package com.sleepflow.fakes

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.AuthSession
import com.sleepflow.domain.model.AuthUser
import com.sleepflow.domain.model.ProfileUpdate
import com.sleepflow.domain.model.UserProfile
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAuthRepository(
    var nextResult: AppResult<AuthSession> = AppResult.Success(
        AuthSession(
            accessToken = "access-1",
            refreshToken = "refresh-1",
            user = AuthUser(
                userId = "user-1",
                email = "aarav@sleepflow.app",
                displayName = "Aarav",
                onboardingCompleted = false,
            ),
        ),
    ),
    var storedSession: Boolean = false,
) : AuthRepository {
    private val emailFlow = MutableStateFlow<String?>(null)
    override val cachedEmail: Flow<String?> = emailFlow
    var registerCalled = false
    var loginCalled = false
    var logoutCalled = false

    override suspend fun hasStoredSession(): Boolean = storedSession

    override suspend fun register(
        email: String,
        password: String,
        displayName: String?,
    ): AppResult<AuthSession> {
        registerCalled = true
        return nextResult
    }

    override suspend fun login(email: String, password: String): AppResult<AuthSession> {
        loginCalled = true
        return nextResult
    }

    override suspend fun refreshSession(): AppResult<AuthSession> = nextResult

    override suspend fun logout() {
        logoutCalled = true
        storedSession = false
    }
}

class FakeProfileRepository(
    var profile: UserProfile = UserProfile(
        userId = "user-1",
        email = "aarav@sleepflow.app",
        displayName = "Aarav",
        onboardingCompleted = true,
        defaultSessionMinutes = 45,
        interests = listOf("history", "mystery"),
    ),
    var nextError: String? = null,
) : ProfileRepository {
    var lastSavedInterests: List<String>? = null
    var deleted = false

    override suspend fun getProfile(): AppResult<UserProfile> =
        nextError?.let { AppResult.Error(it) } ?: AppResult.Success(profile)

    override suspend fun updateProfile(update: ProfileUpdate): AppResult<UserProfile> {
        nextError?.let { return AppResult.Error(it) }
        profile = profile.copy(
            displayName = update.displayName ?: profile.displayName,
            onboardingCompleted = update.onboardingCompleted ?: profile.onboardingCompleted,
            defaultSessionMinutes = update.defaultSessionMinutes ?: profile.defaultSessionMinutes,
            narrationStyle = update.narrationStyle ?: profile.narrationStyle,
            narrationSpeed = update.narrationSpeed ?: profile.narrationSpeed,
            preferredContentMode = update.preferredContentMode ?: profile.preferredContentMode,
        )
        return AppResult.Success(profile)
    }

    override suspend fun saveInterests(interests: List<String>): AppResult<List<String>> {
        nextError?.let { return AppResult.Error(it) }
        val normalized = interests.map { it.trim().lowercase() }.distinct().sorted()
        lastSavedInterests = normalized
        profile = profile.copy(interests = normalized)
        return AppResult.Success(normalized)
    }

    override suspend fun deleteAccount(): AppResult<Unit> {
        nextError?.let { return AppResult.Error(it) }
        deleted = true
        return AppResult.Success(Unit)
    }
}
