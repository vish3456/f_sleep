package com.sleepflow.features.sharing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.IncomingSharePayload
import com.sleepflow.domain.repository.SavedContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShareIntakeViewModel(
    private val savedContentRepository: SavedContentRepository,
    payload: IncomingSharePayload,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShareIntakeUiState(isLoading = true))
    val uiState: StateFlow<ShareIntakeUiState> = _uiState.asStateFlow()

    init {
        ingest(payload)
    }

    private fun ingest(payload: IncomingSharePayload) {
        viewModelScope.launch {
            when (
                val result = savedContentRepository.ingestShared(
                    sharedText = payload.sharedText,
                    title = payload.subject,
                    influenceRecommendations = false,
                )
            ) {
                is AppResult.Success -> {
                    val item = result.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            savedItem = item,
                            selectedCategory = ContentCategory.fromKey(item.category)
                                ?: ContentCategory.GENERAL_KNOWLEDGE,
                            topicsInput = item.topics.joinToString(", "),
                            influenceRecommendations = item.influenceRecommendations,
                            errorMessage = null,
                        )
                    }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun selectCategory(category: ContentCategory) {
        _uiState.update { it.copy(selectedCategory = category, errorMessage = null) }
    }

    fun onTopicsChanged(value: String) {
        _uiState.update { it.copy(topicsInput = value, errorMessage = null) }
    }

    fun toggleInfluenceRecommendations(enabled: Boolean) {
        _uiState.update { it.copy(influenceRecommendations = enabled, errorMessage = null) }
    }

    fun confirmAndSave() {
        val current = _uiState.value
        val item = current.savedItem ?: return
        val topics = current.topicsInput
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            when (
                val result = savedContentRepository.updateSaved(
                    savedId = item.savedId,
                    category = current.selectedCategory.key,
                    topics = topics.ifEmpty { item.topics },
                    influenceRecommendations = current.influenceRecommendations,
                    userConfirmedTopics = true,
                )
            ) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isSaving = false, savedItem = result.data, confirmed = true)
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = result.message)
                }
            }
        }
    }

    class Factory(
        private val savedContentRepository: SavedContentRepository,
        private val payload: IncomingSharePayload,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ShareIntakeViewModel(savedContentRepository, payload) as T
    }
}
