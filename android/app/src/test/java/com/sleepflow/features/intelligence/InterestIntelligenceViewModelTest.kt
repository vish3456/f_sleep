package com.sleepflow.features.intelligence

import com.sleepflow.fakes.FakeIntelligenceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InterestIntelligenceViewModelTest {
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
    fun intelligence_loadsTogglesAvoidAndResets() = runTest {
        val repo = FakeIntelligenceRepository()
        val vm = InterestIntelligenceViewModel(repo)
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.profile.longTerm.size)
        vm.toggleAvoid(vm.uiState.value.profile.longTerm.first())
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.profile.avoided.size)
        assertTrue(vm.uiState.value.profile.longTerm.isEmpty())

        vm.resetProfile()
        advanceUntilIdle()
        assertTrue(repo.resetCalled)
        assertEquals(0, vm.uiState.value.profile.totalTopics)
    }
}
