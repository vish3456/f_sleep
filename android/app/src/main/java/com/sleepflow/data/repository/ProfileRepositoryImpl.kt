package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.local.OfflineCacheStore
import com.sleepflow.data.local.TokenStore
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.InterestUpdateRequestDto
import com.sleepflow.data.remote.dto.ProfileUpdateRequestDto
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.UserProfile
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository
import java.io.IOException
import retrofit2.HttpException

class ProfileRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
    private val tokenStore: TokenStore,
    private val offlineCacheStore: OfflineCacheStore? = null,
) : ProfileRepository {

    override suspend fun getProfile(): AppResult<UserProfile> {
        val result = withSingleRefresh {
            api.getProfile().toDomain().also { profile ->
                offlineCacheStore?.saveProfile(profile)
            }
        }
        if (result is AppResult.Error && result.cause is IOException) {
            offlineCacheStore?.loadProfile()?.let { return AppResult.Success(it) }
        }
        return result
    }

    override suspend fun updateProfile(update: ProfileUpdate): AppResult<UserProfile> =
        withSingleRefresh {
            api.updateProfile(ProfileUpdateRequestDto.fromDomain(update)).toDomain().also { profile ->
                offlineCacheStore?.saveProfile(profile)
            }
        }

    override suspend fun saveInterests(interests: List<String>): AppResult<List<String>> =
        withSingleRefresh {
            api.saveInterests(InterestUpdateRequestDto(interests = interests)).normalizedInterests
        }

    override suspend fun deleteAccount(): AppResult<Unit> = withSingleRefresh {
        api.deleteProfile()
        tokenStore.clear()
        offlineCacheStore?.clear()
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
