package com.sleepflow.core.common

import android.content.Context
import com.sleepflow.core.network.ApiClientFactory
import com.sleepflow.data.local.DataStoreOfflineCacheStore
import com.sleepflow.data.local.DataStoreTokenStore
import com.sleepflow.data.local.OfflineCacheStore
import com.sleepflow.data.local.TokenStore
import com.sleepflow.data.repository.AuthRepositoryImpl
import com.sleepflow.data.repository.AutomationRepositoryImpl
import com.sleepflow.data.repository.ContentRepositoryImpl
import com.sleepflow.data.repository.IntegrationRepositoryImpl
import com.sleepflow.data.repository.IntelligenceRepositoryImpl
import com.sleepflow.data.repository.ProfileRepositoryImpl
import com.sleepflow.data.repository.RecommendationRepositoryImpl
import com.sleepflow.data.repository.SavedContentRepositoryImpl
import com.sleepflow.data.repository.SessionRepositoryImpl
import com.sleepflow.data.repository.VoiceRepositoryImpl
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.AutomationRepository
import com.sleepflow.domain.repository.ContentRepository
import com.sleepflow.domain.repository.IntegrationRepository
import com.sleepflow.domain.repository.IntelligenceRepository
import com.sleepflow.domain.repository.ProfileRepository
import com.sleepflow.domain.repository.RecommendationRepository
import com.sleepflow.domain.repository.SavedContentRepository
import com.sleepflow.domain.repository.SessionRepository
import com.sleepflow.domain.repository.VoiceRepository
import com.sleepflow.features.playback.AndroidTtsNarrationEngine
import com.sleepflow.features.playback.NarrationEngine
import com.sleepflow.features.soundscape.AndroidProceduralSoundscapeEngine
import com.sleepflow.features.soundscape.SoundscapeEngine
import com.sleepflow.features.voice.AndroidSpeechRecognizerEngine
import com.sleepflow.features.voice.VoiceInputEngine

/**
 * Lightweight manual dependency container keeping DI explicit and free of heavy frameworks.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val tokenStore: TokenStore = DataStoreTokenStore(appContext)
    val offlineCacheStore: OfflineCacheStore = DataStoreOfflineCacheStore(appContext)
    private val api = ApiClientFactory.create(tokenStore)
    val authRepository: AuthRepository = AuthRepositoryImpl(
        api = api,
        tokenStore = tokenStore,
        offlineCacheStore = offlineCacheStore,
    )
    val profileRepository: ProfileRepository = ProfileRepositoryImpl(
        api = api,
        authRepository = authRepository,
        tokenStore = tokenStore,
        offlineCacheStore = offlineCacheStore,
    )
    val contentRepository: ContentRepository = ContentRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )
    val recommendationRepository: RecommendationRepository = RecommendationRepositoryImpl(
        api = api,
        authRepository = authRepository,
        offlineCacheStore = offlineCacheStore,
    )
    val voiceRepository: VoiceRepository = VoiceRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )
    val sessionRepository: SessionRepository = SessionRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )
    val savedContentRepository: SavedContentRepository = SavedContentRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )
    val intelligenceRepository: IntelligenceRepository = IntelligenceRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )
    val integrationRepository: IntegrationRepository = IntegrationRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )
    val automationRepository: AutomationRepository = AutomationRepositoryImpl(
        api = api,
        authRepository = authRepository,
    )

    val soundscapeEngine: SoundscapeEngine by lazy { AndroidProceduralSoundscapeEngine() }

    fun createNarrationEngine(): NarrationEngine = AndroidTtsNarrationEngine(appContext)

    fun createVoiceInputEngine(): VoiceInputEngine = AndroidSpeechRecognizerEngine(appContext)
}
