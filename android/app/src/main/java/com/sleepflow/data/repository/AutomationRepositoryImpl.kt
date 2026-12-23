package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.AutomationExecuteRequestDto
import com.sleepflow.data.remote.dto.AutomationPreferencesUpdateRequestDto
import com.sleepflow.domain.model.AutomationExecutionResult
import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.domain.model.AutomationPreferences
import com.sleepflow.domain.model.AutomationStatus
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.AutomationRepository
import retrofit2.HttpException

class AutomationRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : AutomationRepository {

    override suspend fun getStatus(): AppResult<AutomationStatus> = withSingleRefresh {
        api.getAutomationStatus().toDomain()
    }

    override suspend fun updatePreferences(
        exhaustedModeEnabled: Boolean?,
        automationMode: AutomationMode?,
        autoHandoffYoutube: Boolean?,
        maxVideoDurationMinutes: Int?,
    ): AppResult<AutomationPreferences> = withSingleRefresh {
        api.updateAutomationPreferences(
            AutomationPreferencesUpdateRequestDto(
                exhaustedModeEnabled = exhaustedModeEnabled,
                automationMode = automationMode?.wireValue,
                autoHandoffYoutube = autoHandoffYoutube,
                maxVideoDurationMinutes = maxVideoDurationMinutes,
            ),
        ).toDomain()
    }

    override suspend fun executeAutoPick(
        customHint: String?,
        selectedContentId: String?,
        excludeContentIds: List<String>,
        confirmHandoff: Boolean,
    ): AppResult<AutomationExecutionResult> = withSingleRefresh {
        api.executeAutomation(
            AutomationExecuteRequestDto(
                trigger = "exhausted_mode",
                customHint = customHint,
                selectedContentId = selectedContentId,
                excludeContentIds = excludeContentIds,
                confirmHandoff = confirmHandoff,
            ),
        ).toDomain()
    }

    override suspend fun stopExhaustedMode(): AppResult<String> = withSingleRefresh {
        api.stopAutomation().message
    }

    private suspend fun <T> withSingleRefresh(block: suspend () -> T): AppResult<T> {
        return try {
            AppResult.Success(block())
        } catch (exc: HttpException) {
            if (exc.code() == 401) {
                when (authRepository.refreshSession()) {
                    is AppResult.Success -> {
                        try {
                            AppResult.Success(block())
                        } catch (retryExc: Exception) {
                            AppResult.Error(ApiErrorParser.messageFor(retryExc), retryExc)
                        }
                    }

                    is AppResult.Error -> {
                        AppResult.Error("Your session has expired. Please sign in again.", exc)
                    }
                }
            } else {
                AppResult.Error(ApiErrorParser.messageFor(exc), exc)
            }
        } catch (exc: Exception) {
            AppResult.Error(ApiErrorParser.messageFor(exc), exc)
        }
    }
}
