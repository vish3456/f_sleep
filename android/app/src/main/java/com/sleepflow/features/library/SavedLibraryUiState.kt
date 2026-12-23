package com.sleepflow.features.library

import com.sleepflow.domain.model.SavedContentItem

data class SavedLibraryUiState(
    val items: List<SavedContentItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
