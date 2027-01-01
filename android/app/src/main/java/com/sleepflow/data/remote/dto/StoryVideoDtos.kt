package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.StoryVideo
import com.sleepflow.domain.model.StoryVideoScene
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StoryVideoSceneDto(
    @SerialName("chunk_index") val chunkIndex: Int,
    @SerialName("scene_title") val sceneTitle: String,
    val caption: String,
    @SerialName("visual_prompt") val visualPrompt: String,
    val atmosphere: String,
    val palette: List<String> = emptyList(),
    @SerialName("motion_style") val motionStyle: String = "slow_drift",
    @SerialName("duration_seconds") val durationSeconds: Int = 60,
    @SerialName("image_url") val imageUrl: String? = null,
) {
    fun toDomain(): StoryVideoScene = StoryVideoScene(
        chunkIndex = chunkIndex,
        sceneTitle = sceneTitle,
        caption = caption,
        visualPrompt = visualPrompt,
        atmosphere = atmosphere,
        palette = palette,
        motionStyle = motionStyle,
        durationSeconds = durationSeconds,
        imageUrl = imageUrl,
    )
}

@Serializable
data class StoryVideoGenerateRequestDto(
    @SerialName("render_mode") val renderMode: String = "auto",
    @SerialName("aspect_ratio") val aspectRatio: String = "16:9",
    @SerialName("force_regenerate") val forceRegenerate: Boolean = false,
)

@Serializable
data class StoryVideoResponseDto(
    @SerialName("video_id") val videoId: String,
    @SerialName("content_id") val contentId: String,
    val title: String,
    @SerialName("language_code") val languageCode: String = "en",
    val provider: String = "ambient_cinema",
    @SerialName("model_name") val modelName: String = "",
    @SerialName("render_mode") val renderMode: String = "ambient_cinema",
    val status: String = "ready",
    @SerialName("aspect_ratio") val aspectRatio: String = "16:9",
    @SerialName("total_duration_seconds") val totalDurationSeconds: Int = 60,
    @SerialName("video_url") val videoUrl: String? = null,
    @SerialName("stream_url") val streamUrl: String? = null,
    val scenes: List<StoryVideoSceneDto> = emptyList(),
    val disclosure: String? = null,
) {
    fun toDomain(): StoryVideo = StoryVideo(
        videoId = videoId,
        contentId = contentId,
        title = title,
        languageCode = languageCode,
        provider = provider,
        modelName = modelName,
        renderMode = renderMode,
        status = status,
        aspectRatio = aspectRatio,
        totalDurationSeconds = totalDurationSeconds,
        videoUrl = videoUrl,
        streamUrl = streamUrl,
        scenes = scenes.map { it.toDomain() },
        disclosure = disclosure,
    )
}
