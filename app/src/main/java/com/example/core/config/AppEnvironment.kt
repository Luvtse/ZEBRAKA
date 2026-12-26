package com.example.core.config

/**
 * Runtime environment separation without adding Gradle product flavors.
 * Keep secrets, payment keys, and privileged tokens strictly out of client configs.
 */
enum class AppEnvironment(val wireValue: String) {
    DEVELOPMENT("development"),
    STAGING("staging"),
    PRODUCTION("production"),
}

data class EnvironmentConfig(
    val environment: AppEnvironment,
    val firebaseProjectId: String,
    val defaultRegion: String,
    val enforceAppCheck: Boolean,
    val enableVerboseLogging: Boolean,
    val usePaymentSandbox: Boolean,
    val defaultMaxScenes: Int,
) {
    companion object {
        private const val CURRENT_FIREBASE_PROJECT_ID = "gen-lang-client-0699845615"
        private const val DEFAULT_REGION = "europe-west1"
        private const val DEFAULT_FREE_SCENES = 3

        fun forEnvironment(environment: AppEnvironment): EnvironmentConfig = when (environment) {
            AppEnvironment.DEVELOPMENT -> EnvironmentConfig(
                environment = AppEnvironment.DEVELOPMENT,
                firebaseProjectId = CURRENT_FIREBASE_PROJECT_ID,
                defaultRegion = DEFAULT_REGION,
                enforceAppCheck = true,
                enableVerboseLogging = true,
                usePaymentSandbox = true,
                defaultMaxScenes = DEFAULT_FREE_SCENES,
            )

            AppEnvironment.STAGING -> EnvironmentConfig(
                environment = AppEnvironment.STAGING,
                firebaseProjectId = CURRENT_FIREBASE_PROJECT_ID,
                defaultRegion = DEFAULT_REGION,
                enforceAppCheck = true,
                enableVerboseLogging = true,
                usePaymentSandbox = true,
                defaultMaxScenes = DEFAULT_FREE_SCENES,
            )

            AppEnvironment.PRODUCTION -> EnvironmentConfig(
                environment = AppEnvironment.PRODUCTION,
                firebaseProjectId = CURRENT_FIREBASE_PROJECT_ID,
                defaultRegion = DEFAULT_REGION,
                enforceAppCheck = true,
                enableVerboseLogging = false,
                usePaymentSandbox = false,
                defaultMaxScenes = DEFAULT_FREE_SCENES,
            )
        }

        fun resolve(isDebugBuild: Boolean): EnvironmentConfig =
            forEnvironment(if (isDebugBuild) AppEnvironment.DEVELOPMENT else AppEnvironment.PRODUCTION)
    }
}
