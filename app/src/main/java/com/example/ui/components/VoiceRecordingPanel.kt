package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.VoiceInsertMode
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer
import com.example.ui.theme.ZebrakaTextMuted

private val WAVEFORM_PROFILE = listOf(0.38f, 0.62f, 0.85f, 1.0f, 0.78f, 0.96f, 0.70f, 0.54f, 0.36f)

@Composable
fun VoiceRecordingPanel(
    voiceLevel: Float,
    partialTranscript: String,
    isOnDeviceVoice: Boolean,
    hasExistingText: Boolean,
    insertMode: VoiceInsertMode,
    onInsertModeChanged: (VoiceInsertMode) -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_recording_panel"),
        shape = RoundedCornerShape(18.dp),
        color = ZebrakaCyanContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.75f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Engine badge + Live RMS Waveform
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ZebrakaCyan.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (isOnDeviceVoice) Icons.Rounded.Shield else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = ZebrakaCyan,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(
                                if (isOnDeviceVoice) R.string.mic_badge_on_device else R.string.mic_badge_system
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZebrakaCyan,
                        )
                    }
                }

                VoiceWaveformMeter(voiceLevel = voiceLevel)
            }

            // Live partial transcription text
            Text(
                text = partialTranscript.ifBlank {
                    stringResource(R.string.mic_partial_placeholder)
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontStyle = if (partialTranscript.isBlank()) FontStyle.Italic else FontStyle.Normal,
                ),
                color = if (partialTranscript.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_partial_transcript"),
            )

            // Append / Replace toggle (shown only when there is already text to preserve or overwrite)
            if (hasExistingText) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InsertModeChip(
                        label = stringResource(R.string.mic_mode_append),
                        selected = insertMode == VoiceInsertMode.APPEND,
                        onClick = { onInsertModeChanged(VoiceInsertMode.APPEND) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_mode_append_chip"),
                    )
                    InsertModeChip(
                        label = stringResource(R.string.mic_mode_replace),
                        selected = insertMode == VoiceInsertMode.REPLACE,
                        onClick = { onInsertModeChanged(VoiceInsertMode.REPLACE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_mode_replace_chip"),
                    )
                }
            }

            // Done & Edit button so user can stop immediately and refine the transcript
            Button(
                onClick = onStopClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZebrakaCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("voice_done_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.mic_stop_and_edit_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun VoiceWaveformMeter(voiceLevel: Float) {
    val activeLevel = voiceLevel.coerceIn(0.08f, 1f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.height(28.dp),
    ) {
        WAVEFORM_PROFILE.forEachIndexed { index, multiplier ->
            val targetFraction = (0.2f + activeLevel * 0.8f * multiplier).coerceIn(0.18f, 1f)
            val animatedFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "wave_bar_$index",
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((26f * animatedFraction).dp)
                    .clip(CircleShape)
                    .background(ZebrakaCyan.copy(alpha = 0.55f + 0.45f * animatedFraction)),
            )
        }
    }
}

@Composable
private fun InsertModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ZebrakaCyan.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ZebrakaCyan else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = ZebrakaCyan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) ZebrakaCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun TranscriptReadyBanner(
    onRecordAgainClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("transcript_ready_banner"),
        shape = RoundedCornerShape(14.dp),
        color = ZebrakaCyanContainer.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.EditNote,
                contentDescription = null,
                tint = ZebrakaCyan,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.mic_transcript_ready_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onRecordAgainClick)
                    .testTag("record_again_button"),
                shape = RoundedCornerShape(10.dp),
                color = ZebrakaCyan.copy(alpha = 0.16f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = ZebrakaCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.mic_record_again_button),
                        style = MaterialTheme.typography.labelMedium,
                        color = ZebrakaCyan,
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceStatusBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_status_banner"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_voice_status_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.mic_dismiss_status_cd),
                    tint = ZebrakaTextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
