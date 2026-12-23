package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.FeedbackCreateRequestDto
import com.sleepflow.data.remote.dto.RecommendationRequestDto
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.RecommendationRepository
import retrofit2.HttpException

class RecommendationRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : RecommendationRepository {

    override suspend fun getQueue(
        sessionStage: SessionStage,
        contentMode: ContentMode?,
        limit: Int,
        excludeContentIds: List<String>,
    ): AppResult<List<RecommendedStory>> = withSingleRefresh {
        api.getRecommendations(
            RecommendationRequestDto(
                sessionStage = sessionStage.key,
                contentMode = contentMode?.key,
                limit = limit,
                excludeContentIds = excludeContentIds,
                includeChunks = true,
            ),
        ).items.map { it.toDomain() }
    }

    override suspend fun getNext(
        sessionStage: SessionStage,
        contentMode: ContentMode?,
        excludeContentIds: List<String>,
    ): AppResult<RecommendedStory> = withSingleRefresh {
        api.getNextRecommendation(
            sessionStage = sessionStage.key,
            contentMode = contentMode?.key,
            excludeContentIds = excludeContentIds,
        ).toDomain()
    }

    override suspend fun submitFeedback(
        contentId: String,
        feedbackType: FeedbackType,
        rating: Int?,
    ): AppResult<Unit> = withSingleRefresh {
        api.submitFeedback(
            FeedbackCreateRequestDto(
                contentId = contentId,
                feedbackType = feedbackType.key,
                rating = rating,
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
