package com.sleepflow.features.home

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

class HomeViewModel(
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refreshProfile()
    }

    fun refreshProfile() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = profileRepository.getProfile()) {
                is AppResult.Success -> {
                    val profile = result.data
                    _uiState.update { current ->
                        current.copy(
                            displayName = profile.displayName,
                            languageCode = profile.languageCode,
                            defaultSessionMinutes = profile.defaultSessionMinutes,
                            narrationStyle = profile.narrationStyle,
                            narrationSpeed = profile.narrationSpeed,
                            interestCount = profile.interests.size,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }

                is AppResult.Error -> _uiState.update { current ->
                    current.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    class Factory(
        private val profileRepository: ProfileRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(profileRepository) as T
    }
}
