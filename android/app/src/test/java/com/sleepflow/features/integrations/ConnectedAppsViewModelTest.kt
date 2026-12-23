package com.sleepflow.features.integrations

import com.sleepflow.fakes.FakeIntegrationRepository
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
class ConnectedAppsViewModelTest {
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
    fun connectedApps_loadsConnectsRssDiscoversAndDisconnects() = runTest {
        val repo = FakeIntegrationRepository()
        val vm = ConnectedAppsViewModel(repo)
        advanceUntilIdle()

        assertEquals(3, vm.uiState.value.providers.size)

        // Blank RSS URL shows validation error
        vm.connectRssFeed("   ", null)
        assertNotNull(vm.uiState.value.errorMessage)

        // Valid RSS URL connects
        vm.connectRssFeed("https://example.com/calm.xml", "My Calm Feed")
        advanceUntilIdle()
        val rss = vm.uiState.value.providers.first { it.provider == "rss_podcast" }
        assertTrue(rss.isConnected)
        assertEquals("My Calm Feed", rss.displayLabel)

        // Discover episodes
        vm.discoverEpisodes("rss_podcast")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.discoveredEpisodes["rss_podcast"]?.size)

        // Disconnect clears episodes and resets status
        vm.disconnect("rss_podcast")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.discoveredEpisodes.isEmpty())
        assertTrue(!vm.uiState.value.providers.first { it.provider == "rss_podcast" }.isConnected)
    }

    @Test
    fun connectedApps_setsAndConsumesPendingOAuthUrl() = runTest {
        val repo = FakeIntegrationRepository()
        val vm = ConnectedAppsViewModel(repo)
        advanceUntilIdle()

        vm.connectOAuthProvider("youtube")
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.pendingOAuthUrl)

        vm.consumePendingOAuthUrl()
        assertNull(vm.uiState.value.pendingOAuthUrl)
    }
}
