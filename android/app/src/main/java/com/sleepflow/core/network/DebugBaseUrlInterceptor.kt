package com.sleepflow.core.network

import com.sleepflow.BuildConfig
import com.sleepflow.data.local.TokenStore
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Debug-only interceptor allowing runtime server URL switching (e.g., LAN IP,
 * emulator 10.0.2.2, or USB adb reverse 127.0.0.1) without rebuilding the APK.
 */
class DebugBaseUrlInterceptor(
    private val tokenStore: TokenStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!BuildConfig.DEBUG) return chain.proceed(request)

        val overrideUrl = runBlocking { tokenStore.getDebugBaseUrl() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.toHttpUrlOrNull()
            ?: return chain.proceed(request)

        val updatedUrl = request.url.newBuilder()
            .scheme(overrideUrl.scheme)
            .host(overrideUrl.host)
            .port(overrideUrl.port)
            .build()

        return chain.proceed(request.newBuilder().url(updatedUrl).build())
    }
}
