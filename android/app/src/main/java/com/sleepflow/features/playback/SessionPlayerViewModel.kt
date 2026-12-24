package com.sleepflow.features.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.VoiceCommandResult
import com.sleepflow.domain.model.VoiceIntent
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.ProfileRepository
import com.sleepflow.domain.repository.RecommendationRepository
import com.sleepflow.domain.repository.SavedContentRepository
import com.sleepflow.domain.repository.SessionRepository
import com.sleepflow.domain.repository.VoiceRepository
import com.sleepflow.features.voice.VoiceInputEngine
import com.sleepflow.features.voice.VoiceInputState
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
    private val voiceRepository: VoiceRepository,
    private val sessionRepository: SessionRepository,
    private val savedContentRepository: SavedContentRepository,
    private val narrationEngine: NarrationEngine,
    private val voiceInputEngine: VoiceInputEngine,
    private val startTimerLoop: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionPlayerUiState())
    val uiState: StateFlow<SessionPlayerUiState> = _uiState.asStateFlow()

    val narrationState: StateFlow<NarrationState> = narrationEngine.state
    val voiceInputState: StateFlow<VoiceInputState> = voiceInputEngine.state

    private var timerJob: Job? = null
    private var fadeEventLogged = false
    private var lastSyncedStage: SessionStage? = null
    private var remoteSessionCreated = false

    init {
        startNightSession()
    }

    private fun startNightSession() {
        viewModelScope.launch {
            var languageCode = "en"
            var style = NarrationStyle.CALM
            var speed = 1.0f
            var minutes = 60
            var contentMode = com.sleepflow.domain.model.ContentMode.HYBRID

            when (val profileRes = profileRepository.getProfile()) {
                is AppResult.Success -> {
                    languageCode = AppLanguage.fromCode(profileRes.data.languageCode).code
                    style = profileRes.data.narrationStyle
                    speed = profileRes.data.narrationSpeed
                    minutes = profileRes.data.defaultSessionMinutes
                    contentMode = profileRes.data.preferredContentMode
                }

                is AppResult.Error -> Unit
            }

            val totalSeconds = minutes * 60
            val initialSessionId = _uiState.value.sessionId
            _uiState.update {
                it.copy(
                    languageCode = languageCode,
                    narrationStyle = style,
                    narrationSpeed = speed,
                    configuredDurationMinutes = minutes,
                    totalTimerSeconds = totalSeconds,
                    remainingTimerSeconds = totalSeconds,
                )
            }

            when (
                val sessionRes = sessionRepository.createSession(
                    configuredDurationMinutes = minutes,
                    contentMode = contentMode,
                    idempotencyKey = initialSessionId,
                )
            ) {
                is AppResult.Success -> {
                    remoteSessionCreated = true
                    _uiState.update { it.copy(sessionId = sessionRes.data.sessionId) }
                }

                is AppResult.Error -> Unit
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
            narrationEngine.setFadeVolume(0f)
            completeSession(stoppedByUser = false)
            return
        }
        val fadeMultiplier = SleepFadeCalculator.computeFadeMultiplier(
            remainingSeconds = nextRemaining,
            totalSeconds = state.totalTimerSeconds,
        )
        narrationEngine.setFadeVolume(fadeMultiplier)
        val isFading = fadeMultiplier < 1.0f
        if (isFading && !fadeEventLogged) {
            fadeEventLogged = true
            logSessionEvent("fade_started", state.story?.content?.contentId)
        }
        val nextStage = SessionStage.forProgress(
            ((state.totalTimerSeconds - nextRemaining).coerceAtLeast(0).toFloat() /
                state.totalTimerSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        )
        if (lastSyncedStage != null && nextStage != lastSyncedStage && remoteSessionCreated) {
            lastSyncedStage = nextStage
            val sid = state.sessionId
            viewModelScope.launch {
                sessionRepository.updateSession(sessionId = sid, currentStage = nextStage)
            }
        } else if (lastSyncedStage == null) {
            lastSyncedStage = nextStage
        }
        _uiState.update {
            it.copy(
                remainingTimerSeconds = nextRemaining,
                isFadingOut = isFading,
            )
        }
    }

    private fun logSessionEvent(eventType: String, contentId: String? = null) {
        if (!remoteSessionCreated) return
        val sid = _uiState.value.sessionId
        viewModelScope.launch {
            sessionRepository.recordEvent(sessionId = sid, eventType = eventType, contentId = contentId)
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
                isCurrentStorySaved = false,
                storyVideo = null,
                videoErrorMessage = null,
                currentChunkIndex = 0,
                isStoryFinished = false,
                playedContentIds = (current.playedContentIds + item.content.contentId).distinct().takeLast(50),
                playedTitles = (current.playedTitles + item.content.title).distinct().takeLast(50),
                storiesPlayedCount = current.storiesPlayedCount + 1,
                errorMessage = null,
            )
        }
        logSessionEvent("item_started", item.content.contentId)
        if (_uiState.value.isVideoVisible) {
            loadVideoForCurrentStory()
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

    private fun loadGeneratedStory(
        allowCache: Boolean,
        topic: String? = null,
        categoryKey: String? = null,
    ) {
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
                    categoryKey = categoryKey,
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
                            storyVideo = null,
                            videoErrorMessage = null,
                            currentChunkIndex = 0,
                            isStoryFinished = false,
                            playedContentIds = (current.playedContentIds + loaded.content.contentId).distinct().takeLast(50),
                            playedTitles = (current.playedTitles + loaded.content.title).distinct().takeLast(50),
                            errorMessage = null,
                        )
                    }
                    if (_uiState.value.isVideoVisible) {
                        loadVideoForCurrentStory()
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
        val activeLanguage = state.story?.content?.languageCode?.takeIf { it.isNotBlank() }
            ?: state.languageCode
        narrationEngine.speak(
            text = text,
            speed = state.narrationSpeed,
            utteranceId = utteranceId,
            languageCode = activeLanguage,
            style = state.narrationStyle,
            stage = state.currentStage,
            mediaTitle = state.story?.content?.title,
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
        } else if (state.currentStage == SessionStage.FINAL && state.remainingTimerSeconds < 90) {
            _uiState.update { it.copy(isPlaying = false, isStoryFinished = true) }
        } else {
            // Seamlessly continue to the next story without logging a skip so playback stays unbroken all night.
            logSessionEvent("item_completed", state.story?.content?.contentId)
            _uiState.update { it.copy(isStoryFinished = true) }
            generateNextStory(recordSkip = false)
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

    fun setNarrationStyle(style: NarrationStyle) {
        if (_uiState.value.narrationStyle == style) return
        _uiState.update { it.copy(narrationStyle = style) }
        if (_uiState.value.isPlaying) {
            speakCurrentChunk()
        }
        viewModelScope.launch {
            profileRepository.updateProfile(ProfileUpdate(narrationStyle = style))
        }
    }

    fun switchLanguage(languageCode: String) {
        val normalized = AppLanguage.fromCode(languageCode).code
        if (_uiState.value.languageCode == normalized) return
        narrationEngine.stop()
        _uiState.update {
            it.copy(
                languageCode = normalized,
                queue = emptyList(),
                playedContentIds = emptyList(),
                playedTitles = emptyList(),
                feedbackState = null,
                feedbackConfirmation = null,
                isCurrentStorySaved = false,
                isGenerating = true,
                isPlaying = false,
                isStoryFinished = false,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            profileRepository.updateProfile(ProfileUpdate(languageCode = normalized))
            loadPersonalizedQueue()
        }
    }

    fun addTimerMinutes(extraMinutes: Int) {
        val extraSeconds = extraMinutes * 60
        fadeEventLogged = false
        narrationEngine.setFadeVolume(1.0f)
        _uiState.update {
            it.copy(
                totalTimerSeconds = it.totalTimerSeconds + extraSeconds,
                remainingTimerSeconds = it.remainingTimerSeconds + extraSeconds,
                configuredDurationMinutes = it.configuredDurationMinutes + extraMinutes,
                isFadingOut = false,
                isSessionCompleted = false,
            )
        }
        logSessionEvent("timer_extended", null)
    }

    fun generateNextStory(recordSkip: Boolean = true) {
        val state = _uiState.value
        val currentId = state.story?.content?.contentId
        if (recordSkip && currentId != null && !state.isStoryFinished) {
            logSessionEvent("item_skipped", currentId)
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

    fun saveCurrentStory() {
        val currentId = _uiState.value.story?.content?.contentId ?: return
        _uiState.update {
            it.copy(
                isCurrentStorySaved = true,
                feedbackConfirmation = "Added to your Saved library.",
            )
        }
        viewModelScope.launch {
            savedContentRepository.saveSleepFlowStory(
                contentId = currentId,
                influenceRecommendations = false,
            )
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

    fun openVoiceSheet() {
        _uiState.update {
            it.copy(isVoiceSheetOpen = true, voiceErrorMessage = null)
        }
    }

    fun closeVoiceSheet() {
        voiceInputEngine.stopListening()
        _uiState.update {
            it.copy(isVoiceSheetOpen = false, voiceErrorMessage = null)
        }
    }

    fun startVoiceListening() {
        val wasPlaying = _uiState.value.isPlaying
        // Pause narration and give speaker audio a brief moment to settle before opening the mic.
        if (wasPlaying) {
            narrationEngine.stop()
            _uiState.update { it.copy(isPlaying = false) }
        }
        _uiState.update { it.copy(isVoiceSheetOpen = true, voiceErrorMessage = null) }
        viewModelScope.launch {
            if (wasPlaying) {
                delay(250L)
            }
            voiceInputEngine.startListening(_uiState.value.languageCode) { primary, alternatives ->
                submitVoiceTranscript(primary, alternatives)
            }
        }
    }

    fun stopVoiceListening() {
        voiceInputEngine.stopListening()
    }

    fun onTypedVoiceCommandChanged(value: String) {
        _uiState.update { it.copy(typedVoiceCommand = value, voiceErrorMessage = null) }
    }

    fun submitTypedVoiceCommand() {
        val text = _uiState.value.typedVoiceCommand.trim()
        if (text.isEmpty()) return
        _uiState.update { it.copy(typedVoiceCommand = "") }
        submitVoiceTranscript(text)
    }

    fun submitVoiceTranscript(transcript: String, alternatives: List<String> = emptyList()) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return
        _uiState.update {
            it.copy(
                isProcessingVoiceCommand = true,
                lastVoiceTranscript = cleaned,
                voiceErrorMessage = null,
            )
        }
        viewModelScope.launch {
            val state = _uiState.value
            when (
                val result = voiceRepository.submitCommand(
                    sessionId = state.sessionId,
                    transcript = cleaned,
                    languageCode = state.languageCode,
                    alternatives = alternatives,
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isProcessingVoiceCommand = false,
                            lastVoiceResponseMessage = result.data.assistantMessage,
                            voiceErrorMessage = null,
                        )
                    }
                    executeVoiceIntent(result.data)
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(
                        isProcessingVoiceCommand = false,
                        voiceErrorMessage = result.message,
                    )
                }
            }
        }
    }

    private fun executeVoiceIntent(command: VoiceCommandResult) {
        when (command.intent) {
            VoiceIntent.START_NIGHT -> {
                val targetLang = command.languageCode
                if (!targetLang.isNullOrBlank() && AppLanguage.fromCode(targetLang).code != _uiState.value.languageCode) {
                    val normalized = AppLanguage.fromCode(targetLang).code
                    _uiState.update { it.copy(languageCode = normalized) }
                    viewModelScope.launch {
                        profileRepository.updateProfile(ProfileUpdate(languageCode = normalized))
                    }
                }
                if (command.topic != null || command.category != null) {
                    loadGeneratedStory(
                        allowCache = false,
                        topic = command.topic,
                        categoryKey = command.category,
                    )
                } else if (!_uiState.value.isPlaying && _uiState.value.story != null) {
                    togglePlayPause()
                }
            }

            VoiceIntent.PAUSE -> {
                if (_uiState.value.isPlaying) {
                    togglePlayPause()
                }
            }

            VoiceIntent.STOP -> completeSession()
            VoiceIntent.NEXT_STORY -> generateNextStory(recordSkip = true)
            VoiceIntent.PREVIOUS_CHUNK -> previousChunk()
            VoiceIntent.REPEAT -> repeatChunk()
            VoiceIntent.SHORTER -> {
                val requestedMinutes = command.durationMinutes
                if (requestedMinutes != null) {
                    val safeSeconds = requestedMinutes.coerceIn(5, 240) * 60
                    _uiState.update {
                        it.copy(
                            totalTimerSeconds = safeSeconds,
                            remainingTimerSeconds = safeSeconds,
                            isSessionCompleted = false,
                        )
                    }
                } else {
                    val reduced = (_uiState.value.remainingTimerSeconds - 15 * 60).coerceAtLeast(5 * 60)
                    _uiState.update { it.copy(remainingTimerSeconds = reduced) }
                }
            }

            VoiceIntent.LONGER -> addTimerMinutes(command.addMinutes ?: 15)
            VoiceIntent.CALMER -> {
                setNarrationStyle(NarrationStyle.WHISPERED)
                setSpeed((_uiState.value.narrationSpeed - 0.10f).coerceAtLeast(0.75f))
            }

            VoiceIntent.SLOWER -> setSpeed(_uiState.value.narrationSpeed - 0.10f)
            VoiceIntent.FASTER -> setSpeed(_uiState.value.narrationSpeed + 0.10f)
            VoiceIntent.CHANGE_LANGUAGE -> {
                val targetLang = command.languageCode
                if (!targetLang.isNullOrBlank()) {
                    switchLanguage(targetLang)
                }
            }

            VoiceIntent.CHANGE_TOPIC -> {
                val targetLang = command.languageCode
                if (!targetLang.isNullOrBlank() && AppLanguage.fromCode(targetLang).code != _uiState.value.languageCode) {
                    val normalized = AppLanguage.fromCode(targetLang).code
                    _uiState.update { it.copy(languageCode = normalized) }
                    viewModelScope.launch {
                        profileRepository.updateProfile(ProfileUpdate(languageCode = normalized))
                    }
                }
                loadGeneratedStory(
                    allowCache = false,
                    topic = command.topic,
                    categoryKey = command.category,
                )
            }

            VoiceIntent.UNKNOWN -> Unit
        }
    }

    fun toggleStoryVideo() {
        val state = _uiState.value
        if (state.isVideoVisible) {
            _uiState.update { it.copy(isVideoVisible = false, isVideoFullscreen = false) }
            return
        }
        _uiState.update { it.copy(isVideoVisible = true, videoErrorMessage = null) }
        val activeId = state.story?.content?.contentId
        if (activeId != null && state.storyVideo?.contentId != activeId) {
            loadVideoForCurrentStory()
        }
    }

    fun toggleVideoFullscreen() {
        _uiState.update {
            if (it.storyVideo != null) it.copy(isVideoFullscreen = !it.isVideoFullscreen) else it
        }
    }

    fun closeStoryVideo() {
        _uiState.update { it.copy(isVideoVisible = false, isVideoFullscreen = false) }
    }

    private fun loadVideoForCurrentStory() {
        val contentId = _uiState.value.story?.content?.contentId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingVideo = true, videoErrorMessage = null) }
            when (val res = contentRepository.generateStoryVideo(contentId = contentId)) {
                is AppResult.Success -> _uiState.update { current ->
                    if (current.story?.content?.contentId == contentId) {
                        current.copy(isGeneratingVideo = false, storyVideo = res.data)
                    } else {
                        current.copy(isGeneratingVideo = false)
                    }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isGeneratingVideo = false, videoErrorMessage = res.message)
                }
            }
        }
    }

    fun completeSession(stoppedByUser: Boolean = false) {
        timerJob?.cancel()
        voiceInputEngine.stopListening()
        narrationEngine.stop()
        val state = _uiState.value
        if (remoteSessionCreated) {
            val status = if (stoppedByUser) "stopped" else "completed"
            val sid = state.sessionId
            viewModelScope.launch {
                sessionRepository.completeSession(
                    sessionId = sid,
                    completionStatus = status,
                    reason = if (stoppedByUser) "user_stopped" else "timer_elapsed",
                )
            }
        }
        _uiState.update {
            it.copy(
                isPlaying = false,
                isFadingOut = false,
                isSessionCompleted = true,
                isVoiceSheetOpen = false,
                isVideoFullscreen = false,
                remainingTimerSeconds = 0,
            )
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        voiceInputEngine.destroy()
        narrationEngine.shutdown()
        super.onCleared()
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val contentRepository: ContentRepository,
        private val recommendationRepository: RecommendationRepository,
        private val voiceRepository: VoiceRepository,
        private val sessionRepository: SessionRepository,
        private val savedContentRepository: SavedContentRepository,
        private val narrationEngine: NarrationEngine,
        private val voiceInputEngine: VoiceInputEngine,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SessionPlayerViewModel(
                profileRepository = profileRepository,
                contentRepository = contentRepository,
                recommendationRepository = recommendationRepository,
                voiceRepository = voiceRepository,
                sessionRepository = sessionRepository,
                savedContentRepository = savedContentRepository,
                narrationEngine = narrationEngine,
                voiceInputEngine = voiceInputEngine,
            ) as T
    }
}
