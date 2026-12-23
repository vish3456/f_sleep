package com.sleepflow.core.network

import com.sleepflow.BuildConfig

object NetworkConfig {
    val apiBaseUrl: String = BuildConfig.API_BASE_URL
    const val CONNECT_TIMEOUT_SECONDS: Long = 45L
    const val READ_TIMEOUT_SECONDS: Long = 65L
    const val WRITE_TIMEOUT_SECONDS: Long = 30L
    const val HEADER_REQUEST_ID: String = "X-Request-ID"
    const val HEADER_IDEMPOTENCY_KEY: String = "Idempotency-Key"
}
