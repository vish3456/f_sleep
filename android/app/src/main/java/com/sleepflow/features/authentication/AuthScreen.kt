package com.sleepflow.features.authentication

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowTextField
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.repository.AuthRepository

@Composable
fun AuthRoute(
    authRepository: AuthRepository,
    initialSignUpMode: Boolean,
    onBackClick: () -> Unit,
    onAuthenticated: (onboardingCompleted: Boolean) -> Unit,
) {
    val viewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(authRepository, initialSignUpMode),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.authenticatedOnboardingCompleted) {
        uiState.authenticatedOnboardingCompleted?.let { completed ->
            onAuthenticated(completed)
        }
    }

    AuthScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onDisplayNameChanged = viewModel::onDisplayNameChanged,
        onEmailChanged = viewModel::onEmailChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onSubmit = viewModel::submit,
        onToggleMode = viewModel::toggleMode,
    )
}

@Composable
fun AuthScreen(
    uiState: AuthUiState,
    onBackClick: () -> Unit,
    onDisplayNameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = if (uiState.isSignUpMode) "Create account" else "Sign in",
                onBackClick = onBackClick,
            )
            Spacer(Modifier.height(SleepFlowSpacing.lg))
            Text(
                text = if (uiState.isSignUpMode) "Make SleepFlow yours" else "Welcome back",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = if (uiState.isSignUpMode) {
                    "Your preferences stay private and follow you across nights."
                } else {
                    "Sign in to return to your quiet space."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(SleepFlowSpacing.lg))

            if (uiState.isSignUpMode) {
                SleepFlowTextField(
                    value = uiState.displayName,
                    onValueChange = onDisplayNameChanged,
                    label = "First name (optional)",
                )
                Spacer(Modifier.height(SleepFlowSpacing.sm))
            }

            SleepFlowTextField(
                value = uiState.email,
                onValueChange = onEmailChanged,
                label = "Email",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            Spacer(Modifier.height(SleepFlowSpacing.sm))
            SleepFlowTextField(
                value = uiState.password,
                onValueChange = onPasswordChanged,
                label = if (uiState.isSignUpMode) "Password (min 8 characters)" else "Password",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
            )

            uiState.errorMessage?.let { error ->
                Spacer(Modifier.height(SleepFlowSpacing.sm))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(SleepFlowSpacing.lg))
            SleepFlowPrimaryButton(
                text = if (uiState.isSignUpMode) "Continue" else "Sign in",
                onClick = onSubmit,
                isLoading = uiState.isLoading,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.sm))
            TextButton(
                onClick = onToggleMode,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    text = if (uiState.isSignUpMode) {
                        "Already have an account? Sign in"
                    } else {
                        "New here? Create an account"
                    },
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
