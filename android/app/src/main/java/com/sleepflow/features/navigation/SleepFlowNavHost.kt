package com.sleepflow.features.navigation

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
import com.sleepflow.features.authentication.AuthRoute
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
                onStartNightClick = { navController.navigate(SleepFlowRoutes.SESSION_PLAYER) },
                onToggleExhaustedAutoRun = {
                    navController.navigate(SleepFlowRoutes.AUTOMATION_AUTORUN)
                },
                onOpenExhaustedModeClick = {
                    navController.navigate(SleepFlowRoutes.AUTOMATION)
                },
                onEditInterestsClick = { navController.navigate(SleepFlowRoutes.INTERESTS_EDIT) },
                onLibraryClick = { navController.navigate(SleepFlowRoutes.LIBRARY) },
                onHistoryClick = { navController.navigate(SleepFlowRoutes.HISTORY) },
                onSettingsClick = { navController.navigate(SleepFlowRoutes.SETTINGS) },
            )
        }

        composable(SleepFlowRoutes.SESSION_PLAYER) {
            SessionPlayerRoute(
                profileRepository = container.profileRepository,
                contentRepository = container.contentRepository,
                recommendationRepository = container.recommendationRepository,
                voiceRepository = container.voiceRepository,
                sessionRepository = container.sessionRepository,
                savedContentRepository = container.savedContentRepository,
                narrationEngineFactory = { container.createNarrationEngine() },
                voiceInputEngineFactory = { container.createVoiceInputEngine() },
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
