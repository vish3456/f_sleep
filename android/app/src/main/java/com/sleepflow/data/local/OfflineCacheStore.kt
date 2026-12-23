package com.sleepflow.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sleepflow.domain.model.ContentChunk
import com.sleepflow.domain.model.ContentIntensity
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.UserProfile
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.offlineCacheDataStore by preferencesDataStore(name = "sleepflow_offline_cache")

interface OfflineCacheStore {
    suspend fun saveProfile(profile: UserProfile)
    suspend fun loadProfile(): UserProfile?
    suspend fun saveRecommendedQueue(stories: List<RecommendedStory>)
    suspend fun loadRecommendedQueue(): List<RecommendedStory>
    suspend fun clear()
}

@Serializable
private data class CachedUserProfile(
    val userId: String,
    val email: String,
    val displayName: String? = null,
    val onboardingCompleted: Boolean = false,
    val languageCode: String = "en",
    val defaultSessionMinutes: Int = 60,
    val narrationStyle: String = "calm",
    val narrationSpeed: Float = 1.0f,
    val preferredContentMode: String = "hybrid",
    val preferredIntensity: String = "low",
    val interests: List<String> = emptyList(),
) {
    fun toDomain(): UserProfile = UserProfile(
        userId = userId,
        email = email,
        displayName = displayName,
        onboardingCompleted = onboardingCompleted,
        languageCode = languageCode,
        defaultSessionMinutes = defaultSessionMinutes,
        narrationStyle = NarrationStyle.fromKey(narrationStyle),
        narrationSpeed = narrationSpeed,
        preferredContentMode = ContentMode.fromKey(preferredContentMode),
        preferredIntensity = ContentIntensity.fromKey(preferredIntensity),
        interests = interests,
    )

    companion object {
        fun fromDomain(profile: UserProfile): CachedUserProfile = CachedUserProfile(
            userId = profile.userId,
            email = profile.email,
            displayName = profile.displayName,
            onboardingCompleted = profile.onboardingCompleted,
            languageCode = profile.languageCode,
            defaultSessionMinutes = profile.defaultSessionMinutes,
            narrationStyle = profile.narrationStyle.key,
            narrationSpeed = profile.narrationSpeed,
            preferredContentMode = profile.preferredContentMode.key,
            preferredIntensity = profile.preferredIntensity.key,
            interests = profile.interests,
        )
    }
}

@Serializable
private data class CachedChunk(
    val chunkIndex: Int,
    val text: String,
    val audioStorageKey: String? = null,
    val safetyStatus: String = "approved",
)

@Serializable
private data class CachedRecommendedStory(
    val contentId: String,
    val title: String,
    val description: String? = null,
    val category: String,
    val contentType: String = "story",
    val sourceType: String = "ai_generated",
    val durationSeconds: Int? = null,
    val languageCode: String = "en",
    val narrationStyle: String? = null,
    val intensityLevel: String = "low",
    val sourceName: String? = null,
    val sourceUrl: String? = null,
    val attribution: String? = null,
    val generationModel: String? = null,
    val chunks: List<CachedChunk> = emptyList(),
    val score: Float = 0f,
    val reason: String = "",
) {
    fun toDomain(): RecommendedStory = RecommendedStory(
        content = ContentItem(
            contentId = contentId,
            title = title,
            description = description,
            category = category,
            contentType = contentType,
            sourceType = sourceType,
            durationSeconds = durationSeconds,
            languageCode = languageCode,
            narrationStyle = narrationStyle,
            intensityLevel = intensityLevel,
            sourceName = sourceName,
            sourceUrl = sourceUrl,
            attribution = attribution,
            generationModel = generationModel,
        ),
        chunks = chunks.map {
            ContentChunk(
                chunkIndex = it.chunkIndex,
                text = it.text,
                audioStorageKey = it.audioStorageKey,
                safetyStatus = it.safetyStatus,
            )
        },
        score = score,
        reason = reason,
    )

    companion object {
        fun fromDomain(story: RecommendedStory): CachedRecommendedStory = CachedRecommendedStory(
            contentId = story.content.contentId,
            title = story.content.title,
            description = story.content.description,
            category = story.content.category,
            contentType = story.content.contentType,
            sourceType = story.content.sourceType,
            durationSeconds = story.content.durationSeconds,
            languageCode = story.content.languageCode,
            narrationStyle = story.content.narrationStyle,
            intensityLevel = story.content.intensityLevel,
            sourceName = story.content.sourceName,
            sourceUrl = story.content.sourceUrl,
            attribution = story.content.attribution,
            generationModel = story.content.generationModel,
            chunks = story.chunks.map {
                CachedChunk(
                    chunkIndex = it.chunkIndex,
                    text = it.text,
                    audioStorageKey = it.audioStorageKey,
                    safetyStatus = it.safetyStatus,
                )
            },
            score = story.score,
            reason = story.reason,
        )
    }
}

class DataStoreOfflineCacheStore(
    private val context: Context,
) : OfflineCacheStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private companion object {
        val KEY_PROFILE = stringPreferencesKey("cached_profile_json")
        val KEY_QUEUE = stringPreferencesKey("cached_queue_json")
        const val MAX_CACHED_STORIES = 12
    }

    override suspend fun saveProfile(profile: UserProfile) {
        val encoded = runCatching { json.encodeToString(CachedUserProfile.fromDomain(profile)) }.getOrNull()
            ?: return
        context.offlineCacheDataStore.edit { prefs -> prefs[KEY_PROFILE] = encoded }
    }

    override suspend fun loadProfile(): UserProfile? {
        val raw = context.offlineCacheDataStore.data.map { it[KEY_PROFILE] }.firstOrNull()
            ?: return null
        return runCatching { json.decodeFromString<CachedUserProfile>(raw).toDomain() }.getOrNull()
    }

    override suspend fun saveRecommendedQueue(stories: List<RecommendedStory>) {
        if (stories.isEmpty()) return
        val payload = stories.take(MAX_CACHED_STORIES).map { CachedRecommendedStory.fromDomain(it) }
        val encoded = runCatching { json.encodeToString(payload) }.getOrNull() ?: return
        context.offlineCacheDataStore.edit { prefs -> prefs[KEY_QUEUE] = encoded }
    }

    override suspend fun loadRecommendedQueue(): List<RecommendedStory> {
        val raw = context.offlineCacheDataStore.data.map { it[KEY_QUEUE] }.firstOrNull()
            ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<CachedRecommendedStory>>(raw).map { it.toDomain() }
        }.getOrDefault(emptyList())
    }

    override suspend fun clear() {
        context.offlineCacheDataStore.edit { prefs -> prefs.clear() }
    }
}
