package com.sleepflow.features.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.SleepTimerPreset
import com.sleepflow.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class OnboardingPreferencesUiState(
    val languageCode: String = "en",
    val narrationStyle: NarrationStyle = NarrationStyle.CALM,
    val narrationSpeed: Float = 1.0f,
    val contentMode: ContentMode = ContentMode.HYBRID,
    val selectedMinutes: Int = SleepTimerPreset.DEFAULT.minutes,
    val customMinutesInput: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val completed: Boolean = false,
)

class OnboardingPreferencesViewModel(
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingPreferencesUiState())
    val uiState: StateFlow<OnboardingPreferencesUiState> = _uiState.asStateFlow()

    fun selectLanguage(languageCode: String) {
        _uiState.update { it.copy(languageCode = languageCode, errorMessage = null) }
    }

    fun selectNarrationStyle(style: NarrationStyle) {
        _uiState.update { it.copy(narrationStyle = style, errorMessage = null) }
    }

    fun setNarrationSpeed(speed: Float) {
        val rounded = ((speed.coerceIn(0.75f, 1.50f)) * 20).roundToInt() / 20f
        _uiState.update { it.copy(narrationSpeed = rounded, errorMessage = null) }
    }

    fun selectContentMode(mode: ContentMode) {
        _uiState.update { it.copy(contentMode = mode, errorMessage = null) }
    }

    fun selectPresetMinutes(minutes: Int) {
        _uiState.update {
            it.copy(selectedMinutes = minutes, customMinutesInput = "", errorMessage = null)
        }
    }

    fun onCustomMinutesChanged(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(3)
        val parsed = digitsOnly.toIntOrNull()
        _uiState.update {
            it.copy(
                customMinutesInput = digitsOnly,
                selectedMinutes = parsed ?: it.selectedMinutes,
                errorMessage = null,
            )
        }
    }

    fun finishOnboarding() {
        val state = _uiState.value
        val minutes = if (state.customMinutesInput.isNotBlank()) {
            state.customMinutesInput.toIntOrNull() ?: -1
        } else {
            state.selectedMinutes
        }
        if (!SleepTimerPreset.isValidCustomMinutes(minutes)) {
            _uiState.update {
                it.copy(errorMessage = "Please choose a duration between 5 and 240 minutes.")
            }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val result = profileRepository.updateProfile(
                ProfileUpdate(
                    onboardingCompleted = true,
                    languageCode = state.languageCode,
                    defaultSessionMinutes = minutes,
                    narrationStyle = state.narrationStyle,
                    narrationSpeed = state.narrationSpeed,
                    preferredContentMode = state.contentMode,
                ),
            )
            when (result) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isSaving = false, completed = true)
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
            OnboardingPreferencesViewModel(profileRepository) as T
    }
}
