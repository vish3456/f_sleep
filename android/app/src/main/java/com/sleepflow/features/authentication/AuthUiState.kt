package com.sleepflow.features.authentication

data class AuthUiState(
    val isSignUpMode: Boolean = true,
    val displayName: String = "",
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val authenticatedOnboardingCompleted: Boolean? = null,
)
