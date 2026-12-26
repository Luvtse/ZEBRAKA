package com.example.model

enum class DreamMood(val wireValue: String) {
    EERIE("eerie"),
    JOYFUL("joyful"),
    ABSURD("absurd"),
    TENSE("tense"),
    CALM("calm");

    companion object {
        fun fromWireValue(value: String): DreamMood? =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
    }
}

enum class ChoiceAction(val wireValue: String) {
    CONTINUE("continue"),
    REWRITE("rewrite"),
    EXPLORE("explore");

    companion object {
        fun fromWireValue(value: String): ChoiceAction? =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
    }
}

data class DreamChoice(
    val text: String,
    val nextAction: ChoiceAction,
)

data class DreamScene(
    val sceneTitle: String,
    val sceneDescription: String,
    val mood: DreamMood,
    val choices: List<DreamChoice>,
    val storyId: String? = null,
    val sceneNumber: Int? = null,
    val isFinalScene: Boolean? = null,
)

data class DreamPathStep(
    val sceneNumber: Int,
    val sceneTitle: String,
    val choiceText: String,
    val action: ChoiceAction,
    val mood: DreamMood,
)

sealed interface SceneUiState {
    data object Idle : SceneUiState
    data class Loading(val isTransition: Boolean, val activeChoiceLabel: String? = null) : SceneUiState
    data class Success(val scene: DreamScene) : SceneUiState
    data class Error(val message: String, val retryRequest: RetryRequest) : SceneUiState
}

sealed interface RetryRequest {
    data object InitialGeneration : RetryRequest
    data class ChoiceTransition(
        val choice: DreamChoice,
        val previousSceneTitle: String,
        val pendingStep: DreamPathStep,
    ) : RetryRequest
}

enum class VoiceInsertMode {
    APPEND,
    REPLACE,
}

enum class AppDestination {
    HOME,
    HISTORY,
}

enum class SyncStatus(val wireValue: String) {
    LOCAL_ONLY("local_only"),
    SYNCING("syncing"),
    SYNCED("synced"),
    ERROR("error");

    companion object {
        fun fromWireValue(value: String): SyncStatus =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
                ?: LOCAL_ONLY
    }
}

data class AccountUiState(
    val uid: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val isSyncingCloud: Boolean = false,
    val isMigratingLocal: Boolean = false,
    val localPendingMigrationCount: Int = 0,
    val cloudSyncError: String? = null,
    val migrationStatusMessage: String? = null,
    val isDeletingAccount: Boolean = false,
    val deleteAccountError: String? = null,
    val requiresReauthForDeletion: Boolean = false,
    val lastSyncedAtMillis: Long? = null,
)

data class SavedDream(
    val id: Long,
    val originalDreamText: String,
    val sceneTitle: String,
    val sceneDescription: String,
    val mood: DreamMood,
    val choicesMade: List<DreamPathStep>,
    val timestamp: Long,
    val cloudStoryId: String? = null,
    val inputLanguage: com.example.core.contracts.SupportedLanguage =
        com.example.core.contracts.SupportedLanguage.ENGLISH,
    val outputLanguage: com.example.core.contracts.SupportedLanguage =
        com.example.core.contracts.SupportedLanguage.ENGLISH,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
) {
    fun toFinalScene(): DreamScene = DreamScene(
        sceneTitle = sceneTitle,
        sceneDescription = sceneDescription,
        mood = mood,
        choices = emptyList(),
    )
}

data class ZebrakaUiState(
    val destination: AppDestination = AppDestination.HOME,
    val dreamInput: String = "",
    val originalDreamText: String = "",
    val sceneCount: Int = 0,
    val maxScenes: Int = MAX_DREAM_SCENES,
    val pathHistory: List<DreamPathStep> = emptyList(),
    val sceneState: SceneUiState = SceneUiState.Idle,
    val isCurrentDreamSaved: Boolean = false,
    val isListening: Boolean = false,
    val voiceLevel: Float = 0f,
    val partialTranscript: String = "",
    val isOnDeviceVoice: Boolean = false,
    val voiceInsertMode: VoiceInsertMode = VoiceInsertMode.APPEND,
    val voiceStatusMessage: String? = null,
    val isSharing: Boolean = false,
    val shareErrorMessage: String? = null,
    val inputErrorMessage: String? = null,
    val hasTranscribedText: Boolean = false,
    val focusInputNonce: Int = 0,
    val savedDreams: List<SavedDream> = emptyList(),
    val historyMoodFilter: DreamMood? = null,
    val selectedSavedDream: SavedDream? = null,
    val interfaceLanguage: com.example.core.contracts.SupportedLanguage =
        com.example.core.contracts.SupportedLanguage.ENGLISH,
    val outputLanguageOverride: com.example.core.contracts.SupportedLanguage? = null,
    val detectedInputLanguage: com.example.core.contracts.SupportedLanguage =
        com.example.core.contracts.SupportedLanguage.ENGLISH,
    val activeStoryOutputLanguage: com.example.core.contracts.SupportedLanguage =
        com.example.core.contracts.SupportedLanguage.ENGLISH,
    val showLanguageDialog: Boolean = false,
    val showProfileDialog: Boolean = false,
    val showWalletDialog: Boolean = false,
    val accountState: AccountUiState = AccountUiState(),
    val freemiumState: com.example.data.remote.FreemiumUiState =
        com.example.data.remote.FreemiumUiState(),
    val paymentState: com.example.data.remote.PaymentUiState =
        com.example.data.remote.PaymentUiState(),
) {
    val effectiveOutputLanguage: com.example.core.contracts.SupportedLanguage
        get() = outputLanguageOverride ?: detectedInputLanguage

    val isGenerating: Boolean
        get() = sceneState is SceneUiState.Loading

    val isDreamComplete: Boolean
        get() = sceneCount >= maxScenes && sceneState is SceneUiState.Success

    val canGenerateInitial: Boolean
        get() = !isGenerating && dreamInput.isNotBlank()

    val filteredSavedDreams: List<SavedDream>
        get() = if (historyMoodFilter == null) {
            savedDreams
        } else {
            savedDreams.filter { it.mood == historyMoodFilter }
        }
}

const val MAX_DREAM_SCENES = 3
