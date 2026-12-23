package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.SavedContentItem

interface SavedContentRepository {
    suspend fun ingestShared(
        sharedText: String?,
        url: String? = null,
        title: String? = null,
        influenceRecommendations: Boolean = false,
    ): AppResult<SavedContentItem>

    suspend fun saveSleepFlowStory(
        contentId: String,
        influenceRecommendations: Boolean = false,
    ): AppResult<SavedContentItem>

    suspend fun listSaved(limit: Int = 50): AppResult<List<SavedContentItem>>

    suspend fun updateSaved(
        savedId: String,
        title: String? = null,
        category: String? = null,
        topics: List<String>? = null,
        influenceRecommendations: Boolean? = null,
        userConfirmedTopics: Boolean? = null,
    ): AppResult<SavedContentItem>

    suspend fun deleteSaved(savedId: String): AppResult<Unit>
}
