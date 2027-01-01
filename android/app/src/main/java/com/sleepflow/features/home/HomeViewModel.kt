package com.sleepflow.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.core.dsa.LruPromptCache
import com.sleepflow.core.dsa.WeightedPrefixTrie
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.repository.AutomationRepository
import com.sleepflow.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val profileRepository: ProfileRepository,
    private val automationRepository: AutomationRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val promptTrie = WeightedPrefixTrie.defaultSleepFlowTrie()
    private val recentPromptCache = LruPromptCache<String, String>(capacity = 5)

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
            automationRepository?.let { repo ->
                val status = repo.getStatus()
                if (status is AppResult.Success) {
                    _uiState.update {
                        it.copy(exhaustedModeEnabled = status.data.preferences.exhaustedModeEnabled)
                    }
                }
            }
        }
    }

    fun setExhaustedMode(enabled: Boolean, onEnabledLaunch: () -> Unit = {}) {
        _uiState.update { it.copy(exhaustedModeEnabled = enabled) }
        viewModelScope.launch {
            automationRepository?.updatePreferences(exhaustedModeEnabled = enabled)
            if (enabled) onEnabledLaunch()
        }
    }

    fun selectQuickTimer(minutes: Int) {
        val safeMinutes = minutes.coerceIn(5, 240)
        _uiState.update { it.copy(defaultSessionMinutes = safeMinutes) }
        viewModelScope.launch {
            profileRepository.updateProfile(ProfileUpdate(defaultSessionMinutes = safeMinutes))
        }
    }

    fun selectMood(mood: EveningMood) {
        _uiState.update { current ->
            val toggled = if (current.selectedMood == mood) null else mood
            current.copy(
                selectedMood = toggled,
                narrationStyle = toggled?.suggestedStyle ?: current.narrationStyle,
            )
        }
    }

    fun onCustomPromptChange(value: String) {
        val clipped = value.take(120)
        val matches = if (clipped.length >= 2) {
            promptTrie.search(clipped, limit = 4)
        } else {
            emptyList()
        }
        _uiState.update { it.copy(customPrompt = clipped, trieSuggestions = matches) }
    }

    fun recordPromptUsed(prompt: String) {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty()) return
        recentPromptCache.put(cleaned.lowercase(), cleaned)
        _uiState.update {
            it.copy(
                recentPrompts = recentPromptCache.entriesMostRecentFirst().map { pair -> pair.second },
            )
        }
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val automationRepository: AutomationRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(profileRepository, automationRepository) as T
    }
}
