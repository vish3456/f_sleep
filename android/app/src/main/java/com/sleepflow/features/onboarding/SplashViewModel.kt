package com.sleepflow.features.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SplashDestination {
    data object Loading : SplashDestination
    data object Welcome : SplashDestination
    data object Interests : SplashDestination
    data object Home : SplashDestination
}

class SplashViewModel(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _destination = MutableStateFlow<SplashDestination>(SplashDestination.Loading)
    val destination: StateFlow<SplashDestination> = _destination.asStateFlow()

    init {
        resolveStartDestination()
    }

    private fun resolveStartDestination() {
        viewModelScope.launch {
            if (!authRepository.hasStoredSession()) {
                _destination.value = SplashDestination.Welcome
                return@launch
            }
            when (val result = profileRepository.getProfile()) {
                is AppResult.Success -> {
                    _destination.value = if (result.data.onboardingCompleted) {
                        SplashDestination.Home
                    } else {
                        SplashDestination.Interests
                    }
                }

                is AppResult.Error -> {
                    _destination.value = if (authRepository.hasStoredSession()) {
                        SplashDestination.Home
                    } else {
                        SplashDestination.Welcome
                    }
                }
            }
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val profileRepository: ProfileRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SplashViewModel(authRepository, profileRepository) as T
    }
}
