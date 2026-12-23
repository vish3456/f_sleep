package com.sleepflow.features.automation

import com.sleepflow.domain.model.AutomationCandidate
import com.sleepflow.domain.model.AutomationEventItem
import com.sleepflow.domain.model.AutomationMode

data class ExhaustedModeUiState(
    val isLoading: Boolean = true,
    val isSearching: Boolean = false,
    val exhaustedModeEnabled: Boolean = false,
    val automationMode: AutomationMode = AutomationMode.SMART_HYBRID,
    val autoHandoffYoutube: Boolean = true,
    val youtubeLiveSearchAvailable: Boolean = false,
    val setupHint: String? = null,
    val topTopics: List<String> = emptyList(),
    val avoidedTopics: List<String> = emptyList(),
    val searchQuery: String? = null,
    val selectedPick: AutomationCandidate? = null,
    val alternatives: List<AutomationCandidate> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val disclosure: String = "",
    val recentEvents: List<AutomationEventItem> = emptyList(),
    val excludedIds: List<String> = emptyList(),
    val pendingHandoffUrl: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
