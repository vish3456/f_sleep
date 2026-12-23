package com.sleepflow.features.playback

import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.fakes.FakeContentRepository
import com.sleepflow.fakes.FakeNarrationEngine
import com.sleepflow.fakes.FakeProfileRepository
import com.sleepflow.fakes.FakeRecommendationRepository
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

    @Test
    fun startSession_loadsPersonalizedQueueAndSpeaksFirstChunk() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val vm = SessionPlayerViewModel(
            profileRepository = FakeProfileRepository(),
            contentRepository = FakeContentRepository(),
            recommendationRepository = recRepo,
            narrationEngine = engine,
            startTimerLoop = false,
        )
        advanceUntilIdle()

        assertEquals(1, recRepo.getQueueCalls)
        assertFalse(vm.uiState.value.isGenerating)
        assertTrue(vm.uiState.value.isPlaying)
        assertEquals("Voyager Quiet Journey", vm.uiState.value.story?.content?.title)
        assertEquals(listOf("Lanterns by Still Water"), vm.uiState.value.upNextTitles)
        assertEquals(1, engine.spokenTexts.size)
    }

    @Test
    fun chunkCompletion_advancesAutomaticallyAndMarksFinished() = runTest {
        val engine = FakeNarrationEngine()
        val vm = SessionPlayerViewModel(
            profileRepository = FakeProfileRepository(),
            contentRepository = FakeContentRepository(),
            recommendationRepository = FakeRecommendationRepository(),
            narrationEngine = engine,
            startTimerLoop = false,
        )
        advanceUntilIdle()

        engine.triggerComplete()
        assertEquals(1, vm.uiState.value.currentChunkIndex)
        engine.triggerComplete()
        assertEquals(2, vm.uiState.value.currentChunkIndex)
        engine.triggerComplete()
        assertFalse(vm.uiState.value.isPlaying)
        assertTrue(vm.uiState.value.isStoryFinished)
    }

    @Test
    fun nextStory_recordsSkipAndPopsFromQueue() = runTest {
        val engine = FakeNarrationEngine()
        val recRepo = FakeRecommendationRepository()
        val vm = SessionPlayerViewModel(
            profileRepository = FakeProfileRepository(),
            contentRepository = FakeContentRepository(),
            recommendationRepository = recRepo,
            narrationEngine = engine,
            startTimerLoop = false,
        )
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
        val vm = SessionPlayerViewModel(
            profileRepository = FakeProfileRepository(),
            contentRepository = FakeContentRepository(),
            recommendationRepository = recRepo,
            narrationEngine = engine,
            startTimerLoop = false,
        )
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
        val vm = SessionPlayerViewModel(
            profileRepository = FakeProfileRepository(),
            contentRepository = FakeContentRepository(),
            recommendationRepository = FakeRecommendationRepository(),
            narrationEngine = engine,
            startTimerLoop = false,
        )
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
}
