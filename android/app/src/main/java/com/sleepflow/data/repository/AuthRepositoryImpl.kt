package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.local.OfflineCacheStore
import com.sleepflow.data.local.TokenStore
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.LoginRequestDto
import com.sleepflow.data.remote.dto.RefreshTokenRequestDto
import com.sleepflow.data.remote.dto.RegisterRequestDto
import com.sleepflow.domain.model.AuthSession
import com.sleepflow.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow

class AuthRepositoryImpl(
    private val api: SleepFlowApi,
    private val tokenStore: TokenStore,
    private val offlineCacheStore: OfflineCacheStore? = null,
) : AuthRepository {

    override val cachedEmail: Flow<String?> = tokenStore.cachedEmailFlow

    override suspend fun hasStoredSession(): Boolean =
        !tokenStore.getAccessToken().isNullOrBlank() || !tokenStore.getRefreshToken().isNullOrBlank()

    override suspend fun register(
        email: String,
        password: String,
        displayName: String?,
    ): AppResult<AuthSession> = runCatching {
        val response = api.register(
            RegisterRequestDto(
                email = email.trim(),
                password = password,
                displayName = displayName?.trim()?.ifEmpty { null },
            ),
        )
        tokenStore.saveTokens(response.accessToken, response.refreshToken, response.user.email)
        response.toDomain()
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(ApiErrorParser.messageFor(it), it) },
    )

    override suspend fun login(email: String, password: String): AppResult<AuthSession> =
        runCatching {
            val response = api.login(LoginRequestDto(email = email.trim(), password = password))
            tokenStore.saveTokens(response.accessToken, response.refreshToken, response.user.email)
            response.toDomain()
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(ApiErrorParser.messageFor(it), it) },
        )

    override suspend fun refreshSession(): AppResult<AuthSession> {
        val refreshToken = tokenStore.getRefreshToken()
            ?: return AppResult.Error("Your session has expired. Please sign in again.")

        return runCatching {
            val response = api.refresh(RefreshTokenRequestDto(refreshToken = refreshToken))
            tokenStore.saveTokens(response.accessToken, response.refreshToken, response.user.email)
            response.toDomain()
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = {
                tokenStore.clear()
                AppResult.Error(ApiErrorParser.messageFor(it), it)
            },
        )
    }

    override suspend fun logout() {
        tokenStore.clear()
        offlineCacheStore?.clear()
    }
}
