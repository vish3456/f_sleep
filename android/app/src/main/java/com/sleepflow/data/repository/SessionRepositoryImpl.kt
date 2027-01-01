package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.SessionCompleteRequestDto
import com.sleepflow.data.remote.dto.SessionCreateRequestDto
import com.sleepflow.data.remote.dto.SessionEventCreateRequestDto
import com.sleepflow.data.remote.dto.SessionUpdateRequestDto
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.EveningRhythmInsights
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepSessionSummary
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.SessionRepository
import retrofit2.HttpException

class SessionRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : SessionRepository {

    override suspend fun createSession(
        configuredDurationMinutes: Int,
        contentMode: ContentMode?,
        idempotencyKey: String?,
    ): AppResult<SleepSessionSummary> = withSingleRefresh {
        api.createSession(
            request = SessionCreateRequestDto(
                configuredDurationMinutes = configuredDurationMinutes,
                contentMode = contentMode?.key,
            ),
            idempotencyKey = idempotencyKey,
        ).session.toDomain()
    }

    override suspend fun listSessions(limit: Int): AppResult<List<SleepSessionSummary>> =
        withSingleRefresh {
            api.listSessions(limit = limit).items.map { it.toDomain() }
        }

    override suspend fun getInsights(): AppResult<EveningRhythmInsights> =
        withSingleRefresh {
            api.getSessionInsights().toDomain()
        }

    override suspend fun updateSession(
        sessionId: String,
        configuredDurationMinutes: Int?,
        currentStage: SessionStage?,
    ): AppResult<SleepSessionSummary> = withSingleRefresh {
        api.updateSession(
            sessionId = sessionId,
            request = SessionUpdateRequestDto(
                configuredDurationMinutes = configuredDurationMinutes,
                currentStage = currentStage?.key,
            ),
        ).session.toDomain()
    }

    override suspend fun completeSession(
        sessionId: String,
        completionStatus: String,
        reason: String?,
    ): AppResult<SleepSessionSummary> = withSingleRefresh {
        api.completeSession(
            sessionId = sessionId,
            request = SessionCompleteRequestDto(
                completionStatus = completionStatus,
                reason = reason,
            ),
        ).session.toDomain()
    }

    override suspend fun recordEvent(
        sessionId: String,
        eventType: String,
        contentId: String?,
    ): AppResult<Unit> = withSingleRefresh {
        api.recordSessionEvent(
            sessionId = sessionId,
            request = SessionEventCreateRequestDto(
                eventType = eventType,
                contentId = contentId,
            ),
        )
    }

    private suspend fun <T> withSingleRefresh(block: suspend () -> T): AppResult<T> {
        return try {
            AppResult.Success(block())
        } catch (exc: HttpException) {
            if (exc.code() == 401) {
                when (authRepository.refreshSession()) {
                    is AppResult.Success -> {
                        try {
                            AppResult.Success(block())
                        } catch (retryExc: Exception) {
                            AppResult.Error(ApiErrorParser.messageFor(retryExc), retryExc)
                        }
                    }

                    is AppResult.Error -> {
                        AppResult.Error("Your session has expired. Please sign in again.", exc)
                    }
                }
            } else {
                AppResult.Error(ApiErrorParser.messageFor(exc), exc)
            }
        } catch (exc: Exception) {
            AppResult.Error(ApiErrorParser.messageFor(exc), exc)
        }
    }
}
