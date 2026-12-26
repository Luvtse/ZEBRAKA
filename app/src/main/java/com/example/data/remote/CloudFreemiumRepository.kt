package com.example.data.remote

import com.example.core.contracts.EntitlementConfig
import com.example.core.contracts.PlanTier
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Strictly READ-ONLY repository exposing server-managed wallet balances, immutable credit
 * ledger entries, subscription state, and remotely configurable plan entitlements.
 *
 * Security invariant: This client never writes to creditWallets, creditTransactions,
 * subscriptions, entitlements, or systemSettings (all writes are denied by firestore.rules
 * and restricted to trusted backend services).
 */
class CloudFreemiumRepository(
    private val db: FirebaseFirestore,
) {
    fun observeWallet(uid: String): Flow<CreditWalletDoc?> =
        db.collection(CREDIT_WALLETS_COLLECTION)
            .document(uid)
            .snapshots()
            .map { snap -> if (!snap.exists()) null else FreemiumMappers.walletFromSnapshot(snap) }

    fun observeTransactions(uid: String): Flow<List<CreditTransactionDoc>> =
        db.collection(CREDIT_TRANSACTIONS_COLLECTION)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { querySnap ->
                querySnap.documents
                    .mapNotNull { FreemiumMappers.transactionFromSnapshot(it) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(50)
            }

    fun observeSubscriptions(uid: String): Flow<List<SubscriptionDoc>> =
        db.collection(SUBSCRIPTIONS_COLLECTION)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { querySnap ->
                querySnap.documents
                    .mapNotNull { FreemiumMappers.subscriptionFromSnapshot(it) }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }

    fun observeEntitlementCatalog(): Flow<Map<PlanTier, EntitlementConfig>> =
        db.collection(ENTITLEMENTS_COLLECTION)
            .snapshots()
            .map { querySnap ->
                buildMap {
                    querySnap.documents.forEach { doc ->
                        val config = FreemiumMappers.entitlementFromSnapshot(doc)
                        if (config != null) {
                            put(config.planTier, config)
                        }
                    }
                }
            }

    fun observeStoryCreditCost(): Flow<Int?> =
        db.collection(SYSTEM_SETTINGS_COLLECTION)
            .document(FREEMIUM_CONFIG_DOC)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else (snap.data?.get("storyCreditCost") as? Number)?.toInt()?.coerceAtLeast(1)
            }

    companion object {
        const val CREDIT_WALLETS_COLLECTION = "creditWallets"
        const val CREDIT_TRANSACTIONS_COLLECTION = "creditTransactions"
        const val SUBSCRIPTIONS_COLLECTION = "subscriptions"
        const val ENTITLEMENTS_COLLECTION = "entitlements"
        const val SYSTEM_SETTINGS_COLLECTION = "systemSettings"
        const val FREEMIUM_CONFIG_DOC = "freemiumConfig"
    }
}
