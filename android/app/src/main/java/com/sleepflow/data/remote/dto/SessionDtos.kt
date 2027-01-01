package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.CategoryAffinity
import com.sleepflow.domain.model.EveningRhythmInsights
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepSessionSummary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class SessionCreateRequestDto(
    @SerialName("configured_duration_minutes") val configuredDurationMinutes: Int? = null,
    @SerialName("content_mode") val contentMode: String? = null,
    @SerialName("queue_content_ids") val queueContentIds: List<String> = emptyList(),
)

@Serializable
data class SessionUpdateRequestDto(
    @SerialName("configured_duration_minutes") val configuredDurationMinutes: Int? = null,
    @SerialName("current_stage") val currentStage: String? = null,
    val status: String? = null,
)

@Serializable
data class SessionCompleteRequestDto(
    @SerialName("completion_status") val completionStatus: String = "completed",
    val reason: String? = null,
)

@Serializable
data class SessionEventCreateRequestDto(
    @SerialName("event_type") val eventType: String,
    @SerialName("event_data") val eventData: JsonObject = JsonObject(emptyMap()),
    @SerialName("content_id") val contentId: String? = null,
)

@Serializable
data class SessionSummaryDto(
    @SerialName("session_id") val sessionId: String,
    val status: String,
    @SerialName("current_stage") val currentStage: String = "beginning",
    @SerialName("started_at") val startedAt: String,
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("configured_duration_minutes") val configuredDurationMinutes: Int,
    @SerialName("content_mode") val contentMode: String = "hybrid",
    @SerialName("items_played_count") val itemsPlayedCount: Int = 0,
) {
    fun toDomain(): SleepSessionSummary = SleepSessionSummary(
        sessionId = sessionId,
        status = status,
        currentStage = SessionStage.entries.firstOrNull {
            it.key.equals(currentStage, ignoreCase = true)
        } ?: SessionStage.BEGINNING,
        startedAt = startedAt,
        endedAt = endedAt,
        configuredDurationMinutes = configuredDurationMinutes,
        contentMode = contentMode,
        itemsPlayedCount = itemsPlayedCount,
    )
}

@Serializable
data class SessionDetailResponseDto(
    val session: SessionSummaryDto,
)

@Serializable
data class SessionListResponseDto(
    val items: List<SessionSummaryDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class CategoryAffinityItemDto(
    val category: String,
    val count: Int = 0,
    val share: Float = 0f,
)

@Serializable
data class SessionInsightsResponseDto(
    @SerialName("total_sessions") val totalSessions: Int = 0,
    @SerialName("completed_sessions") val completedSessions: Int = 0,
    @SerialName("total_calm_minutes") val totalCalmMinutes: Int = 0,
    @SerialName("average_duration_minutes") val averageDurationMinutes: Int = 0,
    @SerialName("preferred_content_mode") val preferredContentMode: String = "hybrid",
    @SerialName("favorite_categories") val favoriteCategories: List<CategoryAffinityItemDto> = emptyList(),
    @SerialName("calm_tip") val calmTip: String = "",
    val disclaimer: String = "",
) {
    fun toDomain(): EveningRhythmInsights = EveningRhythmInsights(
        totalSessions = totalSessions,
        completedSessions = completedSessions,
        totalCalmMinutes = totalCalmMinutes,
        averageDurationMinutes = averageDurationMinutes,
        preferredContentMode = preferredContentMode,
        favoriteCategories = favoriteCategories.map {
            CategoryAffinity(category = it.category, count = it.count, share = it.share)
        },
        calmTip = calmTip,
        disclaimer = disclaimer.ifBlank {
            "Evening rhythm summaries reflect your SleepFlow listening habits only and are not medical or sleep-quality measurements."
        },
    )
}
