package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.ContentChunk
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.GeneratedStoryResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ContentGenerateRequestDto(
    val topic: String? = null,
    val category: String? = null,
    @SerialName("content_type") val contentType: String = "story",
    @SerialName("target_duration_minutes") val targetDurationMinutes: Int? = null,
    @SerialName("narration_style") val narrationStyle: String? = null,
    @SerialName("session_stage") val sessionStage: String = "beginning",
    @SerialName("allow_cache") val allowCache: Boolean = true,
    @SerialName("exclude_content_ids") val excludeContentIds: List<String> = emptyList(),
    @SerialName("exclude_titles") val excludeTitles: List<String> = emptyList(),
)

@Serializable
data class ContentChunkDto(
    @SerialName("chunk_index") val chunkIndex: Int,
    @SerialName("chunk_text") val chunkText: String,
    @SerialName("audio_storage_key") val audioStorageKey: String? = null,
    @SerialName("safety_status") val safetyStatus: String = "approved",
) {
    fun toDomain(): ContentChunk = ContentChunk(
        chunkIndex = chunkIndex,
        text = chunkText,
        audioStorageKey = audioStorageKey,
        safetyStatus = safetyStatus,
    )
}

@Serializable
data class ContentItemDto(
    @SerialName("content_id") val contentId: String,
    val title: String,
    val description: String? = null,
    val category: String,
    @SerialName("content_type") val contentType: String = "story",
    @SerialName("source_type") val sourceType: String = "ai_generated",
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    @SerialName("language_code") val languageCode: String = "en",
    @SerialName("narration_style") val narrationStyle: String? = null,
    @SerialName("intensity_level") val intensityLevel: String = "low",
    @SerialName("source_name") val sourceName: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    val attribution: String? = null,
    @SerialName("generation_model") val generationModel: String? = null,
) {
    fun toDomain(): ContentItem = ContentItem(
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
    )
}

@Serializable
data class ContentGenerateResponseDto(
    @SerialName("job_id") val jobId: String? = null,
    @SerialName("cache_hit") val cacheHit: Boolean = false,
    val provider: String = "local_template",
    @SerialName("model_name") val modelName: String = "",
    @SerialName("latency_ms") val latencyMs: Int = 0,
    val content: ContentItemDto,
    val chunks: List<ContentChunkDto> = emptyList(),
) {
    fun toDomain(): GeneratedStoryResult = GeneratedStoryResult(
        jobId = jobId,
        cacheHit = cacheHit,
        provider = provider,
        modelName = modelName,
        latencyMs = latencyMs,
        content = content.toDomain(),
        chunks = chunks.map { it.toDomain() },
    )
}

@Serializable
data class ContentListResponseDto(
    val items: List<ContentItemDto> = emptyList(),
    val total: Int = 0,
)
