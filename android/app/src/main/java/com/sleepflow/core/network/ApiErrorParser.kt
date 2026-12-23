package com.sleepflow.core.network

import com.sleepflow.BuildConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

@Serializable
private data class ErrorEnvelopeDto(
    val error: ErrorDetailDto? = null,
)

@Serializable
private data class ErrorDetailDto(
    val code: String? = null,
    val message: String? = null,
)

object ApiErrorParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun messageFor(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> parseHttpBody(throwable)
            is IOException -> if (BuildConfig.DEBUG) {
                "Unable to reach SleepFlow (${throwable.javaClass.simpleName}). " +
                    "Check that the backend is running and your phone/PC share Wi-Fi."
            } else {
                "Unable to reach SleepFlow. Check your connection and try again."
            }
            else -> throwable.message ?: "Something went wrong. Please try again."
        }
    }

    private fun parseHttpBody(exc: HttpException): String {
        val raw = runCatching { exc.response()?.errorBody()?.string() }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<ErrorEnvelopeDto>(raw) }.getOrNull()
            val message = parsed?.error?.message
            if (!message.isNullOrBlank()) return message
        }
        return when (exc.code()) {
            401 -> "Your session has expired. Please sign in again."
            409 -> "An account with this email already exists."
            422 -> "Please check your details and try again."
            503 -> "SleepFlow service is temporarily unavailable."
            else -> "Request failed (${exc.code()}). Please try again."
        }
    }
}
