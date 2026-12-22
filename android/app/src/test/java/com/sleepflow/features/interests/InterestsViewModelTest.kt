package com.sleepflow.features.interests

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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InterestsViewModelTest {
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
    fun toggleAndSaveInterests_persistsSortedSelection() = runTest {
        val repo = FakeProfileRepository()
        val viewModel = InterestsViewModel(repo)
        advanceUntilIdle()

        assertEquals(setOf("history", "mystery"), viewModel.uiState.value.selectedKeys)
        viewModel.toggleInterest("history")
        viewModel.toggleInterest("space_and_astronomy")
        viewModel.saveInterests()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.saveCompleted)
        assertEquals(listOf("mystery", "space_and_astronomy"), repo.lastSavedInterests)
    }

    @Test
    fun saveInterests_requiresAtLeastOneSelection() = runTest {
        val repo = FakeProfileRepository(
            profile = FakeProfileRepository().profile.copy(interests = emptyList()),
        )
        val viewModel = InterestsViewModel(repo)
        advanceUntilIdle()

        viewModel.saveInterests()
        assertNotNull(viewModel.uiState.value.errorMessage)
    }
}
