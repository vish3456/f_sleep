package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.UserProfile

interface ProfileRepository {
    suspend fun getProfile(): AppResult<UserProfile>
    suspend fun updateProfile(update: ProfileUpdate): AppResult<UserProfile>
    suspend fun saveInterests(interests: List<String>): AppResult<List<String>>
    suspend fun deleteAccount(): AppResult<Unit>
}
