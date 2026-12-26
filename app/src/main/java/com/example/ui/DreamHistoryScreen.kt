package com.example.ui

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DreamMood
import com.example.model.MAX_DREAM_SCENES
import com.example.model.SavedDream
import com.example.share.DreamCardSharer
import com.example.ui.components.CapturableDreamCard
import com.example.ui.components.MoodChip
import com.example.ui.components.icon
import com.example.ui.components.labelRes
import com.example.ui.theme.NightCanvas
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer
import com.example.ui.theme.ZebrakaTextMuted
import com.example.ui.theme.forStoryBodyText
import com.example.ui.theme.forStoryDisplayText
import com.example.ui.theme.toPalette
import kotlinx.coroutines.launch

@Composable
fun DreamHistoryScreen(
    savedDreams: List<SavedDream>,
    filteredDreams: List<SavedDream>,
    selectedMoodFilter: DreamMood?,
    selectedDream: SavedDream?,
    isSharing: Boolean,
    shareErrorMessage: String?,
    isCloudSyncEnabled: Boolean = false,
    onBackClick: () -> Unit,
    onMoodFilterSelected: (DreamMood?) -> Unit,
    onDreamClick: (SavedDream) -> Unit,
    onCloseDetail: () -> Unit,
    onDeleteDream: (Long) -> Unit,
    onClearAll: () -> Unit,
    onSharingStateChanged: (Boolean, String?) -> Unit,
    activityContext: android.content.Context = LocalContext.current,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val shareFailedText = stringResource(R.string.share_failed_message)
    val shareCaptionText = stringResource(R.string.share_dream_caption)
    val shareChooserTitle = stringResource(R.string.share_dream_chooser_title)

    var showClearDialog by remember { mutableStateOf(false) }
    var dreamPendingDelete by remember { mutableStateOf<SavedDream?>(null) }

    BackHandler(enabled = true) {
        if (selectedDream != null) {
            onCloseDetail()
        } else {
            onBackClick()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = NightCanvas,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NightCanvas),
        ) {
            DreamAmbientBackground()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 620.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                if (selectedDream != null) onCloseDetail() else onBackClick()
                            },
                            modifier = Modifier.testTag("history_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.history_back_cd),
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.history_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = when (savedDreams.size) {
                                    0 -> stringResource(
                                        if (isCloudSyncEnabled) R.string.history_subtitle_cloud_empty
                                        else R.string.history_subtitle_empty
                                    )
                                    1 -> stringResource(
                                        if (isCloudSyncEnabled) R.string.history_subtitle_cloud_single
                                        else R.string.history_subtitle_single
                                    )
                                    else -> stringResource(
                                        if (isCloudSyncEnabled) R.string.history_subtitle_cloud_count
                                        else R.string.history_subtitle_count,
                                        savedDreams.size,
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (selectedDream == null && savedDreams.isNotEmpty()) {
                            IconButton(
                                onClick = { showClearDialog = true },
                                modifier = Modifier.testTag("history_clear_all_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.history_clear_all_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = selectedDream,
                        transitionSpec = {
                            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                        },
                        label = "history_detail_transition",
                        modifier = Modifier.weight(1f),
                    ) { detailDream ->
                        if (detailDream != null) {
                            val detailCaptureLayer = rememberGraphicsLayer()
                            SavedDreamDetailView(
                                dream = detailDream,
                                captureLayer = detailCaptureLayer,
                                isSharing = isSharing,
                                shareErrorMessage = shareErrorMessage,
                                onShareClick = {
                                    if (!isSharing) {
                                        onSharingStateChanged(true, null)
                                        coroutineScope.launch {
                                            try {
                                                val bitmap = detailCaptureLayer.toImageBitmap()
                                                val pngFile = DreamCardSharer.saveCardAsPng(context, bitmap)
                                                DreamCardSharer.openShareSheet(
                                                    context = activityContext,
                                                    pngFile = pngFile,
                                                    sceneTitle = detailDream.sceneTitle,
                                                    captionOverride = shareCaptionText,
                                                    chooserTitleOverride = shareChooserTitle,
                                                )
                                                onSharingStateChanged(false, null)
                                            } catch (_: Exception) {
                                                onSharingStateChanged(false, shareFailedText)
                                            }
                                        }
                                    }
                                },
                                onDeleteClick = { dreamPendingDelete = detailDream },
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                // Mood filter chips
                                if (savedDreams.isNotEmpty()) {
                                    MoodFilterRow(
                                        selectedMood = selectedMoodFilter,
                                        onMoodSelected = onMoodFilterSelected,
                                    )
                                }

                                if (filteredDreams.isEmpty()) {
                                    HistoryEmptyState(
                                        filteredMood = selectedMoodFilter,
                                        hasAnySaved = savedDreams.isNotEmpty(),
                                        onPrimaryAction = {
                                            if (selectedMoodFilter != null) {
                                                onMoodFilterSelected(null)
                                            } else {
                                                onBackClick()
                                            }
                                        },
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("history_list"),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(bottom = 24.dp),
                                    ) {
                                        items(
                                            items = filteredDreams,
                                            key = { it.id },
                                        ) { dream ->
                                            SavedDreamRowCard(
                                                dream = dream,
                                                onClick = { onDreamClick(dream) },
                                                onDeleteClick = { dreamPendingDelete = dream },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.history_clear_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        if (isCloudSyncEnabled) R.string.history_clear_dialog_body_cloud
                        else R.string.history_clear_dialog_body
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    },
                    modifier = Modifier.testTag("confirm_clear_history_button"),
                ) {
                    Text(
                        text = stringResource(R.string.history_clear_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.history_cancel_button))
                }
            },
        )
    }

    dreamPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { dreamPendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.history_delete_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        if (isCloudSyncEnabled && !target.cloudStoryId.isNullOrBlank()) {
                            R.string.history_delete_dialog_body_cloud
                        } else {
                            R.string.history_delete_dialog_body
                        }
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dreamPendingDelete = null
                        onDeleteDream(target.id)
                    },
                    modifier = Modifier.testTag("confirm_delete_dream_button"),
                ) {
                    Text(
                        text = stringResource(R.string.history_delete_button),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { dreamPendingDelete = null }) {
                    Text(stringResource(R.string.history_cancel_button))
                }
            },
        )
    }
}

@Composable
private fun MoodFilterRow(
    selectedMood: DreamMood?,
    onMoodSelected: (DreamMood?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterPill(
            label = stringResource(R.string.history_filter_all),
            selected = selectedMood == null,
            accentColor = ZebrakaCyan,
            chipBackground = ZebrakaCyanContainer,
            chipText = ZebrakaCyan,
            onClick = { onMoodSelected(null) },
            modifier = Modifier.testTag("history_filter_all"),
        )
        DreamMood.entries.forEach { mood ->
            val palette = mood.toPalette()
            FilterPill(
                label = stringResource(mood.labelRes()),
                selected = selectedMood == mood,
                accentColor = palette.accent,
                chipBackground = palette.chipBackground,
                chipText = palette.chipText,
                onClick = { onMoodSelected(mood) },
                modifier = Modifier.testTag("history_filter_${mood.wireValue}"),
            )
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    chipBackground: Color,
    chipText: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) chipBackground else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) chipText else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SavedDreamRowCard(
    dream: SavedDream,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val palette = dream.mood.toPalette()
    val relativeDate = remember(dream.timestamp) {
        DateUtils.getRelativeTimeSpanString(
            dream.timestamp,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("saved_dream_card_${dream.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MoodChip(mood = dream.mood, palette = palette)
                    Text(
                        text = relativeDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZebrakaTextMuted,
                    )
                }

                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("delete_saved_dream_${dream.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.history_delete_dream_cd),
                        tint = ZebrakaTextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = dream.sceneTitle,
                    style = MaterialTheme.typography.titleLarge.forStoryDisplayText(dream.sceneTitle),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = dream.originalDreamText,
                    style = MaterialTheme.typography.bodySmall.forStoryBodyText(dream.originalDreamText),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.history_choices_count_format, dream.choicesMade.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                    )
                    val isSynced = !dream.cloudStoryId.isNullOrBlank()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isSynced) Icons.Rounded.CloudDone else Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = if (isSynced) ZebrakaCyan else ZebrakaTextMuted,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(
                                if (isSynced) R.string.history_badge_synced
                                else R.string.history_badge_local
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSynced) ZebrakaCyan else ZebrakaTextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedDreamDetailView(
    dream: SavedDream,
    captureLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isSharing: Boolean,
    shareErrorMessage: String?,
    onShareClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val palette = dream.mood.toPalette()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CapturableDreamCard(
            scene = dream.toFinalScene(),
            sceneCount = MAX_DREAM_SCENES,
            maxScenes = MAX_DREAM_SCENES,
            pathHistory = dream.choicesMade,
            isDreamComplete = true,
            palette = palette,
            captureLayer = captureLayer,
        )

        // Original dream prompt context box (outside PNG capture)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.history_original_prompt_label).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZebrakaTextMuted,
                )
                Text(
                    text = dream.originalDreamText,
                    style = MaterialTheme.typography.bodyMedium.forStoryBodyText(dream.originalDreamText),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (!shareErrorMessage.isNullOrBlank()) {
            Text(
                text = shareErrorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Button(
            onClick = onShareClick,
            enabled = !isSharing,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.accent.copy(alpha = 0.5f),
                disabledContentColor = palette.onAccent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("history_detail_share_button"),
        ) {
            if (isSharing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = palette.onAccent,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.sharing_dream_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.share_dream_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        OutlinedButton(
            onClick = onDeleteClick,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("history_detail_delete_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.history_delete_button),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun HistoryEmptyState(
    filteredMood: DreamMood?,
    hasAnySaved: Boolean,
    onPrimaryAction: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_empty_state"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ZebrakaCyanContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = filteredMood?.icon() ?: Icons.Rounded.Bookmarks,
                    contentDescription = null,
                    tint = filteredMood?.toPalette()?.accent ?: ZebrakaCyan,
                    modifier = Modifier.size(28.dp),
                )
            }

            Text(
                text = if (filteredMood != null && hasAnySaved) {
                    stringResource(R.string.history_empty_filter_title, stringResource(filteredMood.labelRes()))
                } else {
                    stringResource(R.string.history_empty_title)
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (filteredMood != null && hasAnySaved) {
                    stringResource(R.string.history_empty_filter_body)
                } else {
                    stringResource(R.string.history_empty_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onPrimaryAction,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.65f)),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = ZebrakaCyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (filteredMood != null && hasAnySaved) {
                        stringResource(R.string.history_filter_all)
                    } else {
                        stringResource(R.string.history_empty_cta)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = ZebrakaCyan,
                )
            }
        }
    }
}
