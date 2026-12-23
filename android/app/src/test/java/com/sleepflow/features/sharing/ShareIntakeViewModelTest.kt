package com.sleepflow.features.sharing

import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.IncomingSharePayload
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
class ShareIntakeViewModelTest {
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
    fun intake_defaultsConsentOffAndConfirmsEditedTopics() = runTest {
        val repo = FakeSavedContentRepository()
        val vm = ShareIntakeViewModel(
            savedContentRepository = repo,
            payload = IncomingSharePayload("https://www.youtube.com/watch?v=space1"),
        )
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.influenceRecommendations)
        assertEquals(ContentCategory.SPACE_AND_ASTRONOMY, vm.uiState.value.selectedCategory)

        vm.selectCategory(ContentCategory.HISTORY)
        vm.onTopicsChanged("history, astronomy")
        vm.toggleInfluenceRecommendations(true)
        vm.confirmAndSave()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.confirmed)
        assertTrue(repo.items.first().influenceRecommendations)
        assertTrue(repo.items.first().userConfirmedTopics)
        assertEquals("history", repo.items.first().category)
        assertEquals(listOf("history", "astronomy"), repo.items.first().topics)
    }
}
