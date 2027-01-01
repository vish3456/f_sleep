package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.EveningRhythmInsights
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepSessionSummary

interface SessionRepository {
    suspend fun createSession(
        configuredDurationMinutes: Int,
        contentMode: ContentMode? = null,
        idempotencyKey: String? = null,
    ): AppResult<SleepSessionSummary>

    suspend fun listSessions(limit: Int = 20): AppResult<List<SleepSessionSummary>>

    suspend fun getInsights(): AppResult<EveningRhythmInsights> =
        AppResult.Success(EveningRhythmInsights())

    suspend fun updateSession(
        sessionId: String,
        configuredDurationMinutes: Int? = null,
        currentStage: SessionStage? = null,
    ): AppResult<SleepSessionSummary>

    suspend fun completeSession(
        sessionId: String,
        completionStatus: String = "completed",
        reason: String? = null,
    ): AppResult<SleepSessionSummary>

    suspend fun recordEvent(
        sessionId: String,
        eventType: String,
        contentId: String? = null,
    ): AppResult<Unit>
}
