package com.sleepflow.fakes

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AuthSession
import com.sleepflow.domain.model.AuthUser
import com.sleepflow.domain.model.AutomationCandidate
import com.sleepflow.domain.model.AutomationExecutionResult
import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.domain.model.AutomationPreferences
import com.sleepflow.domain.model.AutomationStatus
import com.sleepflow.domain.model.ContentChunk
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.IncomingSharePayload
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.model.ProviderAuthorizeResult
import com.sleepflow.domain.model.ProviderDiscoveredItem
import com.sleepflow.domain.model.ProviderIntegration
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SavedContentItem
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepSessionSummary
import com.sleepflow.domain.model.StoryVideo
import com.sleepflow.domain.model.StoryVideoScene
import com.sleepflow.domain.model.UserInterestIntelligence
import com.sleepflow.domain.model.UserProfile
import com.sleepflow.domain.model.VoiceCommandResult
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.AutomationRepository
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.IntegrationRepository
import com.sleepflow.domain.repository.IntelligenceRepository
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

    var generateVideoCalls = 0
    override suspend fun generateStoryVideo(
        contentId: String,
        renderMode: String,
        aspectRatio: String,
    ): AppResult<StoryVideo> {
        generateVideoCalls += 1
        nextError?.let { return AppResult.Error(it) }
        return AppResult.Success(
            StoryVideo(
                videoId = "vid-$contentId",
                contentId = contentId,
                title = "Story Video for $contentId",
                provider = "ambient_cinema",
                renderMode = "ambient_cinema",
                status = "ready",
                aspectRatio = aspectRatio,
                totalDurationSeconds = 180,
                scenes = listOf(
                    StoryVideoScene(
                        chunkIndex = 0,
                        sceneTitle = "Quiet Starfield",
                        caption = "Soft starlight drifts past.",
                        visualPrompt = "Calm night sky",
                        atmosphere = "starfield",
                        palette = listOf("#070A16", "#141B38", "#C4BCFF"),
                        imageUrl = "/api/v1/content/$contentId/video/scenes/0/image",
                    ),
                ),
                disclosure = "Rendered as interactive Ambient Story Cinema.",
            ),
        )
    }

    override suspend fun getStoryVideo(contentId: String): AppResult<StoryVideo> =
        generateStoryVideo(contentId = contentId)

    var fetchImageCalls = 0
    override suspend fun fetchStoryVideoSceneImage(
        contentId: String,
        chunkIndex: Int,
    ): AppResult<ByteArray> {
        fetchImageCalls += 1
        nextError?.let { return AppResult.Error(it) }
        return AppResult.Success(byteArrayOf(1, 2, 3, 4))
    }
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

    override suspend fun getInsights(): AppResult<com.sleepflow.domain.model.EveningRhythmInsights> =
        nextError?.let { AppResult.Error(it) } ?: AppResult.Success(
            com.sleepflow.domain.model.EveningRhythmInsights(
                totalSessions = sessions.size,
                completedSessions = sessions.count { it.status == "completed" },
                totalCalmMinutes = sessions.sumOf { it.configuredDurationMinutes },
                averageDurationMinutes = if (sessions.isNotEmpty()) {
                    sessions.sumOf { it.configuredDurationMinutes } / sessions.size
                } else 0,
                calmTip = "Keep a gentle fade timer.",
            ),
        )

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

class FakeIntelligenceRepository(
    var longTerm: MutableList<InterestProfileItem> = mutableListOf(
        InterestProfileItem(
            topic = "space_and_astronomy",
            category = "space_and_astronomy",
            score = 0.85f,
            confidence = 0.9f,
            source = "onboarding",
            horizon = "long_term",
            isAvoided = false,
            signalCount = 2,
        ),
    ),
    var avoided: MutableList<InterestProfileItem> = mutableListOf(),
) : IntelligenceRepository {
    var resetCalled = false

    override suspend fun getInterestProfile(): AppResult<UserInterestIntelligence> =
        AppResult.Success(
            UserInterestIntelligence(
                longTerm = longTerm.toList(),
                avoided = avoided.toList(),
                totalTopics = longTerm.size + avoided.size,
            ),
        )

    override suspend fun updateTopic(
        topic: String,
        score: Float?,
        isAvoided: Boolean?,
    ): AppResult<InterestProfileItem> {
        val current = (longTerm + avoided).first { it.topic == topic }
        val updated = current.copy(
            score = score ?: current.score,
            isAvoided = isAvoided ?: current.isAvoided,
            source = "manual_edit",
            confidence = 1.0f,
        )
        longTerm.removeAll { it.topic == topic }
        avoided.removeAll { it.topic == topic }
        if (updated.isAvoided) avoided.add(updated) else longTerm.add(updated)
        return AppResult.Success(updated)
    }

    override suspend fun resetProfile(): AppResult<Unit> {
        resetCalled = true
        longTerm.clear()
        avoided.clear()
        return AppResult.Success(Unit)
    }
}

class FakeIntegrationRepository(
    var providers: MutableList<ProviderIntegration> = mutableListOf(
        ProviderIntegration(
            provider = "sleepflow",
            displayName = "SleepFlow Native",
            category = "native",
            description = "Built-in bedtime stories",
            authType = "none",
            playbackMode = "native_audio",
            isConfigured = true,
            supportsConnect = false,
            connectionStatus = "connected",
        ),
        ProviderIntegration(
            provider = "rss_podcast",
            displayName = "RSS & Podcasts",
            category = "podcast",
            description = "Public podcast feeds",
            authType = "rss_url",
            playbackMode = "audio_stream_or_handoff",
            isConfigured = true,
            supportsConnect = true,
            connectionStatus = "not_connected",
        ),
        ProviderIntegration(
            provider = "youtube",
            displayName = "YouTube",
            category = "video",
            description = "Read-only metadata & handoff",
            authType = "oauth2",
            playbackMode = "external_handoff",
            isConfigured = true,
            supportsConnect = true,
            connectionStatus = "not_connected",
        ),
    ),
    var episodes: List<ProviderDiscoveredItem> = listOf(
        ProviderDiscoveredItem(
            provider = "rss_podcast",
            providerContentId = "ep-1",
            title = "Quiet Cosmos",
            creator = "Sleepy Host",
            audioUrl = "https://cdn.example.com/ep1.mp3",
            playbackCapability = "native_audio",
        ),
    ),
) : IntegrationRepository {
    override suspend fun listIntegrations(): AppResult<List<ProviderIntegration>> =
        AppResult.Success(providers.toList())

    override suspend fun authorizeProvider(
        provider: String,
        feedUrl: String?,
        displayLabel: String?,
    ): AppResult<ProviderAuthorizeResult> {
        if (provider == "rss_podcast") {
            val idx = providers.indexOfFirst { it.provider == provider }
            if (idx >= 0) {
                providers[idx] = providers[idx].copy(
                    connectionStatus = "connected",
                    displayLabel = displayLabel ?: "Calm Feed",
                    feedUrl = feedUrl,
                )
            }
            return AppResult.Success(
                ProviderAuthorizeResult(
                    provider = provider,
                    status = "connected",
                    message = "Connected feed",
                    displayLabel = displayLabel ?: "Calm Feed",
                    feedUrl = feedUrl,
                    episodeCount = episodes.size,
                ),
            )
        }
        return AppResult.Success(
            ProviderAuthorizeResult(
                provider = provider,
                status = "authorization_required",
                message = "Open browser to sign in",
                authorizationUrl = "https://accounts.google.com/o/oauth2/v2/auth?state=test",
            ),
        )
    }

    override suspend fun discoverContent(
        provider: String,
        query: String?,
        limit: Int,
    ): AppResult<List<ProviderDiscoveredItem>> = AppResult.Success(episodes)

    override suspend fun disconnectProvider(provider: String): AppResult<String> {
        val idx = providers.indexOfFirst { it.provider == provider }
        if (idx >= 0) {
            providers[idx] = providers[idx].copy(
                connectionStatus = "not_connected",
                displayLabel = null,
                feedUrl = null,
            )
        }
        return AppResult.Success("Disconnected $provider")
    }
}

class FakeAutomationRepository(
    var prefs: AutomationPreferences = AutomationPreferences(
        exhaustedModeEnabled = false,
        automationMode = AutomationMode.SMART_HYBRID,
    ),
    var liveAvailable: Boolean = true,
) : AutomationRepository {
    val excludedHistory = mutableListOf<List<String>>()
    var stopCalled = false

    private val firstPick = AutomationCandidate(
        provider = "youtube",
        contentId = "yt-1",
        title = "Calm Astronomy Documentary",
        creator = "Quiet Cosmos",
        durationSeconds = 1800,
        externalUrl = "https://www.youtube.com/watch?v=yt-1",
        sourceOrigin = "youtube_live_api",
        score = 0.91f,
        matchPercent = 91,
        reason = "Matches your interest in space & astronomy",
    )

    private val secondPick = AutomationCandidate(
        provider = "youtube",
        contentId = "yt-2",
        title = "Peaceful History of Ancient Libraries",
        creator = "Sleepy Historian",
        durationSeconds = 2100,
        externalUrl = "https://www.youtube.com/watch?v=yt-2",
        sourceOrigin = "youtube_live_api",
        score = 0.86f,
        matchPercent = 86,
        reason = "Matches your calm bedtime profile",
    )

    override suspend fun getStatus(): AppResult<AutomationStatus> = AppResult.Success(
        AutomationStatus(
            preferences = prefs,
            youtubeLiveSearchAvailable = liveAvailable,
            topTopics = listOf("space_and_astronomy", "history"),
        ),
    )

    override suspend fun updatePreferences(
        exhaustedModeEnabled: Boolean?,
        automationMode: AutomationMode?,
        autoHandoffYoutube: Boolean?,
        maxVideoDurationMinutes: Int?,
    ): AppResult<AutomationPreferences> {
        prefs = prefs.copy(
            exhaustedModeEnabled = exhaustedModeEnabled ?: prefs.exhaustedModeEnabled,
            automationMode = automationMode ?: prefs.automationMode,
            autoHandoffYoutube = autoHandoffYoutube ?: prefs.autoHandoffYoutube,
            maxVideoDurationMinutes = maxVideoDurationMinutes ?: prefs.maxVideoDurationMinutes,
        )
        return AppResult.Success(prefs)
    }

    override suspend fun executeAutoPick(
        customHint: String?,
        selectedContentId: String?,
        excludeContentIds: List<String>,
        confirmHandoff: Boolean,
    ): AppResult<AutomationExecutionResult> {
        excludedHistory.add(excludeContentIds)
        val pool = listOf(firstPick, secondPick).filterNot { it.contentId in excludeContentIds }
        val chosen = pool.firstOrNull() ?: secondPick
        val requiresConfirm = prefs.automationMode == AutomationMode.ASSISTED && !confirmHandoff
        return AppResult.Success(
            AutomationExecutionResult(
                eventId = "evt-1",
                status = if (requiresConfirm) "planned" else "handed_off",
                automationMode = prefs.automationMode,
                shouldAutoOpenHandoff = !requiresConfirm,
                requiresConfirmation = requiresConfirm,
                searchQuery = "space astronomy calm relaxing bedtime documentary",
                selectedPick = chosen,
                alternatives = pool.drop(1),
                handoffUrl = chosen.externalUrl,
                youtubeLiveSearchAvailable = liveAvailable,
                disclosure = "YouTube opens in the YouTube app per YouTube Terms of Service.",
            ),
        )
    }

    override suspend fun stopExhaustedMode(): AppResult<String> {
        stopCalled = true
        prefs = prefs.copy(exhaustedModeEnabled = false)
        return AppResult.Success("Exhausted mode turned off.")
    }
}
