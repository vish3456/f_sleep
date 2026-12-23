package com.sleepflow.features.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepFlowTheme
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.repository.AutomationRepository
import com.sleepflow.domain.repository.ProfileRepository
import java.util.Locale

@Composable
fun HomeRoute(
    profileRepository: ProfileRepository,
    automationRepository: AutomationRepository? = null,
    refreshKey: Int,
    onStartNightClick: () -> Unit,
    onToggleExhaustedAutoRun: () -> Unit = {},
    onOpenExhaustedModeClick: () -> Unit = {},
    onEditInterestsClick: () -> Unit,
    onLibraryClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(profileRepository, automationRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(refreshKey) {
        if (refreshKey > 0) viewModel.refreshProfile()
    }

    HomeScreen(
        uiState = uiState,
        onStartNightClick = onStartNightClick,
        onToggleExhaustedMode = { enabled ->
            viewModel.setExhaustedMode(enabled, onEnabledLaunch = onToggleExhaustedAutoRun)
        },
        onOpenExhaustedModeClick = onOpenExhaustedModeClick,
        onRetryClick = viewModel::refreshProfile,
        onEditInterestsClick = onEditInterestsClick,
        onLibraryClick = onLibraryClick,
        onHistoryClick = onHistoryClick,
        onSettingsClick = onSettingsClick,
    )
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onStartNightClick: () -> Unit,
    onToggleExhaustedMode: (Boolean) -> Unit = {},
    onOpenExhaustedModeClick: () -> Unit = {},
    onRetryClick: () -> Unit,
    onEditInterestsClick: () -> Unit,
    onLibraryClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MidnightBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "✦",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 28.sp,
            )
            Spacer(Modifier.height(SleepFlowSpacing.md))
            Text(
                text = uiState.greeting,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "Let the day gently fade away.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(SleepFlowSpacing.xl))
            SleepFlowPrimaryButton(
                text = "Start my night",
                onClick = onStartNightClick,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.sm))

            SleepFlowCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Exhausted mode · Auto-pick YouTube",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Turn on to auto-search YouTube for your favorite calm content.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.exhaustedModeEnabled,
                        onCheckedChange = onToggleExhaustedMode,
                    )
                }
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                TextButton(onClick = onOpenExhaustedModeClick) {
                    Text(
                        text = "Auto-pick on YouTube",
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            Spacer(Modifier.height(SleepFlowSpacing.sm))

            if (uiState.isLoading) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
            } else {
                SleepFlowCard {
                    Text(
                        text = "Tonight's setup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = String.format(
                            Locale.US,
                            "Timer: %d min · %s · %s (%.2fx) · %d topics",
                            uiState.defaultSessionMinutes,
                            AppLanguage.fromCode(uiState.languageCode).nativeLabel,
                            uiState.narrationStyle.displayName,
                            uiState.narrationSpeed,
                            uiState.interestCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Spacer(Modifier.height(SleepFlowSpacing.sm))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onRetryClick) {
                    Text("Retry", color = MaterialTheme.colorScheme.secondary)
                }
            }

            Spacer(Modifier.height(SleepFlowSpacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                SleepFlowSecondaryButton(
                    text = "Library",
                    onClick = onLibraryClick,
                    modifier = Modifier.weight(1f),
                )
                SleepFlowSecondaryButton(
                    text = "History",
                    onClick = onHistoryClick,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                SleepFlowSecondaryButton(
                    text = "Interests",
                    onClick = onEditInterestsClick,
                    modifier = Modifier.weight(1f),
                )
                SleepFlowSecondaryButton(
                    text = "Settings",
                    onClick = onSettingsClick,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF080B18)
@Composable
private fun HomeScreenPreview() {
    SleepFlowTheme {
        HomeScreen(
            uiState = HomeUiState(
                displayName = "Aarav",
                defaultSessionMinutes = 45,
                interestCount = 4,
            ),
            onStartNightClick = {},
            onRetryClick = {},
            onEditInterestsClick = {},
            onSettingsClick = {},
        )
    }
}
