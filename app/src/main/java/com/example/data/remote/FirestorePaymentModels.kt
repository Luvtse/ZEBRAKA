package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.contracts.PaymentOrderStatus
import com.example.core.contracts.PaymentProvider
import com.example.core.contracts.PlanTier
import com.example.core.contracts.SupportedCurrency
import com.example.core.contracts.SupportedLanguage
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class PricingPackageDoc(
    @DocumentId val id: String = "",
    val packageId: String = "",
    val version: Int = 1,
    val active: Boolean = true,
    val kind: String = "credit_pack",
    val nameEn: String = "",
    val nameAm: String = "",
    val creditsGranted: Int = 0,
    val planTier: String? = null,
    val pricesByCurrency: Map<String, Long> = emptyMap(),
    val updatedAt: Timestamp? = null,
) {
    fun displayName(language: SupportedLanguage): String =
        if (language == SupportedLanguage.AMHARIC && nameAm.isNotBlank()) nameAm
        else nameEn.ifBlank { packageId.ifBlank { id } }

    fun priceMinor(currency: SupportedCurrency): Long? =
        pricesByCurrency[currency.wireValue]?.takeIf { it > 0L }

    fun resolvedPlanTier(): PlanTier? =
        planTier?.let { raw ->
            PlanTier.entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) }
        }
}

@Keep
@IgnoreExtraProperties
data class PaymentOrderDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val packageId: String = "",
    val packageVersion: Int = 1,
    val provider: String = PaymentProvider.CHAPA.wireValue,
    val merchantReference: String = "",
    val amountMinor: Long = 0L,
    val currency: String = SupportedCurrency.ETB.wireValue,
    val status: String = PaymentOrderStatus.CREATED.wireValue,
    val mode: String = "sandbox",
    val paymentMethod: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun resolvedStatus(): PaymentOrderStatus =
        PaymentOrderStatus.entries.firstOrNull {
            it.wireValue.equals(status.trim(), ignoreCase = true)
        } ?: PaymentOrderStatus.PENDING

    fun resolvedCurrency(): SupportedCurrency =
        SupportedCurrency.entries.firstOrNull {
            it.wireValue.equals(currency.trim(), ignoreCase = true)
        } ?: SupportedCurrency.ETB

    fun resolvedProvider(): PaymentProvider =
        PaymentProvider.entries.firstOrNull {
            it.wireValue.equals(provider.trim(), ignoreCase = true)
        } ?: PaymentProvider.CHAPA
}

@Keep
@IgnoreExtraProperties
data class PaymentTransactionDoc(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val userId: String = "",
    val merchantReference: String = "",
    val providerReference: String? = null,
    val type: String = "charge",
    val status: String = "succeeded",
    val amountMinor: Long = 0L,
    val currency: String = SupportedCurrency.ETB.wireValue,
    val mode: String = "sandbox",
    val paymentMethod: String? = null,
    val createdAt: Timestamp? = null,
)

/**
 * Non-secret storefront flags fetched from `/systemSettings/paymentConfig`.
 * Fails closed to sandbox-only ETB defaults until merchant onboarding is approved.
 */
data class PaymentConfigState(
    val sandboxMode: Boolean = true,
    val usdEnabled: Boolean = false,
    val internationalCardsEnabled: Boolean = false,
    val paypalEnabled: Boolean = false,
    val enabledMethods: List<String> = DEFAULT_ENABLED_METHODS,
) {
    companion object {
        val DEFAULT_ENABLED_METHODS = listOf("telebirr", "cbe_birr")
    }
}

data class PaymentUiState(
    val hasServerPackages: Boolean = false,
    val config: PaymentConfigState = PaymentConfigState(),
    val packages: List<PricingPackageDoc> = PaymentMappers.DEFAULT_EXPERIMENT_PACKAGES,
    val orders: List<PaymentOrderDoc> = emptyList(),
    val transactions: List<PaymentTransactionDoc> = emptyList(),
    val errorMessage: String? = null,
) {
    val activeCatalog: List<PricingPackageDoc>
        get() = packages.filter { it.active && it.priceMinor(SupportedCurrency.ETB) != null }
}

internal object PaymentMappers {
    private val ESTIMATED = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    /**
     * Initial Blueprint Section 8 experiment prices shown only as read-only previews
     * until server-side `pricingPackages` docs are seeded by the backend/admin panel.
     */
    val DEFAULT_EXPERIMENT_PACKAGES: List<PricingPackageDoc> = listOf(
        PricingPackageDoc(
            id = "starter_credits",
            packageId = "starter_credits",
            version = 1,
            active = true,
            kind = "credit_pack",
            nameEn = "Starter Credits (5)",
            nameAm = "መጀመሪያ ክሬዲቶች (5)",
            creditsGranted = 5,
            pricesByCurrency = mapOf("ETB" to 5000L, "USD" to 99L),
        ),
        PricingPackageDoc(
            id = "creator_credits",
            packageId = "creator_credits",
            version = 1,
            active = true,
            kind = "credit_pack",
            nameEn = "Creator Credits (20)",
            nameAm = "ፈጣሪ ክሬዲቶች (20)",
            creditsGranted = 20,
            pricesByCurrency = mapOf("ETB" to 15000L, "USD" to 299L),
        ),
        PricingPackageDoc(
            id = "premium_monthly",
            packageId = "premium_monthly",
            version = 1,
            active = true,
            kind = "membership",
            nameEn = "Premium Monthly (30)",
            nameAm = "ፕሪሚየም ወርሃዊ (30)",
            creditsGranted = 30,
            planTier = PlanTier.PREMIUM.wireValue,
            pricesByCurrency = mapOf("ETB" to 25000L, "USD" to 499L),
        ),
    )

    fun pricingPackageFromSnapshot(doc: DocumentSnapshot): PricingPackageDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        val rawPrices = data["pricesByCurrency"] as? Map<*, *> ?: emptyMap<Any, Any>()
        val normalizedPrices = buildMap<String, Long> {
            rawPrices.forEach { (k, v) ->
                val currencyKey = (k as? String)?.trim()?.uppercase()
                val amountMinor = (v as? Number)?.toLong()
                if (!currencyKey.isNullOrBlank() && amountMinor != null && amountMinor > 0L) {
                    put(currencyKey, amountMinor)
                }
            }
        }
        return PricingPackageDoc(
            id = doc.id,
            packageId = (data["packageId"] as? String)?.takeIf { it.isNotBlank() } ?: doc.id,
            version = ((data["version"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            active = (data["active"] as? Boolean) ?: false,
            kind = (data["kind"] as? String) ?: "credit_pack",
            nameEn = (data["nameEn"] as? String).orEmpty(),
            nameAm = (data["nameAm"] as? String).orEmpty(),
            creditsGranted = ((data["creditsGranted"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            planTier = (data["planTier"] as? String)?.takeIf { it.isNotBlank() },
            pricesByCurrency = normalizedPrices,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun paymentOrderFromSnapshot(doc: DocumentSnapshot): PaymentOrderDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return PaymentOrderDoc(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            packageId = (data["packageId"] as? String).orEmpty(),
            packageVersion = ((data["packageVersion"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            provider = (data["provider"] as? String) ?: PaymentProvider.CHAPA.wireValue,
            merchantReference = (data["merchantReference"] as? String).orEmpty(),
            amountMinor = ((data["amountMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            currency = (data["currency"] as? String) ?: SupportedCurrency.ETB.wireValue,
            status = (data["status"] as? String) ?: PaymentOrderStatus.PENDING.wireValue,
            mode = (data["mode"] as? String)?.lowercase()?.takeIf { it == "live" || it == "sandbox" }
                ?: "sandbox",
            paymentMethod = (data["paymentMethod"] as? String)?.takeIf { it.isNotBlank() },
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun paymentTransactionFromSnapshot(doc: DocumentSnapshot): PaymentTransactionDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return PaymentTransactionDoc(
            id = doc.id,
            orderId = (data["orderId"] as? String).orEmpty(),
            userId = (data["userId"] as? String).orEmpty(),
            merchantReference = (data["merchantReference"] as? String).orEmpty(),
            providerReference = (data["providerReference"] as? String)?.takeIf { it.isNotBlank() },
            type = (data["type"] as? String) ?: "charge",
            status = (data["status"] as? String) ?: "succeeded",
            amountMinor = ((data["amountMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            currency = (data["currency"] as? String) ?: SupportedCurrency.ETB.wireValue,
            mode = (data["mode"] as? String)?.lowercase()?.takeIf { it == "live" || it == "sandbox" }
                ?: "sandbox",
            paymentMethod = (data["paymentMethod"] as? String)?.takeIf { it.isNotBlank() },
            createdAt = data["createdAt"] as? Timestamp,
        )
    }

    fun paymentConfigFromSnapshot(doc: DocumentSnapshot): PaymentConfigState {
        val data = doc.getData(ESTIMATED) ?: return PaymentConfigState()
        val rawMethods = (data["enabledMethods"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() } }
            ?.takeIf { it.isNotEmpty() }
            ?: PaymentConfigState.DEFAULT_ENABLED_METHODS
        return PaymentConfigState(
            sandboxMode = (data["sandboxMode"] as? Boolean) ?: true,
            usdEnabled = (data["usdEnabled"] as? Boolean) ?: false,
            internationalCardsEnabled = (data["internationalCardsEnabled"] as? Boolean) ?: false,
            paypalEnabled = (data["paypalEnabled"] as? Boolean) ?: false,
            enabledMethods = rawMethods,
        )
    }

    /**
     * Formats integer minor units (santim for ETB, cents for USD) without float rounding drift.
     */
    fun formatMoneyMinor(amountMinor: Long, currency: SupportedCurrency): String {
        val safe = amountMinor.coerceAtLeast(0L)
        val major = safe / 100L
        val minor = (safe % 100L).toString().padStart(2, '0')
        return when (currency) {
            SupportedCurrency.ETB -> if (minor == "00") "$major ETB" else "$major.$minor ETB"
            SupportedCurrency.USD -> "$$major.$minor"
        }
    }

    fun formatPackagePriceLabel(
        pkg: PricingPackageDoc,
        usdEnabled: Boolean,
    ): String {
        val etb = pkg.priceMinor(SupportedCurrency.ETB)?.let { formatMoneyMinor(it, SupportedCurrency.ETB) }
        val usd = if (usdEnabled) {
            pkg.priceMinor(SupportedCurrency.USD)?.let { formatMoneyMinor(it, SupportedCurrency.USD) }
        } else {
            null
        }
        return listOfNotNull(etb, usd).joinToString(" · ")
    }

    fun formatMethodDisplay(wireMethod: String): String = when (wireMethod.trim().lowercase()) {
        "telebirr" -> "Telebirr"
        "cbe_birr", "cbebirr" -> "CBE Birr"
        else -> wireMethod.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}
