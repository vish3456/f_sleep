package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.dsa.BanditPickResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.local.OfflineCacheStore
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.BanditPickRequestDto
import com.sleepflow.data.remote.dto.FeedbackCreateRequestDto
import com.sleepflow.data.remote.dto.RecommendationRequestDto
import com.sleepflow.data.remote.dto.SleepArcRequestDto
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.FeedbackType
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepArcPlan
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.RecommendationRepository
import java.io.IOException
import retrofit2.HttpException

class RecommendationRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
    private val offlineCacheStore: OfflineCacheStore? = null,
) : RecommendationRepository {

    override suspend fun getQueue(
        sessionStage: SessionStage,
        contentMode: ContentMode?,
        limit: Int,
        excludeContentIds: List<String>,
    ): AppResult<List<RecommendedStory>> {
        val result = withSingleRefresh {
            api.getRecommendations(
                RecommendationRequestDto(
                    sessionStage = sessionStage.key,
                    contentMode = contentMode?.key,
                    limit = limit,
                    excludeContentIds = excludeContentIds,
                    includeChunks = true,
                ),
            ).items.map { it.toDomain() }.also { items ->
                if (items.isNotEmpty()) {
                    val existing = offlineCacheStore?.loadRecommendedQueue().orEmpty()
                    val merged = (items + existing).distinctBy { it.content.contentId }
                    offlineCacheStore?.saveRecommendedQueue(merged)
                }
            }
        }
        if (result is AppResult.Error && result.cause is IOException) {
            val cached = offlineCacheStore?.loadRecommendedQueue().orEmpty()
                .filterNot { it.content.contentId in excludeContentIds }
            if (cached.isNotEmpty()) return AppResult.Success(cached.take(limit))
        }
        return result
    }

    override suspend fun getNext(
        sessionStage: SessionStage,
        contentMode: ContentMode?,
        excludeContentIds: List<String>,
    ): AppResult<RecommendedStory> {
        val result = withSingleRefresh {
            api.getNextRecommendation(
                sessionStage = sessionStage.key,
                contentMode = contentMode?.key,
                excludeContentIds = excludeContentIds,
            ).toDomain().also { story ->
                val existing = offlineCacheStore?.loadRecommendedQueue().orEmpty()
                val merged = (listOf(story) + existing).distinctBy { it.content.contentId }
                offlineCacheStore?.saveRecommendedQueue(merged)
            }
        }
        if (result is AppResult.Error && result.cause is IOException) {
            val cached = offlineCacheStore?.loadRecommendedQueue().orEmpty()
                .firstOrNull { it.content.contentId !in excludeContentIds }
            if (cached != null) return AppResult.Success(cached)
        }
        return result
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

    override suspend fun buildSleepArc(
        targetDurationMinutes: Int,
        calmnessSlope: String,
        seedTopic: String?,
    ): AppResult<SleepArcPlan> = withSingleRefresh {
        api.buildSleepArc(
            SleepArcRequestDto(
                targetDurationMinutes = targetDurationMinutes,
                calmnessSlope = calmnessSlope,
                seedTopic = seedTopic,
                includeChunks = true,
            ),
        ).toDomain()
    }

    override suspend fun banditPick(
        context: String,
        explorationTemperature: Float,
    ): AppResult<BanditPickResult> = withSingleRefresh {
        api.banditPick(
            BanditPickRequestDto(
                context = context,
                explorationTemperature = explorationTemperature,
                includeChunks = false,
            ),
        ).toDomain()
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
