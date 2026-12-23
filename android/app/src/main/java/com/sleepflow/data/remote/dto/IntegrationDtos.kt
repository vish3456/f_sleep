package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.ProviderAuthorizeResult
import com.sleepflow.domain.model.ProviderDiscoveredItem
import com.sleepflow.domain.model.ProviderIntegration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProviderIntegrationItemDto(
    val provider: String,
    @SerialName("display_name") val displayName: String,
    val category: String,
    val description: String,
    @SerialName("auth_type") val authType: String,
    @SerialName("playback_mode") val playbackMode: String,
    val capabilities: List<String> = emptyList(),
    val limitations: List<String> = emptyList(),
    @SerialName("is_configured") val isConfigured: Boolean = false,
    @SerialName("supports_connect") val supportsConnect: Boolean = true,
    @SerialName("setup_hint") val setupHint: String? = null,
    @SerialName("connection_status") val connectionStatus: String = "not_connected",
    @SerialName("display_label") val displayLabel: String? = null,
    @SerialName("feed_url") val feedUrl: String? = null,
    val scopes: List<String> = emptyList(),
) {
    fun toDomain(): ProviderIntegration = ProviderIntegration(
        provider = provider,
        displayName = displayName,
        category = category,
        description = description,
        authType = authType,
        playbackMode = playbackMode,
        capabilities = capabilities,
        limitations = limitations,
        isConfigured = isConfigured,
        supportsConnect = supportsConnect,
        setupHint = setupHint,
        connectionStatus = connectionStatus,
        displayLabel = displayLabel,
        feedUrl = feedUrl,
        scopes = scopes,
    )
}

@Serializable
data class ProviderListResponseDto(
    val items: List<ProviderIntegrationItemDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class ProviderAuthorizeRequestDto(
    @SerialName("feed_url") val feedUrl: String? = null,
    @SerialName("display_label") val displayLabel: String? = null,
)

@Serializable
data class ProviderAuthorizeResponseDto(
    val provider: String,
    val status: String,
    val message: String,
    @SerialName("authorization_url") val authorizationUrl: String? = null,
    @SerialName("display_label") val displayLabel: String? = null,
    @SerialName("feed_url") val feedUrl: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
) {
    fun toDomain(): ProviderAuthorizeResult = ProviderAuthorizeResult(
        provider = provider,
        status = status,
        message = message,
        authorizationUrl = authorizationUrl,
        displayLabel = displayLabel,
        feedUrl = feedUrl,
        episodeCount = episodeCount,
    )
}

@Serializable
data class ProviderDisconnectResponseDto(
    val provider: String,
    val disconnected: Boolean,
    val message: String,
)

@Serializable
data class ProviderDiscoverRequestDto(
    val query: String? = null,
    val limit: Int = 10,
)

@Serializable
data class ProviderDiscoveredItemDto(
    val provider: String,
    @SerialName("provider_content_id") val providerContentId: String,
    val title: String,
    val description: String? = null,
    @SerialName("content_type") val contentType: String = "podcast",
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    val creator: String? = null,
    @SerialName("external_url") val externalUrl: String? = null,
    @SerialName("audio_url") val audioUrl: String? = null,
    @SerialName("playback_capability") val playbackCapability: String = "external_handoff",
) {
    fun toDomain(): ProviderDiscoveredItem = ProviderDiscoveredItem(
        provider = provider,
        providerContentId = providerContentId,
        title = title,
        description = description,
        contentType = contentType,
        durationSeconds = durationSeconds,
        creator = creator,
        externalUrl = externalUrl,
        audioUrl = audioUrl,
        playbackCapability = playbackCapability,
    )
}

@Serializable
data class ProviderDiscoverResponseDto(
    val provider: String,
    val items: List<ProviderDiscoveredItemDto> = emptyList(),
    val total: Int = 0,
)
