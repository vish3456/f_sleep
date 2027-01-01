package com.sleepflow.features.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.repository.SessionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState(isLoading = true))
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        loadHistory()
    }

    fun loadHistory() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val sessionsResult = sessionRepository.listSessions(limit = 25)
            val insightsResult = sessionRepository.getInsights()
            val insights = (insightsResult as? AppResult.Success)?.data
            when (sessionsResult) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        sessions = sessionsResult.data,
                        insights = insights,
                        isLoading = false,
                        errorMessage = null,
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(
                        insights = insights,
                        isLoading = false,
                        errorMessage = sessionsResult.message,
                    )
                }
            }
        }
    }

    class Factory(
        private val sessionRepository: SessionRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HistoryViewModel(sessionRepository) as T
    }
}
