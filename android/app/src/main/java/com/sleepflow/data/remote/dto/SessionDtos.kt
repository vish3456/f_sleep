package com.sleepflow.data.remote.dto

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
