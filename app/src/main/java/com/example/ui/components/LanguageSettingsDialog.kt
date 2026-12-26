package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.contracts.SupportedLanguage
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer

@Composable
fun LanguageSettingsDialog(
    interfaceLanguage: SupportedLanguage,
    outputLanguageOverride: SupportedLanguage?,
    onInterfaceLanguageSelected: (SupportedLanguage) -> Unit,
    onOutputLanguageSelected: (SupportedLanguage?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = null,
                tint = ZebrakaCyan,
                modifier = Modifier.size(24.dp),
            )
        },
        title = {
            Text(
                text = stringResource(R.string.language_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Interface Language Section
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.language_ui_section_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LanguageOptionRow(
                        label = stringResource(R.string.language_option_english),
                        selected = interfaceLanguage == SupportedLanguage.ENGLISH,
                        onClick = { onInterfaceLanguageSelected(SupportedLanguage.ENGLISH) },
                        modifier = Modifier.testTag("ui_language_en"),
                    )
                    LanguageOptionRow(
                        label = stringResource(R.string.language_option_amharic),
                        selected = interfaceLanguage == SupportedLanguage.AMHARIC,
                        onClick = { onInterfaceLanguageSelected(SupportedLanguage.AMHARIC) },
                        modifier = Modifier.testTag("ui_language_am"),
                    )
                }

                // Story Output Language Section
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.language_output_section_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LanguageOptionRow(
                        label = stringResource(R.string.language_option_auto),
                        selected = outputLanguageOverride == null,
                        onClick = { onOutputLanguageSelected(null) },
                        modifier = Modifier.testTag("output_language_auto"),
                    )
                    LanguageOptionRow(
                        label = stringResource(R.string.language_option_english),
                        selected = outputLanguageOverride == SupportedLanguage.ENGLISH,
                        onClick = { onOutputLanguageSelected(SupportedLanguage.ENGLISH) },
                        modifier = Modifier.testTag("output_language_en"),
                    )
                    LanguageOptionRow(
                        label = stringResource(R.string.language_option_amharic),
                        selected = outputLanguageOverride == SupportedLanguage.AMHARIC,
                        onClick = { onOutputLanguageSelected(SupportedLanguage.AMHARIC) },
                        modifier = Modifier.testTag("output_language_am"),
                    )
                }

                // Honest Voice Transcription Qualification Notice
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = ZebrakaCyan,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 1.dp),
                        )
                        Text(
                            text = stringResource(R.string.language_voice_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("language_dialog_done_button"),
            ) {
                Text(
                    text = stringResource(R.string.language_done_button),
                    color = ZebrakaCyan,
                )
            }
        },
    )
}

@Composable
private fun LanguageOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = if (selected) ZebrakaCyanContainer else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ZebrakaCyan.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) ZebrakaCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
