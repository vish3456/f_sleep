package com.sleepflow.features.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository

@Composable
fun SplashRoute(
    authRepository: AuthRepository,
    profileRepository: ProfileRepository,
    onNavigateWelcome: () -> Unit,
    onNavigateInterests: () -> Unit,
    onNavigateHome: () -> Unit,
) {
    val viewModel: SplashViewModel = viewModel(
        factory = SplashViewModel.Factory(authRepository, profileRepository),
    )
    val destination by viewModel.destination.collectAsState()

    LaunchedEffect(destination) {
        when (destination) {
            SplashDestination.Welcome -> onNavigateWelcome()
            SplashDestination.Interests -> onNavigateInterests()
            SplashDestination.Home -> onNavigateHome()
            SplashDestination.Loading -> Unit
        }
    }

    MidnightBackground {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = "✦", color = MaterialTheme.colorScheme.primary, fontSize = 32.sp)
            Spacer(Modifier.height(SleepFlowSpacing.sm))
            Text(
                text = "SleepFlow",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(SleepFlowSpacing.lg))
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.secondary,
                strokeWidth = 2.dp,
            )
        }
    }
}
