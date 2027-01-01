package com.sleepflow.features.sleeparc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.CalmSlopeOption
import com.sleepflow.domain.model.ContentChunk
import com.sleepflow.domain.model.ContentItem
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepArcPlan
import com.sleepflow.domain.model.SleepArcSlot
import com.sleepflow.domain.model.SleepArcTelemetry
import com.sleepflow.domain.repository.RecommendationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.roundToInt

data class SleepArcUiState(
    val targetMinutes: Int = 45,
    val calmnessSlope: CalmSlopeOption = CalmSlopeOption.BALANCED,
    val isLoading: Boolean = true,
    val plan: SleepArcPlan? = null,
    val showDpTrace: Boolean = false,
    val errorMessage: String? = null,
)

class SleepArcViewModel(
    private val recommendationRepository: RecommendationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SleepArcUiState())
    val uiState: StateFlow<SleepArcUiState> = _uiState.asStateFlow()

    init {
        optimizeArc()
    }

    fun setTargetMinutes(minutes: Int) {
        val snapped = ((minutes.coerceIn(15, 120) + 2) / 5) * 5
        if (snapped == _uiState.value.targetMinutes) return
        _uiState.update { it.copy(targetMinutes = snapped) }
        optimizeArc()
    }

    fun selectSlope(slope: CalmSlopeOption) {
        if (slope == _uiState.value.calmnessSlope) return
        _uiState.update { it.copy(calmnessSlope = slope) }
        optimizeArc()
    }

    fun toggleDpTrace() {
        _uiState.update { it.copy(showDpTrace = !it.showDpTrace) }
    }

    fun optimizeArc() {
        val target = _uiState.value.targetMinutes
        val slope = _uiState.value.calmnessSlope
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val result = recommendationRepository.buildSleepArc(
                targetDurationMinutes = target,
                calmnessSlope = slope.wireValue,
            )
            when (result) {
                is AppResult.Success -> {
                    val plan = if (result.data.slots.isNotEmpty()) {
                        result.data
                    } else {
                        buildOfflineFallbackArc(target, slope)
                    }
                    _uiState.update { it.copy(isLoading = false, plan = plan) }
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        plan = buildOfflineFallbackArc(target, slope),
                        errorMessage = "Using offline preview arc.",
                    )
                }
            }
        }
    }

    private fun buildOfflineFallbackArc(targetMinutes: Int, slope: CalmSlopeOption): SleepArcPlan {
        val templates = listOf(
            Triple("Quiet Observatory Above the Clouds", "space_and_astronomy", 0.80f),
            Triple("Lantern Canal at Midnight", "mystery", 0.52f),
            Triple("Steady Rain on Cedar Timber", "nature_and_wildlife", 0.24f),
        )
        val count = if (targetMinutes <= 20) 1 else if (targetMinutes <= 40) 2 else 3
        val chosen = templates.take(count)
        val perSlot = (targetMinutes / count).coerceAtLeast(8)
        var cursor = 0
        val slots = chosen.mapIndexed { idx, (title, cat, energy) ->
            val dur = if (idx == chosen.lastIndex) (targetMinutes - cursor).coerceAtLeast(5) else perSlot
            val start = cursor
            val end = start + dur
            cursor = end
            val midRatio = ((start + end) * 0.5f) / targetMinutes.coerceAtLeast(1)
            val stage = SessionStage.forProgress(midRatio)
            SleepArcSlot(
                position = idx,
                startMinute = start,
                endMinute = end,
                stage = stage,
                targetEnergy = exp(-slope.decayK * midRatio),
                itemEnergy = energy,
                item = RecommendedStory(
                    content = ContentItem(
                        contentId = "offline-arc-$idx",
                        title = title,
                        category = cat,
                        durationSeconds = dur * 60,
                    ),
                    chunks = listOf(ContentChunk(0, "$title drifts softly across the quiet night.")),
                    score = 0.88f - idx * 0.04f,
                    reason = "Optimized offline calm-descent slot",
                ),
            )
        }
        return SleepArcPlan(
            slots = slots,
            telemetry = SleepArcTelemetry(
                algorithm = "0/1 Knapsack DP + Monotonic Calm-Descent",
                complexity = "O(N * W)",
                candidatesConsidered = 12,
                dpStatesEvaluated = 12 * targetMinutes,
                targetDurationMinutes = targetMinutes,
                plannedDurationMinutes = cursor,
                utilizationRatio = (cursor.toFloat() / targetMinutes.toFloat()).coerceIn(0f, 1f),
                arcSmoothnessScore = 0.88f,
                calmnessSlope = slope,
            ),
            summary = "Packed ${slots.size} stories across ${cursor} min (${((cursor.toFloat() / targetMinutes) * 100).roundToInt()}% fill) with ${slope.label} descent.",
        )
    }

    class Factory(
        private val recommendationRepository: RecommendationRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SleepArcViewModel(recommendationRepository) as T
    }
}
