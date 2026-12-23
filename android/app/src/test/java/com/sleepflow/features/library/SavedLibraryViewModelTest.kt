package com.sleepflow.features.library

import com.sleepflow.fakes.FakeSavedContentRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SavedLibraryViewModelTest {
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
    fun library_loadsTogglesConsentAndRemovesItem() = runTest {
        val repo = FakeSavedContentRepository()
        val vm = SavedLibraryViewModel(repo)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(1, vm.uiState.value.items.size)

        vm.toggleConsent(vm.uiState.value.items.first(), true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.items.first().influenceRecommendations)

        vm.removeItem("saved-1")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.items.isEmpty())
    }
}
