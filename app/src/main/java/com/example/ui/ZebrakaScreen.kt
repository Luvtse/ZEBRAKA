package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.contracts.SupportedLanguage
import com.example.model.AppDestination
import com.example.model.SceneUiState
import com.example.model.VoiceInsertMode
import com.example.share.DreamCardSharer
import com.example.ui.components.DreamSceneSection
import com.example.ui.components.LanguageSettingsDialog
import com.example.ui.components.ProfileSettingsDialog
import com.example.ui.components.TranscriptReadyBanner
import com.example.ui.components.VoiceRecordingPanel
import com.example.ui.components.VoiceStatusBanner
import com.example.ui.components.WalletEntitlementsDialog
import com.example.ui.theme.NightCanvas
import com.example.ui.theme.ZebrakaCyan
import com.example.ui.theme.ZebrakaCyanContainer
import com.example.ui.theme.ZebrakaCyanDeep
import com.example.ui.theme.ZebrakaIvory
import com.example.ui.theme.ZebrakaTextMuted
import com.example.ui.theme.forStoryBodyText
import com.example.voice.DreamVoiceRecognizer
import kotlinx.coroutines.launch

@Composable
fun ZebrakaScreen(
    viewModel: ZebrakaViewModel = viewModel(),
    activityContext: android.content.Context = LocalContext.current,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val cardGraphicsLayer = rememberGraphicsLayer()
    val inputFocusRequester = remember { FocusRequester() }

    val voiceRecognizer = remember(context) {
        DreamVoiceRecognizer(
            context = context,
            onPartialResult = viewModel::onVoicePartialResult,
            onFinalResult = viewModel::onVoiceFinalResult,
            onListeningChanged = viewModel::onListeningChanged,
            onRmsLevelChanged = viewModel::onVoiceRmsChanged,
            onEngineModeChanged = viewModel::onVoiceEngineChanged,
            onError = viewModel::onVoiceError,
        )
    }

    LaunchedEffect(uiState.focusInputNonce) {
        if (uiState.focusInputNonce > 0) {
            inputFocusRequester.requestFocus()
        }
    }

    DisposableEffect(voiceRecognizer) {
        onDispose {
            voiceRecognizer.stopAndRelease()
        }
    }

    val micUnavailableText = stringResource(R.string.mic_unavailable)
    val micPermissionDeniedText = stringResource(R.string.mic_permission_denied)
    val shareFailedText = stringResource(R.string.share_failed_message)
    val shareCaptionText = stringResource(R.string.share_dream_caption)
    val shareChooserTitle = stringResource(R.string.share_dream_chooser_title)

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (isGranted) {
            if (voiceRecognizer.isAvailable()) {
                voiceRecognizer.startListening()
            } else {
                viewModel.onVoiceError(micUnavailableText)
            }
        } else {
            viewModel.onVoiceError(micPermissionDeniedText)
        }
    }

    // Automatically scroll gently toward the newly appearing scene area when generation starts or succeeds.
    LaunchedEffect(uiState.sceneState, uiState.sceneCount) {
        if (uiState.sceneState is SceneUiState.Loading || uiState.sceneState is SceneUiState.Success) {
            if (scrollState.maxValue > 0 && uiState.sceneCount == 1) {
                scrollState.animateScrollTo((scrollState.maxValue * 0.55f).toInt())
            }
        }
    }

    val onMicToggle = {
        focusManager.clearFocus()
        if (uiState.isListening) {
            voiceRecognizer.stopListening()
            viewModel.commitPendingPartialIfNeeded()
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                if (voiceRecognizer.isAvailable()) {
                    voiceRecognizer.startListening()
                } else {
                    viewModel.onVoiceError(micUnavailableText)
                }
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val onShareDream = {
        val currentScene = (uiState.sceneState as? SceneUiState.Success)?.scene
        if (currentScene != null && !uiState.isSharing) {
            viewModel.setSharingState(isSharing = true, errorMessage = null)
            coroutineScope.launch {
                try {
                    val bitmap = cardGraphicsLayer.toImageBitmap()
                    val pngFile = DreamCardSharer.saveCardAsPng(context, bitmap)
                    DreamCardSharer.openShareSheet(
                        context = activityContext,
                        pngFile = pngFile,
                        sceneTitle = currentScene.sceneTitle,
                        captionOverride = shareCaptionText,
                        chooserTitleOverride = shareChooserTitle,
                    )
                    viewModel.setSharingState(isSharing = false)
                } catch (_: Exception) {
                    viewModel.setSharingState(
                        isSharing = false,
                        errorMessage = shareFailedText,
                    )
                }
            }
        }
    }

    if (uiState.showLanguageDialog) {
        LanguageSettingsDialog(
            interfaceLanguage = uiState.interfaceLanguage,
            outputLanguageOverride = uiState.outputLanguageOverride,
            onInterfaceLanguageSelected = viewModel::setInterfaceLanguage,
            onOutputLanguageSelected = viewModel::setOutputLanguageOverride,
            onDismiss = viewModel::dismissLanguageDialog,
        )
    }

    if (uiState.showProfileDialog) {
        ProfileSettingsDialog(
            accountState = uiState.accountState,
            onMigrateLocalClick = viewModel::migrateLocalHistoryToCloud,
            onOpenWalletClick = {
                viewModel.dismissProfileDialog()
                viewModel.openWalletDialog()
            },
            onOpenLanguageClick = {
                viewModel.dismissProfileDialog()
                viewModel.openLanguageDialog()
            },
            onSignOutClick = {
                voiceRecognizer.stopListening()
                viewModel.dismissProfileDialog()
                viewModel.signOut()
            },
            onDeleteAccountConfirmed = {
                voiceRecognizer.stopListening()
                viewModel.deleteAccountAndData()
            },
            onDismiss = viewModel::dismissProfileDialog,
        )
    }

    if (uiState.showWalletDialog) {
        WalletEntitlementsDialog(
            freemiumState = uiState.freemiumState,
            paymentState = uiState.paymentState,
            interfaceLanguage = uiState.interfaceLanguage,
            onDismiss = viewModel::dismissWalletDialog,
        )
    }

    if (uiState.destination == AppDestination.HISTORY) {
        DreamHistoryScreen(
            savedDreams = uiState.savedDreams,
            filteredDreams = uiState.filteredSavedDreams,
            selectedMoodFilter = uiState.historyMoodFilter,
            selectedDream = uiState.selectedSavedDream,
            isSharing = uiState.isSharing,
            shareErrorMessage = uiState.shareErrorMessage,
            isCloudSyncEnabled = !uiState.accountState.uid.isNullOrBlank(),
            onBackClick = viewModel::closeHistory,
            onMoodFilterSelected = viewModel::setHistoryMoodFilter,
            onDreamClick = viewModel::openSavedDream,
            onCloseDetail = viewModel::closeSavedDream,
            onDeleteDream = viewModel::deleteSavedDream,
            onClearAll = viewModel::clearAllSavedDreams,
            onSharingStateChanged = { sharing, error ->
                viewModel.setSharingState(isSharing = sharing, errorMessage = error)
            },
            activityContext = activityContext,
        )
        return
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
            // Atmospheric nocturnal background canvas
            DreamAmbientBackground()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 620.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // Header with Zebraka emblem + Language + Dream Journal button
                    ZebrakaHeader(
                        interfaceLanguage = uiState.interfaceLanguage,
                        savedDreamCount = uiState.savedDreams.size,
                        showReset = uiState.sceneState !is SceneUiState.Idle,
                        hasCloudAccount = !uiState.accountState.uid.isNullOrBlank(),
                        onLanguageClick = viewModel::openLanguageDialog,
                        onProfileClick = {
                            voiceRecognizer.stopListening()
                            viewModel.openProfileDialog()
                        },
                        onHistoryClick = {
                            voiceRecognizer.stopListening()
                            viewModel.openHistory()
                        },
                        onResetClick = {
                            voiceRecognizer.stopListening()
                            viewModel.startNewDream()
                        },
                    )

                    // Dream Input Card (Microphone + Live Voice Panel + Editable TextField + Generate Dream Button)
                    DreamInputCard(
                        dreamInput = uiState.dreamInput,
                        detectedInputLanguage = uiState.detectedInputLanguage,
                        outputLanguage = if (uiState.sceneState is SceneUiState.Success) {
                            uiState.activeStoryOutputLanguage
                        } else {
                            uiState.effectiveOutputLanguage
                        },
                        isStoryLanguageLocked = uiState.sceneState is SceneUiState.Success,
                        isListening = uiState.isListening,
                        voiceLevel = uiState.voiceLevel,
                        partialTranscript = uiState.partialTranscript,
                        isOnDeviceVoice = uiState.isOnDeviceVoice,
                        voiceInsertMode = uiState.voiceInsertMode,
                        isGenerating = uiState.isGenerating,
                        hasTranscribedText = uiState.hasTranscribedText,
                        voiceStatusMessage = uiState.voiceStatusMessage,
                        inputErrorMessage = uiState.inputErrorMessage,
                        showStarterPrompts = uiState.dreamInput.isBlank() && !uiState.isListening && uiState.sceneState is SceneUiState.Idle,
                        inputFocusRequester = inputFocusRequester,
                        onInputChange = viewModel::onDreamInputChanged,
                        onClearInput = viewModel::clearInput,
                        onLanguageChipClick = viewModel::openLanguageDialog,
                        onMicClick = onMicToggle,
                        onInsertModeChanged = viewModel::onVoiceInsertModeChanged,
                        onDismissVoiceStatus = viewModel::dismissVoiceStatus,
                        onStarterSelected = viewModel::applyStarterPrompt,
                        onGenerateClick = {
                            if (uiState.isListening) {
                                voiceRecognizer.stopListening()
                                viewModel.commitPendingPartialIfNeeded()
                            }
                            focusManager.clearFocus()
                            viewModel.generateDream()
                        },
                    )

                    // Scene Card Area (animated transitions)
                    AnimatedContent(
                        targetState = uiState.sceneState,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(260)) +
                                slideInVertically(
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
                                    initialOffsetY = { it / 12 },
                                )) togetherWith fadeOut(animationSpec = tween(180))
                        },
                        label = "scene_area_transition",
                    ) { sceneState ->
                        when (sceneState) {
                            SceneUiState.Idle -> EmptyScenePlaceholder()

                            is SceneUiState.Loading -> GeneratingSceneCard(
                                isTransition = sceneState.isTransition,
                                activeChoiceLabel = sceneState.activeChoiceLabel,
                            )

                            is SceneUiState.Error -> SceneErrorCard(
                                message = sceneState.message,
                                onRetry = viewModel::retryLastError,
                            )

                            is SceneUiState.Success -> DreamSceneSection(
                                scene = sceneState.scene,
                                sceneCount = uiState.sceneCount,
                                maxScenes = uiState.maxScenes,
                                pathHistory = uiState.pathHistory,
                                isDreamComplete = uiState.isDreamComplete,
                                isDreamSaved = uiState.isCurrentDreamSaved,
                                isSharing = uiState.isSharing,
                                shareErrorMessage = uiState.shareErrorMessage,
                                captureLayer = cardGraphicsLayer,
                                onChoiceSelected = viewModel::selectChoice,
                                onShareClick = onShareDream,
                                onViewJournalClick = {
                                    voiceRecognizer.stopListening()
                                    viewModel.openHistory()
                                },
                                onNewDreamClick = {
                                    voiceRecognizer.stopListening()
                                    viewModel.startNewDream()
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
internal fun DreamAmbientBackground() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Upper cyan aura matching the Zebraka stripe
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ZebrakaCyan.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(x = size.width * 0.92f, y = size.height * 0.06f),
                radius = size.width * 0.72f,
            ),
        )
        // Lower deep teal aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ZebrakaCyanDeep.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(x = size.width * 0.1f, y = size.height * 0.85f),
                radius = size.width * 0.65f,
            ),
        )
        // Subtle geometric diagonal zebra lines
        val spacing = 46.dp.toPx()
        var startX = -size.height * 0.4f
        while (startX < size.width + size.height * 0.2f) {
            drawLine(
                color = Color.White.copy(alpha = 0.02f),
                start = Offset(startX, 0f),
                end = Offset(startX + size.height * 0.42f, size.height),
                strokeWidth = 10.dp.toPx(),
            )
            startX += spacing
        }
    }
}

@Composable
private fun ZebrakaHeader(
    interfaceLanguage: SupportedLanguage,
    savedDreamCount: Int,
    showReset: Boolean,
    hasCloudAccount: Boolean,
    onLanguageClick: () -> Unit,
    onProfileClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onResetClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ZebrakaIvory)
                .border(1.dp, ZebrakaCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.zebraka_emblem),
                contentDescription = stringResource(R.string.logo_content_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(44.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onLanguageClick,
                modifier = Modifier.testTag("open_language_button"),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ZebrakaCyanContainer,
                    border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = stringResource(
                            if (interfaceLanguage == SupportedLanguage.AMHARIC) {
                                R.string.language_short_amharic
                            } else {
                                R.string.language_short_english
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = ZebrakaCyan,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                }
            }

            IconButton(
                onClick = onHistoryClick,
                modifier = Modifier.testTag("open_history_button"),
            ) {
                BadgedBox(
                    badge = {
                        if (savedDreamCount > 0) {
                            Badge(
                                containerColor = ZebrakaCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Text(
                                    text = if (savedDreamCount > 99) "99+" else savedDreamCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = stringResource(R.string.history_button_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (hasCloudAccount) {
                IconButton(
                    onClick = onProfileClick,
                    modifier = Modifier.testTag("open_profile_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = stringResource(R.string.profile_button_cd),
                        tint = ZebrakaCyan,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }

            if (showReset) {
                IconButton(
                    onClick = onResetClick,
                    modifier = Modifier.testTag("header_new_dream_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.new_dream_button),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DreamInputCard(
    dreamInput: String,
    detectedInputLanguage: SupportedLanguage,
    outputLanguage: SupportedLanguage,
    isStoryLanguageLocked: Boolean,
    isListening: Boolean,
    voiceLevel: Float,
    partialTranscript: String,
    isOnDeviceVoice: Boolean,
    voiceInsertMode: VoiceInsertMode,
    isGenerating: Boolean,
    hasTranscribedText: Boolean,
    voiceStatusMessage: String?,
    inputErrorMessage: String?,
    showStarterPrompts: Boolean,
    inputFocusRequester: FocusRequester,
    onInputChange: (String) -> Unit,
    onClearInput: () -> Unit,
    onLanguageChipClick: () -> Unit,
    onMicClick: () -> Unit,
    onInsertModeChanged: (VoiceInsertMode) -> Unit,
    onDismissVoiceStatus: () -> Unit,
    onStarterSelected: (String) -> Unit,
    onGenerateClick: () -> Unit,
) {
    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(720),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mic_pulse_scale",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isListening) ZebrakaCyan else MaterialTheme.colorScheme.outline,
        ),
        tonalElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Heading + Prominent Microphone Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.input_card_heading),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (isListening) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = ZebrakaCyan,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.mic_listening_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZebrakaCyan,
                            )
                        }
                    }
                }

                // Pulsing circular Microphone Button (>= 48dp touch target)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(56.dp),
                ) {
                    if (isListening) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(ZebrakaCyan.copy(alpha = 0.25f)),
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClick = onMicClick,
                            )
                            .testTag("microphone_button"),
                        shape = CircleShape,
                        color = if (isListening) ZebrakaCyan else ZebrakaCyanContainer,
                        border = BorderStroke(
                            width = 1.dp,
                            color = ZebrakaCyan.copy(alpha = if (isListening) 1f else 0.55f),
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = stringResource(
                                    if (isListening) R.string.mic_button_stop_cd else R.string.mic_button_start_cd
                                ),
                                tint = if (isListening) MaterialTheme.colorScheme.onPrimary else ZebrakaCyan,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            // Live Voice Recording Panel (on-device badge, RMS waveform, partial transcript, append/replace toggle)
            AnimatedVisibility(visible = isListening) {
                VoiceRecordingPanel(
                    voiceLevel = voiceLevel,
                    partialTranscript = partialTranscript,
                    isOnDeviceVoice = isOnDeviceVoice,
                    hasExistingText = dreamInput.isNotBlank(),
                    insertMode = voiceInsertMode,
                    onInsertModeChanged = onInsertModeChanged,
                    onStopClick = onMicClick,
                )
            }

            // Post-transcription editable confirmation banner with quick Record Again CTA
            AnimatedVisibility(visible = hasTranscribedText && !isListening && dreamInput.isNotBlank()) {
                TranscriptReadyBanner(
                    onRecordAgainClick = onMicClick,
                )
            }

            // Editable Dream Text Input Field
            OutlinedTextField(
                value = dreamInput,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.dream_input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZebrakaTextMuted,
                    )
                },
                trailingIcon = if (dreamInput.isNotEmpty() && !isGenerating) {
                    {
                        IconButton(
                            onClick = onClearInput,
                            modifier = Modifier.testTag("clear_input_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.clear_input_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else null,
                minLines = 3,
                maxLines = 5,
                enabled = !isGenerating,
                shape = RoundedCornerShape(16.dp),
                textStyle = MaterialTheme.typography.bodyLarge.forStoryBodyText(dreamInput),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZebrakaCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    cursorColor = ZebrakaCyan,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(inputFocusRequester)
                    .testTag("dream_input_field"),
            )

            // Detected input language & story output language indicator row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val outputLabel = stringResource(
                    if (outputLanguage == SupportedLanguage.AMHARIC) {
                        R.string.language_option_amharic
                    } else {
                        R.string.language_option_english
                    }
                )
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button, onClick = onLanguageChipClick)
                        .testTag("language_summary_chip"),
                    shape = RoundedCornerShape(999.dp),
                    color = ZebrakaCyanContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = ZebrakaCyan,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.language_output_chip_format, outputLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZebrakaCyan,
                        )
                    }
                }

                if (dreamInput.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = stringResource(
                                if (detectedInputLanguage == SupportedLanguage.AMHARIC) {
                                    R.string.language_detected_amharic
                                } else {
                                    R.string.language_detected_english
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (isStoryLanguageLocked) {
                val lockedLabel = stringResource(
                    if (outputLanguage == SupportedLanguage.AMHARIC) {
                        R.string.language_option_amharic
                    } else {
                        R.string.language_option_english
                    }
                )
                Text(
                    text = stringResource(R.string.story_language_locked_note, lockedLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = ZebrakaTextMuted,
                )
            }

            // Voice status or error message (dismissible so users stay unblocked)
            AnimatedVisibility(visible = !voiceStatusMessage.isNullOrBlank()) {
                voiceStatusMessage?.let { msg ->
                    VoiceStatusBanner(
                        message = msg,
                        onDismiss = onDismissVoiceStatus,
                    )
                }
            }

            AnimatedVisibility(visible = !inputErrorMessage.isNullOrBlank()) {
                inputErrorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Starter fragment chips when idle
            AnimatedVisibility(visible = showStarterPrompts) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.starter_prompts_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = ZebrakaTextMuted,
                    )
                    val starters = listOf(
                        stringResource(R.string.starter_prompt_1),
                        stringResource(R.string.starter_prompt_2),
                        stringResource(R.string.starter_prompt_3),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        starters.forEachIndexed { index, prompt ->
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { onStarterSelected(prompt) }
                                    .testTag("starter_prompt_$index"),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Generate Dream CTA Button
            Button(
                onClick = onGenerateClick,
                enabled = !isGenerating,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZebrakaCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = ZebrakaCyan.copy(alpha = 0.55f),
                    disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("generate_dream_button"),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.generating_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.generate_dream_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyScenePlaceholder() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scene_empty_state"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(64.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = ZebrakaCyan.copy(alpha = 0.35f),
                        startAngle = -40f,
                        sweepAngle = 250f,
                        useCenter = false,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = ZebrakaCyan.copy(alpha = 0.16f),
                        startAngle = 140f,
                        sweepAngle = 120f,
                        useCenter = false,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.NightsStay,
                    contentDescription = null,
                    tint = ZebrakaCyan,
                    modifier = Modifier.size(28.dp),
                )
            }

            Text(
                text = stringResource(R.string.scene_placeholder_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.scene_placeholder_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp,
            )
        }
    }
}

@Composable
private fun GeneratingSceneCard(
    isTransition: Boolean,
    activeChoiceLabel: String?,
) {
    val pulseTransition = rememberInfiniteTransition(label = "scene_shimmer")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scene_glow_alpha",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scene_loading_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ZebrakaCyan.copy(alpha = glowAlpha)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircularProgressIndicator(
                color = ZebrakaCyan,
                trackColor = ZebrakaCyanContainer,
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = stringResource(R.string.scene_loading_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (isTransition && !activeChoiceLabel.isNullOrBlank()) {
                    "\"$activeChoiceLabel\""
                } else {
                    stringResource(R.string.scene_loading_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SceneErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scene_error_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("retry_scene_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.retry_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
