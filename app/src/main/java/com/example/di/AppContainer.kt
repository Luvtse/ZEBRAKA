package com.example.di

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.auth.GoogleAuthHelper
import com.example.core.config.EnvironmentConfig
import com.example.core.contracts.EntitlementConfig
import com.example.data.DreamAiRepository
import com.example.data.DreamGenerator
import com.example.data.local.DreamHistoryStore
import com.example.data.local.LanguagePreferencesRepository
import com.example.data.local.RoomDreamHistoryRepository
import com.example.data.local.ZebrakaDatabase
import com.example.data.remote.CloudDreamHistoryRepository
import com.example.data.remote.CloudFreemiumRepository
import com.example.data.remote.CloudIdentityRepository
import com.example.data.remote.CloudPaymentsRepository
import com.example.domain.DefaultStoryPolicyProvider
import com.example.domain.LanguagePreferenceBoundary
import com.example.domain.StoryPolicyProvider
import com.example.domain.StoryUseCases
import com.example.ui.ZebrakaViewModelFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

/**
 * Manual dependency container keeping construction boundaries explicit without
 * adding annotation-processing DI overhead.
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val environmentConfig: EnvironmentConfig =
        EnvironmentConfig.resolve(isDebugBuild = BuildConfig.DEBUG)

    val storyPolicyProvider: StoryPolicyProvider = DefaultStoryPolicyProvider(
        activeEntitlement = EntitlementConfig.DEFAULT_FREE.copy(
            scenesPerStory = environmentConfig.defaultMaxScenes,
        )
    )

    val firebaseAuth: FirebaseAuth by lazy {
        FirebaseAuth.getInstance()
    }

    /**
     * Always binds to the single named Firestore database configured in
     * `firebase_applet_config.xml`, with persistent offline disk cache enabled.
     */
    val firestore: FirebaseFirestore by lazy {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId).apply {
            runCatching {
                firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(
                        persistentCacheSettings {
                            // Uses Firestore's default safe persistent cache size for offline access.
                        }
                    )
                }
            }
        }
    }

    val googleAuthHelper: GoogleAuthHelper by lazy {
        GoogleAuthHelper(appContext, firebaseAuth)
    }

    val cloudIdentityRepository: CloudIdentityRepository by lazy {
        CloudIdentityRepository(firestore)
    }

    val cloudDreamHistoryRepository: CloudDreamHistoryRepository by lazy {
        CloudDreamHistoryRepository(firestore)
    }

    val cloudFreemiumRepository: CloudFreemiumRepository by lazy {
        CloudFreemiumRepository(firestore)
    }

    val cloudPaymentsRepository: CloudPaymentsRepository by lazy {
        CloudPaymentsRepository(firestore)
    }

    val historyStore: DreamHistoryStore by lazy {
        RoomDreamHistoryRepository(
            ZebrakaDatabase.getInstance(appContext).dreamHistoryDao()
        )
    }

    val dreamGenerator: DreamGenerator by lazy {
        DreamAiRepository()
    }

    val languagePreferences: LanguagePreferenceBoundary by lazy {
        LanguagePreferencesRepository(appContext)
    }

    val storyUseCases: StoryUseCases by lazy {
        StoryUseCases(
            dreamGenerator = dreamGenerator,
            historyStore = historyStore,
            policyProvider = storyPolicyProvider,
        )
    }

    fun zebrakaViewModelFactory(currentUser: FirebaseUser? = null): ZebrakaViewModelFactory =
        ZebrakaViewModelFactory(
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
        )
}
