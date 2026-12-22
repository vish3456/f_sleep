package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.ContentIntensity
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.UserProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileResponseDto(
    @SerialName("user_id") val userId: String,
    val email: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = false,
    @SerialName("language_code") val languageCode: String = "en",
    @SerialName("default_session_minutes") val defaultSessionMinutes: Int = 60,
    @SerialName("narration_style") val narrationStyle: String = "calm",
    @SerialName("narration_speed") val narrationSpeed: Float = 1.0f,
    @SerialName("preferred_content_mode") val preferredContentMode: String = "hybrid",
    @SerialName("preferred_intensity") val preferredIntensity: String = "low",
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
}

@Serializable
data class ProfileUpdateRequestDto(
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean? = null,
    @SerialName("language_code") val languageCode: String? = null,
    @SerialName("default_session_minutes") val defaultSessionMinutes: Int? = null,
    @SerialName("narration_style") val narrationStyle: String? = null,
    @SerialName("narration_speed") val narrationSpeed: Float? = null,
    @SerialName("preferred_content_mode") val preferredContentMode: String? = null,
    @SerialName("preferred_intensity") val preferredIntensity: String? = null,
) {
    companion object {
        fun fromDomain(update: ProfileUpdate): ProfileUpdateRequestDto = ProfileUpdateRequestDto(
            displayName = update.displayName,
            onboardingCompleted = update.onboardingCompleted,
            languageCode = update.languageCode,
            defaultSessionMinutes = update.defaultSessionMinutes,
            narrationStyle = update.narrationStyle?.key,
            narrationSpeed = update.narrationSpeed,
            preferredContentMode = update.preferredContentMode?.key,
            preferredIntensity = update.preferredIntensity?.key,
        )
    }
}

@Serializable
data class InterestUpdateRequestDto(
    val interests: List<String>,
)

@Serializable
data class InterestUpdateResponseDto(
    @SerialName("accepted_count") val acceptedCount: Int = 0,
    @SerialName("normalized_interests") val normalizedInterests: List<String> = emptyList(),
)

@Serializable
data class AccountDeletionResponseDto(
    val deleted: Boolean = true,
    val message: String = "",
)
