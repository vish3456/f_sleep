package com.sleepflow.features.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.SavedContentItem
import com.sleepflow.domain.repository.SavedContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SavedLibraryViewModel(
    private val savedContentRepository: SavedContentRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SavedLibraryUiState(isLoading = true))
    val uiState: StateFlow<SavedLibraryUiState> = _uiState.asStateFlow()

    init {
        loadLibrary()
    }

    fun loadLibrary() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = savedContentRepository.listSaved(limit = 50)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(items = result.data, isLoading = false, errorMessage = null)
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun toggleConsent(item: SavedContentItem, enabled: Boolean) {
        viewModelScope.launch {
            when (
                val result = savedContentRepository.updateSaved(
                    savedId = item.savedId,
                    influenceRecommendations = enabled,
                )
            ) {
                is AppResult.Success -> _uiState.update { current ->
                    current.copy(
                        items = current.items.map {
                            if (it.savedId == item.savedId) result.data else it
                        },
                    )
                }

                is AppResult.Error -> _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    fun removeItem(savedId: String) {
        viewModelScope.launch {
            when (val result = savedContentRepository.deleteSaved(savedId)) {
                is AppResult.Success -> _uiState.update { current ->
                    current.copy(items = current.items.filterNot { it.savedId == savedId })
                }

                is AppResult.Error -> _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    class Factory(
        private val savedContentRepository: SavedContentRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SavedLibraryViewModel(savedContentRepository) as T
    }
}
