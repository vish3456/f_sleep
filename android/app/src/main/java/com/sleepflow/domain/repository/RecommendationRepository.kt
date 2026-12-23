package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage

interface RecommendationRepository {
    suspend fun getQueue(
        sessionStage: SessionStage = SessionStage.BEGINNING,
        contentMode: ContentMode? = null,
        limit: Int = 5,
        excludeContentIds: List<String> = emptyList(),
    ): AppResult<List<RecommendedStory>>

    suspend fun getNext(
        sessionStage: SessionStage = SessionStage.BEGINNING,
        contentMode: ContentMode? = null,
        excludeContentIds: List<String> = emptyList(),
    ): AppResult<RecommendedStory>

    suspend fun submitFeedback(
        contentId: String,
        feedbackType: FeedbackType,
        rating: Int? = null,
    ): AppResult<Unit>
}
