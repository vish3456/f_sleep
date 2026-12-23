package com.sleepflow.features.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.BuildConfig
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTextField
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.network.NetworkConfig
import com.sleepflow.data.local.TokenStore
import com.sleepflow.domain.repository.AuthRepository
import kotlinx.coroutines.launch

@Composable
fun AuthRoute(
    authRepository: AuthRepository,
    tokenStore: TokenStore,
    initialSignUpMode: Boolean,
    onBackClick: () -> Unit,
    onAuthenticated: (onboardingCompleted: Boolean) -> Unit,
) {
    val viewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(authRepository, initialSignUpMode),
    )
    val uiState by viewModel.uiState.collectAsState()
    val savedDebugUrl by tokenStore.debugBaseUrlFlow.collectAsState(initial = null)
    val activeDebugUrl = savedDebugUrl?.takeIf { it.isNotBlank() } ?: NetworkConfig.apiBaseUrl
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(uiState.authenticatedOnboardingCompleted) {
        uiState.authenticatedOnboardingCompleted?.let { completed ->
            onAuthenticated(completed)
        }
    }

    AuthScreen(
        uiState = uiState,
        activeDebugUrl = if (BuildConfig.DEBUG) activeDebugUrl else null,
        onSaveDebugUrl = { url ->
            coroutineScope.launch { tokenStore.saveDebugBaseUrl(url) }
        },
        onBackClick = onBackClick,
        onDisplayNameChanged = viewModel::onDisplayNameChanged,
        onEmailChanged = viewModel::onEmailChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onSubmit = viewModel::submit,
        onToggleMode = viewModel::toggleMode,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    uiState: AuthUiState,
    activeDebugUrl: String? = null,
    onSaveDebugUrl: (String) -> Unit = {},
    onBackClick: () -> Unit,
    onDisplayNameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
) {
    var showDevApiEditor by remember { mutableStateOf(false) }
    var draftDevUrl by remember(activeDebugUrl) { mutableStateOf(activeDebugUrl.orEmpty()) }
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

            if (activeDebugUrl != null) {
                Spacer(Modifier.height(SleepFlowSpacing.xl))
                TextButton(
                    onClick = { showDevApiEditor = !showDevApiEditor },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = if (showDevApiEditor) {
                            "Hide Dev API"
                        } else {
                            "Dev API: $activeDebugUrl · Change"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (showDevApiEditor) {
                    SleepFlowCard {
                        Text(
                            text = "Debug server URL",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        ) {
                            listOf(
                                "LAN 192.168.31.160" to "http://192.168.31.160:8000/api/v1/",
                                "Emulator 10.0.2.2" to "http://10.0.2.2:8000/api/v1/",
                                "USB 127.0.0.1" to "http://127.0.0.1:8000/api/v1/",
                            ).forEach { (label, presetUrl) ->
                                SleepFlowSelectableChip(
                                    label = label,
                                    selected = draftDevUrl.trim() == presetUrl,
                                    onClick = { draftDevUrl = presetUrl },
                                )
                            }
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        SleepFlowTextField(
                            value = draftDevUrl,
                            onValueChange = { draftDevUrl = it },
                            label = "API Base URL",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        SleepFlowSecondaryButton(
                            text = "Save server URL",
                            onClick = {
                                onSaveDebugUrl(draftDevUrl)
                                showDevApiEditor = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
