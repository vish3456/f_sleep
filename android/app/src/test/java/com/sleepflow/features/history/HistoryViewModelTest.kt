package com.sleepflow.features.history

import com.sleepflow.fakes.FakeSessionRepository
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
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
    fun loadHistory_populatesSessions() = runTest {
        val vm = HistoryViewModel(FakeSessionRepository())
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(1, vm.uiState.value.sessions.size)
        assertEquals("completed", vm.uiState.value.sessions.first().status)
    }

    @Test
    fun loadHistory_surfacesErrorGracefully() = runTest {
        val vm = HistoryViewModel(FakeSessionRepository(nextError = "Network down"))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertEquals("Network down", vm.uiState.value.errorMessage)
    }
}
