package com.sleepflow.features.home

import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SleepTimerPreset

data class HomeUiState(
    val displayName: String? = null,
    val languageCode: String = "en",
    val defaultSessionMinutes: Int = SleepTimerPreset.DEFAULT.minutes,
    val narrationStyle: NarrationStyle = NarrationStyle.CALM,
    val narrationSpeed: Float = 1.0f,
    val interestCount: Int = 0,
    val exhaustedModeEnabled: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val greeting: String
        get() = if (!displayName.isNullOrBlank()) "Good evening, $displayName" else "SleepFlow"
}
