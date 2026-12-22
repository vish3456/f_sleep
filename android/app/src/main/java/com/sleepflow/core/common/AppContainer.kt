package com.sleepflow.core.common

import android.content.Context
import com.sleepflow.core.network.ApiClientFactory
import com.sleepflow.data.local.DataStoreTokenStore
import com.sleepflow.data.local.TokenStore
import com.sleepflow.data.repository.AuthRepositoryImpl
import com.sleepflow.data.repository.ProfileRepositoryImpl
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository

/**
 * Lightweight manual dependency container keeping DI explicit and free of heavy frameworks.
 */
class AppContainer(context: Context) {
    val tokenStore: TokenStore = DataStoreTokenStore(context.applicationContext)
    private val api = ApiClientFactory.create(tokenStore)
    val authRepository: AuthRepository = AuthRepositoryImpl(api = api, tokenStore = tokenStore)
    val profileRepository: ProfileRepository = ProfileRepositoryImpl(
        api = api,
        authRepository = authRepository,
        tokenStore = tokenStore,
    )
}
