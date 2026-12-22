package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AuthSession
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val cachedEmail: Flow<String?>
    suspend fun hasStoredSession(): Boolean
    suspend fun register(email: String, password: String, displayName: String?): AppResult<AuthSession>
    suspend fun login(email: String, password: String): AppResult<AuthSession>
    suspend fun refreshSession(): AppResult<AuthSession>
    suspend fun logout()
}
