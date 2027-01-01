package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.dsa.BanditPickResult
import com.sleepflow.core.dsa.BedtimeLogicEngine
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepArcPlan
import com.sleepflow.domain.model.SleepArcTelemetry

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

    suspend fun buildSleepArc(
        targetDurationMinutes: Int = 45,
        calmnessSlope: String = "balanced",
        seedTopic: String? = null,
    ): AppResult<SleepArcPlan> = AppResult.Success(
        SleepArcPlan(
            slots = emptyList(),
            telemetry = SleepArcTelemetry(
                algorithm = "0/1 Knapsack DP + Monotonic Calm-Descent",
                complexity = "O(N * W)",
                candidatesConsidered = 0,
                dpStatesEvaluated = 0,
                targetDurationMinutes = targetDurationMinutes,
                plannedDurationMinutes = 0,
                utilizationRatio = 0f,
                arcSmoothnessScore = 0f,
            ),
            summary = "Connect to optimize your personalized arc.",
        ),
    )

    suspend fun banditPick(
        context: String = "late_night",
        explorationTemperature: Float = 0.35f,
    ): AppResult<BanditPickResult> = AppResult.Success(
        BedtimeLogicEngine.evaluateLocalBandit(context, explorationTemperature),
    )
}
