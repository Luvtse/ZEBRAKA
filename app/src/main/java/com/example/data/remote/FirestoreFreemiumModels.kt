package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.contracts.CreditTransactionType
import com.example.core.contracts.EntitlementConfig
import com.example.core.contracts.PlanTier
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.IgnoreExtraProperties

enum class CreditPool(val wireValue: String) {
    MEMBERSHIP_ALLOWANCE("membership_allowance"),
    PURCHASED_CREDITS("purchased_credits");

    companion object {
        fun fromWireValue(value: String?): CreditPool =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }
                ?: MEMBERSHIP_ALLOWANCE
    }
}

@Keep
@IgnoreExtraProperties
data class CreditWalletDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planTier: String = PlanTier.FREE.wireValue,
    val availableCredits: Int = 0,
    val membershipAllowanceRemaining: Int = 0,
    val membershipAllowanceLimit: Int = 0,
    val purchasedCreditsAvailable: Int = 0,
    val reservedCredits: Int = 0,
    val membershipPeriodEndsAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun resolvedPlanTier(): PlanTier =
        PlanTier.entries.firstOrNull { it.wireValue.equals(planTier, ignoreCase = true) }
            ?: PlanTier.FREE
}

@Keep
@IgnoreExtraProperties
data class CreditTransactionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transactionType: String = CreditTransactionType.FREE_ALLOCATION.wireValue,
    val creditPool: String = CreditPool.MEMBERSHIP_ALLOWANCE.wireValue,
    val amount: Int = 0,
    val referenceType: String = "",
    val referenceId: String = "",
    val idempotencyKey: String = "",
    val status: String = "committed",
    val reason: String? = null,
    val createdAt: Timestamp? = null,
) {
    fun resolvedType(): CreditTransactionType =
        CreditTransactionType.entries.firstOrNull {
            it.wireValue.equals(transactionType, ignoreCase = true)
        } ?: CreditTransactionType.FREE_ALLOCATION

    fun resolvedPool(): CreditPool = CreditPool.fromWireValue(creditPool)
}

@Keep
@IgnoreExtraProperties
data class SubscriptionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planTier: String = PlanTier.FREE.wireValue,
    val status: String = "active",
    val periodEndsAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun resolvedPlanTier(): PlanTier =
        PlanTier.entries.firstOrNull { it.wireValue.equals(planTier, ignoreCase = true) }
            ?: PlanTier.FREE

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val endsAtMillis = periodEndsAt?.toDate()?.time ?: return false
        return endsAtMillis <= nowMillis
    }
}

/**
 * Presentation snapshot combining server-authoritative wallet, subscription, plan catalog,
 * and immutable ledger history. Purchased credits remain strictly separate from monthly
 * membership allowances.
 */
data class FreemiumUiState(
    val isLoading: Boolean = false,
    val hasServerWallet: Boolean = false,
    val hasServerEntitlements: Boolean = false,
    val activePlanTier: PlanTier = PlanTier.FREE,
    val isMembershipExpired: Boolean = false,
    val membershipAllowanceRemaining: Int = 0,
    val membershipAllowanceLimit: Int = 0,
    val purchasedCreditsAvailable: Int = 0,
    val reservedCredits: Int = 0,
    val membershipPeriodEndsAtMillis: Long? = null,
    val freePlanConfig: EntitlementConfig = EntitlementConfig.DEFAULT_FREE,
    val premiumPlanConfig: EntitlementConfig = EntitlementConfig.DEFAULT_PREMIUM,
    val storyCreditCost: Int = 1,
    val recentTransactions: List<CreditTransactionDoc> = emptyList(),
    val errorMessage: String? = null,
) {
    val activeEntitlementConfig: EntitlementConfig
        get() = if (activePlanTier == PlanTier.PREMIUM && !isMembershipExpired) {
            premiumPlanConfig
        } else {
            freePlanConfig
        }

    val totalSpendableCredits: Int
        get() = membershipAllowanceRemaining + purchasedCreditsAvailable
}

internal object FreemiumMappers {
    private val ESTIMATED = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun walletFromSnapshot(doc: DocumentSnapshot): CreditWalletDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return CreditWalletDoc(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            planTier = (data["planTier"] as? String) ?: PlanTier.FREE.wireValue,
            availableCredits = ((data["availableCredits"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            membershipAllowanceRemaining = ((data["membershipAllowanceRemaining"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            membershipAllowanceLimit = ((data["membershipAllowanceLimit"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            purchasedCreditsAvailable = ((data["purchasedCreditsAvailable"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            reservedCredits = ((data["reservedCredits"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            membershipPeriodEndsAt = data["membershipPeriodEndsAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun transactionFromSnapshot(doc: DocumentSnapshot): CreditTransactionDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return CreditTransactionDoc(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            transactionType = (data["transactionType"] as? String)
                ?: CreditTransactionType.FREE_ALLOCATION.wireValue,
            creditPool = (data["creditPool"] as? String)
                ?: CreditPool.MEMBERSHIP_ALLOWANCE.wireValue,
            amount = (data["amount"] as? Number)?.toInt() ?: 0,
            referenceType = (data["referenceType"] as? String).orEmpty(),
            referenceId = (data["referenceId"] as? String).orEmpty(),
            idempotencyKey = (data["idempotencyKey"] as? String).orEmpty(),
            status = (data["status"] as? String) ?: "committed",
            reason = (data["reason"] as? String)?.takeIf { it.isNotBlank() },
            createdAt = data["createdAt"] as? Timestamp,
        )
    }

    fun subscriptionFromSnapshot(doc: DocumentSnapshot): SubscriptionDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return SubscriptionDoc(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            planTier = (data["planTier"] as? String) ?: PlanTier.FREE.wireValue,
            status = (data["status"] as? String) ?: "active",
            periodEndsAt = data["periodEndsAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun entitlementFromSnapshot(doc: DocumentSnapshot): EntitlementConfig? {
        val data = doc.getData(ESTIMATED) ?: return null
        val tier = PlanTier.entries.firstOrNull {
            it.wireValue.equals((data["planTier"] as? String)?.trim(), ignoreCase = true)
        } ?: return null
        return EntitlementConfig(
            planTier = tier,
            monthlyStoryGenerations = ((data["monthlyStoryGenerations"] as? Number)?.toInt()
                ?: if (tier == PlanTier.PREMIUM) 30 else 3).coerceAtLeast(0),
            scenesPerStory = ((data["scenesPerStory"] as? Number)?.toInt()
                ?: if (tier == PlanTier.PREMIUM) 5 else 3).coerceIn(1, 10),
            watermarkFreeSharing = (data["watermarkFreeSharing"] as? Boolean) ?: false,
            premiumThemesEnabled = (data["premiumThemesEnabled"] as? Boolean) ?: false,
            advancedStoryStylesEnabled = (data["advancedStoryStylesEnabled"] as? Boolean) ?: false,
            extendedHistoryEnabled = (data["extendedHistoryEnabled"] as? Boolean) ?: false,
        )
    }

    /**
     * Resolves the effective plan tier from an optional subscription document and current time.
     * Expired memberships revert to FREE without touching purchased credits.
     */
    fun resolveEffectiveTier(
        subscription: SubscriptionDoc?,
        wallet: CreditWalletDoc?,
        nowMillis: Long = System.currentTimeMillis(),
    ): Pair<PlanTier, Boolean> {
        if (subscription != null) {
            val expired = subscription.status.equals("expired", ignoreCase = true) ||
                subscription.isExpired(nowMillis)
            if (expired) {
                return PlanTier.FREE to true
            }
            if (subscription.status.equals("active", ignoreCase = true)) {
                return subscription.resolvedPlanTier() to false
            }
        }
        if (wallet != null) {
            val periodEnd = wallet.membershipPeriodEndsAt?.toDate()?.time
            if (periodEnd != null && periodEnd <= nowMillis && wallet.resolvedPlanTier() == PlanTier.PREMIUM) {
                return PlanTier.FREE to true
            }
            return wallet.resolvedPlanTier() to false
        }
        return PlanTier.FREE to false
    }
}
