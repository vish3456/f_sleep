package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ProviderAuthorizeResult
import com.sleepflow.domain.model.ProviderDiscoveredItem
import com.sleepflow.domain.model.ProviderIntegration

interface IntegrationRepository {
    suspend fun listIntegrations(): AppResult<List<ProviderIntegration>>
    suspend fun authorizeProvider(
        provider: String,
        feedUrl: String? = null,
        displayLabel: String? = null,
    ): AppResult<ProviderAuthorizeResult>

    suspend fun discoverContent(
        provider: String,
        query: String? = null,
        limit: Int = 10,
    ): AppResult<List<ProviderDiscoveredItem>>

    suspend fun disconnectProvider(provider: String): AppResult<String>
}
