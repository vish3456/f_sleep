package com.sleepflow.features.interests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InterestsViewModel(
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InterestsUiState())
    val uiState: StateFlow<InterestsUiState> = _uiState.asStateFlow()

    init {
        loadExistingInterests()
    }

    private fun loadExistingInterests() {
        viewModelScope.launch {
            when (val result = profileRepository.getProfile()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        selectedKeys = result.data.interests.toSet(),
                        isLoading = false,
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun toggleInterest(key: String) {
        _uiState.update { current ->
            val updated = if (key in current.selectedKeys) {
                current.selectedKeys - key
            } else {
                current.selectedKeys + key
            }
            current.copy(selectedKeys = updated, errorMessage = null)
        }
    }

    fun saveInterests() {
        val selected = _uiState.value.selectedKeys.sorted()
        if (selected.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Choose at least one topic to personalize your nights.") }
            return
        }
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = profileRepository.saveInterests(selected)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        selectedKeys = result.data.toSet(),
                        isSaving = false,
                        saveCompleted = true,
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = result.message)
                }
            }
        }
    }

    class Factory(
        private val profileRepository: ProfileRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            InterestsViewModel(profileRepository) as T
    }
}
