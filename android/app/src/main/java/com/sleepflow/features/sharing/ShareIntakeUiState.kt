package com.sleepflow.features.sharing

import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.SavedContentItem

data class ShareIntakeUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val savedItem: SavedContentItem? = null,
    val selectedCategory: ContentCategory = ContentCategory.GENERAL_KNOWLEDGE,
    val topicsInput: String = "",
    val influenceRecommendations: Boolean = false,
    val errorMessage: String? = null,
    val confirmed: Boolean = false,
)
