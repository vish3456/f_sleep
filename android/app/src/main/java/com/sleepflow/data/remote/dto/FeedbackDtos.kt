package com.sleepflow.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeedbackCreateRequestDto(
    @SerialName("content_id") val contentId: String,
    @SerialName("feedback_type") val feedbackType: String,
    val rating: Int? = null,
)

@Serializable
data class FeedbackResponseDto(
    @SerialName("feedback_id") val feedbackId: String,
    @SerialName("feedback_type") val feedbackType: String,
)
