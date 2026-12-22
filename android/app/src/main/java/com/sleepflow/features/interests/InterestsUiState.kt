package com.sleepflow.features.interests

data class InterestsUiState(
    val selectedKeys: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val saveCompleted: Boolean = false,
)
