package com.sleepflow.data.remote.dto

import com.sleepflow.domain.model.VoiceCommandResult
import com.sleepflow.domain.model.VoiceIntent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

@Serializable
data class VoiceCommandRequestDto(
    val transcript: String,
    val alternatives: List<String> = emptyList(),
    @SerialName("language_code") val languageCode: String? = null,
)

@Serializable
data class VoiceCommandResponseDto(
    @SerialName("command_id") val commandId: String,
    @SerialName("session_id") val sessionId: String,
    val transcript: String,
    @SerialName("detected_intent") val detectedIntent: String,
    @SerialName("intent_parameters") val intentParameters: JsonObject = JsonObject(emptyMap()),
    @SerialName("routing_mode") val routingMode: String = "rule_based",
    val confidence: Float? = null,
    @SerialName("execution_status") val executionStatus: String = "executed",
    @SerialName("assistant_message") val assistantMessage: String = "",
) {
    fun toDomain(): VoiceCommandResult {
        val category = (intentParameters["category"] as? JsonPrimitive)?.contentOrNull
        val topic = (intentParameters["topic"] as? JsonPrimitive)?.contentOrNull
        val languageCode = (intentParameters["language_code"] as? JsonPrimitive)?.contentOrNull
        val durationMinutes = (intentParameters["duration_minutes"] as? JsonPrimitive)?.intOrNull
        val addMinutes = (intentParameters["add_minutes"] as? JsonPrimitive)?.intOrNull
        return VoiceCommandResult(
            commandId = commandId,
            transcript = transcript,
            intent = VoiceIntent.fromKey(detectedIntent),
            routingMode = routingMode,
            confidence = confidence,
            executionStatus = executionStatus,
            category = category,
            topic = topic,
            languageCode = languageCode,
            durationMinutes = durationMinutes,
            addMinutes = addMinutes,
            assistantMessage = assistantMessage,
        )
    }
}
