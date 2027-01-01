package com.sleepflow.features.playback

import com.sleepflow.core.dsa.DreamForkOption
import com.sleepflow.core.dsa.TrieSuggestion
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepTimerPreset
import com.sleepflow.domain.model.StoryVideo
import java.util.Locale
import java.util.UUID

data class SessionPlayerUiState(
    val sessionId: String = UUID.randomUUID().toString(),
    val isGenerating: Boolean = true,
    val story: GeneratedStoryResult? = null,
    val queue: List<RecommendedStory> = emptyList(),
    val currentReason: String? = null,
    val feedbackState: FeedbackType? = null,
    val feedbackConfirmation: String? = null,
    val isCurrentStorySaved: Boolean = false,
    val storyVideo: StoryVideo? = null,
    val sceneImages: Map<Int, ByteArray> = emptyMap(),
    val isGeneratingVideo: Boolean = false,
    val isVideoVisible: Boolean = false,
    val isVideoFullscreen: Boolean = false,
    val videoErrorMessage: String? = null,
    val isSoundscapeSheetOpen: Boolean = false,
    val isNightDimEnabled: Boolean = false,
    val isForkSheetOpen: Boolean = false,
    val adaptiveSlowdownEnabled: Boolean = true,
    val dreamTrail: List<String> = emptyList(),
    val dreamForks: List<DreamForkOption> = emptyList(),
    val voiceTrieSuggestions: List<TrieSuggestion> = emptyList(),
    val currentChunkIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isFadingOut: Boolean = false,
    val isStoryFinished: Boolean = false,
    val isSessionCompleted: Boolean = false,
    val totalTimerSeconds: Int = SleepTimerPreset.DEFAULT.minutes * 60,
    val remainingTimerSeconds: Int = SleepTimerPreset.DEFAULT.minutes * 60,
    val configuredDurationMinutes: Int = SleepTimerPreset.DEFAULT.minutes,
    val storiesPlayedCount: Int = 0,
    val languageCode: String = "en",
    val narrationStyle: NarrationStyle = NarrationStyle.CALM,
    val narrationSpeed: Float = 1.0f,
    val showTranscript: Boolean = false,
    val playedContentIds: List<String> = emptyList(),
    val playedTitles: List<String> = emptyList(),
    val isVoiceSheetOpen: Boolean = false,
    val isProcessingVoiceCommand: Boolean = false,
    val lastVoiceTranscript: String? = null,
    val lastVoiceResponseMessage: String? = null,
    val voiceErrorMessage: String? = null,
    val typedVoiceCommand: String = "",
    val errorMessage: String? = null,
) {
    val currentChunkText: String
        get() = story?.chunks?.getOrNull(currentChunkIndex)?.text.orEmpty()

    val chunkCount: Int
        get() = story?.chunks?.size ?: 0

    val upNextTitles: List<String>
        get() = queue.take(2).map { it.content.title }

    val elapsedFraction: Float
        get() {
            if (totalTimerSeconds <= 0) return 0f
            val elapsed = (totalTimerSeconds - remainingTimerSeconds).coerceAtLeast(0)
            return (elapsed.toFloat() / totalTimerSeconds.toFloat()).coerceIn(0f, 1f)
        }

    val currentStage: SessionStage
        get() = SessionStage.forProgress(elapsedFraction)

    val formattedRemainingTime: String
        get() {
            val safe = remainingTimerSeconds.coerceAtLeast(0)
            val minutes = safe / 60
            val seconds = safe % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
}
