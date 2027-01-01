package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.ContentGenerateRequestDto
import com.sleepflow.data.remote.dto.StoryVideoGenerateRequestDto
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.StoryVideo
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ContentRepository
import retrofit2.HttpException

class ContentRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : ContentRepository {

    override suspend fun generateStory(
        topic: String?,
        categoryKey: String?,
        narrationStyle: NarrationStyle?,
        sessionStage: SessionStage,
        allowCache: Boolean,
        excludeContentIds: List<String>,
        excludeTitles: List<String>,
    ): AppResult<GeneratedStoryResult> = withSingleRefresh {
        api.generateContent(
            ContentGenerateRequestDto(
                topic = topic?.trim()?.ifEmpty { null },
                category = categoryKey,
                contentType = "story",
                narrationStyle = narrationStyle?.key,
                sessionStage = sessionStage.key,
                allowCache = allowCache,
                excludeContentIds = excludeContentIds,
                excludeTitles = excludeTitles,
            ),
        ).toDomain()
    }

    override suspend fun listContent(limit: Int): AppResult<List<ContentItem>> = withSingleRefresh {
        api.listContent(limit = limit).items.map { it.toDomain() }
    }

    override suspend fun generateStoryVideo(
        contentId: String,
        renderMode: String,
        aspectRatio: String,
    ): AppResult<StoryVideo> = withSingleRefresh {
        api.generateStoryVideo(
            contentId = contentId,
            request = StoryVideoGenerateRequestDto(
                renderMode = renderMode,
                aspectRatio = aspectRatio,
            ),
        ).toDomain()
    }

    override suspend fun getStoryVideo(contentId: String): AppResult<StoryVideo> =
        withSingleRefresh {
            api.getStoryVideo(contentId = contentId).toDomain()
        }

    override suspend fun fetchStoryVideoSceneImage(
        contentId: String,
        chunkIndex: Int,
    ): AppResult<ByteArray> = withSingleRefresh {
        api.getStoryVideoSceneImage(contentId = contentId, chunkIndex = chunkIndex).bytes()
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
