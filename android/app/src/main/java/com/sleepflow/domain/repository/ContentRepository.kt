package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.GeneratedStoryResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.StoryVideo

interface ContentRepository {
    suspend fun generateStory(
        topic: String? = null,
        categoryKey: String? = null,
        narrationStyle: NarrationStyle? = null,
        sessionStage: SessionStage = SessionStage.BEGINNING,
        allowCache: Boolean = true,
        excludeContentIds: List<String> = emptyList(),
        excludeTitles: List<String> = emptyList(),
    ): AppResult<GeneratedStoryResult>

    suspend fun listContent(limit: Int = 20): AppResult<List<ContentItem>>

    suspend fun generateStoryVideo(
        contentId: String,
        renderMode: String = "auto",
        aspectRatio: String = "16:9",
    ): AppResult<StoryVideo>

    suspend fun getStoryVideo(contentId: String): AppResult<StoryVideo>

    suspend fun fetchStoryVideoSceneImage(
        contentId: String,
        chunkIndex: Int,
    ): AppResult<ByteArray>
}
