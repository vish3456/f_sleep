package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.AutomationCandidate
import com.sleepflow.domain.model.AutomationEventItem
import com.sleepflow.domain.model.AutomationExecutionResult
import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.domain.model.AutomationPreferences
import com.sleepflow.domain.model.AutomationStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AutomationPreferencesDto(
    @SerialName("exhausted_mode_enabled") val exhaustedModeEnabled: Boolean = false,
    @SerialName("automation_mode") val automationMode: String = "smart_hybrid",
    @SerialName("preferred_provider") val preferredProvider: String = "youtube",
    @SerialName("auto_handoff_youtube") val autoHandoffYoutube: Boolean = true,
    @SerialName("max_video_duration_minutes") val maxVideoDurationMinutes: Int = 45,
    @SerialName("allow_native_fallback") val allowNativeFallback: Boolean = true,
) {
    fun toDomain(): AutomationPreferences = AutomationPreferences(
        exhaustedModeEnabled = exhaustedModeEnabled,
        automationMode = AutomationMode.fromWire(automationMode),
        preferredProvider = preferredProvider,
        autoHandoffYoutube = autoHandoffYoutube,
        maxVideoDurationMinutes = maxVideoDurationMinutes,
        allowNativeFallback = allowNativeFallback,
    )
}

@Serializable
data class AutomationPreferencesUpdateRequestDto(
    @SerialName("exhausted_mode_enabled") val exhaustedModeEnabled: Boolean? = null,
    @SerialName("automation_mode") val automationMode: String? = null,
    @SerialName("preferred_provider") val preferredProvider: String? = null,
    @SerialName("auto_handoff_youtube") val autoHandoffYoutube: Boolean? = null,
    @SerialName("max_video_duration_minutes") val maxVideoDurationMinutes: Int? = null,
    @SerialName("allow_native_fallback") val allowNativeFallback: Boolean? = null,
)

@Serializable
data class AutomationCandidateDto(
    val provider: String,
    @SerialName("content_id") val contentId: String,
    val title: String,
    val description: String? = null,
    val creator: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    @SerialName("external_url") val externalUrl: String? = null,
    @SerialName("playback_capability") val playbackCapability: String = "external_handoff",
    @SerialName("source_origin") val sourceOrigin: String = "youtube_smart_search",
    val score: Float = 0f,
    @SerialName("match_percent") val matchPercent: Int = 0,
    val reason: String = "",
    val topics: List<String> = emptyList(),
) {
    fun toDomain(): AutomationCandidate = AutomationCandidate(
        provider = provider,
        contentId = contentId,
        title = title,
        description = description,
        creator = creator,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        externalUrl = externalUrl,
        playbackCapability = playbackCapability,
        sourceOrigin = sourceOrigin,
        score = score,
        matchPercent = matchPercent,
        reason = reason,
        topics = topics,
    )
}

@Serializable
data class AutomationExecuteRequestDto(
    val trigger: String = "exhausted_mode",
    @SerialName("custom_hint") val customHint: String? = null,
    @SerialName("selected_content_id") val selectedContentId: String? = null,
    @SerialName("exclude_content_ids") val excludeContentIds: List<String> = emptyList(),
    @SerialName("confirm_handoff") val confirmHandoff: Boolean = false,
)

@Serializable
data class AutomationExecuteResponseDto(
    @SerialName("event_id") val eventId: String,
    val status: String,
    @SerialName("automation_mode") val automationMode: String,
    @SerialName("should_auto_open_handoff") val shouldAutoOpenHandoff: Boolean,
    @SerialName("requires_confirmation") val requiresConfirmation: Boolean,
    @SerialName("search_query") val searchQuery: String,
    @SerialName("selected_pick") val selectedPick: AutomationCandidateDto,
    val alternatives: List<AutomationCandidateDto> = emptyList(),
    @SerialName("handoff_url") val handoffUrl: String? = null,
    @SerialName("youtube_live_search_available") val youtubeLiveSearchAvailable: Boolean = false,
    val disclosure: String = "",
    @SerialName("setup_hint") val setupHint: String? = null,
) {
    fun toDomain(): AutomationExecutionResult = AutomationExecutionResult(
        eventId = eventId,
        status = status,
        automationMode = AutomationMode.fromWire(automationMode),
        shouldAutoOpenHandoff = shouldAutoOpenHandoff,
        requiresConfirmation = requiresConfirmation,
        searchQuery = searchQuery,
        selectedPick = selectedPick.toDomain(),
        alternatives = alternatives.map { it.toDomain() },
        handoffUrl = handoffUrl,
        youtubeLiveSearchAvailable = youtubeLiveSearchAvailable,
        disclosure = disclosure,
        setupHint = setupHint,
    )
}

@Serializable
data class AutomationEventItemDto(
    @SerialName("event_id") val eventId: String,
    @SerialName("automation_mode") val automationMode: String,
    val trigger: String,
    @SerialName("search_query") val searchQuery: String? = null,
    @SerialName("selected_provider") val selectedProvider: String? = null,
    @SerialName("selected_title") val selectedTitle: String? = null,
    @SerialName("handoff_url") val handoffUrl: String? = null,
    val status: String,
    val reason: String? = null,
    @SerialName("created_at") val createdAt: String,
) {
    fun toDomain(): AutomationEventItem = AutomationEventItem(
        eventId = eventId,
        automationMode = AutomationMode.fromWire(automationMode),
        trigger = trigger,
        searchQuery = searchQuery,
        selectedProvider = selectedProvider,
        selectedTitle = selectedTitle,
        handoffUrl = handoffUrl,
        status = status,
        reason = reason,
        createdAt = createdAt,
    )
}

@Serializable
data class AutomationStatusResponseDto(
    val preferences: AutomationPreferencesDto,
    @SerialName("youtube_live_search_available") val youtubeLiveSearchAvailable: Boolean = false,
    @SerialName("youtube_oauth_connected") val youtubeOauthConnected: Boolean = false,
    @SerialName("setup_hint") val setupHint: String? = null,
    @SerialName("top_topics") val topTopics: List<String> = emptyList(),
    @SerialName("avoided_topics") val avoidedTopics: List<String> = emptyList(),
    @SerialName("last_event") val lastEvent: AutomationEventItemDto? = null,
    @SerialName("recent_events") val recentEvents: List<AutomationEventItemDto> = emptyList(),
) {
    fun toDomain(): AutomationStatus = AutomationStatus(
        preferences = preferences.toDomain(),
        youtubeLiveSearchAvailable = youtubeLiveSearchAvailable,
        youtubeOauthConnected = youtubeOauthConnected,
        setupHint = setupHint,
        topTopics = topTopics,
        avoidedTopics = avoidedTopics,
        lastEvent = lastEvent?.toDomain(),
        recentEvents = recentEvents.map { it.toDomain() },
    )
}

@Serializable
data class AutomationStopResponseDto(
    @SerialName("exhausted_mode_enabled") val exhaustedModeEnabled: Boolean = false,
    @SerialName("event_id") val eventId: String,
    val status: String,
    val message: String,
)
