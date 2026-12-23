package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AutomationExecutionResult
import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.domain.model.AutomationPreferences
import com.sleepflow.domain.model.AutomationStatus

interface AutomationRepository {
    suspend fun getStatus(): AppResult<AutomationStatus>

    suspend fun updatePreferences(
        exhaustedModeEnabled: Boolean? = null,
        automationMode: AutomationMode? = null,
        autoHandoffYoutube: Boolean? = null,
        maxVideoDurationMinutes: Int? = null,
    ): AppResult<AutomationPreferences>

    suspend fun executeAutoPick(
        customHint: String? = null,
        selectedContentId: String? = null,
        excludeContentIds: List<String> = emptyList(),
        confirmHandoff: Boolean = false,
    ): AppResult<AutomationExecutionResult>

    suspend fun stopExhaustedMode(): AppResult<String>
}
