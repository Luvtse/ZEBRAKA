package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.AccountUiState
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer
import com.example.ui.theme.ZebrakaTextMuted

@Composable
fun ProfileSettingsDialog(
    accountState: AccountUiState,
    onMigrateLocalClick: () -> Unit,
    onOpenWalletClick: () -> Unit,
    onOpenLanguageClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountConfirmed: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!accountState.isDeletingAccount) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_settings_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.profile_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // User identity summary
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val initials = remember(accountState.displayName, accountState.email) {
                        val source = accountState.displayName?.takeIf { it.isNotBlank() }
                            ?: accountState.email?.substringBefore("@")
                            ?: "Z"
                        source.split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                            .take(2)
                            .joinToString("")
                            .ifEmpty { "Z" }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(ZebrakaCyanContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium,
                            color = ZebrakaCyan,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = accountState.displayName?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.profile_default_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        accountState.email?.takeIf { it.isNotBlank() }?.let { email ->
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Cloud sync status banner
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (accountState.cloudSyncError != null) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else {
                        ZebrakaCyanContainer.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (accountState.cloudSyncError != null) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        } else {
                            ZebrakaCyan.copy(alpha = 0.35f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                accountState.isSyncingCloud || accountState.isMigratingLocal ->
                                    Icons.Rounded.CloudSync
                                else -> Icons.Rounded.CloudDone
                            },
                            contentDescription = null,
                            tint = if (accountState.cloudSyncError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                ZebrakaCyan
                            },
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = when {
                                accountState.isDeletingAccount ->
                                    stringResource(R.string.profile_deleting_label)
                                accountState.isMigratingLocal ->
                                    stringResource(R.string.profile_migrating_button)
                                accountState.isSyncingCloud ->
                                    stringResource(R.string.profile_sync_syncing)
                                accountState.cloudSyncError != null ->
                                    stringResource(R.string.profile_sync_error)
                                else -> stringResource(R.string.profile_sync_active)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Local-to-cloud migration section
                if (accountState.localPendingMigrationCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(
                                R.string.profile_pending_migration_format,
                                accountState.localPendingMigrationCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onMigrateLocalClick,
                            enabled = !accountState.isMigratingLocal && !accountState.isDeletingAccount,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZebrakaCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("migrate_local_dreams_button"),
                        ) {
                            if (accountState.isMigratingLocal) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.profile_migrating_button))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.profile_migrate_button))
                            }
                        }
                    }
                }

                accountState.migrationStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZebrakaCyan,
                    )
                }

                val deleteError = if (accountState.requiresReauthForDeletion) {
                    stringResource(R.string.profile_reauth_required)
                } else {
                    accountState.deleteAccountError
                }
                if (!deleteError.isNullOrBlank()) {
                    Text(
                        text = deleteError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("delete_account_error_text"),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Read-only Plan & Credit Wallet entry
                OutlinedButton(
                    onClick = onOpenWalletClick,
                    enabled = !accountState.isDeletingAccount,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_wallet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = ZebrakaCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_wallet_button))
                }

                // Quick link to Language Preferences
                OutlinedButton(
                    onClick = onOpenLanguageClick,
                    enabled = !accountState.isDeletingAccount,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_language_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_language_button))
                }

                // Sign out button
                OutlinedButton(
                    onClick = onSignOutClick,
                    enabled = !accountState.isDeletingAccount,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_sign_out_button))
                }

                // Account deletion trigger
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !accountState.isDeletingAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_account_button"),
                ) {
                    if (accountState.isDeletingAccount) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.profile_deleting_label),
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.profile_delete_account_button),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !accountState.isDeletingAccount,
                        modifier = Modifier.testTag("profile_close_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.profile_close_button),
                            color = ZebrakaTextMuted,
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.profile_delete_confirm_title)) },
            text = { Text(stringResource(R.string.profile_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccountConfirmed()
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button"),
                ) {
                    Text(
                        text = stringResource(R.string.profile_delete_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.history_cancel_button))
                }
            },
        )
    }
}
