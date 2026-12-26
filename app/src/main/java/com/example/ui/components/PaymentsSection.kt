package com.example.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.contracts.PaymentOrderStatus
import com.example.core.contracts.SupportedLanguage
import com.example.data.remote.PaymentMappers
import com.example.data.remote.PaymentOrderDoc
import com.example.data.remote.PaymentUiState
import com.example.data.remote.PricingPackageDoc
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer
import com.example.ui.theme.ZebrakaTextMuted

/**
 * Read-only Phase 5 Chapa pricing catalog & payment history section rendered inside
 * WalletEntitlementsDialog. Never provides simulated checkout buttons or client-side
 * payment success triggers.
 */
@Composable
fun PaymentsSection(
    paymentState: PaymentUiState,
    interfaceLanguage: SupportedLanguage,
) {
    val methodsLabel = remember(paymentState.config.enabledMethods) {
        paymentState.config.enabledMethods
            .joinToString(" · ") { PaymentMappers.formatMethodDisplay(it) }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payments_catalog_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CreditCard,
                contentDescription = null,
                tint = ZebrakaCyan,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(
                    if (paymentState.hasServerPackages) R.string.payments_catalog_title_live
                    else R.string.payments_catalog_title_preview
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        // Sandbox & merchant onboarding honesty banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ZebrakaCyanContainer.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("payments_sandbox_banner"),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = ZebrakaCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(
                            if (paymentState.config.sandboxMode) R.string.payments_mode_sandbox
                            else R.string.payments_mode_live
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = ZebrakaCyan,
                    )
                }
                Text(
                    text = stringResource(R.string.payments_methods_format, methodsLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        if (paymentState.config.usdEnabled) R.string.payments_international_enabled
                        else R.string.payments_international_gated
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaTextMuted,
                )
                Text(
                    text = stringResource(R.string.payments_backend_deploy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaTextMuted,
                )
            }
        }

        // Pricing packages (ETB default; USD shown strictly behind merchant approval flag)
        paymentState.activeCatalog.forEach { pkg ->
            PricingPackageRow(
                pkg = pkg,
                language = interfaceLanguage,
                usdEnabled = paymentState.config.usdEnabled,
            )
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    // Owner read-only payment history
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payments_history_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = ZebrakaCyan,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.payments_history_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (paymentState.orders.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.payments_history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = ZebrakaTextMuted,
                    modifier = Modifier.padding(12.dp),
                )
            }
        } else {
            paymentState.orders.take(15).forEach { order ->
                PaymentOrderRow(order = order)
            }
        }
    }
}

@Composable
private fun PricingPackageRow(
    pkg: PricingPackageDoc,
    language: SupportedLanguage,
    usdEnabled: Boolean,
) {
    val priceText = remember(pkg, usdEnabled) {
        PaymentMappers.formatPackagePriceLabel(pkg, usdEnabled)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pricing_package_${pkg.packageId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pkg.displayName(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        if (pkg.kind == "membership") R.string.payments_pkg_kind_membership
                        else R.string.payments_pkg_kind_pack,
                        pkg.creditsGranted,
                        pkg.version,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = priceText,
                style = MaterialTheme.typography.labelLarge,
                color = ZebrakaCyan,
            )
        }
    }
}

@Composable
private fun PaymentOrderRow(order: PaymentOrderDoc) {
    val statusRes = when (order.resolvedStatus()) {
        PaymentOrderStatus.CREATED -> R.string.payment_status_created
        PaymentOrderStatus.PENDING -> R.string.payment_status_pending
        PaymentOrderStatus.SUCCEEDED -> R.string.payment_status_succeeded
        PaymentOrderStatus.FAILED -> R.string.payment_status_failed
        PaymentOrderStatus.EXPIRED -> R.string.payment_status_expired
        PaymentOrderStatus.REFUNDED -> R.string.payment_status_refunded
    }
    val statusColor = when (order.resolvedStatus()) {
        PaymentOrderStatus.SUCCEEDED -> ZebrakaCyan
        PaymentOrderStatus.FAILED, PaymentOrderStatus.EXPIRED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val amountText = remember(order.amountMinor, order.currency) {
        PaymentMappers.formatMoneyMinor(order.amountMinor, order.resolvedCurrency())
    }
    val timeText = remember(order.createdAt) {
        order.createdAt?.toDate()?.time?.let { millis ->
            DateUtils.getRelativeTimeSpanString(
                millis,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
            ).toString()
        }.orEmpty()
    }
    val metaParts = listOfNotNull(
        stringResource(statusRes),
        order.paymentMethod?.let { PaymentMappers.formatMethodDisplay(it) },
        order.mode.uppercase().takeIf { it == "SANDBOX" },
        timeText.takeIf { it.isNotBlank() },
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_order_${order.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = order.merchantReference.ifBlank { order.packageId },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
