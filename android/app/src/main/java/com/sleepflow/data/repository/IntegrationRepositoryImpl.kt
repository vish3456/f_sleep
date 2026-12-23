package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.ProviderAuthorizeRequestDto
import com.sleepflow.data.remote.dto.ProviderDiscoverRequestDto
import com.sleepflow.domain.model.ProviderAuthorizeResult
import com.sleepflow.domain.model.ProviderDiscoveredItem
import com.sleepflow.domain.model.ProviderIntegration
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.IntegrationRepository
import retrofit2.HttpException

class IntegrationRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : IntegrationRepository {

    override suspend fun listIntegrations(): AppResult<List<ProviderIntegration>> =
        withSingleRefresh {
            api.listIntegrations().items.map { it.toDomain() }
        }

    override suspend fun authorizeProvider(
        provider: String,
        feedUrl: String?,
        displayLabel: String?,
    ): AppResult<ProviderAuthorizeResult> = withSingleRefresh {
        api.authorizeProvider(
            provider = provider,
            request = ProviderAuthorizeRequestDto(
                feedUrl = feedUrl,
                displayLabel = displayLabel,
            ),
        ).toDomain()
    }

    override suspend fun discoverContent(
        provider: String,
        query: String?,
        limit: Int,
    ): AppResult<List<ProviderDiscoveredItem>> = withSingleRefresh {
        api.discoverProviderContent(
            provider = provider,
            request = ProviderDiscoverRequestDto(query = query, limit = limit),
        ).items.map { it.toDomain() }
    }

    override suspend fun disconnectProvider(provider: String): AppResult<String> =
        withSingleRefresh {
            api.disconnectProvider(provider).message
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
