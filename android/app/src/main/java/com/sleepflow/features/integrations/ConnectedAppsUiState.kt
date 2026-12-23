package com.sleepflow.features.integrations

import com.sleepflow.domain.model.ProviderDiscoveredItem
import com.sleepflow.domain.model.ProviderIntegration

data class ConnectedAppsUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val providers: List<ProviderIntegration> = emptyList(),
    val discoveredEpisodes: Map<String, List<ProviderDiscoveredItem>> = emptyMap(),
    val pendingOAuthUrl: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
