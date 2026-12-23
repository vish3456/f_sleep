package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.VoiceCommandResult

interface VoiceRepository {
    suspend fun submitCommand(
        sessionId: String,
        transcript: String,
        languageCode: String? = null,
        alternatives: List<String> = emptyList(),
    ): AppResult<VoiceCommandResult>
}
