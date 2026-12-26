package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.DreamAiRepository
import com.example.data.DreamGenerator
import com.example.data.InvalidScenePayloadException
import com.example.core.contracts.SupportedLanguage
import com.example.data.local.DreamHistoryStore
import com.example.domain.LanguageDetector
import com.example.domain.LanguagePreferenceBoundary
import com.example.domain.StoryUseCases
import com.example.model.AppDestination
import com.example.model.DreamChoice
import com.example.model.DreamMood
import com.example.model.DreamPathStep
import com.example.model.DreamScene
import com.example.model.RetryRequest
import com.example.model.SavedDream
import com.example.model.SceneUiState
import com.example.model.VoiceInsertMode
import com.example.model.ZebrakaUiState
import com.example.auth.GoogleAuthHelper
import com.example.core.contracts.PlanTier
import com.example.data.remote.CloudDreamHistoryRepository
import com.example.data.remote.CloudFreemiumRepository
import com.example.data.remote.CloudIdentityRepository
import com.example.data.remote.CloudPaymentsRepository
import com.example.data.remote.CreditWalletDoc
import com.example.data.remote.FreemiumMappers
import com.example.data.remote.SubscriptionDoc
import com.example.model.AccountUiState
import com.example.model.SyncStatus
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "ZebrakaViewModel"

class ZebrakaViewModel(
    private val dreamGenerator: DreamGenerator = DreamAiRepository(),
    private val historyStore: DreamHistoryStore? = null,
    private val storyUseCases: StoryUseCases = StoryUseCases(
        dreamGenerator = dreamGenerator,
        historyStore = historyStore,
    ),
    private val languagePreferences: LanguagePreferenceBoundary? = null,
    private val currentUser: FirebaseUser? = null,
    private val cloudIdentityRepository: CloudIdentityRepository? = null,
    private val cloudDreamHistoryRepository: CloudDreamHistoryRepository? = null,
    private val cloudFreemiumRepository: CloudFreemiumRepository? = null,
    private val cloudPaymentsRepository: CloudPaymentsRepository? = null,
    private val googleAuthHelper: GoogleAuthHelper? = null,
    private val firebaseAuth: FirebaseAuth? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ZebrakaUiState(
            maxScenes = storyUseCases.maxScenes,
            accountState = AccountUiState(
                uid = currentUser?.uid,
                displayName = currentUser?.displayName,
                email = currentUser?.email,
                photoUrl = currentUser?.photoUrl?.toString(),
            ),
        )
    )
    val uiState: StateFlow<ZebrakaUiState> = _uiState.asStateFlow()

    private var activeGenerationJob: Job? = null
    private val cloudSyncJobs = mutableListOf<Job>()

    init {
        historyStore?.let { store ->
            viewModelScope.launch {
                store.savedDreams.collect { dreams ->
                    _uiState.update { state ->
                        val refreshedSelected = state.selectedSavedDream?.let { current ->
                            dreams.firstOrNull { it.id == current.id }
                        }
                        val pendingMigration = dreams.count { it.cloudStoryId.isNullOrBlank() }
                        state.copy(
                            savedDreams = dreams,
                            selectedSavedDream = refreshedSelected,
                            accountState = state.accountState.copy(
                                localPendingMigrationCount = if (currentUser != null) pendingMigration else 0,
                            ),
                        )
                    }
                }
            }
        }
        languagePreferences?.let { prefs ->
            viewModelScope.launch {
                prefs.interfaceLanguage.collect { uiLang ->
                    _uiState.update { state ->
                        val updatedDetected = if (state.dreamInput.isBlank()) {
                            uiLang
                        } else {
                            state.detectedInputLanguage
                        }
                        state.copy(
                            interfaceLanguage = uiLang,
                            detectedInputLanguage = updatedDetected,
                        )
                    }
                }
            }
            viewModelScope.launch {
                prefs.outputLanguageOverride.collect { overrideLang ->
                    _uiState.update { it.copy(outputLanguageOverride = overrideLang) }
                }
            }
        }

        if (currentUser != null) {
            startCloudSyncForUser(currentUser)
        }
    }

    private fun startCloudSyncForUser(user: FirebaseUser) {
        val uid = user.uid
        val identityRepo = cloudIdentityRepository ?: return
        val storyRepo = cloudDreamHistoryRepository ?: return

        cloudSyncJobs.add(
            viewModelScope.launch {
                _uiState.update { it.copy(accountState = it.accountState.copy(isSyncingCloud = true, cloudSyncError = null)) }
                val bootResult = identityRepo.bootstrapProfileAndSettings(
                    user = user,
                    defaultLanguage = _uiState.value.interfaceLanguage,
                    defaultOutputOverride = _uiState.value.outputLanguageOverride,
                )
                if (bootResult.isFailure) {
                    _uiState.update { state ->
                        state.copy(
                            accountState = state.accountState.copy(
                                isSyncingCloud = false,
                                cloudSyncError = bootResult.exceptionOrNull()?.localizedMessage,
                            )
                        )
                    }
                }

                // Safely auto-migrate existing unsynced local Room dreams (idempotent deterministic IDs).
                val store = historyStore
                if (store != null) {
                    val localSnapshot = runCatching { store.getAllDreamsSnapshot() }.getOrDefault(emptyList())
                    val unsynced = localSnapshot.filter { it.cloudStoryId.isNullOrBlank() }
                    if (unsynced.isNotEmpty()) {
                        migrateLocalHistoryInternal(uid, unsynced, autoTriggered = true)
                    }
                }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                identityRepo.observeUserProfile(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Profile snapshot stream error", fsError ?: error)
                    }
                    .collect { profile ->
                        if (profile != null) {
                            _uiState.update { state ->
                                state.copy(
                                    accountState = state.accountState.copy(
                                        displayName = profile.displayName ?: state.accountState.displayName,
                                        email = profile.email ?: state.accountState.email,
                                        photoUrl = profile.photoUrl ?: state.accountState.photoUrl,
                                    )
                                )
                            }
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                identityRepo.observeUserSettings(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Settings snapshot stream error", fsError ?: error)
                    }
                    .collect { settings ->
                        if (settings != null) {
                            val uiLang = settings.resolvedInterfaceLanguage()
                            val outOverride = settings.resolvedOutputOverride()
                            _uiState.update { state ->
                                state.copy(
                                    interfaceLanguage = uiLang,
                                    outputLanguageOverride = outOverride,
                                )
                            }
                            languagePreferences?.setInterfaceLanguage(uiLang)
                            languagePreferences?.setOutputLanguageOverride(outOverride)
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                storyRepo.observeUserStories(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        _uiState.update { state ->
                            state.copy(
                                accountState = state.accountState.copy(
                                    isSyncingCloud = false,
                                    cloudSyncError = fsError?.localizedMessage ?: error.localizedMessage,
                                )
                            )
                        }
                    }
                    .collect { cloudDocs ->
                        val store = historyStore
                        if (store != null) {
                            for (doc in cloudDocs) {
                                runCatching {
                                    store.upsertFromCloud(uid, doc.toSavedDream())
                                }
                            }
                        }
                        _uiState.update { state ->
                            state.copy(
                                accountState = state.accountState.copy(
                                    isSyncingCloud = false,
                                    cloudSyncError = null,
                                    lastSyncedAtMillis = System.currentTimeMillis(),
                                )
                            )
                        }
                    }
            }
        )

        if (cloudFreemiumRepository != null) {
            startFreemiumObservers(uid, cloudFreemiumRepository)
        }
        if (cloudPaymentsRepository != null) {
            startPaymentObservers(uid, cloudPaymentsRepository)
        }
    }

    private fun startFreemiumObservers(
        uid: String,
        freemiumRepo: CloudFreemiumRepository,
    ) {
        var latestWallet: CreditWalletDoc? = null
        var latestSubscription: SubscriptionDoc? = null

        fun recomputePlanState() {
            val (tier, expired) = FreemiumMappers.resolveEffectiveTier(
                subscription = latestSubscription,
                wallet = latestWallet,
            )
            _uiState.update { state ->
                val updatedFreemium = state.freemiumState.copy(
                    hasServerWallet = latestWallet != null,
                    activePlanTier = tier,
                    isMembershipExpired = expired,
                    membershipAllowanceRemaining = latestWallet?.membershipAllowanceRemaining ?: 0,
                    membershipAllowanceLimit = latestWallet?.membershipAllowanceLimit ?: 0,
                    purchasedCreditsAvailable = latestWallet?.purchasedCreditsAvailable ?: 0,
                    reservedCredits = latestWallet?.reservedCredits ?: 0,
                    membershipPeriodEndsAtMillis = (latestSubscription?.periodEndsAt
                        ?: latestWallet?.membershipPeriodEndsAt)?.toDate()?.time,
                )
                state.copy(
                    freemiumState = updatedFreemium,
                    maxScenes = if (updatedFreemium.hasServerEntitlements) {
                        updatedFreemium.activeEntitlementConfig.scenesPerStory
                    } else {
                        state.maxScenes
                    },
                )
            }
        }

        cloudSyncJobs.add(
            viewModelScope.launch {
                freemiumRepo.observeWallet(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Wallet stream error", fsError ?: error)
                    }
                    .collect { wallet ->
                        latestWallet = wallet
                        recomputePlanState()
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                freemiumRepo.observeSubscriptions(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Subscriptions stream error", fsError ?: error)
                    }
                    .collect { subs ->
                        latestSubscription = subs.firstOrNull()
                        recomputePlanState()
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                freemiumRepo.observeTransactions(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Transactions ledger stream error", fsError ?: error)
                    }
                    .collect { txs ->
                        _uiState.update { state ->
                            state.copy(
                                freemiumState = state.freemiumState.copy(recentTransactions = txs)
                            )
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                freemiumRepo.observeEntitlementCatalog()
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Entitlements catalog stream error", fsError ?: error)
                    }
                    .collect { catalog ->
                        if (catalog.isNotEmpty()) {
                            _uiState.update { state ->
                                val nextFreemium = state.freemiumState.copy(
                                    hasServerEntitlements = true,
                                    freePlanConfig = catalog[PlanTier.FREE]
                                        ?: state.freemiumState.freePlanConfig,
                                    premiumPlanConfig = catalog[PlanTier.PREMIUM]
                                        ?: state.freemiumState.premiumPlanConfig,
                                )
                                state.copy(
                                    freemiumState = nextFreemium,
                                    maxScenes = nextFreemium.activeEntitlementConfig.scenesPerStory,
                                )
                            }
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                freemiumRepo.observeStoryCreditCost()
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Freemium config stream error", fsError ?: error)
                    }
                    .collect { cost ->
                        if (cost != null) {
                            _uiState.update { state ->
                                state.copy(
                                    freemiumState = state.freemiumState.copy(storyCreditCost = cost)
                                )
                            }
                        }
                    }
            }
        )
    }

    private fun startPaymentObservers(
        uid: String,
        paymentsRepo: CloudPaymentsRepository,
    ) {
        cloudSyncJobs.add(
            viewModelScope.launch {
                paymentsRepo.observeActivePackages()
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Pricing packages stream error", fsError ?: error)
                    }
                    .collect { pkgs ->
                        if (pkgs.isNotEmpty()) {
                            _uiState.update { state ->
                                state.copy(
                                    paymentState = state.paymentState.copy(
                                        hasServerPackages = true,
                                        packages = pkgs,
                                    )
                                )
                            }
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                paymentsRepo.observePaymentConfig()
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Payment config stream error", fsError ?: error)
                    }
                    .collect { config ->
                        _uiState.update { state ->
                            state.copy(
                                paymentState = state.paymentState.copy(config = config)
                            )
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                paymentsRepo.observeMyPaymentOrders(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Payment orders stream error", fsError ?: error)
                    }
                    .collect { orders ->
                        _uiState.update { state ->
                            state.copy(
                                paymentState = state.paymentState.copy(orders = orders)
                            )
                        }
                    }
            }
        )

        cloudSyncJobs.add(
            viewModelScope.launch {
                paymentsRepo.observeMyPaymentTransactions(uid)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (error is CancellationException && fsError == null) throw error
                        Log.w(TAG, "Payment transactions stream error", fsError ?: error)
                    }
                    .collect { txs ->
                        _uiState.update { state ->
                            state.copy(
                                paymentState = state.paymentState.copy(transactions = txs)
                            )
                        }
                    }
            }
        )
    }

    fun openWalletDialog() {
        _uiState.update { it.copy(showWalletDialog = true) }
    }

    fun dismissWalletDialog() {
        _uiState.update { it.copy(showWalletDialog = false) }
    }

    fun openProfileDialog() {
        _uiState.update { state ->
            state.copy(
                showProfileDialog = true,
                accountState = state.accountState.copy(
                    migrationStatusMessage = null,
                    deleteAccountError = null,
                    requiresReauthForDeletion = false,
                ),
            )
        }
    }

    fun dismissProfileDialog() {
        _uiState.update { it.copy(showProfileDialog = false) }
    }

    fun migrateLocalHistoryToCloud() {
        val uid = currentUser?.uid ?: return
        val store = historyStore ?: return
        if (_uiState.value.accountState.isMigratingLocal) return
        viewModelScope.launch {
            val unsynced = runCatching { store.getAllDreamsSnapshot() }
                .getOrDefault(emptyList())
                .filter { it.cloudStoryId.isNullOrBlank() }
            migrateLocalHistoryInternal(uid, unsynced, autoTriggered = false)
        }
    }

    private suspend fun migrateLocalHistoryInternal(
        uid: String,
        unsynced: List<SavedDream>,
        autoTriggered: Boolean,
    ) {
        val storyRepo = cloudDreamHistoryRepository ?: return
        val identityRepo = cloudIdentityRepository ?: return
        val store = historyStore ?: return
        if (unsynced.isEmpty()) return

        _uiState.update { state ->
            state.copy(
                accountState = state.accountState.copy(
                    isMigratingLocal = true,
                    migrationStatusMessage = null,
                )
            )
        }
        val migrationResult = storyRepo.migrateLocalDreams(
            uid = uid,
            localDreams = unsynced,
            maxScenes = storyUseCases.maxScenes,
            onDreamMigrated = { localId, cloudStoryId ->
                store.markDreamSynced(localId, cloudStoryId, uid, SyncStatus.SYNCED)
            },
        )
        if (migrationResult.isSuccess) {
            val count = migrationResult.getOrDefault(0)
            if (count > 0) {
                identityRepo.markLocalHistoryMigrated(uid)
            }
            _uiState.update { state ->
                state.copy(
                    accountState = state.accountState.copy(
                        isMigratingLocal = false,
                        cloudSyncError = null,
                        migrationStatusMessage = if (!autoTriggered && count > 0) {
                            "Synced $count dream(s)."
                        } else {
                            null
                        },
                        lastSyncedAtMillis = System.currentTimeMillis(),
                    )
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    accountState = state.accountState.copy(
                        isMigratingLocal = false,
                        cloudSyncError = migrationResult.exceptionOrNull()?.localizedMessage,
                    )
                )
            }
        }
    }

    fun signOut() {
        val helper = googleAuthHelper ?: return
        viewModelScope.launch {
            cloudSyncJobs.forEach { it.cancel() }
            cloudSyncJobs.clear()
            withContext(NonCancellable) {
                helper.signOut()
            }
        }
    }

    fun deleteAccountAndData() {
        val user = currentUser ?: firebaseAuth?.currentUser ?: return
        val uid = user.uid
        val identityRepo = cloudIdentityRepository ?: return
        val storyRepo = cloudDreamHistoryRepository ?: return
        val helper = googleAuthHelper ?: return

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    accountState = state.accountState.copy(
                        isDeletingAccount = true,
                        deleteAccountError = null,
                        requiresReauthForDeletion = false,
                    )
                )
            }

            // Stop active listeners first so deletion doesn't race into PERMISSION_DENIED.
            cloudSyncJobs.forEach { it.cancel() }
            cloudSyncJobs.clear()

            try {
                // Attempt Auth deletion check first or delete cloud data then Auth user.
                val deleteCloudResult = identityRepo.deleteAllUserData(uid, storyRepo)
                if (deleteCloudResult.isFailure) {
                    val errorMsg = deleteCloudResult.exceptionOrNull()?.localizedMessage
                        ?: "Failed to remove cloud data."
                    _uiState.update { state ->
                        state.copy(
                            accountState = state.accountState.copy(
                                isDeletingAccount = false,
                                deleteAccountError = errorMsg,
                            )
                        )
                    }
                    return@launch
                }

                // Clear local device dream history.
                historyStore?.clearAll()

                // Delete Firebase Auth user (handles recent-login requirement gracefully).
                try {
                    user.delete().await()
                } catch (recentLogin: FirebaseAuthRecentLoginRequiredException) {
                    Log.w(TAG, "Recent login required before deleting Firebase Auth account", recentLogin)
                    _uiState.update { state ->
                        state.copy(
                            accountState = state.accountState.copy(
                                isDeletingAccount = false,
                                requiresReauthForDeletion = true,
                            )
                        )
                    }
                    return@launch
                }

                withContext(NonCancellable) {
                    helper.signOut()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Account deletion failed", e)
                _uiState.update { state ->
                    state.copy(
                        accountState = state.accountState.copy(
                            isDeletingAccount = false,
                            deleteAccountError = e.localizedMessage ?: "Account deletion failed.",
                        )
                    )
                }
            }
        }
    }

    fun openLanguageDialog() {
        _uiState.update { it.copy(showLanguageDialog = true) }
    }

    fun dismissLanguageDialog() {
        _uiState.update { it.copy(showLanguageDialog = false) }
    }

    fun setInterfaceLanguage(language: SupportedLanguage) {
        _uiState.update { state ->
            val updatedDetected = if (state.dreamInput.isBlank()) {
                language
            } else {
                state.detectedInputLanguage
            }
            state.copy(
                interfaceLanguage = language,
                detectedInputLanguage = updatedDetected,
            )
        }
        languagePreferences?.let { prefs ->
            viewModelScope.launch {
                prefs.setInterfaceLanguage(language)
            }
        }
        val uid = currentUser?.uid
        val identityRepo = cloudIdentityRepository
        if (uid != null && identityRepo != null) {
            viewModelScope.launch {
                identityRepo.syncLanguagePreferences(
                    uid = uid,
                    interfaceLanguage = language,
                    outputLanguageOverride = _uiState.value.outputLanguageOverride,
                )
            }
        }
    }

    fun setOutputLanguageOverride(language: SupportedLanguage?) {
        _uiState.update { it.copy(outputLanguageOverride = language) }
        languagePreferences?.let { prefs ->
            viewModelScope.launch {
                prefs.setOutputLanguageOverride(language)
            }
        }
        val uid = currentUser?.uid
        val identityRepo = cloudIdentityRepository
        if (uid != null && identityRepo != null) {
            viewModelScope.launch {
                identityRepo.syncLanguagePreferences(
                    uid = uid,
                    interfaceLanguage = _uiState.value.interfaceLanguage,
                    outputLanguageOverride = language,
                )
            }
        }
    }

    fun openHistory() {
        _uiState.update { state ->
            state.copy(destination = AppDestination.HISTORY)
        }
    }

    fun closeHistory() {
        _uiState.update { state ->
            state.copy(
                destination = AppDestination.HOME,
                selectedSavedDream = null,
                shareErrorMessage = null,
            )
        }
    }

    fun setHistoryMoodFilter(mood: DreamMood?) {
        _uiState.update { it.copy(historyMoodFilter = mood) }
    }

    fun openSavedDream(dream: SavedDream) {
        _uiState.update { state ->
            state.copy(
                selectedSavedDream = dream,
                shareErrorMessage = null,
            )
        }
    }

    fun closeSavedDream() {
        _uiState.update { state ->
            state.copy(
                selectedSavedDream = null,
                shareErrorMessage = null,
            )
        }
    }

    fun deleteSavedDream(id: Long) {
        val store = historyStore ?: return
        val targetCloudId = _uiState.value.savedDreams.firstOrNull { it.id == id }?.cloudStoryId
        viewModelScope.launch {
            try {
                store.deleteDream(id)
                val uid = currentUser?.uid
                val storyRepo = cloudDreamHistoryRepository
                if (uid != null && storyRepo != null && !targetCloudId.isNullOrBlank()) {
                    storyRepo.deleteStory(uid, targetCloudId)
                }
                _uiState.update { state ->
                    if (state.selectedSavedDream?.id == id) {
                        state.copy(selectedSavedDream = null)
                    } else {
                        state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete dream $id", e)
            }
        }
    }

    fun clearAllSavedDreams() {
        val store = historyStore ?: return
        viewModelScope.launch {
            try {
                store.clearAll()
                val uid = currentUser?.uid
                val storyRepo = cloudDreamHistoryRepository
                if (uid != null && storyRepo != null) {
                    storyRepo.deleteAllUserStoriesAndDreams(uid)
                }
                _uiState.update { state ->
                    state.copy(
                        selectedSavedDream = null,
                        historyMoodFilter = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear dream journal", e)
            }
        }
    }

    fun onDreamInputChanged(newText: String) {
        _uiState.update { state ->
            val detected = LanguageDetector.detectInputLanguage(
                text = newText,
                fallbackLanguage = state.interfaceLanguage,
            )
            state.copy(
                dreamInput = newText,
                detectedInputLanguage = detected,
                inputErrorMessage = null,
            )
        }
    }

    fun applyStarterPrompt(prompt: String) {
        _uiState.update { state ->
            val detected = LanguageDetector.detectInputLanguage(
                text = prompt,
                fallbackLanguage = state.interfaceLanguage,
            )
            state.copy(
                dreamInput = prompt,
                detectedInputLanguage = detected,
                inputErrorMessage = null,
                voiceStatusMessage = null,
                hasTranscribedText = false,
            )
        }
    }

    fun clearInput() {
        _uiState.update { state ->
            state.copy(
                dreamInput = "",
                detectedInputLanguage = state.interfaceLanguage,
                partialTranscript = "",
                inputErrorMessage = null,
                voiceStatusMessage = null,
                hasTranscribedText = false,
            )
        }
    }

    fun onVoiceInsertModeChanged(mode: VoiceInsertMode) {
        _uiState.update { it.copy(voiceInsertMode = mode) }
    }

    fun onVoiceEngineChanged(isOnDevice: Boolean) {
        _uiState.update { it.copy(isOnDeviceVoice = isOnDevice) }
    }

    fun onVoiceRmsChanged(level: Float) {
        _uiState.update { state ->
            if (!state.isListening && level > 0f) state else state.copy(voiceLevel = level.coerceIn(0f, 1f))
        }
    }

    fun onListeningChanged(isListening: Boolean) {
        _uiState.update { state ->
            state.copy(
                isListening = isListening,
                voiceLevel = if (isListening) state.voiceLevel else 0f,
                voiceStatusMessage = if (isListening) null else state.voiceStatusMessage,
                inputErrorMessage = if (isListening) null else state.inputErrorMessage,
            )
        }
    }

    fun onVoicePartialResult(partialText: String) {
        _uiState.update { state ->
            state.copy(
                partialTranscript = partialText,
                inputErrorMessage = null,
            )
        }
    }

    fun onVoiceFinalResult(finalText: String) {
        val cleaned = finalText.trim()
        if (cleaned.isEmpty()) {
            _uiState.update { state ->
                state.copy(
                    isListening = false,
                    voiceLevel = 0f,
                    partialTranscript = "",
                )
            }
            return
        }

        _uiState.update { state ->
            val mergedInput = mergeTranscript(
                existing = state.dreamInput,
                transcript = cleaned,
                mode = state.voiceInsertMode,
            )
            val detected = LanguageDetector.detectInputLanguage(
                text = mergedInput,
                fallbackLanguage = state.interfaceLanguage,
            )
            state.copy(
                dreamInput = mergedInput,
                detectedInputLanguage = detected,
                partialTranscript = "",
                isListening = false,
                voiceLevel = 0f,
                inputErrorMessage = null,
                voiceStatusMessage = null,
                hasTranscribedText = true,
                focusInputNonce = state.focusInputNonce + 1,
            )
        }
    }

    fun commitPendingPartialIfNeeded() {
        val pending = _uiState.value.partialTranscript.trim()
        if (pending.isNotEmpty()) {
            onVoiceFinalResult(pending)
        } else {
            _uiState.update { it.copy(isListening = false, voiceLevel = 0f) }
        }
    }

    fun onVoiceError(message: String) {
        _uiState.update { state ->
            state.copy(
                isListening = false,
                voiceLevel = 0f,
                partialTranscript = "",
                voiceStatusMessage = message,
            )
        }
    }

    fun dismissVoiceStatus() {
        _uiState.update { it.copy(voiceStatusMessage = null) }
    }

    private fun mergeTranscript(
        existing: String,
        transcript: String,
        mode: VoiceInsertMode,
    ): String {
        val trimmedExisting = existing.trim()
        if (trimmedExisting.isEmpty() || mode == VoiceInsertMode.REPLACE) {
            return transcript
        }
        return "$trimmedExisting $transcript"
    }

    fun setSharingState(isSharing: Boolean, errorMessage: String? = null) {
        _uiState.update { state ->
            state.copy(
                isSharing = isSharing,
                shareErrorMessage = errorMessage,
            )
        }
    }

    fun dismissShareError() {
        _uiState.update { it.copy(shareErrorMessage = null) }
    }

    fun generateDream() {
        val dreamText = _uiState.value.dreamInput.trim()
        if (dreamText.isEmpty()) {
            _uiState.update { it.copy(inputErrorMessage = "Enter or speak a dream fragment first.") }
            return
        }

        val currentSnapshot = _uiState.value
        val (detectedInput, resolvedOutput) = LanguageDetector.resolveStoryLanguages(
            dreamText = dreamText,
            interfaceLanguage = currentSnapshot.interfaceLanguage,
            outputLanguageOverride = currentSnapshot.outputLanguageOverride,
        )

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    originalDreamText = dreamText,
                    detectedInputLanguage = detectedInput,
                    activeStoryOutputLanguage = resolvedOutput,
                    sceneCount = 0,
                    pathHistory = emptyList(),
                    isCurrentDreamSaved = false,
                    inputErrorMessage = null,
                    shareErrorMessage = null,
                    hasTranscribedText = false,
                    sceneState = SceneUiState.Loading(isTransition = false),
                )
            }

            try {
                val scene = storyUseCases.startStory(
                    dreamText = dreamText,
                    outputLanguage = resolvedOutput,
                )
                _uiState.update { state ->
                    state.copy(
                        sceneCount = 1,
                        maxScenes = storyUseCases.maxScenes,
                        sceneState = SceneUiState.Success(scene),
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Initial dream scene timed out", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = "Generation timed out. Please try again.",
                            retryRequest = RetryRequest.InitialGeneration,
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidScenePayloadException) {
                Log.e(TAG, "Initial scene remained invalid after retry", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = "The dream lost its thread. Please try again.",
                            retryRequest = RetryRequest.InitialGeneration,
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate initial dream scene", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = e.localizedMessage ?: "Unable to generate dream scene.",
                            retryRequest = RetryRequest.InitialGeneration,
                        )
                    )
                }
            }
        }
    }

    fun selectChoice(choice: DreamChoice) {
        val snapshot = _uiState.value
        val currentScene = (snapshot.sceneState as? SceneUiState.Success)?.scene ?: return
        if (snapshot.isGenerating || !storyUseCases.canAdvanceScene(snapshot.sceneCount)) {
            return
        }

        val nextSceneNumber = snapshot.sceneCount + 1
        val newStep = DreamPathStep(
            sceneNumber = snapshot.sceneCount,
            sceneTitle = currentScene.sceneTitle,
            choiceText = choice.text,
            action = choice.nextAction,
            mood = currentScene.mood,
        )

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    shareErrorMessage = null,
                    sceneState = SceneUiState.Loading(
                        isTransition = true,
                        activeChoiceLabel = choice.text,
                    ),
                )
            }

            try {
                val nextScene = storyUseCases.advanceStory(
                    originalDreamText = snapshot.originalDreamText,
                    previousSceneTitle = currentScene.sceneTitle,
                    selectedChoice = choice,
                    currentSceneCount = snapshot.sceneCount,
                    outputLanguage = snapshot.activeStoryOutputLanguage,
                )
                val completedPath = snapshot.pathHistory + newStep
                _uiState.update { state ->
                    state.copy(
                        sceneCount = nextSceneNumber,
                        maxScenes = storyUseCases.maxScenes,
                        pathHistory = completedPath,
                        sceneState = SceneUiState.Success(nextScene),
                    )
                }
                if (storyUseCases.isStoryComplete(nextSceneNumber)) {
                    persistCompletedDream(
                        originalDreamText = snapshot.originalDreamText,
                        finalScene = nextScene,
                        choicesMade = completedPath,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Scene transition timed out", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = "Generation timed out. Please try again.",
                            retryRequest = RetryRequest.ChoiceTransition(
                                choice = choice,
                                previousSceneTitle = currentScene.sceneTitle,
                                pendingStep = newStep,
                            ),
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidScenePayloadException) {
                Log.e(TAG, "Transition scene remained invalid after retry", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = "The dream lost its thread. Please try again.",
                            retryRequest = RetryRequest.ChoiceTransition(
                                choice = choice,
                                previousSceneTitle = currentScene.sceneTitle,
                                pendingStep = newStep,
                            ),
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate next dream scene", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = e.localizedMessage ?: "Unable to continue the dream.",
                            retryRequest = RetryRequest.ChoiceTransition(
                                choice = choice,
                                previousSceneTitle = currentScene.sceneTitle,
                                pendingStep = newStep,
                            ),
                        )
                    )
                }
            }
        }
    }

    fun retryLastError() {
        val errorState = _uiState.value.sceneState as? SceneUiState.Error ?: return
        when (val request = errorState.retryRequest) {
            RetryRequest.InitialGeneration -> generateDream()
            is RetryRequest.ChoiceTransition -> retryChoiceTransition(request)
        }
    }

    private fun retryChoiceTransition(request: RetryRequest.ChoiceTransition) {
        val snapshot = _uiState.value
        val nextSceneNumber = snapshot.sceneCount + 1

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    sceneState = SceneUiState.Loading(
                        isTransition = true,
                        activeChoiceLabel = request.choice.text,
                    )
                )
            }
            try {
                val nextScene = storyUseCases.advanceStory(
                    originalDreamText = snapshot.originalDreamText,
                    previousSceneTitle = request.previousSceneTitle,
                    selectedChoice = request.choice,
                    currentSceneCount = snapshot.sceneCount,
                    outputLanguage = snapshot.activeStoryOutputLanguage,
                )
                val completedPath = snapshot.pathHistory + request.pendingStep
                _uiState.update { state ->
                    state.copy(
                        sceneCount = nextSceneNumber,
                        maxScenes = storyUseCases.maxScenes,
                        pathHistory = completedPath,
                        sceneState = SceneUiState.Success(nextScene),
                    )
                }
                if (storyUseCases.isStoryComplete(nextSceneNumber)) {
                    persistCompletedDream(
                        originalDreamText = snapshot.originalDreamText,
                        finalScene = nextScene,
                        choicesMade = completedPath,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Retry choice transition timed out", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = "Generation timed out. Please try again.",
                            retryRequest = request,
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Retry choice transition failed", e)
                _uiState.update { state ->
                    state.copy(
                        sceneState = SceneUiState.Error(
                            message = e.localizedMessage ?: "Unable to continue the dream.",
                            retryRequest = request,
                        )
                    )
                }
            }
        }
    }

    private fun persistCompletedDream(
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
    ) {
        val store = historyStore ?: return
        val snapshot = _uiState.value
        val uid = currentUser?.uid
        val inputLang = snapshot.detectedInputLanguage
        val outputLang = snapshot.activeStoryOutputLanguage
        viewModelScope.launch {
            try {
                val localId = store.saveCompletedDreamWithMetadata(
                    originalDreamText = originalDreamText.trim(),
                    finalScene = finalScene,
                    choicesMade = choicesMade,
                    inputLanguage = inputLang,
                    outputLanguage = outputLang,
                    userId = uid,
                    cloudStoryId = null,
                    syncStatus = if (uid != null) SyncStatus.SYNCING else SyncStatus.LOCAL_ONLY,
                )
                _uiState.update { it.copy(isCurrentDreamSaved = true) }

                val storyRepo = cloudDreamHistoryRepository
                if (uid != null && storyRepo != null) {
                    val cloudResult = storyRepo.saveCompletedStory(
                        uid = uid,
                        originalDreamText = originalDreamText,
                        finalScene = finalScene,
                        choicesMade = choicesMade,
                        inputLanguage = inputLang,
                        outputLanguage = outputLang,
                        maxScenes = storyUseCases.maxScenes,
                        localRoomId = localId,
                        source = "cloud",
                    )
                    if (cloudResult.isSuccess) {
                        store.markDreamSynced(localId, cloudResult.getOrThrow(), uid, SyncStatus.SYNCED)
                    } else {
                        store.markDreamSynced(localId, "", uid, SyncStatus.ERROR)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save completed dream", e)
            }
        }
    }

    fun startNewDream() {
        activeGenerationJob?.cancel()
        _uiState.update { state ->
            ZebrakaUiState(
                destination = AppDestination.HOME,
                dreamInput = "",
                maxScenes = storyUseCases.maxScenes,
                isListening = state.isListening,
                savedDreams = state.savedDreams,
                interfaceLanguage = state.interfaceLanguage,
                outputLanguageOverride = state.outputLanguageOverride,
                detectedInputLanguage = state.interfaceLanguage,
                activeStoryOutputLanguage = state.outputLanguageOverride ?: state.interfaceLanguage,
                accountState = state.accountState,
                freemiumState = state.freemiumState,
                paymentState = state.paymentState,
            )
        }
    }

    override fun onCleared() {
        cloudSyncJobs.forEach { it.cancel() }
        cloudSyncJobs.clear()
        super.onCleared()
    }
}

class ZebrakaViewModelFactory(
    private val dreamGenerator: DreamGenerator,
    private val historyStore: DreamHistoryStore,
    private val storyUseCases: StoryUseCases = StoryUseCases(
        dreamGenerator = dreamGenerator,
        historyStore = historyStore,
    ),
    private val languagePreferences: LanguagePreferenceBoundary? = null,
    private val currentUser: FirebaseUser? = null,
    private val cloudIdentityRepository: CloudIdentityRepository? = null,
    private val cloudDreamHistoryRepository: CloudDreamHistoryRepository? = null,
    private val cloudFreemiumRepository: CloudFreemiumRepository? = null,
    private val cloudPaymentsRepository: CloudPaymentsRepository? = null,
    private val googleAuthHelper: GoogleAuthHelper? = null,
    private val firebaseAuth: FirebaseAuth? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ZebrakaViewModel::class.java)) {
            return ZebrakaViewModel(
                dreamGenerator = dreamGenerator,
                historyStore = historyStore,
                storyUseCases = storyUseCases,
                languagePreferences = languagePreferences,
                currentUser = currentUser,
                cloudIdentityRepository = cloudIdentityRepository,
                cloudDreamHistoryRepository = cloudDreamHistoryRepository,
                cloudFreemiumRepository = cloudFreemiumRepository,
                cloudPaymentsRepository = cloudPaymentsRepository,
                googleAuthHelper = googleAuthHelper,
                firebaseAuth = firebaseAuth,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
