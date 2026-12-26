package com.example.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.core.contracts.CreditTransactionType
import com.example.core.contracts.EntitlementConfig
import com.example.core.contracts.PlanTier
import com.example.core.contracts.SupportedLanguage
import com.example.data.remote.CreditPool
import com.example.data.remote.CreditTransactionDoc
import com.example.data.remote.FreemiumUiState
import com.example.data.remote.PaymentUiState
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer
import com.example.ui.theme.ZebrakaTextMuted

@Composable
fun WalletEntitlementsDialog(
    freemiumState: FreemiumUiState,
    paymentState: PaymentUiState,
    interfaceLanguage: SupportedLanguage,
    onDismiss: () -> Unit,
) {
    val isPremium = freemiumState.activePlanTier == PlanTier.PREMIUM && !freemiumState.isMembershipExpired

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .testTag("wallet_entitlements_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ZebrakaCyanContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = ZebrakaCyan,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wallet_dialog_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                if (isPremium) R.string.wallet_plan_premium
                                else R.string.wallet_plan_free
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZebrakaCyan,
                        )
                    }
                }

                // Separate balances: Membership Allowance vs Purchased Credits
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CreditPoolCard(
                                label = stringResource(R.string.wallet_pool_allowance),
                                value = if (freemiumState.hasServerWallet) {
                                    "${freemiumState.membershipAllowanceRemaining}/${freemiumState.membershipAllowanceLimit}"
                                } else {
                                    "—"
                                },
                                helper = stringResource(R.string.wallet_pool_allowance_note),
                                modifier = Modifier.weight(1f),
                            )
                            CreditPoolCard(
                                label = stringResource(R.string.wallet_pool_purchased),
                                value = if (freemiumState.hasServerWallet) {
                                    freemiumState.purchasedCreditsAvailable.toString()
                                } else {
                                    "—"
                                },
                                helper = stringResource(R.string.wallet_pool_purchased_note),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (freemiumState.hasServerWallet && freemiumState.reservedCredits > 0) {
                            Text(
                                text = stringResource(
                                    R.string.wallet_reserved_format,
                                    freemiumState.reservedCredits,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZebrakaCyan,
                            )
                        }

                        if (freemiumState.isMembershipExpired) {
                            Text(
                                text = stringResource(R.string.wallet_membership_expired_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else if (!freemiumState.hasServerWallet) {
                            Text(
                                text = stringResource(R.string.wallet_server_pending_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZebrakaTextMuted,
                            )
                        }
                    }
                }

                // Server-enforced read-only security badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ZebrakaCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.wallet_backend_security_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Configurable Plan Entitlements comparison (no live payments in Phase 4)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            if (freemiumState.hasServerEntitlements) {
                                R.string.wallet_plans_section_live
                            } else {
                                R.string.wallet_plans_section_defaults
                            }
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PlanSummaryCard(
                            title = stringResource(R.string.wallet_plan_free),
                            config = freemiumState.freePlanConfig,
                            isActive = !isPremium,
                            modifier = Modifier.weight(1f),
                        )
                        PlanSummaryCard(
                            title = stringResource(R.string.wallet_plan_premium),
                            config = freemiumState.premiumPlanConfig,
                            isActive = isPremium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = stringResource(R.string.wallet_payments_phase5_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = ZebrakaTextMuted,
                    )
                }

                PaymentsSection(
                    paymentState = paymentState,
                    interfaceLanguage = interfaceLanguage,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Immutable Credit Ledger history
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = ZebrakaCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.wallet_ledger_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (freemiumState.recentTransactions.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.wallet_ledger_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZebrakaTextMuted,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        freemiumState.recentTransactions.take(15).forEach { tx ->
                            LedgerTransactionRow(tx = tx)
                        }
                    }
                }

                freemiumState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("wallet_close_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.profile_close_button),
                            color = ZebrakaCyan,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditPoolCard(
    label: String,
    value: String,
    helper: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = ZebrakaCyan,
            )
            Text(
                text = helper,
                style = MaterialTheme.typography.labelSmall,
                color = ZebrakaTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlanSummaryCard(
    title: String,
    config: EntitlementConfig,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            ZebrakaCyanContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            1.dp,
            if (isActive) ZebrakaCyan else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (config.planTier == PlanTier.PREMIUM) {
                        Icons.Rounded.Star
                    } else {
                        Icons.Rounded.AutoAwesome
                    },
                    contentDescription = null,
                    tint = if (isActive) ZebrakaCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(
                    R.string.wallet_plan_generations_format,
                    config.monthlyStoryGenerations,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.wallet_plan_scenes_format,
                    config.scenesPerStory,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (config.watermarkFreeSharing) {
                Text(
                    text = stringResource(R.string.wallet_plan_no_watermark),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaCyan,
                )
            }
            if (isActive) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.wallet_plan_current_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaCyan,
                )
            }
        }
    }
}

@Composable
private fun LedgerTransactionRow(tx: CreditTransactionDoc) {
    val labelRes = when (tx.resolvedType()) {
        CreditTransactionType.FREE_ALLOCATION -> R.string.ledger_type_free_allocation
        CreditTransactionType.PURCHASE -> R.string.ledger_type_purchase
        CreditTransactionType.RESERVATION -> R.string.ledger_type_reservation
        CreditTransactionType.GENERATION_DEDUCTION -> R.string.ledger_type_deduction
        CreditTransactionType.REFUND -> R.string.ledger_type_refund
        CreditTransactionType.ADMIN_ADJUSTMENT -> R.string.ledger_type_adjustment
        CreditTransactionType.EXPIRATION -> R.string.ledger_type_expiration
    }
    val poolRes = when (tx.resolvedPool()) {
        CreditPool.PURCHASED_CREDITS -> R.string.wallet_pool_purchased
        CreditPool.MEMBERSHIP_ALLOWANCE -> R.string.wallet_pool_allowance
    }
    val timeText = remember(tx.createdAt) {
        tx.createdAt?.toDate()?.time?.let { millis ->
            DateUtils.getRelativeTimeSpanString(
                millis,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
            ).toString()
        }.orEmpty()
    }
    val amountText = if (tx.amount > 0) "+${tx.amount}" else tx.amount.toString()
    val amountColor = if (tx.amount >= 0) ZebrakaCyan else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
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
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOf(stringResource(poolRes), timeText)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleSmall,
                color = amountColor,
            )
        }
    }
}
