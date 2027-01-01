package com.sleepflow.features.home

import com.sleepflow.core.dsa.TrieSuggestion
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SleepTimerPreset
import java.util.Calendar

enum class EveningMood(
    val label: String,
    val suggestedTopic: String,
    val suggestedStyle: NarrationStyle,
) {
    EXHAUSTED("Exhausted", "effortless gentle drifting journey", NarrationStyle.WHISPERED),
    OVERTHINKING("Overthinking", "quiet slow night sky meditation", NarrationStyle.WHISPERED),
    CURIOUS("Curious", "fascinating calm astronomy discovery", NarrationStyle.CALM),
    RESTLESS("Restless", "warm rainy cabin forest story", NarrationStyle.WARM),
}

data class HomeUiState(
    val displayName: String? = null,
    val languageCode: String = "en",
    val defaultSessionMinutes: Int = SleepTimerPreset.DEFAULT.minutes,
    val narrationStyle: NarrationStyle = NarrationStyle.CALM,
    val narrationSpeed: Float = 1.0f,
    val interestCount: Int = 0,
    val exhaustedModeEnabled: Boolean = false,
    val selectedMood: EveningMood? = null,
    val customPrompt: String = "",
    val trieSuggestions: List<TrieSuggestion> = emptyList(),
    val recentPrompts: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val greeting: String
        get() {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val prefix = when {
                hour < 5 -> "Still awake"
                hour < 12 -> "Good morning"
                hour < 17 -> "Quiet afternoon"
                hour < 21 -> "Good evening"
                else -> "Restful night"
            }
            return if (!displayName.isNullOrBlank()) "$prefix, $displayName" else "$prefix"
        }
}
