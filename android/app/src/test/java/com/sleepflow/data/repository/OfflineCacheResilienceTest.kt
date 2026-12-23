package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.data.local.OfflineCacheStore
import com.sleepflow.data.local.TokenStore
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.UserProfile
import com.sleepflow.fakes.FakeAuthRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private class InMemoryOfflineCacheStore : OfflineCacheStore {
    var profile: UserProfile? = null
    var queue: List<RecommendedStory> = emptyList()
    var clearCalls = 0

    override suspend fun saveProfile(profile: UserProfile) {
        this.profile = profile
    }

    override suspend fun loadProfile(): UserProfile? = profile

    override suspend fun saveRecommendedQueue(stories: List<RecommendedStory>) {
        queue = stories
    }

    override suspend fun loadRecommendedQueue(): List<RecommendedStory> = queue

    override suspend fun clear() {
        clearCalls += 1
        profile = null
        queue = emptyList()
    }
}

private class InMemoryTokenStore : TokenStore {
    private val email = MutableStateFlow<String?>("offline@sleepflow.app")
    private val debugUrl = MutableStateFlow<String?>(null)
    override val cachedEmailFlow: Flow<String?> = email
    override val debugBaseUrlFlow: Flow<String?> = debugUrl
    override suspend fun getAccessToken(): String? = "access"
    override suspend fun getRefreshToken(): String? = "refresh"
    override suspend fun saveTokens(accessToken: String, refreshToken: String, email: String) {
        this.email.value = email
    }
    override suspend fun getDebugBaseUrl(): String? = debugUrl.value
    override suspend fun saveDebugBaseUrl(url: String) {
        debugUrl.value = url
    }
    override suspend fun clear() {
        email.value = null
    }
}

private fun buildMockApi(
    responder: (method: String, encodedPath: String) -> String,
    isOffline: () -> Boolean,
): SleepFlowApi {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val interceptor = Interceptor { chain ->
        if (isOffline()) throw IOException("No network connection")
        val req = chain.request()
        val body = responder(req.method, req.url.encodedPath)
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
    return Retrofit.Builder()
        .baseUrl("https://mock.sleepflow.local/api/v1/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(SleepFlowApi::class.java)
}

class OfflineCacheResilienceTest {

    @Test
    fun profileRepository_cachesOnlineAndServesOfflineThenClearsOnDelete() = runTest {
        var offline = false
        val cache = InMemoryOfflineCacheStore()
        val api = buildMockApi(
            isOffline = { offline },
            responder = { method, path ->
                when {
                    method == "GET" && path.endsWith("/profile") -> """
                        {
                          "user_id": "u-1",
                          "email": "offline@sleepflow.app",
                          "display_name": "Aarav",
                          "onboarding_completed": true,
                          "language_code": "en",
                          "default_session_minutes": 45,
                          "narration_style": "calm",
                          "narration_speed": 0.9,
                          "interests": ["space_and_astronomy"]
                        }
                    """.trimIndent()
                    method == "DELETE" && path.endsWith("/profile") ->
                        """{"deleted": true, "message": "Deleted"}"""
                    else -> "{}"
                }
            },
        )
        val repo = ProfileRepositoryImpl(
            api = api,
            authRepository = FakeAuthRepository(),
            tokenStore = InMemoryTokenStore(),
            offlineCacheStore = cache,
        )

        val online = repo.getProfile()
        assertTrue(online is AppResult.Success)
        assertEquals("Aarav", cache.profile?.displayName)

        offline = true
        val fallback = repo.getProfile()
        assertTrue(fallback is AppResult.Success)
        assertEquals("Aarav", (fallback as AppResult.Success).data.displayName)

        offline = false
        repo.deleteAccount()
        assertNull(cache.profile)
        assertEquals(1, cache.clearCalls)
    }

    @Test
    fun recommendationRepository_servesCachedStoriesOfflineAndRespectsExclusions() = runTest {
        var offline = false
        val cache = InMemoryOfflineCacheStore()
        val story1Json = """
            {
              "content": {
                "content_id": "c-1",
                "title": "Quiet Stars",
                "category": "space_and_astronomy"
              },
              "chunks": [{"chunk_index": 0, "chunk_text": "Soft starlight..."}],
              "score": 0.9,
              "reason": "Matches astronomy"
            }
        """.trimIndent()
        val story2Json = """
            {
              "content": {
                "content_id": "c-2",
                "title": "Old Harbor",
                "category": "history"
              },
              "chunks": [{"chunk_index": 0, "chunk_text": "Calm harbor waves..."}],
              "score": 0.8,
              "reason": "Matches history"
            }
        """.trimIndent()
        val api = buildMockApi(
            isOffline = { offline },
            responder = { method, path ->
                when {
                    method == "POST" && path.endsWith("/recommendations") ->
                        """{"items": [$story1Json, $story2Json], "total": 2}"""
                    method == "GET" && path.endsWith("/recommendations/next") -> story1Json
                    else -> "{}"
                }
            },
        )
        val repo = RecommendationRepositoryImpl(
            api = api,
            authRepository = FakeAuthRepository(),
            offlineCacheStore = cache,
        )

        val onlineQueue = repo.getQueue(SessionStage.BEGINNING, limit = 5)
        assertTrue(onlineQueue is AppResult.Success)
        assertEquals(2, cache.queue.size)

        offline = true
        val offlineQueue = repo.getQueue(
            SessionStage.BEGINNING,
            limit = 5,
            excludeContentIds = listOf("c-1"),
        )
        assertTrue(offlineQueue is AppResult.Success)
        assertEquals(
            listOf("c-2"),
            (offlineQueue as AppResult.Success).data.map { it.content.contentId },
        )

        val offlineNext = repo.getNext(
            SessionStage.WIND_DOWN,
            excludeContentIds = listOf("c-1"),
        )
        assertTrue(offlineNext is AppResult.Success)
        assertEquals("c-2", (offlineNext as AppResult.Success).data.content.contentId)
    }
}
