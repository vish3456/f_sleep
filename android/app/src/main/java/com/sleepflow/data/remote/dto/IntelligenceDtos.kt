package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.model.UserInterestIntelligence
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class InterestProfileItemDto(
    val topic: String,
    val category: String? = null,
    val score: Float = 0.5f,
    val confidence: Float = 0.5f,
    val source: String = "onboarding",
    val horizon: String = "long_term",
    @SerialName("is_avoided") val isAvoided: Boolean = false,
    @SerialName("signal_count") val signalCount: Int = 0,
) {
    fun toDomain(): InterestProfileItem = InterestProfileItem(
        topic = topic,
        category = category,
        score = score,
        confidence = confidence,
        source = source,
        horizon = horizon,
        isAvoided = isAvoided,
        signalCount = signalCount,
    )
}

@Serializable
data class UserInterestProfileResponseDto(
    @SerialName("long_term") val longTerm: List<InterestProfileItemDto> = emptyList(),
    val emerging: List<InterestProfileItemDto> = emptyList(),
    val avoided: List<InterestProfileItemDto> = emptyList(),
    @SerialName("total_topics") val totalTopics: Int = 0,
) {
    fun toDomain(): UserInterestIntelligence = UserInterestIntelligence(
        longTerm = longTerm.map { it.toDomain() },
        emerging = emerging.map { it.toDomain() },
        avoided = avoided.map { it.toDomain() },
        totalTopics = totalTopics,
    )
}

@Serializable
data class InterestProfilePatchRequestDto(
    val score: Float? = null,
    @SerialName("is_avoided") val isAvoided: Boolean? = null,
    val horizon: String? = null,
)

@Serializable
data class InterestProfileResetResponseDto(
    val reset: Boolean = true,
    @SerialName("removed_profiles") val removedProfiles: Int = 0,
    @SerialName("removed_signals") val removedSignals: Int = 0,
)
