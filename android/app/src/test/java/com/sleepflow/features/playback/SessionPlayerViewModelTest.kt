package com.sleepflow.features.playback

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ContentChunk
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.UserProfile
import com.sleepflow.domain.model.VoiceCommandResult
import com.sleepflow.domain.model.VoiceIntent
import com.sleepflow.fakes.FakeContentRepository
import com.sleepflow.fakes.FakeNarrationEngine
import com.sleepflow.fakes.FakeProfileRepository
import com.sleepflow.fakes.FakeRecommendationRepository
import com.sleepflow.fakes.FakeSavedContentRepository
import com.sleepflow.fakes.FakeSessionRepository
import com.sleepflow.fakes.FakeVoiceInputEngine
import com.sleepflow.fakes.FakeVoiceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionPlayerViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        profileRepo: FakeProfileRepository = FakeProfileRepository(),
        contentRepo: FakeContentRepository = FakeContentRepository(),
        recRepo: FakeRecommendationRepository = FakeRecommendationRepository(),
        voiceRepo: FakeVoiceRepository = FakeVoiceRepository(),
        sessionRepo: FakeSessionRepository = FakeSessionRepository(),
        savedRepo: FakeSavedContentRepository = FakeSavedContentRepository(),
        engine: FakeNarrationEngine = FakeNarrationEngine(),
        voiceEngine: FakeVoiceInputEngine = FakeVoiceInputEngine(),
    ) = SessionPlayerViewModel(
        profileRepository = profileRepo,
        contentRepository = contentRepo,
        recommendationRepository = recRepo,
        voiceRepository = voiceRepo,
        sessionRepository = sessionRepo,
        savedContentRepository = savedRepo,
        narrationEngine = engine,
        voiceInputEngine = voiceEngine,
        startTimerLoop = false,
    )

    @Test
    fun startSession_loadsPersonalizedQueueAndSpeaksFirstChunk() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val vm = createViewModel(recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        assertEquals(1, recRepo.getQueueCalls)
        assertFalse(vm.uiState.value.isGenerating)
        assertTrue(vm.uiState.value.isPlaying)
        assertEquals("Voyager Quiet Journey", vm.uiState.value.story?.content?.title)
        assertEquals(listOf("Lanterns by Still Water"), vm.uiState.value.upNextTitles)
        assertEquals(1, engine.spokenTexts.size)
    }

    @Test
    fun chunkCompletion_advancesChunksAndAutoAdvancesToNextStoryWithoutSkip() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val vm = createViewModel(recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        engine.triggerComplete()
        assertEquals(1, vm.uiState.value.currentChunkIndex)
        engine.triggerComplete()
        assertEquals(2, vm.uiState.value.currentChunkIndex)
        engine.triggerComplete()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isPlaying)
        assertEquals("Lanterns by Still Water", vm.uiState.value.story?.content?.title)
        assertEquals(0, vm.uiState.value.currentChunkIndex)
        assertTrue(recRepo.submittedFeedback.isEmpty())
    }

    @Test
    fun chunkCompletion_inFinalStageWithUnder90Seconds_stopsWithoutStartingNewStory() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val profileRepo = FakeProfileRepository(
            profile = FakeProfileRepository().profile.copy(defaultSessionMinutes = 1),
        )
        val vm = createViewModel(profileRepo = profileRepo, recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        repeat(56) { vm.onTimerTick() }
        assertEquals(SessionStage.FINAL, vm.uiState.value.currentStage)

        engine.triggerComplete()
        engine.triggerComplete()
        engine.triggerComplete()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isPlaying)
        assertTrue(vm.uiState.value.isStoryFinished)
        assertEquals("Voyager Quiet Journey", vm.uiState.value.story?.content?.title)
    }

    @Test
    fun nextStory_recordsSkipAndPopsFromQueue() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val vm = createViewModel(recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        vm.generateNextStory()
        advanceUntilIdle()

        assertEquals(listOf("rec-1" to FeedbackType.SKIP), recRepo.submittedFeedback)
        assertEquals("Lanterns by Still Water", vm.uiState.value.story?.content?.title)
        assertTrue(vm.uiState.value.upNextTitles.isEmpty())
    }

    @Test
    fun likeAndDislike_recordFeedbackAndDislikeAdvances() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val vm = createViewModel(recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        vm.likeCurrentStory()
        advanceUntilIdle()
        assertEquals(FeedbackType.LIKE, vm.uiState.value.feedbackState)
        assertNotNull(vm.uiState.value.feedbackConfirmation)

        vm.dislikeCurrentStory()
        advanceUntilIdle()
        assertEquals(
            listOf("rec-1" to FeedbackType.LIKE, "rec-1" to FeedbackType.DISLIKE),
            recRepo.submittedFeedback,
        )
        assertEquals("Lanterns by Still Water", vm.uiState.value.story?.content?.title)
    }

    @Test
    fun completeSession_stopsNarrationAndMarksCompleted() = runTest {
        val engine = FakeNarrationEngine()
        val vm = createViewModel(engine = engine)
        advanceUntilIdle()

        vm.completeSession()
        assertTrue(vm.uiState.value.isSessionCompleted)
        assertFalse(vm.uiState.value.isPlaying)
        assertEquals(0, vm.uiState.value.remainingTimerSeconds)
        assertTrue(engine.stopCount >= 2)
    }

    @Test
    fun sessionStage_transitionsByElapsedProgress() {
        assertEquals(SessionStage.BEGINNING, SessionStage.forProgress(0.0f))
        assertEquals(SessionStage.MIDDLE, SessionStage.forProgress(0.4f))
        assertEquals(SessionStage.WIND_DOWN, SessionStage.forProgress(0.75f))
        assertEquals(SessionStage.FINAL, SessionStage.forProgress(0.95f))
    }

    @Test
    fun hindiWhisperedProfile_passesLanguageAndDeepSleepStyleToEngine() = runTest {
        val engine = FakeNarrationEngine()
        val profileRepo = FakeProfileRepository(
            profile = UserProfile(
                userId = "user-hi",
                email = "aarav@sleepflow.app",
                displayName = "Aarav",
                onboardingCompleted = true,
                languageCode = "hi",
                narrationStyle = NarrationStyle.WHISPERED,
                narrationSpeed = 0.90f,
                interests = listOf("space_and_astronomy"),
            ),
        )
        val recRepo = FakeRecommendationRepository(
            queue = listOf(
                RecommendedStory(
                    content = ContentItem(
                        contentId = "hi-1",
                        title = "शांत तारामंडल",
                        category = "space_and_astronomy",
                        languageCode = "hi",
                        sourceType = "external_curated",
                        sourceName = "NASA Science Public Domain",
                    ),
                    chunks = listOf(ContentChunk(0, "धीरे-धीरे साँस लें। आकाश शांत है।")),
                ),
            ),
        )
        val vm = createViewModel(profileRepo = profileRepo, recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        assertEquals("hi", vm.uiState.value.languageCode)
        assertEquals("hi", engine.lastLanguageCode)
        assertEquals(NarrationStyle.WHISPERED, engine.lastStyle)
    }

    @Test
    fun setNarrationStyleAndSwitchLanguage_persistAndReloadQueue() = runTest {
        val engine = FakeNarrationEngine()
        val profileRepo = FakeProfileRepository()
        val recRepo = FakeRecommendationRepository()
        val vm = createViewModel(profileRepo = profileRepo, recRepo = recRepo, engine = engine)
        advanceUntilIdle()

        vm.setNarrationStyle(NarrationStyle.WHISPERED)
        advanceUntilIdle()
        assertEquals(NarrationStyle.WHISPERED, vm.uiState.value.narrationStyle)
        assertEquals(NarrationStyle.WHISPERED, profileRepo.profile.narrationStyle)
        assertEquals(NarrationStyle.WHISPERED, engine.lastStyle)

        vm.switchLanguage("hi")
        advanceUntilIdle()
        assertEquals("hi", vm.uiState.value.languageCode)
        assertEquals("hi", profileRepo.profile.languageCode)
        assertEquals(2, recRepo.getQueueCalls)
    }

    @Test
    fun voiceCommands_executeCalmerShorterChangeTopicLanguageAndStop() = runTest {
        val contentRepo = FakeContentRepository()
        val recRepo = FakeRecommendationRepository()
        val profileRepo = FakeProfileRepository()
        val voiceEngine = FakeVoiceInputEngine()
        val voiceRepo = FakeVoiceRepository { transcript ->
            val result = when (transcript) {
                "Make it calmer" -> VoiceCommandResult("c1", transcript, VoiceIntent.CALMER, assistantMessage = "Calmer")
                "Set 20 minutes" -> VoiceCommandResult("c2", transcript, VoiceIntent.SHORTER, durationMinutes = 20, assistantMessage = "20m")
                "Tell me a mystery story" -> VoiceCommandResult("c3", transcript, VoiceIntent.CHANGE_TOPIC, category = "mystery", topic = "mystery", assistantMessage = "Mystery")
                "Switch to Hindi" -> VoiceCommandResult("c4", transcript, VoiceIntent.CHANGE_LANGUAGE, languageCode = "hi", assistantMessage = "Hindi")
                "Stop everything" -> VoiceCommandResult("c5", transcript, VoiceIntent.STOP, assistantMessage = "Stopped")
                else -> VoiceCommandResult("c0", transcript, VoiceIntent.UNKNOWN, assistantMessage = "Unknown")
            }
            AppResult.Success(result)
        }
        val vm = createViewModel(
            profileRepo = profileRepo,
            contentRepo = contentRepo,
            recRepo = recRepo,
            voiceRepo = voiceRepo,
            voiceEngine = voiceEngine,
        )
        advanceUntilIdle()

        vm.startVoiceListening()
        advanceUntilIdle()
        assertEquals(1, voiceEngine.startListeningCalls)
        voiceEngine.emitTranscript("Make it calmer", alternatives = listOf("make it karma"))
        advanceUntilIdle()
        assertEquals(NarrationStyle.WHISPERED, vm.uiState.value.narrationStyle)
        assertEquals(0.90f, vm.uiState.value.narrationSpeed, 0.01f)
        assertEquals(listOf("make it karma"), voiceRepo.submittedAlternatives.first())

        vm.submitVoiceTranscript("Set 20 minutes")
        advanceUntilIdle()
        assertEquals(20 * 60, vm.uiState.value.remainingTimerSeconds)

        vm.submitVoiceTranscript("Tell me a mystery story")
        advanceUntilIdle()
        assertEquals(1, contentRepo.generateCalls)

        vm.submitVoiceTranscript("Switch to Hindi")
        advanceUntilIdle()
        assertEquals("hi", vm.uiState.value.languageCode)

        vm.submitVoiceTranscript("Stop everything")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSessionCompleted)
        assertFalse(vm.uiState.value.isPlaying)
        assertEquals("Stop everything".let { 5 }, voiceRepo.submittedTranscripts.size)
    }

    @Test
    fun sessionSyncAndGradualFade_createsCompletesAndFadesNearEnd() = runTest {
        val engine = FakeNarrationEngine()
        val sessionRepo = FakeSessionRepository()
        val profileRepo = FakeProfileRepository(
            profile = FakeProfileRepository().profile.copy(defaultSessionMinutes = 2),
        )
        val vm = createViewModel(
            profileRepo = profileRepo,
            sessionRepo = sessionRepo,
            engine = engine,
        )
        advanceUntilIdle()

        assertEquals(1, sessionRepo.createdCount)
        assertEquals("sess-active-1", vm.uiState.value.sessionId)

        // Advance into the 60s fade window (120s -> 30s remaining)
        repeat(90) { vm.onTimerTick() }
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isFadingOut)
        assertTrue(engine.lastFadeVolume < 1.0f && engine.lastFadeVolume > 0.0f)
        assertTrue("fade_started" in sessionRepo.recordedEvents)

        vm.completeSession(stoppedByUser = false)
        advanceUntilIdle()
        assertEquals("completed", sessionRepo.completedStatus)
        assertTrue(vm.uiState.value.isSessionCompleted)
    }

    @Test
    fun saveCurrentStory_persistsToSavedLibrary() = runTest {
        val savedRepo = FakeSavedContentRepository()
        val vm = createViewModel(savedRepo = savedRepo)
        advanceUntilIdle()

        vm.saveCurrentStory()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isCurrentStorySaved)
        assertEquals(listOf("rec-1"), savedRepo.savedStoryIds)
    }

    @Test
    fun toggleStoryVideo_loadsScenesAndRefreshesOnNextStory() = runTest {
        val contentRepo = FakeContentRepository()
        val vm = createViewModel(contentRepo = contentRepo)
        advanceUntilIdle()

        vm.toggleStoryVideo()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isVideoVisible)
        assertEquals("rec-1", vm.uiState.value.storyVideo?.contentId)
        assertEquals(1, contentRepo.generateVideoCalls)
        assertTrue(vm.uiState.value.sceneImages.containsKey(0))

        vm.toggleVideoFullscreen()
        assertTrue(vm.uiState.value.isVideoFullscreen)

        vm.generateNextStory()
        advanceUntilIdle()
        assertEquals("rec-2", vm.uiState.value.storyVideo?.contentId)
        assertEquals(2, contentRepo.generateVideoCalls)

        vm.toggleStoryVideo()
        assertFalse(vm.uiState.value.isVideoVisible)
        assertFalse(vm.uiState.value.isVideoFullscreen)
    }

    @Test
    fun toggleStoryVideo_fallsBackToLocalCinemaWhenBackendFails() = runTest {
        val contentRepo = FakeContentRepository(nextError = "Server sleeping")
        val vm = createViewModel(contentRepo = contentRepo)
        advanceUntilIdle()

        vm.toggleStoryVideo()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isVideoVisible)
        assertNotNull(vm.uiState.value.storyVideo)
        assertTrue(vm.uiState.value.storyVideo!!.videoId.startsWith("local-"))
        assertTrue(vm.uiState.value.videoErrorMessage == null)
    }
}
