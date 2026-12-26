package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ChoiceAction
import com.example.model.DreamChoice
import com.example.model.DreamMood
import com.example.model.DreamPathStep
import com.example.model.DreamScene
import com.example.ui.theme.MoodPalette
import com.example.ui.theme.ZebrakaIvory
import com.example.ui.theme.forStoryBodyText
import com.example.ui.theme.forStoryDisplayText
import com.example.ui.theme.toPalette

@Composable
fun DreamSceneSection(
    scene: DreamScene,
    sceneCount: Int,
    maxScenes: Int,
    pathHistory: List<DreamPathStep>,
    isDreamComplete: Boolean,
    isDreamSaved: Boolean,
    isSharing: Boolean,
    shareErrorMessage: String?,
    captureLayer: GraphicsLayer,
    onChoiceSelected: (DreamChoice) -> Unit,
    onShareClick: () -> Unit,
    onViewJournalClick: () -> Unit,
    onNewDreamClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = scene.mood.toPalette()
    val animatedAccent by animateColorAsState(
        targetValue = palette.accent,
        animationSpec = tween(durationMillis = 320),
        label = "scene_accent_anim",
    )

    // Subtle fade-in reveal whenever a new scene card appears.
    var cardVisible by remember(scene.sceneTitle, sceneCount) { mutableStateOf(false) }
    LaunchedEffect(scene.sceneTitle, sceneCount) {
        cardVisible = true
    }
    val cardAlpha by animateFloatAsState(
        targetValue = if (cardVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "scene_card_fade_in",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Capturable innermost scene card — excludes interactive buttons and external progress chrome.
        CapturableDreamCard(
            scene = scene,
            sceneCount = sceneCount,
            maxScenes = maxScenes,
            pathHistory = pathHistory,
            isDreamComplete = isDreamComplete,
            palette = palette,
            captureLayer = captureLayer,
            modifier = Modifier.alpha(cardAlpha),
        )

        // Scene progress indicator (outside capture layer)
        SceneProgressStrip(
            sceneCount = sceneCount,
            maxScenes = maxScenes,
            accentColor = animatedAccent,
        )

        // Choices section — explicitly disabled after 3 scenes
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (isDreamComplete) {
                    stringResource(R.string.scene_choices_complete_note)
                } else {
                    stringResource(R.string.scene_choices_header)
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (isDreamComplete) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )

            scene.choices.forEachIndexed { index, choice ->
                DreamChoiceButton(
                    choice = choice,
                    palette = palette,
                    enabled = !isDreamComplete,
                    onClick = { onChoiceSelected(choice) },
                    modifier = Modifier.testTag("choice_button_$index"),
                )
            }
        }

        // Share CTA + Journal confirmation shown once the 3rd scene completes
        if (isDreamComplete) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isDreamSaved) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dream_saved_banner"),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.chipBackground.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdded,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.history_saved_badge),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.chipText,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button, onClick = onViewJournalClick)
                                    .testTag("saved_banner_view_journal_button"),
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Transparent,
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.history_view_journal_button),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.accent,
                                    )
                                }
                            }
                        }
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
                        .testTag("share_dream_button"),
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
                    onClick = onNewDreamClick,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("new_dream_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.new_dream_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun CapturableDreamCard(
    scene: DreamScene,
    sceneCount: Int,
    maxScenes: Int,
    pathHistory: List<DreamPathStep>,
    isDreamComplete: Boolean,
    palette: MoodPalette,
    captureLayer: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("scene_card")
            .drawWithContent {
                captureLayer.record {
                    this@drawWithContent.drawContent()
                }
                drawLayer(captureLayer)
            }
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.cardTopTint, palette.cardBottomTint),
                )
            )
            .border(width = 1.5.dp, color = palette.border, shape = cardShape),
    ) {
        // Subtle zebra-inspired diagonal mood stripe ribbon across the top edge.
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .align(Alignment.TopCenter),
        ) {
            drawRect(color = palette.accent.copy(alpha = 0.28f))
            val stripeWidth = 22.dp.toPx()
            val gap = 22.dp.toPx()
            var x = -size.height
            while (x < size.width + size.height) {
                val path = Path().apply {
                    moveTo(x, size.height)
                    lineTo(x + stripeWidth, size.height)
                    lineTo(x + stripeWidth + size.height * 1.4f, 0f)
                    lineTo(x + size.height * 1.4f, 0f)
                    close()
                }
                drawPath(path = path, color = palette.accent.copy(alpha = 0.78f))
                x += stripeWidth + gap
            }
        }

        // Soft radial mood glow in the upper corner for atmospheric depth.
        Canvas(
            modifier = Modifier
                .matchParentSize(),
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    center = Offset(x = size.width * 0.85f, y = size.height * 0.12f),
                    radius = size.width * 0.65f,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Mood chip + Scene badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MoodChip(
                    mood = scene.mood,
                    palette = palette,
                    modifier = Modifier.testTag("scene_mood_chip"),
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Text(
                        text = if (isDreamComplete) {
                            stringResource(R.string.scene_final_badge)
                        } else {
                            stringResource(R.string.scene_progress_format, sceneCount, maxScenes)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Scene Title (Editorial Serif — switches to Noto Serif Ethiopic when Amharic)
            Text(
                text = scene.sceneTitle,
                style = MaterialTheme.typography.headlineMedium.forStoryDisplayText(scene.sceneTitle),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("scene_title_text"),
            )

            // Scene Description (switches to Noto Sans Ethiopic when Amharic)
            Text(
                text = scene.sceneDescription,
                style = MaterialTheme.typography.bodyLarge
                    .copy(lineHeight = 25.sp)
                    .forStoryBodyText(scene.sceneDescription),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                modifier = Modifier.testTag("scene_description_text"),
            )

            // Path trail showing the choices the user made to reach this moment.
            if (pathHistory.isNotEmpty()) {
                HorizontalDivider(
                    color = palette.accent.copy(alpha = 0.24f),
                    thickness = 1.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.card_chosen_path_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent.copy(alpha = 0.9f),
                    )
                    pathHistory.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = step.action.icon(),
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = step.choiceText,
                                style = MaterialTheme.typography.bodySmall.forStoryBodyText(step.choiceText),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.1f),
                thickness = 1.dp,
            )

            // Subtle collectible card watermark footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ZebrakaIvory),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.zebraka_emblem),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(18.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.card_watermark_brand),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                        letterSpacing = 1.4.sp,
                    )
                }

                Text(
                    text = stringResource(R.string.card_watermark_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                )
            }
        }
    }
}

@Composable
fun MoodChip(
    mood: DreamMood,
    palette: MoodPalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.chipBackground,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.85f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = mood.icon(),
                contentDescription = null,
                tint = palette.chipText,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = stringResource(mood.labelRes()),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.chipText,
            )
        }
    }
}

@Composable
private fun SceneProgressStrip(
    sceneCount: Int,
    maxScenes: Int,
    accentColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (step in 1..maxScenes) {
            val isReached = step <= sceneCount
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (isReached) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    ),
            )
        }
    }
}

@Composable
private fun DreamChoiceButton(
    choice: DreamChoice,
    palette: MoodPalette,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentAlpha = if (enabled) 1f else 0.56f
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(contentAlpha)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(16.dp),
        color = palette.choiceBackground,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) palette.choiceBorder.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accent.copy(alpha = if (enabled) 0.18f else 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = choice.nextAction.icon(),
                    contentDescription = null,
                    tint = if (enabled) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = choice.text,
                    style = MaterialTheme.typography.labelLarge.forStoryBodyText(choice.text),
                    color = palette.choiceText,
                )
                Text(
                    text = stringResource(choice.nextAction.labelRes()).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) palette.accent.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = palette.accent.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

fun DreamMood.labelRes(): Int = when (this) {
    DreamMood.EERIE -> R.string.mood_eerie
    DreamMood.JOYFUL -> R.string.mood_joyful
    DreamMood.ABSURD -> R.string.mood_absurd
    DreamMood.TENSE -> R.string.mood_tense
    DreamMood.CALM -> R.string.mood_calm
}

fun DreamMood.icon(): ImageVector = when (this) {
    DreamMood.EERIE -> Icons.Rounded.DarkMode
    DreamMood.JOYFUL -> Icons.Rounded.WbSunny
    DreamMood.ABSURD -> Icons.Rounded.Psychology
    DreamMood.TENSE -> Icons.Rounded.Bolt
    DreamMood.CALM -> Icons.Rounded.Water
}

fun ChoiceAction.labelRes(): Int = when (this) {
    ChoiceAction.CONTINUE -> R.string.action_continue
    ChoiceAction.REWRITE -> R.string.action_rewrite
    ChoiceAction.EXPLORE -> R.string.action_explore
}

fun ChoiceAction.icon(): ImageVector = when (this) {
    ChoiceAction.CONTINUE -> Icons.AutoMirrored.Rounded.ArrowForward
    ChoiceAction.REWRITE -> Icons.Rounded.AutoFixHigh
    ChoiceAction.EXPLORE -> Icons.Rounded.Explore
}
