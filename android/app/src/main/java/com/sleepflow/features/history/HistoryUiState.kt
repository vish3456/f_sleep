package com.sleepflow.features.history

import com.sleepflow.domain.model.SleepSessionSummary

data class HistoryUiState(
    val sessions: List<SleepSessionSummary> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
