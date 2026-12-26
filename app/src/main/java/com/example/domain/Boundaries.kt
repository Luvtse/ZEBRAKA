package com.example.domain

import com.example.core.contracts.AccountStatus
import com.example.core.contracts.CreditTransactionType
import com.example.core.contracts.EntitlementConfig
import com.example.core.contracts.PaymentOrderStatus
import com.example.core.contracts.PaymentProvider
import com.example.core.contracts.PlanTier
import com.example.core.contracts.StoryStatus
import com.example.core.contracts.SupportedCurrency
import com.example.core.contracts.SupportedLanguage
import kotlinx.coroutines.flow.StateFlow

/**
 * Domain boundary models & service contracts isolating presentation from Firebase,
 * AI orchestration, identity, entitlements, wallet, payments, and analytics.
 */

data class UserSession(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val countryCode: String?,
    val preferredLanguage: SupportedLanguage,
    val accountStatus: AccountStatus,
)

interface IdentityBoundary {
    val session: StateFlow<UserSession?>
    suspend fun signOut(): Result<Unit>
}

interface LanguagePreferenceBoundary {
    val interfaceLanguage: StateFlow<SupportedLanguage>
    val outputLanguageOverride: StateFlow<SupportedLanguage?>
    suspend fun setInterfaceLanguage(language: SupportedLanguage)
    suspend fun setOutputLanguageOverride(language: SupportedLanguage?)
}

data class EntitlementSnapshot(
    val planTier: PlanTier,
    val config: EntitlementConfig,
    val remainingMonthlyGenerations: Int,
    val periodEndsAtMillis: Long?,
)

interface EntitlementBoundary {
    suspend fun getMyEntitlements(): Result<EntitlementSnapshot>
}

data class WalletSnapshot(
    val userId: String,
    val availableCredits: Int,
    val reservedCredits: Int,
    val updatedAtMillis: Long,
)

data class CreditTransactionSummary(
    val transactionId: String,
    val type: CreditTransactionType,
    val amount: Int,
    val referenceType: String,
    val referenceId: String,
    val status: String,
    val createdAtMillis: Long,
)

interface WalletBoundary {
    suspend fun getMyWallet(): Result<WalletSnapshot>
    suspend fun listTransactions(limit: Int = 50): Result<List<CreditTransactionSummary>>
}

data class PaymentOrderSummary(
    val orderId: String,
    val packageId: String,
    val provider: PaymentProvider,
    val amountMinor: Long,
    val currency: SupportedCurrency,
    val status: PaymentOrderStatus,
    val createdAtMillis: Long,
)

interface PaymentsBoundary {
    suspend fun listMyPaymentHistory(limit: Int = 50): Result<List<PaymentOrderSummary>>
}

data class StoryMetadata(
    val storyId: String,
    val inputLanguage: SupportedLanguage,
    val outputLanguage: SupportedLanguage,
    val status: StoryStatus,
    val sceneCount: Int,
    val maxScenes: Int,
)

data class GenerationTelemetry(
    val modelName: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val retries: Int,
    val durationMillis: Long,
    val language: SupportedLanguage,
)

interface AnalyticsBoundary {
    fun trackEvent(name: String, properties: Map<String, String> = emptyMap())
}

/**
 * Provides runtime story limits sourced from environment/entitlement configuration.
 */
interface StoryPolicyProvider {
    val activeEntitlement: EntitlementConfig
    val maxScenesPerStory: Int
        get() = activeEntitlement.scenesPerStory
}

class DefaultStoryPolicyProvider(
    override val activeEntitlement: EntitlementConfig = EntitlementConfig.DEFAULT_FREE,
) : StoryPolicyProvider
