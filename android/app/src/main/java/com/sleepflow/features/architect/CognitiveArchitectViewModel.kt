package com.sleepflow.features.architect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.core.dsa.BanditPickResult
import com.sleepflow.core.dsa.BedtimeLogicEngine
import com.sleepflow.core.dsa.BedtimeReasonResult
import com.sleepflow.domain.repository.IntelligenceRepository
import com.sleepflow.domain.repository.RecommendationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

data class CognitiveArchitectUiState(
    val selectedMood: String = "overthinking",
    val energyLevel: Int = 2,
    val availableMinutes: Int = 45,
    val requestedTopic: String = "",
    val explorationTemperature: Float = 0.35f,
    val isLoading: Boolean = false,
    val showProofTrace: Boolean = true,
    val reasonResult: BedtimeReasonResult? = null,
    val banditResult: BanditPickResult? = null,
    val statusMessage: String? = null,
)

class CognitiveArchitectViewModel(
    private val intelligenceRepository: IntelligenceRepository,
    private val recommendationRepository: RecommendationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CognitiveArchitectUiState())
    val uiState: StateFlow<CognitiveArchitectUiState> = _uiState.asStateFlow()

    init {
        reasonMyNight()
    }

    fun selectMood(mood: String) {
        _uiState.update { it.copy(selectedMood = mood) }
    }

    fun selectEnergy(energy: Int) {
        _uiState.update { it.copy(energyLevel = energy.coerceIn(1, 5)) }
    }

    fun setMinutes(minutes: Int) {
        val snapped = ((minutes.coerceIn(15, 120) + 2) / 5) * 5
        _uiState.update { it.copy(availableMinutes = snapped) }
    }

    fun onTopicChange(value: String) {
        _uiState.update { it.copy(requestedTopic = value.take(120)) }
    }

    fun setExplorationTemperature(temp: Float) {
        _uiState.update { it.copy(explorationTemperature = temp.coerceIn(0f, 1f)) }
    }

    fun toggleProofTrace() {
        _uiState.update { it.copy(showProofTrace = !it.showProofTrace) }
    }

    fun reasonMyNight() {
        val s = _uiState.value
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val contextWire = when {
            s.selectedMood == "exhausted" -> "exhausted"
            hour < 4 -> "midnight_plus"
            hour >= 21 -> "late_night"
            else -> "early_evening"
        }

        _uiState.update { it.copy(isLoading = true, statusMessage = null) }
        viewModelScope.launch {
            val reasonRes = intelligenceRepository.reasonNight(
                mood = s.selectedMood,
                energyLevel = s.energyLevel,
                availableMinutes = s.availableMinutes,
                hourOfDay = hour,
                requestedTopic = s.requestedTopic.trim().takeIf { it.isNotEmpty() },
                explorationTemperature = s.explorationTemperature,
            )
            val resolvedReason = when (reasonRes) {
                is AppResult.Success -> reasonRes.data
                is AppResult.Error -> BedtimeLogicEngine.evaluateNightPlanLocally(
                    mood = s.selectedMood,
                    energyLevel = s.energyLevel,
                    availableMinutes = s.availableMinutes,
                    hourOfDay = hour,
                    requestedTopic = s.requestedTopic.trim().takeIf { it.isNotEmpty() },
                    explorationTemperature = s.explorationTemperature,
                )
            }

            val banditRes = recommendationRepository.banditPick(
                context = contextWire,
                explorationTemperature = resolvedReason.blueprint.explorationTemperature,
            )
            val resolvedBandit = when (banditRes) {
                is AppResult.Success -> banditRes.data
                is AppResult.Error -> BedtimeLogicEngine.evaluateLocalBandit(
                    context = contextWire,
                    explorationTemperature = resolvedReason.blueprint.explorationTemperature,
                )
            }

            val offline = reasonRes is AppResult.Error || banditRes is AppResult.Error
            _uiState.update {
                it.copy(
                    isLoading = false,
                    reasonResult = resolvedReason,
                    banditResult = resolvedBandit,
                    statusMessage = if (offline) "Computed locally offline (zero latency)." else null,
                )
            }
        }
    }

    class Factory(
        private val intelligenceRepository: IntelligenceRepository,
        private val recommendationRepository: RecommendationRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CognitiveArchitectViewModel(intelligenceRepository, recommendationRepository) as T
    }
}
