package com.example.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Strictly READ-ONLY repository exposing server-managed pricing packages, non-secret
 * payment feature flags, and the authenticated user's payment order & transaction history.
 *
 * Security invariants:
 * - Zero client writes anywhere in this repository (firestore.rules denies all writes).
 * - Never touches `paymentWebhookEvents` (blocked for all clients).
 * - Never holds or references Chapa secret keys or webhook secrets.
 */
class CloudPaymentsRepository(
    private val db: FirebaseFirestore,
) {
    fun observeActivePackages(): Flow<List<PricingPackageDoc>> =
        db.collection(PRICING_PACKAGES_COLLECTION)
            .snapshots()
            .map { querySnap ->
                querySnap.documents
                    .mapNotNull { PaymentMappers.pricingPackageFromSnapshot(it) }
                    .filter { it.active }
                    .sortedBy { it.priceMinor(com.example.core.contracts.SupportedCurrency.ETB) ?: Long.MAX_VALUE }
            }

    fun observePaymentConfig(): Flow<PaymentConfigState> =
        db.collection(SYSTEM_SETTINGS_COLLECTION)
            .document(PAYMENT_CONFIG_DOC)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) PaymentConfigState()
                else PaymentMappers.paymentConfigFromSnapshot(snap)
            }

    fun observeMyPaymentOrders(uid: String): Flow<List<PaymentOrderDoc>> =
        db.collection(PAYMENT_ORDERS_COLLECTION)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { querySnap ->
                querySnap.documents
                    .mapNotNull { PaymentMappers.paymentOrderFromSnapshot(it) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(50)
            }

    fun observeMyPaymentTransactions(uid: String): Flow<List<PaymentTransactionDoc>> =
        db.collection(PAYMENT_TRANSACTIONS_COLLECTION)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { querySnap ->
                querySnap.documents
                    .mapNotNull { PaymentMappers.paymentTransactionFromSnapshot(it) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(50)
            }

    companion object {
        const val PRICING_PACKAGES_COLLECTION = "pricingPackages"
        const val PAYMENT_ORDERS_COLLECTION = "paymentOrders"
        const val PAYMENT_TRANSACTIONS_COLLECTION = "paymentTransactions"
        const val SYSTEM_SETTINGS_COLLECTION = "systemSettings"
        const val PAYMENT_CONFIG_DOC = "paymentConfig"
    }
}
