package com.sleepflow.features.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.domain.repository.AutomationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ExhaustedModeViewModel(
    private val automationRepository: AutomationRepository,
    private val autoRunOnStart: Boolean = false,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExhaustedModeUiState())
    val uiState: StateFlow<ExhaustedModeUiState> = _uiState.asStateFlow()

    init {
        loadStatus(triggerAutoRun = autoRunOnStart)
    }

    fun loadStatus(triggerAutoRun: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = automationRepository.getStatus()) {
                is AppResult.Success -> {
                    val status = result.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            exhaustedModeEnabled = status.preferences.exhaustedModeEnabled,
                            automationMode = status.preferences.automationMode,
                            autoHandoffYoutube = status.preferences.autoHandoffYoutube,
                            youtubeLiveSearchAvailable = status.youtubeLiveSearchAvailable,
                            setupHint = status.setupHint,
                            topTopics = status.topTopics,
                            avoidedTopics = status.avoidedTopics,
                            recentEvents = status.recentEvents,
                        )
                    }
                    if (triggerAutoRun) {
                        executeAutoPick()
                    }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun toggleExhaustedMode(enabled: Boolean) {
        if (!enabled) {
            stopExhaustedMode()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
            when (val result = automationRepository.updatePreferences(exhaustedModeEnabled = true)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            exhaustedModeEnabled = result.data.exhaustedModeEnabled,
                            automationMode = result.data.automationMode,
                            statusMessage = "Exhausted Mode is ON — finding your best match...",
                        )
                    }
                    executeAutoPick()
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(errorMessage = result.message)
                }
            }
        }
    }

    fun selectMode(mode: AutomationMode) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            when (val result = automationRepository.updatePreferences(automationMode = mode)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        automationMode = result.data.automationMode,
                        statusMessage = "Mode set to ${result.data.automationMode.displayName}.",
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(errorMessage = result.message)
                }
            }
        }
    }

    fun executeAutoPick(confirmHandoff: Boolean = false) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearching = true,
                    errorMessage = null,
                    statusMessage = null,
                    pendingHandoffUrl = null,
                )
            }
            when (
                val result = automationRepository.executeAutoPick(
                    selectedContentId = if (confirmHandoff) state.selectedPick?.contentId else null,
                    excludeContentIds = if (confirmHandoff) emptyList() else state.excludedIds,
                    confirmHandoff = confirmHandoff,
                )
            ) {
                is AppResult.Success -> {
                    val exec = result.data
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchQuery = exec.searchQuery,
                            selectedPick = exec.selectedPick,
                            alternatives = exec.alternatives,
                            requiresConfirmation = exec.requiresConfirmation,
                            youtubeLiveSearchAvailable = exec.youtubeLiveSearchAvailable,
                            disclosure = exec.disclosure,
                            setupHint = exec.setupHint,
                            pendingHandoffUrl = if (exec.shouldAutoOpenHandoff) exec.handoffUrl else null,
                            statusMessage = if (exec.requiresConfirmation) {
                                "Ready for your tap — confirm to open on YouTube."
                            } else {
                                "Picked your best match: ${exec.selectedPick.title}"
                            },
                        )
                    }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isSearching = false, errorMessage = result.message)
                }
            }
        }
    }

    fun pickAnother() {
        val currentId = _uiState.value.selectedPick?.contentId
        if (!currentId.isNullOrBlank()) {
            _uiState.update { it.copy(excludedIds = (it.excludedIds + currentId).distinct()) }
        }
        executeAutoPick(confirmHandoff = false)
    }

    fun confirmSelectedHandoff() {
        executeAutoPick(confirmHandoff = true)
    }

    fun consumePendingHandoffUrl() {
        _uiState.update { it.copy(pendingHandoffUrl = null) }
    }

    fun stopExhaustedMode() {
        viewModelScope.launch {
            when (val result = automationRepository.stopExhaustedMode()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        exhaustedModeEnabled = false,
                        requiresConfirmation = false,
                        pendingHandoffUrl = null,
                        statusMessage = result.data,
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(errorMessage = result.message)
                }
            }
        }
    }

    class Factory(
        private val automationRepository: AutomationRepository,
        private val autoRunOnStart: Boolean = false,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ExhaustedModeViewModel(automationRepository, autoRunOnStart) as T
    }
}
