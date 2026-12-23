package com.sleepflow.features.automation

import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.fakes.FakeAutomationRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExhaustedModeViewModelTest {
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
    fun autoRunOnStart_picksBestVideoAndEmitsHandoffUrl() = runTest {
        val repo = FakeAutomationRepository()
        val vm = ExhaustedModeViewModel(repo, autoRunOnStart = true)
        advanceUntilIdle()

        assertEquals("yt-1", vm.uiState.value.selectedPick?.contentId)
        assertEquals("https://www.youtube.com/watch?v=yt-1", vm.uiState.value.pendingHandoffUrl)
        assertFalse(vm.uiState.value.requiresConfirmation)

        vm.consumePendingHandoffUrl()
        assertNull(vm.uiState.value.pendingHandoffUrl)

        vm.pickAnother()
        advanceUntilIdle()
        assertEquals("yt-2", vm.uiState.value.selectedPick?.contentId)
    }

    @Test
    fun assistedMode_waitsForConfirmationAndStopDisablesMode() = runTest {
        val repo = FakeAutomationRepository()
        val vm = ExhaustedModeViewModel(repo, autoRunOnStart = false)
        advanceUntilIdle()

        vm.selectMode(AutomationMode.ASSISTED)
        advanceUntilIdle()
        vm.executeAutoPick()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.requiresConfirmation)
        assertNull(vm.uiState.value.pendingHandoffUrl)

        vm.confirmSelectedHandoff()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.requiresConfirmation)
        assertNotNull(vm.uiState.value.pendingHandoffUrl)

        vm.stopExhaustedMode()
        advanceUntilIdle()
        assertTrue(repo.stopCalled)
        assertFalse(vm.uiState.value.exhaustedModeEnabled)
    }
}
