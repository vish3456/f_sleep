package com.sleepflow.features.home

import com.sleepflow.fakes.FakeProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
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
    fun loadProfile_populatesGreetingAndPreferences() = runTest {
        val repo = FakeProfileRepository()
        val viewModel = HomeViewModel(repo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Good evening, Aarav", state.greeting)
        assertEquals(45, state.defaultSessionMinutes)
        assertEquals(2, state.interestCount)
        assertNull(state.errorMessage)
    }

    @Test
    fun onStartNightClicked_setsNoticeAndDismissClearsIt() = runTest {
        val repo = FakeProfileRepository()
        val viewModel = HomeViewModel(repo)
        advanceUntilIdle()

        viewModel.onStartNightClicked()
        assertNotNull(viewModel.uiState.value.statusNotice)
        assertTrue(viewModel.uiState.value.statusNotice!!.contains("45 min"))

        viewModel.onDismissNotice()
        assertNull(viewModel.uiState.value.statusNotice)
    }

    @Test
    fun loadProfileError_isExposedAndClearedOnRetry() = runTest {
        val repo = FakeProfileRepository(nextError = "Network unreachable")
        val viewModel = HomeViewModel(repo)
        advanceUntilIdle()
        assertEquals("Network unreachable", viewModel.uiState.value.errorMessage)

        repo.nextError = null
        viewModel.refreshProfile()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("Aarav", viewModel.uiState.value.displayName)
    }
}
