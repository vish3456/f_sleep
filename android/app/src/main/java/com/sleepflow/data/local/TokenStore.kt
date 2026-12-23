package com.sleepflow.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sleepflow_session",
)

interface TokenStore {
    val cachedEmailFlow: Flow<String?>
    val debugBaseUrlFlow: Flow<String?>
    suspend fun getAccessToken(): String?
    suspend fun getRefreshToken(): String?
    suspend fun getDebugBaseUrl(): String?
    suspend fun saveDebugBaseUrl(url: String)
    suspend fun saveTokens(accessToken: String, refreshToken: String, email: String)
    suspend fun clear()
}

class DataStoreTokenStore(private val context: Context) : TokenStore {
    private val keyAccessToken = stringPreferencesKey("access_token")
    private val keyRefreshToken = stringPreferencesKey("refresh_token")
    private val keyEmail = stringPreferencesKey("cached_email")
    private val keyDebugBaseUrl = stringPreferencesKey("debug_base_url")

    override val cachedEmailFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyEmail]
    }

    override val debugBaseUrlFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyDebugBaseUrl]
    }

    override suspend fun getAccessToken(): String? =
        context.sessionDataStore.data.first()[keyAccessToken]

    override suspend fun getRefreshToken(): String? =
        context.sessionDataStore.data.first()[keyRefreshToken]

    override suspend fun getDebugBaseUrl(): String? =
        context.sessionDataStore.data.first()[keyDebugBaseUrl]

    override suspend fun saveDebugBaseUrl(url: String) {
        val cleaned = url.trim().let { if (it.isNotEmpty() && !it.endsWith("/")) "$it/" else it }
        context.sessionDataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(keyDebugBaseUrl)
            } else {
                prefs[keyDebugBaseUrl] = cleaned
            }
        }
    }

    override suspend fun saveTokens(accessToken: String, refreshToken: String, email: String) {
        context.sessionDataStore.edit { prefs ->
            prefs[keyAccessToken] = accessToken
            prefs[keyRefreshToken] = refreshToken
            prefs[keyEmail] = email
        }
    }

    override suspend fun clear() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(keyAccessToken)
            prefs.remove(keyRefreshToken)
            prefs.remove(keyEmail)
        }
    }
}
