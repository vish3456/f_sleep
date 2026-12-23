package com.sleepflow.features.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sleepflow.core.common.AppContainer
import com.sleepflow.features.authentication.AuthRoute
import com.sleepflow.features.history.HistoryRoute
import com.sleepflow.features.home.HomeRoute
import com.sleepflow.features.interests.InterestsRoute
import com.sleepflow.features.onboarding.NarrationPreferencesScreen
import com.sleepflow.features.onboarding.OnboardingPreferencesViewModel
import com.sleepflow.features.onboarding.SplashRoute
import com.sleepflow.features.onboarding.WelcomeScreen
import com.sleepflow.features.playback.SessionPlayerRoute
import com.sleepflow.features.settings.SettingsRoute
import com.sleepflow.features.sleep.TimerConfigScreen

@Composable
fun SleepFlowNavHost(container: AppContainer) {
    val navController = rememberNavController()
    var homeRefreshKey by remember { mutableIntStateOf(0) }

    // Shared across Narration -> Timer steps during onboarding.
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
                    navController.navigate(SleepFlowRoutes.WELCOME) {
                        popUpTo(SleepFlowRoutes.SPLASH) { inclusive = true }
                    }
                },
                onNavigateInterests = {
                    navController.navigate(SleepFlowRoutes.INTERESTS_ONBOARDING) {
                        popUpTo(SleepFlowRoutes.SPLASH) { inclusive = true }
                    }
                },
                onNavigateHome = {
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
                refreshKey = homeRefreshKey,
                onStartNightClick = { navController.navigate(SleepFlowRoutes.SESSION_PLAYER) },
                onEditInterestsClick = { navController.navigate(SleepFlowRoutes.INTERESTS_EDIT) },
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

        composable(SleepFlowRoutes.SETTINGS) {
            SettingsRoute(
                authRepository = container.authRepository,
                profileRepository = container.profileRepository,
                onBackClick = {
                    homeRefreshKey += 1
                    navController.popBackStack()
                },
                onEditInterestsClick = { navController.navigate(SleepFlowRoutes.INTERESTS_EDIT) },
                onSignedOut = {
                    navController.navigate(SleepFlowRoutes.WELCOME) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
    }
}
