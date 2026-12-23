package com.sleepflow.fakes

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AuthSession
import com.sleepflow.domain.model.AuthUser
import com.sleepflow.domain.model.ContentChunk
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SavedContentItem
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepSessionSummary
import com.sleepflow.domain.model.UserProfile
import com.sleepflow.domain.model.VoiceCommandResult
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.ProfileRepository
import com.sleepflow.domain.repository.RecommendationRepository
import com.sleepflow.domain.repository.SavedContentRepository
import com.sleepflow.domain.repository.SessionRepository
import com.sleepflow.domain.repository.VoiceRepository
import com.sleepflow.features.playback.NarrationEngine
import com.sleepflow.features.playback.NarrationState
import com.sleepflow.features.voice.VoiceInputEngine
import com.sleepflow.features.voice.VoiceInputState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeAuthRepository(
    var nextResult: AppResult<AuthSession> = AppResult.Success(
        AuthSession(
            accessToken = "access-1",
            refreshToken = "refresh-1",
            user = AuthUser(
                userId = "user-1",
                email = "aarav@sleepflow.app",
                displayName = "Aarav",
                onboardingCompleted = false,
            ),
        ),
    ),
    var storedSession: Boolean = false,
) : AuthRepository {
    private val emailFlow = MutableStateFlow<String?>(null)
    override val cachedEmail: Flow<String?> = emailFlow
    var registerCalled = false
    var loginCalled = false
    var logoutCalled = false

    override suspend fun hasStoredSession(): Boolean = storedSession

    override suspend fun register(
        email: String,
        password: String,
        displayName: String?,
    ): AppResult<AuthSession> {
        registerCalled = true
        return nextResult
    }

    override suspend fun login(email: String, password: String): AppResult<AuthSession> {
        loginCalled = true
        return nextResult
    }

    override suspend fun refreshSession(): AppResult<AuthSession> = nextResult

    override suspend fun logout() {
        logoutCalled = true
        storedSession = false
    }
}

class FakeProfileRepository(
    var profile: UserProfile = UserProfile(
        userId = "user-1",
        email = "aarav@sleepflow.app",
        displayName = "Aarav",
        onboardingCompleted = true,
        defaultSessionMinutes = 45,
        interests = listOf("history", "mystery"),
    ),
    var nextError: String? = null,
) : ProfileRepository {
    var lastSavedInterests: List<String>? = null
    var deleted = false

    override suspend fun getProfile(): AppResult<UserProfile> =
        nextError?.let { AppResult.Error(it) } ?: AppResult.Success(profile)

    override suspend fun updateProfile(update: ProfileUpdate): AppResult<UserProfile> {
        nextError?.let { return AppResult.Error(it) }
        profile = profile.copy(
            displayName = update.displayName ?: profile.displayName,
            onboardingCompleted = update.onboardingCompleted ?: profile.onboardingCompleted,
            languageCode = update.languageCode ?: profile.languageCode,
            defaultSessionMinutes = update.defaultSessionMinutes ?: profile.defaultSessionMinutes,
            narrationStyle = update.narrationStyle ?: profile.narrationStyle,
            narrationSpeed = update.narrationSpeed ?: profile.narrationSpeed,
            preferredContentMode = update.preferredContentMode ?: profile.preferredContentMode,
        )
        return AppResult.Success(profile)
    }

    override suspend fun saveInterests(interests: List<String>): AppResult<List<String>> {
        nextError?.let { return AppResult.Error(it) }
        val normalized = interests.map { it.trim().lowercase() }.distinct().sorted()
        lastSavedInterests = normalized
        profile = profile.copy(interests = normalized)
        return AppResult.Success(normalized)
    }

    override suspend fun deleteAccount(): AppResult<Unit> {
        nextError?.let { return AppResult.Error(it) }
        deleted = true
        return AppResult.Success(Unit)
    }
}

class FakeContentRepository(
    var nextStory: GeneratedStoryResult = GeneratedStoryResult(
        jobId = "job-1",
        cacheHit = false,
        provider = "local_template",
        modelName = "sleepflow-calm-template-v1",
        content = ContentItem(
            contentId = "content-1",
            title = "Quiet Harbor Lanterns",
            description = "An evening reflection by still water.",
            category = "history",
        ),
        chunks = listOf(
            ContentChunk(0, "Part one opens quietly by the harbor."),
            ContentChunk(1, "Part two drifts gently across calm water."),
            ContentChunk(2, "Part three settles softly into rest."),
        ),
    ),
    var nextError: String? = null,
) : ContentRepository {
    var generateCalls = 0
    var lastExcludeContentIds: List<String> = emptyList()
    var lastExcludeTitles: List<String> = emptyList()

    override suspend fun generateStory(
        topic: String?,
        categoryKey: String?,
        narrationStyle: NarrationStyle?,
        sessionStage: SessionStage,
        allowCache: Boolean,
        excludeContentIds: List<String>,
        excludeTitles: List<String>,
    ): AppResult<GeneratedStoryResult> {
        generateCalls += 1
        lastExcludeContentIds = excludeContentIds
        lastExcludeTitles = excludeTitles
        nextError?.let { return AppResult.Error(it) }
        return AppResult.Success(nextStory)
    }

    override suspend fun listContent(limit: Int): AppResult<List<ContentItem>> =
        nextError?.let { AppResult.Error(it) } ?: AppResult.Success(listOf(nextStory.content))
}

class FakeNarrationEngine : NarrationEngine {
    private val _state = MutableStateFlow(NarrationState(isReady = true, isSpeaking = false))
    override val state: StateFlow<NarrationState> = _state

    var spokenTexts = mutableListOf<String>()
    var lastLanguageCode: String? = null
    var lastStyle: NarrationStyle? = null
    var lastStage: SessionStage? = null
    var lastMediaTitle: String? = null
    var lastFadeVolume: Float = 1.0f
    var stopCount = 0
    var shutdownCalled = false
    private var lastOnCompleted: (() -> Unit)? = null

    override fun speak(
        text: String,
        speed: Float,
        utteranceId: String,
        languageCode: String,
        style: NarrationStyle,
        stage: SessionStage,
        mediaTitle: String?,
        onCompleted: () -> Unit,
    ) {
        spokenTexts.add(text)
        lastLanguageCode = languageCode
        lastStyle = style
        lastStage = stage
        lastMediaTitle = mediaTitle
        lastOnCompleted = onCompleted
        _state.value = NarrationState(
            isReady = true,
            isSpeaking = true,
            activeLanguageCode = languageCode,
        )
    }

    override fun setFadeVolume(multiplier: Float) {
        lastFadeVolume = multiplier
    }

    fun triggerComplete() {
        val cb = lastOnCompleted
        lastOnCompleted = null
        _state.value = NarrationState(isReady = true, isSpeaking = false)
        cb?.invoke()
    }

    override fun stop() {
        stopCount += 1
        _state.value = NarrationState(isReady = true, isSpeaking = false)
    }

    override fun shutdown() {
        shutdownCalled = true
        stop()
    }
}

class FakeRecommendationRepository(
    var queue: List<RecommendedStory> = listOf(
        RecommendedStory(
            content = ContentItem(
                contentId = "rec-1",
                title = "Voyager Quiet Journey",
                description = "Calm outer-space reflection.",
                category = "space_and_astronomy",
                sourceType = "external_curated",
                sourceName = "NASA Science Public Domain",
                attribution = "Public-domain reference via NASA Science.",
            ),
            chunks = listOf(
                ContentChunk(0, "Part one drifts beyond Neptune."),
                ContentChunk(1, "Part two crosses silent dark space."),
                ContentChunk(2, "Part three settles peacefully into night."),
            ),
            score = 0.85f,
            reason = "Matches your Space And Astronomy interest",
        ),
        RecommendedStory(
            content = ContentItem(
                contentId = "rec-2",
                title = "Lanterns by Still Water",
                description = "Peaceful pond at dusk.",
                category = "nature_and_wildlife",
                sourceType = "external_curated",
                sourceName = "Project Gutenberg",
                attribution = "Adapted from public domain via Project Gutenberg.",
            ),
            chunks = listOf(ContentChunk(0, "Still water reflects faint stars.")),
            score = 0.72f,
            reason = "Curated public-domain pick (Project Gutenberg)",
        ),
    ),
    var nextError: String? = null,
) : RecommendationRepository {
    var getQueueCalls = 0
    val submittedFeedback = mutableListOf<Pair<String, FeedbackType>>()

    override suspend fun getQueue(
        sessionStage: SessionStage,
        contentMode: ContentMode?,
        limit: Int,
        excludeContentIds: List<String>,
    ): AppResult<List<RecommendedStory>> {
        getQueueCalls += 1
        nextError?.let { return AppResult.Error(it) }
        return AppResult.Success(queue.filterNot { it.content.contentId in excludeContentIds })
    }

    override suspend fun getNext(
        sessionStage: SessionStage,
        contentMode: ContentMode?,
        excludeContentIds: List<String>,
    ): AppResult<RecommendedStory> {
        nextError?.let { return AppResult.Error(it) }
        val next = queue.firstOrNull { it.content.contentId !in excludeContentIds }
            ?: return AppResult.Error("No items left")
        return AppResult.Success(next)
    }

    override suspend fun submitFeedback(
        contentId: String,
        feedbackType: FeedbackType,
        rating: Int?,
    ): AppResult<Unit> {
        submittedFeedback.add(contentId to feedbackType)
        return AppResult.Success(Unit)
    }
}

class FakeVoiceRepository(
    var responder: (String) -> AppResult<VoiceCommandResult> = { transcript ->
        AppResult.Success(
            VoiceCommandResult(
                commandId = "cmd-1",
                transcript = transcript,
                intent = com.sleepflow.domain.model.VoiceIntent.UNKNOWN,
                assistantMessage = "Heard: $transcript",
            ),
        )
    },
) : VoiceRepository {
    val submittedTranscripts = mutableListOf<String>()
    val submittedAlternatives = mutableListOf<List<String>>()

    override suspend fun submitCommand(
        sessionId: String,
        transcript: String,
        languageCode: String?,
        alternatives: List<String>,
    ): AppResult<VoiceCommandResult> {
        submittedTranscripts.add(transcript)
        submittedAlternatives.add(alternatives)
        return responder(transcript)
    }
}

class FakeVoiceInputEngine : VoiceInputEngine {
    private val _state = MutableStateFlow(VoiceInputState(isAvailable = true))
    override val state: StateFlow<VoiceInputState> = _state

    var startListeningCalls = 0
    var stopListeningCalls = 0
    var destroyCalled = false
    private var lastCallback: ((String, List<String>) -> Unit)? = null

    override fun startListening(
        languageCode: String,
        onTranscript: (primary: String, alternatives: List<String>) -> Unit,
    ) {
        startListeningCalls += 1
        lastCallback = onTranscript
        _state.value = VoiceInputState(isAvailable = true, isListening = true)
    }

    fun emitTranscript(text: String, alternatives: List<String> = emptyList()) {
        val cb = lastCallback
        lastCallback = null
        _state.value = VoiceInputState(isAvailable = true, isListening = false, partialTranscript = text)
        cb?.invoke(text, alternatives)
    }

    override fun stopListening() {
        stopListeningCalls += 1
        _state.value = _state.value.copy(isListening = false)
    }

    override fun destroy() {
        destroyCalled = true
        stopListening()
    }
}

class FakeSessionRepository(
    var sessions: List<SleepSessionSummary> = listOf(
        SleepSessionSummary(
            sessionId = "sess-1",
            status = "completed",
            currentStage = SessionStage.FINAL,
            startedAt = "2026-12-22T22:30:00Z",
            endedAt = "2026-12-22T23:15:00Z",
            configuredDurationMinutes = 45,
            contentMode = "hybrid",
            itemsPlayedCount = 2,
        ),
    ),
    var nextError: String? = null,
) : SessionRepository {
    var createdCount = 0
    var completedStatus: String? = null
    val recordedEvents = mutableListOf<String>()

    override suspend fun createSession(
        configuredDurationMinutes: Int,
        contentMode: ContentMode?,
        idempotencyKey: String?,
    ): AppResult<SleepSessionSummary> {
        nextError?.let { return AppResult.Error(it) }
        createdCount += 1
        return AppResult.Success(
            SleepSessionSummary(
                sessionId = "sess-active-1",
                status = "active",
                startedAt = "2026-12-23T22:00:00Z",
                configuredDurationMinutes = configuredDurationMinutes,
                contentMode = contentMode?.key ?: "hybrid",
            ),
        )
    }

    override suspend fun listSessions(limit: Int): AppResult<List<SleepSessionSummary>> =
        nextError?.let { AppResult.Error(it) } ?: AppResult.Success(sessions)

    override suspend fun updateSession(
        sessionId: String,
        configuredDurationMinutes: Int?,
        currentStage: SessionStage?,
    ): AppResult<SleepSessionSummary> =
        AppResult.Success(sessions.first())

    override suspend fun completeSession(
        sessionId: String,
        completionStatus: String,
        reason: String?,
    ): AppResult<SleepSessionSummary> {
        completedStatus = completionStatus
        return AppResult.Success(sessions.first().copy(status = completionStatus))
    }

    override suspend fun recordEvent(
        sessionId: String,
        eventType: String,
        contentId: String?,
    ): AppResult<Unit> {
        recordedEvents.add(eventType)
        return AppResult.Success(Unit)
    }
}

class FakeSavedContentRepository(
    var items: MutableList<SavedContentItem> = mutableListOf(
        SavedContentItem(
            savedId = "saved-1",
            provider = "youtube",
            externalUrl = "https://www.youtube.com/watch?v=space1",
            title = "Calm Deep Space Documentary",
            contentType = "video",
            category = "space_and_astronomy",
            topics = listOf("space", "stars"),
            bedtimeSuitability = "high",
            playbackCapability = "external_handoff",
            influenceRecommendations = false,
        ),
    ),
    var nextError: String? = null,
) : SavedContentRepository {
    val savedStoryIds = mutableListOf<String>()

    override suspend fun ingestShared(
        sharedText: String?,
        url: String?,
        title: String?,
        influenceRecommendations: Boolean,
    ): AppResult<SavedContentItem> {
        nextError?.let { return AppResult.Error(it) }
        val item = items.first()
        return AppResult.Success(item)
    }

    override suspend fun saveSleepFlowStory(
        contentId: String,
        influenceRecommendations: Boolean,
    ): AppResult<SavedContentItem> {
        nextError?.let { return AppResult.Error(it) }
        savedStoryIds.add(contentId)
        val item = SavedContentItem(
            savedId = "saved-story-$contentId",
            provider = "sleepflow",
            providerContentId = contentId,
            title = "Saved Story",
            playbackCapability = "native_audio",
            influenceRecommendations = influenceRecommendations,
        )
        items.add(item)
        return AppResult.Success(item)
    }

    override suspend fun listSaved(limit: Int): AppResult<List<SavedContentItem>> =
        nextError?.let { AppResult.Error(it) } ?: AppResult.Success(items.toList())

    override suspend fun updateSaved(
        savedId: String,
        title: String?,
        category: String?,
        topics: List<String>?,
        influenceRecommendations: Boolean?,
        userConfirmedTopics: Boolean?,
    ): AppResult<SavedContentItem> {
        nextError?.let { return AppResult.Error(it) }
        val idx = items.indexOfFirst { it.savedId == savedId }
        if (idx < 0) return AppResult.Error("Not found")
        val updated = items[idx].copy(
            title = title ?: items[idx].title,
            category = category ?: items[idx].category,
            topics = topics ?: items[idx].topics,
            influenceRecommendations = influenceRecommendations ?: items[idx].influenceRecommendations,
            userConfirmedTopics = userConfirmedTopics ?: items[idx].userConfirmedTopics,
        )
        items[idx] = updated
        return AppResult.Success(updated)
    }

    override suspend fun deleteSaved(savedId: String): AppResult<Unit> {
        nextError?.let { return AppResult.Error(it) }
        items.removeAll { it.savedId == savedId }
        return AppResult.Success(Unit)
    }
}
