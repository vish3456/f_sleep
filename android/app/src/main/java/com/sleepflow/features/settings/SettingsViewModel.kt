package com.sleepflow.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.SleepTimerPreset
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class SettingsUiState(
    val email: String = "",
    val displayName: String? = null,
    val languageCode: String = "en",
    val narrationStyle: NarrationStyle = NarrationStyle.CALM,
    val narrationSpeed: Float = 1.0f,
    val defaultSessionMinutes: Int = SleepTimerPreset.DEFAULT.minutes,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val signedOut: Boolean = false,
)

class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
    }

    private fun loadProfile() {
        viewModelScope.launch {
            when (val result = profileRepository.getProfile()) {
                is AppResult.Success -> {
                    val p = result.data
                    _uiState.update {
                        it.copy(
                            email = p.email,
                            displayName = p.displayName,
                            languageCode = p.languageCode,
                            narrationStyle = p.narrationStyle,
                            narrationSpeed = p.narrationSpeed,
                            defaultSessionMinutes = p.defaultSessionMinutes,
                            isLoading = false,
                        )
                    }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun selectLanguage(languageCode: String) {
        _uiState.update { it.copy(languageCode = languageCode, statusMessage = null, errorMessage = null) }
    }

    fun selectStyle(style: NarrationStyle) {
        _uiState.update { it.copy(narrationStyle = style, statusMessage = null, errorMessage = null) }
    }

    fun setSpeed(speed: Float) {
        val rounded = ((speed.coerceIn(0.75f, 1.50f)) * 20).roundToInt() / 20f
        _uiState.update { it.copy(narrationSpeed = rounded, statusMessage = null, errorMessage = null) }
    }

    fun selectMinutes(minutes: Int) {
        _uiState.update {
            it.copy(defaultSessionMinutes = minutes, statusMessage = null, errorMessage = null)
        }
    }

    fun savePreferences() {
        val state = _uiState.value
        _uiState.update { it.copy(isSaving = true, statusMessage = null, errorMessage = null) }
        viewModelScope.launch {
            when (
                val result = profileRepository.updateProfile(
                    ProfileUpdate(
                        languageCode = state.languageCode,
                        narrationStyle = state.narrationStyle,
                        narrationSpeed = state.narrationSpeed,
                        defaultSessionMinutes = state.defaultSessionMinutes,
                    ),
                )
            ) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isSaving = false, statusMessage = "Preferences saved.")
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = result.message)
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.logout()
            _uiState.update { it.copy(signedOut = true) }
        }
    }

    fun deleteAccount() {
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = profileRepository.deleteAccount()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isSaving = false, signedOut = true)
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = result.message)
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
            SettingsViewModel(authRepository, profileRepository) as T
    }
}
