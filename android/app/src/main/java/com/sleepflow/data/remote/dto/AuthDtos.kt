package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.AuthSession
import com.sleepflow.domain.model.AuthUser
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequestDto(
    val email: String,
    val password: String,
    @SerialName("display_name") val displayName: String? = null,
)

@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String,
)

@Serializable
data class RefreshTokenRequestDto(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class AuthUserDto(
    @SerialName("user_id") val userId: String,
    val email: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = false,
) {
    fun toDomain(): AuthUser = AuthUser(
        userId = userId,
        email = email,
        displayName = displayName,
        onboardingCompleted = onboardingCompleted,
    )
}

@Serializable
data class AuthTokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "bearer",
    @SerialName("expires_in") val expiresIn: Int = 1800,
    val user: AuthUserDto,
) {
    fun toDomain(): AuthSession = AuthSession(
        accessToken = accessToken,
        refreshToken = refreshToken,
        user = user.toDomain(),
    )
}
