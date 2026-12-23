package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.RecommendedStory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RecommendationRequestDto(
    @SerialName("session_stage") val sessionStage: String = "beginning",
    @SerialName("content_mode") val contentMode: String? = null,
    val limit: Int = 5,
    @SerialName("exclude_content_ids") val excludeContentIds: List<String> = emptyList(),
    @SerialName("include_chunks") val includeChunks: Boolean = true,
)

@Serializable
data class RecommendedItemDto(
    val content: ContentItemDto,
    val chunks: List<ContentChunkDto> = emptyList(),
    val score: Float = 0f,
    val reason: String = "",
) {
    fun toDomain(): RecommendedStory = RecommendedStory(
        content = content.toDomain(),
        chunks = chunks.map { it.toDomain() },
        score = score,
        reason = reason,
    )
}

@Serializable
data class RecommendationQueueResponseDto(
    val items: List<RecommendedItemDto> = emptyList(),
    val total: Int = 0,
)
