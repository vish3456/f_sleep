package com.sleepflow.features.playback

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.core.permissions.PermissionPolicy
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.ProfileRepository
import com.sleepflow.domain.repository.RecommendationRepository
import com.sleepflow.domain.repository.SavedContentRepository
import com.sleepflow.domain.repository.SessionRepository
import com.sleepflow.domain.repository.VoiceRepository
import com.sleepflow.features.voice.VoiceInputEngine
import com.sleepflow.features.voice.VoiceInputState
import java.util.Locale

private val QUICK_VOICE_COMMANDS = listOf(
    "Tell me a mystery story",
    "Tell me something about space",
    "Make it calmer",
    "Make it shorter",
    "Play the next story",
    "Switch to Hindi",
    "Stop everything",
)

@Composable
fun SessionPlayerRoute(
    profileRepository: ProfileRepository,
    contentRepository: ContentRepository,
    recommendationRepository: RecommendationRepository,
    voiceRepository: VoiceRepository,
    sessionRepository: SessionRepository,
    savedContentRepository: SavedContentRepository,
    narrationEngineFactory: () -> NarrationEngine,
    voiceInputEngineFactory: () -> VoiceInputEngine,
    onExitToHome: () -> Unit,
) {
    val context = LocalContext.current
    val engine = remember { narrationEngineFactory() }
    val voiceEngine = remember { voiceInputEngineFactory() }
    val viewModel: SessionPlayerViewModel = viewModel(
        factory = SessionPlayerViewModel.Factory(
            profileRepository = profileRepository,
            contentRepository = contentRepository,
            recommendationRepository = recommendationRepository,
            voiceRepository = voiceRepository,
            sessionRepository = sessionRepository,
            savedContentRepository = savedContentRepository,
            narrationEngine = engine,
            voiceInputEngine = voiceEngine,
        ),
    )
    val uiState by viewModel.uiState.collectAsState()
    val narrationState by viewModel.narrationState.collectAsState()
    val voiceInputState by viewModel.voiceInputState.collectAsState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceListening()
        } else {
            viewModel.openVoiceSheet()
        }
    }

    val onTapToSpeak: () -> Unit = {
        if (voiceInputState.isListening) {
            viewModel.stopVoiceListening()
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                viewModel.startVoiceListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    SessionPlayerScreen(
        uiState = uiState,
        narrationError = narrationState.errorMessage,
        voiceInputState = voiceInputState,
        onExitClick = {
            if (!uiState.isSessionCompleted) {
                viewModel.completeSession(stoppedByUser = true)
            }
            onExitToHome()
        },
        onTogglePlayPause = viewModel::togglePlayPause,
        onPreviousChunk = viewModel::previousChunk,
        onNextChunk = viewModel::nextChunk,
        onRepeatChunk = viewModel::repeatChunk,
        onSpeedChange = viewModel::setSpeed,
        onStyleChange = viewModel::setNarrationStyle,
        onLanguageChange = viewModel::switchLanguage,
        onAddFifteenMinutes = { viewModel.addTimerMinutes(15) },
        onAnotherStory = { viewModel.generateNextStory() },
        onLikeClick = viewModel::likeCurrentStory,
        onDislikeClick = viewModel::dislikeCurrentStory,
        onSaveClick = viewModel::saveCurrentStory,
        onToggleStoryVideo = viewModel::toggleStoryVideo,
        onToggleVideoFullscreen = viewModel::toggleVideoFullscreen,
        onToggleTranscript = viewModel::toggleTranscript,
        onOpenVoiceSheet = viewModel::openVoiceSheet,
        onDismissVoiceSheet = viewModel::closeVoiceSheet,
        onTapToSpeak = onTapToSpeak,
        onTypedVoiceCommandChanged = viewModel::onTypedVoiceCommandChanged,
        onSubmitTypedVoiceCommand = viewModel::submitTypedVoiceCommand,
        onQuickCommandClick = viewModel::submitVoiceTranscript,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SessionPlayerScreen(
    uiState: SessionPlayerUiState,
    narrationError: String?,
    voiceInputState: VoiceInputState = VoiceInputState(),
    onExitClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousChunk: () -> Unit,
    onNextChunk: () -> Unit,
    onRepeatChunk: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onStyleChange: (NarrationStyle) -> Unit,
    onLanguageChange: (String) -> Unit,
    onAddFifteenMinutes: () -> Unit,
    onAnotherStory: () -> Unit,
    onLikeClick: () -> Unit,
    onDislikeClick: () -> Unit,
    onSaveClick: () -> Unit = {},
    onToggleStoryVideo: () -> Unit = {},
    onToggleVideoFullscreen: () -> Unit = {},
    onToggleTranscript: () -> Unit,
    onOpenVoiceSheet: () -> Unit = {},
    onDismissVoiceSheet: () -> Unit = {},
    onTapToSpeak: () -> Unit = {},
    onTypedVoiceCommandChanged: (String) -> Unit = {},
    onSubmitTypedVoiceCommand: () -> Unit = {},
    onQuickCommandClick: (String) -> Unit = {},
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "Tonight's session",
                onBackClick = onExitClick,
            )

            if (uiState.isSessionCompleted) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(text = "✦", color = MaterialTheme.colorScheme.secondary, fontSize = 32.sp)
                    Spacer(Modifier.height(SleepFlowSpacing.md))
                    Text(
                        text = "Good night",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "Playback has stopped. Your phone will dim using its normal timeout.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Text(
                        text = "Session: ${uiState.configuredDurationMinutes} min · ${uiState.storiesPlayedCount} ${if (uiState.storiesPlayedCount == 1) "story" else "stories"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xl))
                    SleepFlowPrimaryButton(
                        text = "Back to Home",
                        onClick = onExitClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                return@Column
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = if (uiState.isFadingOut) {
                        "Pacing: ${uiState.currentStage.displayName} · Gently fading out..."
                    } else {
                        "Pacing: ${uiState.currentStage.displayName}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                Text(
                    text = uiState.formattedRemainingTime,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(onClick = onAddFifteenMinutes) {
                    Text("+15 min", color = MaterialTheme.colorScheme.secondary)
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                if (uiState.isGenerating) {
                    Spacer(Modifier.height(SleepFlowSpacing.xl))
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(SleepFlowSpacing.md))
                    Text(
                        text = "Preparing your personalized queue...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (uiState.story != null) {
                    val content = uiState.story.content
                    val categoryLabel = ContentCategory.fromKey(content.category)?.displayName
                        ?: content.category
                    val sourceBadge = if (content.sourceType == "external_curated") {
                        "Curated · ${content.sourceName ?: "Public Domain"}"
                    } else {
                        "AI Story"
                    }

                    SleepFlowCard {
                        Text(
                            text = "$categoryLabel · $sourceBadge",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = content.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        content.description?.let { desc ->
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        Text(
                            text = "Part ${uiState.currentChunkIndex + 1} of ${uiState.chunkCount}" +
                                if (uiState.isStoryFinished) " · Finished" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        uiState.currentReason?.let { reason ->
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        content.attribution?.let { attr ->
                            if (content.sourceType == "external_curated") {
                                Spacer(Modifier.height(SleepFlowSpacing.xs))
                                Text(
                                    text = attr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (uiState.isVideoVisible) {
                        Spacer(Modifier.height(SleepFlowSpacing.md))
                        if (uiState.isGeneratingVideo) {
                            StoryVideoLoadingCard()
                        } else if (uiState.storyVideo != null) {
                            StoryVideoStage(
                                video = uiState.storyVideo,
                                currentChunkIndex = uiState.currentChunkIndex,
                                stage = uiState.currentStage,
                                isPlaying = uiState.isPlaying,
                                isFadingOut = uiState.isFadingOut,
                                onToggleFullscreen = onToggleVideoFullscreen,
                            )
                            uiState.storyVideo.disclosure?.let { note ->
                                Spacer(Modifier.height(SleepFlowSpacing.xs))
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        uiState.videoErrorMessage?.let { err ->
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Spacer(Modifier.height(SleepFlowSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        SleepFlowSecondaryButton(
                            text = "Prev",
                            onClick = onPreviousChunk,
                            enabled = uiState.currentChunkIndex > 0,
                            modifier = Modifier.weight(1f),
                        )
                        SleepFlowPrimaryButton(
                            text = if (uiState.isPlaying) "Pause" else "Play",
                            onClick = onTogglePlayPause,
                            modifier = Modifier.weight(1.4f),
                        )
                        SleepFlowSecondaryButton(
                            text = "Next",
                            onClick = onNextChunk,
                            enabled = uiState.currentChunkIndex < uiState.chunkCount - 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        SleepFlowSecondaryButton(
                            text = "Repeat",
                            onClick = onRepeatChunk,
                            modifier = Modifier.weight(1f),
                        )
                        SleepFlowSecondaryButton(
                            text = "Next story",
                            onClick = onAnotherStory,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    SleepFlowSecondaryButton(
                        text = if (voiceInputState.isListening) "Listening..." else "Voice command",
                        onClick = onOpenVoiceSheet,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        SleepFlowSelectableChip(
                            label = "Like",
                            selected = uiState.feedbackState == FeedbackType.LIKE,
                            onClick = onLikeClick,
                        )
                        SleepFlowSelectableChip(
                            label = "Not for me",
                            selected = uiState.feedbackState == FeedbackType.DISLIKE,
                            onClick = onDislikeClick,
                        )
                        SleepFlowSelectableChip(
                            label = if (uiState.isCurrentStorySaved) "Saved" else "Save",
                            selected = uiState.isCurrentStorySaved,
                            onClick = onSaveClick,
                        )
                        SleepFlowSelectableChip(
                            label = if (uiState.isVideoVisible) "Hide video" else "Story video",
                            selected = uiState.isVideoVisible,
                            onClick = onToggleStoryVideo,
                        )
                    }
                    uiState.feedbackConfirmation?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }

                    Spacer(Modifier.height(SleepFlowSpacing.md))
                    SleepFlowCard {
                        Text(
                            text = "Voice & Language",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                SleepFlowSelectableChip(
                                    label = if (lang == AppLanguage.HINDI) "हिन्दी" else "English",
                                    selected = AppLanguage.fromCode(uiState.languageCode) == lang,
                                    onClick = { onLanguageChange(lang.code) },
                                )
                            }
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        ) {
                            listOf(
                                NarrationStyle.WHISPERED,
                                NarrationStyle.CALM,
                                NarrationStyle.WARM,
                            ).forEach { style ->
                                SleepFlowSelectableChip(
                                    label = style.displayName,
                                    selected = uiState.narrationStyle == style,
                                    onClick = { onStyleChange(style) },
                                )
                            }
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        Text(
                            text = String.format(Locale.US, "Narration speed: %.2fx", uiState.narrationSpeed),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Slider(
                            value = uiState.narrationSpeed,
                            onValueChange = onSpeedChange,
                            valueRange = 0.75f..1.50f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.secondary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }

                    if (uiState.upNextTitles.isNotEmpty()) {
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        SleepFlowCard {
                            Text(
                                text = "Up next",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            uiState.upNextTitles.forEachIndexed { idx, title ->
                                Text(
                                    text = "${idx + 1}. $title",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    TextButton(onClick = onToggleTranscript) {
                        Text(
                            text = if (uiState.showTranscript) "Hide text" else "Show text",
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (uiState.showTranscript) {
                        SleepFlowCard {
                            Text(
                                text = uiState.currentChunkText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                (uiState.errorMessage ?: narrationError)?.let { error ->
                    Spacer(Modifier.height(SleepFlowSpacing.md))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    if (uiState.story == null && !uiState.isGenerating) {
                        TextButton(onClick = onAnotherStory) {
                            Text("Try again", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
                Spacer(Modifier.height(SleepFlowSpacing.lg))
            }
        }
    }

    if (uiState.isVideoFullscreen && uiState.storyVideo != null) {
        StoryVideoFullscreenDialog(
            video = uiState.storyVideo,
            currentChunkIndex = uiState.currentChunkIndex,
            chunkCount = uiState.chunkCount,
            stage = uiState.currentStage,
            isPlaying = uiState.isPlaying,
            isFadingOut = uiState.isFadingOut,
            onDismiss = onToggleVideoFullscreen,
            onTogglePlayPause = onTogglePlayPause,
            onPreviousChunk = onPreviousChunk,
            onNextChunk = onNextChunk,
        )
    }

    if (uiState.isVoiceSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = onDismissVoiceSheet,
            containerColor = SurfaceNavy,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SleepFlowSpacing.lg)
                    .padding(bottom = SleepFlowSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                Text(
                    text = "Voice command",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = PermissionPolicy.MICROPHONE_RATIONALE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SleepFlowPrimaryButton(
                    text = if (voiceInputState.isListening) "Stop listening" else "Tap to speak",
                    onClick = onTapToSpeak,
                    isLoading = uiState.isProcessingVoiceCommand,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (voiceInputState.partialTranscript.isNotBlank() && voiceInputState.isListening) {
                    Text(
                        text = "\"${voiceInputState.partialTranscript}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                uiState.lastVoiceTranscript?.let { spoken ->
                    Text(
                        text = "You said: \"$spoken\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                uiState.lastVoiceResponseMessage?.let { reply ->
                    Text(
                        text = reply,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                (uiState.voiceErrorMessage ?: voiceInputState.errorMessage)?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    text = "Quick commands",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    QUICK_VOICE_COMMANDS.forEach { cmd ->
                        SleepFlowSelectableChip(
                            label = cmd,
                            selected = false,
                            onClick = { onQuickCommandClick(cmd) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = uiState.typedVoiceCommand,
                        onValueChange = onTypedVoiceCommandChanged,
                        placeholder = { Text("Or type a command...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onSubmitTypedVoiceCommand,
                        enabled = uiState.typedVoiceCommand.isNotBlank() && !uiState.isProcessingVoiceCommand,
                    ) {
                        Text("Send", color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}
