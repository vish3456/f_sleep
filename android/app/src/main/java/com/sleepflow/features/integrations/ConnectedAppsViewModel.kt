package com.sleepflow.features.integrations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.repository.IntegrationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ConnectedAppsViewModel(
    private val integrationRepository: IntegrationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConnectedAppsUiState())
    val uiState: StateFlow<ConnectedAppsUiState> = _uiState.asStateFlow()

    init {
        loadProviders()
    }

    fun loadProviders() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = integrationRepository.listIntegrations()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isLoading = false, providers = result.data)
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun connectRssFeed(feedUrl: String, displayLabel: String?) {
        val cleaned = feedUrl.trim()
        if (cleaned.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a valid public https:// RSS feed URL.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            when (
                val result = integrationRepository.authorizeProvider(
                    provider = "rss_podcast",
                    feedUrl = cleaned,
                    displayLabel = displayLabel?.trim()?.takeIf { it.isNotBlank() },
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = result.data.message)
                    }
                    loadProviders()
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = result.message)
                }
            }
        }
    }

    fun connectOAuthProvider(provider: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    statusMessage = null,
                    pendingOAuthUrl = null,
                )
            }
            when (val result = integrationRepository.authorizeProvider(provider = provider)) {
                is AppResult.Success -> {
                    val authUrl = result.data.authorizationUrl
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingOAuthUrl = authUrl,
                            statusMessage = result.data.message,
                        )
                    }
                    if (authUrl == null) {
                        loadProviders()
                    }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = result.message)
                }
            }
        }
    }

    fun consumePendingOAuthUrl() {
        _uiState.update { it.copy(pendingOAuthUrl = null) }
    }

    fun discoverEpisodes(provider: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            when (val result = integrationRepository.discoverContent(provider = provider, limit = 8)) {
                is AppResult.Success -> _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        discoveredEpisodes = state.discoveredEpisodes + (provider to result.data),
                        statusMessage = if (result.data.isEmpty()) {
                            "No episodes found in this feed yet."
                        } else {
                            "Loaded ${result.data.size} episodes."
                        },
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = result.message)
                }
            }
        }
    }

    fun disconnect(provider: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            when (val result = integrationRepository.disconnectProvider(provider)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            discoveredEpisodes = state.discoveredEpisodes - provider,
                            statusMessage = result.data,
                        )
                    }
                    loadProviders()
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = result.message)
                }
            }
        }
    }

    class Factory(
        private val integrationRepository: IntegrationRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ConnectedAppsViewModel(integrationRepository) as T
        }
    }
}
