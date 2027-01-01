package com.sleepflow.features.history

import com.sleepflow.domain.model.EveningRhythmInsights
import com.sleepflow.domain.model.SleepSessionSummary

data class HistoryUiState(
    val sessions: List<SleepSessionSummary> = emptyList(),
    val insights: EveningRhythmInsights? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
