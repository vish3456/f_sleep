package com.sleepflow.features.intelligence

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.repository.IntelligenceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InterestIntelligenceViewModel(
    private val intelligenceRepository: IntelligenceRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InterestIntelligenceUiState(isLoading = true))
    val uiState: StateFlow<InterestIntelligenceUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = intelligenceRepository.getInterestProfile()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(profile = result.data, isLoading = false, errorMessage = null)
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun toggleAvoid(item: InterestProfileItem) {
        viewModelScope.launch {
            when (val result = intelligenceRepository.updateTopic(item.topic, isAvoided = !item.isAvoided)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            statusMessage = if (result.data.isAvoided) {
                                "Will avoid '${item.topic}' at bedtime."
                            } else {
                                "Allowed '${item.topic}' again."
                            },
                        )
                    }
                    loadProfile()
                }

                is AppResult.Error -> _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    fun resetProfile() {
        viewModelScope.launch {
            when (val result = intelligenceRepository.resetProfile()) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(statusMessage = "Inferred interest profile reset.") }
                    loadProfile()
                }

                is AppResult.Error -> _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    class Factory(
        private val intelligenceRepository: IntelligenceRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            InterestIntelligenceViewModel(intelligenceRepository) as T
    }
}
