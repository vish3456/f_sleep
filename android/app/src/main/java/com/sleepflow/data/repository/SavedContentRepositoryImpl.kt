package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.SavedContentCreateRequestDto
import com.sleepflow.data.remote.dto.SavedContentUpdateRequestDto
import com.sleepflow.data.remote.dto.SharedContentCreateRequestDto
import com.sleepflow.domain.model.SavedContentItem
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.SavedContentRepository
import retrofit2.HttpException

class SavedContentRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : SavedContentRepository {

    override suspend fun ingestShared(
        sharedText: String?,
        url: String?,
        title: String?,
        influenceRecommendations: Boolean,
    ): AppResult<SavedContentItem> = withSingleRefresh {
        api.submitSharedContent(
            SharedContentCreateRequestDto(
                sharedText = sharedText?.trim()?.ifEmpty { null },
                url = url?.trim()?.ifEmpty { null },
                title = title?.trim()?.ifEmpty { null },
                influenceRecommendations = influenceRecommendations,
            ),
        ).toDomain()
    }

    override suspend fun saveSleepFlowStory(
        contentId: String,
        influenceRecommendations: Boolean,
    ): AppResult<SavedContentItem> = withSingleRefresh {
        api.saveContentItem(
            SavedContentCreateRequestDto(
                contentId = contentId,
                influenceRecommendations = influenceRecommendations,
            ),
        ).toDomain()
    }

    override suspend fun listSaved(limit: Int): AppResult<List<SavedContentItem>> =
        withSingleRefresh {
            api.listSavedContent(limit = limit).items.map { it.toDomain() }
        }

    override suspend fun updateSaved(
        savedId: String,
        title: String?,
        category: String?,
        topics: List<String>?,
        influenceRecommendations: Boolean?,
        userConfirmedTopics: Boolean?,
    ): AppResult<SavedContentItem> = withSingleRefresh {
        api.updateSavedContent(
            savedId = savedId,
            request = SavedContentUpdateRequestDto(
                title = title,
                category = category,
                topics = topics,
                influenceRecommendations = influenceRecommendations,
                userConfirmedTopics = userConfirmedTopics,
            ),
        ).toDomain()
    }

    override suspend fun deleteSaved(savedId: String): AppResult<Unit> = withSingleRefresh {
        api.deleteSavedContent(savedId = savedId)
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
