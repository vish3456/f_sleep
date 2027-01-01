package com.sleepflow.features.playback

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.core.design.theme.SurfaceRaised
import com.sleepflow.core.dsa.DreamForkOption
import com.sleepflow.core.permissions.PermissionPolicy
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.ProfileRepository
import com.sleepflow.domain.repository.RecommendationRepository
import com.sleepflow.domain.repository.SavedContentRepository
import com.sleepflow.domain.repository.SessionRepository
import com.sleepflow.domain.repository.VoiceRepository
import com.sleepflow.features.soundscape.SoundscapeEngine
import com.sleepflow.features.soundscape.SoundscapeMixerSheet
import com.sleepflow.features.voice.VoiceInputEngine
import com.sleepflow.features.voice.VoiceInputState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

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
    soundscapeEngine: SoundscapeEngine? = null,
    initialTopic: String? = null,
    initialStyle: String? = null,
    initialArcQueue: List<RecommendedStory> = emptyList(),
    initialArcDurationMinutes: Int? = null,
    initialSpeed: Float? = null,
    initialNightDim: Boolean = false,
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
            soundscapeEngine = soundscapeEngine,
            initialTopic = initialTopic,
            initialStyle = initialStyle,
            initialArcQueue = initialArcQueue,
            initialArcDurationMinutes = initialArcDurationMinutes,
            initialSpeed = initialSpeed,
            initialNightDim = initialNightDim,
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
        onSelectChunk = viewModel::selectChunk,
        onToggleTranscript = viewModel::toggleTranscript,
        onOpenVoiceSheet = viewModel::openVoiceSheet,
        onDismissVoiceSheet = viewModel::closeVoiceSheet,
        onTapToSpeak = onTapToSpeak,
        onTypedVoiceCommandChanged = viewModel::onTypedVoiceCommandChanged,
        onSubmitTypedVoiceCommand = viewModel::submitTypedVoiceCommand,
        onQuickCommandClick = viewModel::submitVoiceTranscript,
        onOpenSoundscapes = viewModel::openSoundscapeSheet,
        onToggleNightDim = viewModel::toggleNightDim,
        onOpenDreamForks = viewModel::openDreamForkSheet,
        onDismissDreamForks = viewModel::closeDreamForkSheet,
        onChooseDreamFork = viewModel::chooseDreamFork,
        soundscapeEngine = soundscapeEngine,
        onDismissSoundscapes = viewModel::closeSoundscapeSheet,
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
    onSelectChunk: (Int) -> Unit = {},
    onToggleTranscript: () -> Unit,
    onOpenVoiceSheet: () -> Unit = {},
    onDismissVoiceSheet: () -> Unit = {},
    onTapToSpeak: () -> Unit = {},
    onTypedVoiceCommandChanged: (String) -> Unit = {},
    onSubmitTypedVoiceCommand: () -> Unit = {},
    onQuickCommandClick: (String) -> Unit = {},
    onOpenSoundscapes: () -> Unit = {},
    onToggleNightDim: () -> Unit = {},
    onOpenDreamForks: () -> Unit = {},
    onDismissDreamForks: () -> Unit = {},
    onChooseDreamFork: (DreamForkOption) -> Unit = {},
    soundscapeEngine: SoundscapeEngine? = null,
    onDismissSoundscapes: () -> Unit = {},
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
                Spacer(Modifier.height(SleepFlowSpacing.sm))
                // Circular glowing sleep timer ring + 4-stage pacing dots
                SleepTimerRing(
                    formattedTime = uiState.formattedRemainingTime,
                    remainingFraction = (1f - uiState.elapsedFraction).coerceIn(0f, 1f),
                    stage = uiState.currentStage,
                    isFadingOut = uiState.isFadingOut,
                    onAddFifteenMinutes = onAddFifteenMinutes,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                StagePacingDots(currentStage = uiState.currentStage)
                if (uiState.story != null && !uiState.isGenerating) {
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    AmbientWaveformVisualizer(isPlaying = uiState.isPlaying)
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
                                sceneImages = uiState.sceneImages,
                                onSelectScene = onSelectChunk,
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

                    if (uiState.dreamTrail.size >= 2) {
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = "Dream trail: " + uiState.dreamTrail.takeLast(3).joinToString(" → "),
                            style = MaterialTheme.typography.labelSmall,
                            color = Lavender.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                    }

                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    // Pro quick action strip: Story Video · Soundscapes · Branch · Night Dim
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        ProActionPill(
                            icon = Icons.Rounded.PlayCircleOutline,
                            label = if (uiState.isVideoVisible) "Hide" else "Video",
                            active = uiState.isVideoVisible,
                            onClick = onToggleStoryVideo,
                            modifier = Modifier.weight(1f),
                        )
                        ProActionPill(
                            icon = Icons.Rounded.AccountTree,
                            label = "Branch",
                            active = uiState.isForkSheetOpen,
                            onClick = onOpenDreamForks,
                            modifier = Modifier.weight(1f),
                        )
                        if (soundscapeEngine != null) {
                            val mixState by soundscapeEngine.state.collectAsState()
                            ProActionPill(
                                icon = Icons.Rounded.GraphicEq,
                                label = if (mixState.isEnabled) "Sounds" else "Audio",
                                active = mixState.isEnabled,
                                onClick = onOpenSoundscapes,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ProActionPill(
                            icon = Icons.Rounded.Brightness2,
                            label = if (uiState.isNightDimEnabled) "Wake" else "Dim",
                            active = uiState.isNightDimEnabled,
                            onClick = onToggleNightDim,
                            modifier = Modifier.weight(1f),
                        )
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
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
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
            sceneImages = uiState.sceneImages,
            onSelectScene = onSelectChunk,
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
                if (uiState.voiceTrieSuggestions.isNotEmpty()) {
                    Text(
                        text = "Instant matches (Trie + Fuzzy)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Lavender,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        uiState.voiceTrieSuggestions.forEach { sug ->
                            SleepFlowSelectableChip(
                                label = sug.text,
                                selected = false,
                                onClick = { onQuickCommandClick(sug.text) },
                            )
                        }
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

    if (uiState.isSoundscapeSheetOpen && soundscapeEngine != null) {
        SoundscapeMixerSheet(
            engine = soundscapeEngine,
            onDismiss = onDismissSoundscapes,
        )
    }

    if (uiState.isForkSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = onDismissDreamForks,
            containerColor = SurfaceNavy,
            contentColor = SoftWhite,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SleepFlowSpacing.lg)
                    .padding(bottom = SleepFlowSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                Text(
                    text = "Branch Your Dream (DAG)",
                    style = MaterialTheme.typography.titleLarge,
                    color = SoftWhite,
                )
                Text(
                    text = "Choose where this story gently drifts next. Every branch stays cycle-free in your evening trail.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
                uiState.dreamForks.forEach { fork ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = SleepPurple.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SleepPurple.copy(alpha = 0.42f)),
                        onClick = { onChooseDreamFork(fork) },
                    ) {
                        Column(
                            modifier = Modifier.padding(SleepFlowSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = fork.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = SoftWhite,
                                )
                                Text(
                                    text = fork.moodTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Lavender,
                                )
                            }
                            Text(
                                text = fork.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                    }
                }
            }
        }
    }

    // OLED true-black bedside dimmer overlay (tap anywhere to wake)
    if (uiState.isNightDimEnabled && !uiState.isSessionCompleted) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(onClick = onToggleNightDim),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                Text(
                    text = uiState.formattedRemainingTime,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraLight),
                    color = Lavender.copy(alpha = 0.28f),
                )
                Text(
                    text = uiState.story?.content?.title.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText.copy(alpha = 0.24f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = SleepFlowSpacing.xl),
                )
                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = "Tap anywhere to wake screen",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedText.copy(alpha = 0.20f),
                )
            }
        }
    }
}

@Composable
private fun SleepTimerRing(
    formattedTime: String,
    remainingFraction: Float,
    stage: SessionStage,
    isFadingOut: Boolean,
    onAddFifteenMinutes: () -> Unit,
) {
    Box(
        modifier = Modifier.size(168.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            val inset = strokeWidth / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Background track
            drawArc(
                color = SurfaceRaised.copy(alpha = 0.85f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            // Glowing remaining arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(SleepPurple, Lavender, SleepPurple),
                ),
                startAngle = -90f,
                sweepAngle = 360f * remainingFraction.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isFadingOut) "Fading out" else stage.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = Lavender,
            )
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Light,
                    fontSize = 30.sp,
                ),
                color = SoftWhite,
            )
            TextButton(onClick = onAddFifteenMinutes) {
                Text("+15m", style = MaterialTheme.typography.labelMedium, color = Lavender)
            }
        }
    }
}

@Composable
private fun StagePacingDots(currentStage: SessionStage) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SessionStage.entries.forEach { s ->
            val active = s.ordinal <= currentStage.ordinal
            val isCurrent = s == currentStage
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isCurrent) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (active) Lavender else SubtleBorder),
                )
                Text(
                    text = s.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) Lavender else MutedText.copy(alpha = 0.65f),
                )
            }
        }
    }
}

@Composable
private fun AmbientWaveformVisualizer(isPlaying: Boolean) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth(0.72f)
            .height(28.dp),
    ) {
        val bars = 18
        val spacing = size.width / bars
        val barWidth = (spacing * 0.48f).coerceAtLeast(3f)
        for (i in 0 until bars) {
            val centerFactor = 1f - kotlin.math.abs((i - bars / 2f) / (bars / 2f))
            val anim = if (isPlaying) {
                0.28f + 0.72f * ((sin(phase + i * 0.55f) + 1f) * 0.5f)
            } else {
                0.18f
            }
            val barHeight = (size.height * (0.2f + 0.8f * centerFactor) * anim).coerceAtLeast(4f)
            val x = i * spacing + (spacing - barWidth) / 2f
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = if (isPlaying) Lavender.copy(alpha = 0.55f + 0.35f * centerFactor) else SubtleBorder,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun ProActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (active) SleepPurple.copy(alpha = 0.25f) else SurfaceNavy.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, if (active) SleepPurple else SubtleBorder),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Lavender else MutedText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) SoftWhite else MutedText,
                maxLines = 1,
            )
        }
    }
}
