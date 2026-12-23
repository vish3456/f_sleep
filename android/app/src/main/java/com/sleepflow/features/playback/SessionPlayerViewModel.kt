package com.sleepflow.features.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.ProfileRepository
import com.sleepflow.domain.repository.RecommendationRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

class SessionPlayerViewModel(
    private val profileRepository: ProfileRepository,
    private val contentRepository: ContentRepository,
    private val recommendationRepository: RecommendationRepository,
    private val narrationEngine: NarrationEngine,
    private val startTimerLoop: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionPlayerUiState())
    val uiState: StateFlow<SessionPlayerUiState> = _uiState.asStateFlow()

    val narrationState: StateFlow<NarrationState> = narrationEngine.state

    private var timerJob: Job? = null

    init {
        startNightSession()
    }

    private fun startNightSession() {
        viewModelScope.launch {
            var style = NarrationStyle.CALM
            var speed = 1.0f
            var minutes = 60

            when (val profileRes = profileRepository.getProfile()) {
                is AppResult.Success -> {
                    style = profileRes.data.narrationStyle
                    speed = profileRes.data.narrationSpeed
                    minutes = profileRes.data.defaultSessionMinutes
                }

                is AppResult.Error -> Unit
            }

            val totalSeconds = minutes * 60
            _uiState.update {
                it.copy(
                    narrationStyle = style,
                    narrationSpeed = speed,
                    totalTimerSeconds = totalSeconds,
                    remainingTimerSeconds = totalSeconds,
                )
            }

            if (startTimerLoop) {
                launchTimer()
            }
            loadPersonalizedQueue()
        }
    }

    private fun launchTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_uiState.value.remainingTimerSeconds > 0 && !_uiState.value.isSessionCompleted) {
                delay(1000L)
                onTimerTick()
            }
        }
    }

    fun onTimerTick() {
        val state = _uiState.value
        if (state.isSessionCompleted) return
        val nextRemaining = (state.remainingTimerSeconds - 1).coerceAtLeast(0)
        if (nextRemaining == 0) {
            completeSession()
        } else {
            _uiState.update { it.copy(remainingTimerSeconds = nextRemaining) }
        }
    }

    private fun activateRecommendedStory(
        item: RecommendedStory,
        remainingQueue: List<RecommendedStory>,
    ) {
        val asGenerated = GeneratedStoryResult(
            provider = item.content.sourceName ?: item.content.sourceType,
            modelName = item.content.generationModel.orEmpty(),
            content = item.content,
            chunks = item.chunks,
        )
        _uiState.update { current ->
            current.copy(
                isGenerating = false,
                story = asGenerated,
                queue = remainingQueue,
                currentReason = item.reason.ifBlank { null },
                feedbackState = null,
                feedbackConfirmation = null,
                currentChunkIndex = 0,
                isStoryFinished = false,
                playedContentIds = (current.playedContentIds + item.content.contentId).distinct().takeLast(50),
                playedTitles = (current.playedTitles + item.content.title).distinct().takeLast(50),
                errorMessage = null,
            )
        }
        speakCurrentChunk()
    }

    private fun loadPersonalizedQueue() {
        narrationEngine.stop()
        _uiState.update {
            it.copy(
                isGenerating = true,
                isPlaying = false,
                isStoryFinished = false,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            val state = _uiState.value
            val queueResult = recommendationRepository.getQueue(
                sessionStage = state.currentStage,
                limit = 5,
                excludeContentIds = state.playedContentIds,
            )
            if (queueResult is AppResult.Success && queueResult.data.isNotEmpty()) {
                val first = queueResult.data.first()
                val rest = queueResult.data.drop(1)
                activateRecommendedStory(first, rest)
            } else {
                // Clean fallback to direct story generation when queue is unavailable or empty.
                loadGeneratedStory(allowCache = state.playedContentIds.isEmpty())
            }
        }
    }

    private fun loadGeneratedStory(allowCache: Boolean, topic: String? = null) {
        narrationEngine.stop()
        _uiState.update {
            it.copy(
                isGenerating = true,
                isPlaying = false,
                isStoryFinished = false,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            val state = _uiState.value
            when (
                val result = contentRepository.generateStory(
                    topic = topic,
                    narrationStyle = state.narrationStyle,
                    sessionStage = state.currentStage,
                    allowCache = allowCache,
                    excludeContentIds = state.playedContentIds,
                    excludeTitles = state.playedTitles,
                )
            ) {
                is AppResult.Success -> {
                    val loaded = result.data
                    _uiState.update { current ->
                        current.copy(
                            isGenerating = false,
                            story = loaded,
                            currentReason = "Generated for tonight's session",
                            feedbackState = null,
                            feedbackConfirmation = null,
                            currentChunkIndex = 0,
                            isStoryFinished = false,
                            playedContentIds = (current.playedContentIds + loaded.content.contentId).distinct().takeLast(50),
                            playedTitles = (current.playedTitles + loaded.content.title).distinct().takeLast(50),
                            errorMessage = null,
                        )
                    }
                    speakCurrentChunk()
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(
                        isGenerating = false,
                        isPlaying = false,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    private fun speakCurrentChunk() {
        val state = _uiState.value
        if (state.isSessionCompleted) return
        val text = state.currentChunkText
        if (text.isBlank()) return

        _uiState.update { it.copy(isPlaying = true, isStoryFinished = false) }
        val utteranceId = "${state.story?.content?.contentId ?: "story"}-${state.currentChunkIndex}-${UUID.randomUUID()}"
        narrationEngine.speak(
            text = text,
            speed = state.narrationSpeed,
            utteranceId = utteranceId,
            onCompleted = { onChunkCompleted() },
        )
    }

    fun onChunkCompleted() {
        val state = _uiState.value
        if (state.isSessionCompleted || !state.isPlaying) return
        val nextIndex = state.currentChunkIndex + 1
        if (nextIndex < state.chunkCount) {
            _uiState.update { it.copy(currentChunkIndex = nextIndex) }
            speakCurrentChunk()
        } else {
            _uiState.update { it.copy(isPlaying = false, isStoryFinished = true) }
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.isGenerating || state.story == null || state.isSessionCompleted) return
        if (state.isPlaying) {
            narrationEngine.stop()
            _uiState.update { it.copy(isPlaying = false) }
        } else {
            if (state.isStoryFinished) {
                _uiState.update { it.copy(currentChunkIndex = 0, isStoryFinished = false) }
            }
            speakCurrentChunk()
        }
    }

    fun nextChunk() {
        val state = _uiState.value
        val nextIndex = (state.currentChunkIndex + 1).coerceAtMost((state.chunkCount - 1).coerceAtLeast(0))
        if (nextIndex != state.currentChunkIndex) {
            _uiState.update { it.copy(currentChunkIndex = nextIndex, isStoryFinished = false) }
            speakCurrentChunk()
        }
    }

    fun previousChunk() {
        val state = _uiState.value
        val prevIndex = (state.currentChunkIndex - 1).coerceAtLeast(0)
        _uiState.update { it.copy(currentChunkIndex = prevIndex, isStoryFinished = false) }
        speakCurrentChunk()
    }

    fun repeatChunk() {
        if (_uiState.value.story != null) {
            speakCurrentChunk()
        }
    }

    fun setSpeed(speed: Float) {
        val rounded = ((speed.coerceIn(0.75f, 1.50f)) * 20).roundToInt() / 20f
        _uiState.update { it.copy(narrationSpeed = rounded) }
        if (_uiState.value.isPlaying) {
            speakCurrentChunk()
        }
    }

    fun addTimerMinutes(extraMinutes: Int) {
        val extraSeconds = extraMinutes * 60
        _uiState.update {
            it.copy(
                totalTimerSeconds = it.totalTimerSeconds + extraSeconds,
                remainingTimerSeconds = it.remainingTimerSeconds + extraSeconds,
                isSessionCompleted = false,
            )
        }
    }

    fun generateNextStory(recordSkip: Boolean = true) {
        val state = _uiState.value
        val currentId = state.story?.content?.contentId
        if (recordSkip && currentId != null && !state.isStoryFinished) {
            viewModelScope.launch {
                recommendationRepository.submitFeedback(currentId, FeedbackType.SKIP)
            }
        }
        val queuedNext = state.queue.firstOrNull()
        if (queuedNext != null) {
            narrationEngine.stop()
            activateRecommendedStory(queuedNext, state.queue.drop(1))
        } else {
            loadPersonalizedQueue()
        }
    }

    fun likeCurrentStory() {
        val currentId = _uiState.value.story?.content?.contentId ?: return
        _uiState.update {
            it.copy(
                feedbackState = FeedbackType.LIKE,
                feedbackConfirmation = "Saved — we'll bring more like this.",
            )
        }
        viewModelScope.launch {
            recommendationRepository.submitFeedback(currentId, FeedbackType.LIKE)
        }
    }

    fun dislikeCurrentStory() {
        val currentId = _uiState.value.story?.content?.contentId ?: return
        _uiState.update {
            it.copy(
                feedbackState = FeedbackType.DISLIKE,
                feedbackConfirmation = "Got it — we'll adjust future nights.",
            )
        }
        viewModelScope.launch {
            recommendationRepository.submitFeedback(currentId, FeedbackType.DISLIKE)
            generateNextStory(recordSkip = false)
        }
    }

    fun toggleTranscript() {
        _uiState.update { it.copy(showTranscript = !it.showTranscript) }
    }

    fun completeSession() {
        timerJob?.cancel()
        narrationEngine.stop()
        _uiState.update {
            it.copy(
                isPlaying = false,
                isSessionCompleted = true,
                remainingTimerSeconds = 0,
            )
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        narrationEngine.shutdown()
        super.onCleared()
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val contentRepository: ContentRepository,
        private val recommendationRepository: RecommendationRepository,
        private val narrationEngine: NarrationEngine,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SessionPlayerViewModel(
                profileRepository = profileRepository,
                contentRepository = contentRepository,
                recommendationRepository = recommendationRepository,
                narrationEngine = narrationEngine,
            ) as T
    }
}
