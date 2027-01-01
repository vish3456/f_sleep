package com.sleepflow.features.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sleepflow.core.common.AppContainer
import com.sleepflow.domain.model.IncomingSharePayload
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.features.architect.CognitiveArchitectRoute
import com.sleepflow.features.authentication.AuthRoute
import com.sleepflow.features.breathing.BreathingStudioRoute
import com.sleepflow.features.constellation.ConstellationRoute
import com.sleepflow.features.history.HistoryRoute
import com.sleepflow.features.home.HomeRoute
import com.sleepflow.features.automation.ExhaustedModeRoute
import com.sleepflow.features.integrations.ConnectedAppsRoute
import com.sleepflow.features.intelligence.InterestIntelligenceRoute
import com.sleepflow.features.interests.InterestsRoute
import com.sleepflow.features.library.SavedLibraryRoute
import com.sleepflow.features.onboarding.NarrationPreferencesScreen
import com.sleepflow.features.onboarding.OnboardingPreferencesViewModel
import com.sleepflow.features.onboarding.SplashRoute
import com.sleepflow.features.onboarding.WelcomeScreen
import com.sleepflow.features.playback.SessionPlayerRoute
import com.sleepflow.features.settings.SettingsRoute
import com.sleepflow.features.sharing.ShareIntakeRoute
import com.sleepflow.features.sleep.TimerConfigScreen
import com.sleepflow.features.sleeparc.SleepArcRoute
import com.sleepflow.features.soundscape.SoundscapeStudioRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Composable
fun SleepFlowNavHost(
    container: AppContainer,
    pendingShareFlow: StateFlow<IncomingSharePayload?> = MutableStateFlow(null),
    onShareConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    var homeRefreshKey by remember { mutableIntStateOf(0) }
    var activeSharePayload by remember { mutableStateOf<IncomingSharePayload?>(null) }
    var pendingStoryTopic by remember { mutableStateOf<String?>(null) }
    var pendingStoryStyle by remember { mutableStateOf<String?>(null) }
    var pendingArcQueue by remember { mutableStateOf<List<RecommendedStory>>(emptyList()) }
    var pendingArcMinutes by remember { mutableStateOf<Int?>(null) }
    var pendingStorySpeed by remember { mutableStateOf<Float?>(null) }
    var pendingNightDim by remember { mutableStateOf(false) }
    var isAuthenticated by remember { mutableStateOf(false) }
    val pendingShare by pendingShareFlow.collectAsState()

    LaunchedEffect(pendingShare, isAuthenticated) {
        val incoming = pendingShare
        if (incoming != null && isAuthenticated) {
            activeSharePayload = incoming
            onShareConsumed()
            navController.navigate(SleepFlowRoutes.SHARE_INTAKE) {
                launchSingleTop = true
            }
        }
    }

    val onboardingPrefsViewModel: OnboardingPreferencesViewModel = viewModel(
        factory = OnboardingPreferencesViewModel.Factory(container.profileRepository),
    )

    NavHost(
        navController = navController,
        startDestination = SleepFlowRoutes.SPLASH,
        enterTransition = { fadeIn(animationSpec = tween(260)) },
        exitTransition = { fadeOut(animationSpec = tween(220)) },
        popEnterTransition = { fadeIn(animationSpec = tween(240)) },
        popExitTransition = { fadeOut(animationSpec = tween(200)) },
    ) {
        composable(SleepFlowRoutes.SPLASH) {
            SplashRoute(
                authRepository = container.authRepository,
                profileRepository = container.profileRepository,
                onNavigateWelcome = {
                    isAuthenticated = false
                    navController.navigate(SleepFlowRoutes.WELCOME) {
                        popUpTo(SleepFlowRoutes.SPLASH) { inclusive = true }
                    }
                },
                onNavigateInterests = {
                    isAuthenticated = true
                    navController.navigate(SleepFlowRoutes.INTERESTS_ONBOARDING) {
                        popUpTo(SleepFlowRoutes.SPLASH) { inclusive = true }
                    }
                },
                onNavigateHome = {
                    isAuthenticated = true
                    navController.navigate(SleepFlowRoutes.HOME) {
                        popUpTo(SleepFlowRoutes.SPLASH) { inclusive = true }
                    }
                },
            )
        }

        composable(SleepFlowRoutes.WELCOME) {
            WelcomeScreen(
                onGetStartedClick = { navController.navigate(SleepFlowRoutes.AUTH_SIGN_UP) },
                onSignInClick = { navController.navigate(SleepFlowRoutes.AUTH_SIGN_IN) },
            )
        }

        composable(SleepFlowRoutes.AUTH_SIGN_UP) {
            AuthRoute(
                authRepository = container.authRepository,
                tokenStore = container.tokenStore,
                initialSignUpMode = true,
                onBackClick = { navController.popBackStack() },
                onAuthenticated = { onboardingCompleted ->
                    isAuthenticated = true
                    val target = if (onboardingCompleted) {
                        SleepFlowRoutes.HOME
                    } else {
                        SleepFlowRoutes.INTERESTS_ONBOARDING
                    }
                    navController.navigate(target) {
                        popUpTo(SleepFlowRoutes.WELCOME) { inclusive = true }
                    }
                },
            )
        }

        composable(SleepFlowRoutes.AUTH_SIGN_IN) {
            AuthRoute(
                authRepository = container.authRepository,
                tokenStore = container.tokenStore,
                initialSignUpMode = false,
                onBackClick = { navController.popBackStack() },
                onAuthenticated = { onboardingCompleted ->
                    isAuthenticated = true
                    val target = if (onboardingCompleted) {
                        SleepFlowRoutes.HOME
                    } else {
                        SleepFlowRoutes.INTERESTS_ONBOARDING
                    }
                    navController.navigate(target) {
                        popUpTo(SleepFlowRoutes.WELCOME) { inclusive = true }
                    }
                },
            )
        }

        composable(SleepFlowRoutes.INTERESTS_ONBOARDING) {
            InterestsRoute(
                profileRepository = container.profileRepository,
                isEditMode = false,
                onBackClick = null,
                onSaved = { navController.navigate(SleepFlowRoutes.NARRATION_ONBOARDING) },
            )
        }

        composable(SleepFlowRoutes.NARRATION_ONBOARDING) {
            NarrationPreferencesScreen(
                viewModel = onboardingPrefsViewModel,
                onBackClick = { navController.popBackStack() },
                onContinueClick = { navController.navigate(SleepFlowRoutes.TIMER_ONBOARDING) },
            )
        }

        composable(SleepFlowRoutes.TIMER_ONBOARDING) {
            TimerConfigScreen(
                viewModel = onboardingPrefsViewModel,
                onBackClick = { navController.popBackStack() },
                onFinished = {
                    homeRefreshKey += 1
                    navController.navigate(SleepFlowRoutes.HOME) {
                        popUpTo(SleepFlowRoutes.INTERESTS_ONBOARDING) { inclusive = true }
                    }
                },
            )
        }

        composable(SleepFlowRoutes.HOME) {
            HomeRoute(
                profileRepository = container.profileRepository,
                automationRepository = container.automationRepository,
                refreshKey = homeRefreshKey,
                onStartNightClick = {
                    pendingStoryTopic = null
                    pendingStoryStyle = null
                    pendingArcQueue = emptyList()
                    pendingArcMinutes = null
                    navController.navigate(SleepFlowRoutes.SESSION_PLAYER)
                },
                onStartCustomStory = { topic, styleKey ->
                    pendingStoryTopic = topic
                    pendingStoryStyle = styleKey
                    pendingArcQueue = emptyList()
                    pendingArcMinutes = null
                    navController.navigate(SleepFlowRoutes.SESSION_PLAYER)
                },
                onToggleExhaustedAutoRun = {
                    navController.navigate(SleepFlowRoutes.AUTOMATION_AUTORUN)
                },
                onOpenExhaustedModeClick = {
                    navController.navigate(SleepFlowRoutes.AUTOMATION)
                },
                onBreathingClick = { navController.navigate(SleepFlowRoutes.BREATHING) },
                onSoundscapesClick = { navController.navigate(SleepFlowRoutes.SOUNDSCAPES) },
                onConstellationClick = { navController.navigate(SleepFlowRoutes.CONSTELLATION) },
                onSleepArcClick = { navController.navigate(SleepFlowRoutes.SLEEP_ARC) },
                onArchitectClick = { navController.navigate(SleepFlowRoutes.ARCHITECT) },
                onEditInterestsClick = { navController.navigate(SleepFlowRoutes.INTERESTS_EDIT) },
                onLibraryClick = { navController.navigate(SleepFlowRoutes.LIBRARY) },
                onHistoryClick = { navController.navigate(SleepFlowRoutes.HISTORY) },
                onSettingsClick = { navController.navigate(SleepFlowRoutes.SETTINGS) },
            )
        }

        composable(SleepFlowRoutes.BREATHING) {
            BreathingStudioRoute(
                onBackClick = { navController.popBackStack() },
                onContinueToStory = {
                    pendingStoryTopic = null
                    pendingStoryStyle = null
                    navController.navigate(SleepFlowRoutes.SESSION_PLAYER)
                },
            )
        }

        composable(SleepFlowRoutes.SOUNDSCAPES) {
            SoundscapeStudioRoute(
                engine = container.soundscapeEngine,
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(SleepFlowRoutes.CONSTELLATION) {
            ConstellationRoute(
                intelligenceRepository = container.intelligenceRepository,
                onBackClick = { navController.popBackStack() },
                onPlayTopicStory = { prompt, styleKey ->
                    pendingStoryTopic = prompt
                    pendingStoryStyle = styleKey
                    pendingArcQueue = emptyList()
                    pendingArcMinutes = null
                    navController.navigate(SleepFlowRoutes.SESSION_PLAYER)
                },
            )
        }

        composable(SleepFlowRoutes.SLEEP_ARC) {
            SleepArcRoute(
                recommendationRepository = container.recommendationRepository,
                onBackClick = { navController.popBackStack() },
                onPlaySleepArc = { queue, targetMinutes ->
                    pendingStoryTopic = null
                    pendingStoryStyle = null
                    pendingArcQueue = queue
                    pendingArcMinutes = targetMinutes
                    navController.navigate(SleepFlowRoutes.SESSION_PLAYER)
                },
            )
        }

        composable(SleepFlowRoutes.ARCHITECT) {
            CognitiveArchitectRoute(
                intelligenceRepository = container.intelligenceRepository,
                recommendationRepository = container.recommendationRepository,
                soundscapeEngine = container.soundscapeEngine,
                onBackClick = { navController.popBackStack() },
                onLaunchBlueprint = { bp ->
                    pendingStoryTopic = bp.storyPrompt
                    pendingStoryStyle = bp.narrationStyle
                    pendingArcQueue = emptyList()
                    pendingArcMinutes = bp.timerMinutes
                    pendingStorySpeed = bp.narrationSpeed
                    pendingNightDim = bp.enableNightDim
                    navController.navigate(SleepFlowRoutes.SESSION_PLAYER)
                },
            )
        }

        composable(SleepFlowRoutes.SESSION_PLAYER) {
            val launchTopic = remember { pendingStoryTopic }
            val launchStyle = remember { pendingStoryStyle }
            val launchArcQueue = remember { pendingArcQueue }
            val launchArcMinutes = remember { pendingArcMinutes }
            val launchSpeed = remember { pendingStorySpeed }
            val launchNightDim = remember { pendingNightDim }
            LaunchedEffect(Unit) {
                pendingStoryTopic = null
                pendingStoryStyle = null
                pendingArcQueue = emptyList()
                pendingArcMinutes = null
                pendingStorySpeed = null
                pendingNightDim = false
            }
            SessionPlayerRoute(
                profileRepository = container.profileRepository,
                contentRepository = container.contentRepository,
                recommendationRepository = container.recommendationRepository,
                voiceRepository = container.voiceRepository,
                sessionRepository = container.sessionRepository,
                savedContentRepository = container.savedContentRepository,
                narrationEngineFactory = { container.createNarrationEngine() },
                voiceInputEngineFactory = { container.createVoiceInputEngine() },
                soundscapeEngine = container.soundscapeEngine,
                initialTopic = launchTopic,
                initialStyle = launchStyle,
                initialArcQueue = launchArcQueue,
                initialArcDurationMinutes = launchArcMinutes,
                initialSpeed = launchSpeed,
                initialNightDim = launchNightDim,
                onExitToHome = { navController.popBackStack() },
            )
        }

        composable(SleepFlowRoutes.HISTORY) {
            HistoryRoute(
                sessionRepository = container.sessionRepository,
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(SleepFlowRoutes.LIBRARY) {
            SavedLibraryRoute(
                savedContentRepository = container.savedContentRepository,
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(SleepFlowRoutes.SHARE_INTAKE) {
            val payload = activeSharePayload
            if (payload != null) {
                ShareIntakeRoute(
                    savedContentRepository = container.savedContentRepository,
                    payload = payload,
                    onCancelClick = {
                        activeSharePayload = null
                        navController.popBackStack()
                    },
                    onConfirmed = {
                        activeSharePayload = null
                        navController.navigate(SleepFlowRoutes.LIBRARY) {
                            popUpTo(SleepFlowRoutes.SHARE_INTAKE) { inclusive = true }
                        }
                    },
                )
            }
        }

        composable(SleepFlowRoutes.INTERESTS_EDIT) {
            InterestsRoute(
                profileRepository = container.profileRepository,
                isEditMode = true,
                onBackClick = { navController.popBackStack() },
                onSaved = {
                    homeRefreshKey += 1
                    navController.popBackStack()
                },
            )
        }

        composable(SleepFlowRoutes.INTELLIGENCE) {
            InterestIntelligenceRoute(
                intelligenceRepository = container.intelligenceRepository,
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(SleepFlowRoutes.INTEGRATIONS) {
            ConnectedAppsRoute(
                integrationRepository = container.integrationRepository,
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(SleepFlowRoutes.AUTOMATION) {
            ExhaustedModeRoute(
                automationRepository = container.automationRepository,
                autoRunOnStart = false,
                onBackClick = {
                    homeRefreshKey += 1
                    navController.popBackStack()
                },
                onPlayNativeFallback = { navController.navigate(SleepFlowRoutes.SESSION_PLAYER) },
            )
        }

        composable(SleepFlowRoutes.AUTOMATION_AUTORUN) {
            ExhaustedModeRoute(
                automationRepository = container.automationRepository,
                autoRunOnStart = true,
                onBackClick = {
                    homeRefreshKey += 1
                    navController.popBackStack()
                },
                onPlayNativeFallback = { navController.navigate(SleepFlowRoutes.SESSION_PLAYER) },
            )
        }

        composable(SleepFlowRoutes.SETTINGS) {
            SettingsRoute(
                authRepository = container.authRepository,
                profileRepository = container.profileRepository,
                onBackClick = {
                    homeRefreshKey += 1
                    navController.popBackStack()
                },
                onEditInterestsClick = { navController.navigate(SleepFlowRoutes.INTERESTS_EDIT) },
                onInspectIntelligenceClick = { navController.navigate(SleepFlowRoutes.INTELLIGENCE) },
                onConnectedAppsClick = { navController.navigate(SleepFlowRoutes.INTEGRATIONS) },
                onSignedOut = {
                    isAuthenticated = false
                    activeSharePayload = null
                    navController.navigate(SleepFlowRoutes.WELCOME) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
    }
}
