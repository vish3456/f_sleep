package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.SavedContentItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SharedContentCreateRequestDto(
    @SerialName("shared_text") val sharedText: String? = null,
    val url: String? = null,
    val title: String? = null,
    @SerialName("influence_recommendations") val influenceRecommendations: Boolean = false,
)

@Serializable
data class SavedContentCreateRequestDto(
    @SerialName("content_id") val contentId: String? = null,
    val title: String? = null,
    val url: String? = null,
    @SerialName("shared_text") val sharedText: String? = null,
    val category: String? = null,
    val topics: List<String> = emptyList(),
    @SerialName("influence_recommendations") val influenceRecommendations: Boolean = false,
)

@Serializable
data class SavedContentUpdateRequestDto(
    val title: String? = null,
    val category: String? = null,
    val topics: List<String>? = null,
    @SerialName("influence_recommendations") val influenceRecommendations: Boolean? = null,
    @SerialName("user_confirmed_topics") val userConfirmedTopics: Boolean? = null,
)

@Serializable
data class SavedContentItemDto(
    @SerialName("saved_id") val savedId: String,
    val provider: String,
    @SerialName("provider_content_id") val providerContentId: String? = null,
    @SerialName("external_url") val externalUrl: String? = null,
    val title: String,
    val description: String? = null,
    val creator: String? = null,
    @SerialName("content_type") val contentType: String = "article",
    val category: String = "general_knowledge",
    val topics: List<String> = emptyList(),
    val language: String = "en",
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    @SerialName("bedtime_suitability") val bedtimeSuitability: String = "medium",
    @SerialName("suitability_note") val suitabilityNote: String? = null,
    @SerialName("playback_capability") val playbackCapability: String = "external_handoff",
    @SerialName("influence_recommendations") val influenceRecommendations: Boolean = false,
    @SerialName("user_confirmed_topics") val userConfirmedTopics: Boolean = false,
    @SerialName("is_duplicate") val isDuplicate: Boolean = false,
    @SerialName("metadata_accessible") val metadataAccessible: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
) {
    fun toDomain(): SavedContentItem = SavedContentItem(
        savedId = savedId,
        provider = provider,
        providerContentId = providerContentId,
        externalUrl = externalUrl,
        title = title,
        description = description,
        creator = creator,
        contentType = contentType,
        category = category,
        topics = topics,
        language = language,
        durationSeconds = durationSeconds,
        bedtimeSuitability = bedtimeSuitability,
        suitabilityNote = suitabilityNote,
        playbackCapability = playbackCapability,
        influenceRecommendations = influenceRecommendations,
        userConfirmedTopics = userConfirmedTopics,
        isDuplicate = isDuplicate,
        metadataAccessible = metadataAccessible,
        createdAt = createdAt,
    )
}

@Serializable
data class SavedContentListResponseDto(
    val items: List<SavedContentItemDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class SavedContentDeleteResponseDto(
    val deleted: Boolean = true,
    @SerialName("saved_id") val savedId: String,
)
