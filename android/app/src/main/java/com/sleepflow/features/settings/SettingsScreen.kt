package com.sleepflow.features.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SleepTimerPreset
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.ProfileRepository
import java.util.Locale

@Composable
fun SettingsRoute(
    authRepository: AuthRepository,
    profileRepository: ProfileRepository,
    onBackClick: () -> Unit,
    onEditInterestsClick: () -> Unit,
    onInspectIntelligenceClick: () -> Unit = {},
    onConnectedAppsClick: () -> Unit = {},
    onSignedOut: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(authRepository, profileRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.signedOut) {
        if (uiState.signedOut) onSignedOut()
    }

    SettingsScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onEditInterestsClick = onEditInterestsClick,
        onInspectIntelligenceClick = onInspectIntelligenceClick,
        onConnectedAppsClick = onConnectedAppsClick,
        onSelectLanguage = viewModel::selectLanguage,
        onSelectStyle = viewModel::selectStyle,
        onSetSpeed = viewModel::setSpeed,
        onSelectMinutes = viewModel::selectMinutes,
        onSaveClick = viewModel::savePreferences,
        onSignOutClick = viewModel::signOut,
        onConfirmDeleteAccount = viewModel::deleteAccount,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onEditInterestsClick: () -> Unit,
    onInspectIntelligenceClick: () -> Unit = {},
    onConnectedAppsClick: () -> Unit = {},
    onSelectLanguage: (String) -> Unit,
    onSelectStyle: (NarrationStyle) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSaveClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onConfirmDeleteAccount: () -> Unit,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }

    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(title = "Settings", onBackClick = onBackClick)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(SleepFlowSpacing.sm))
                SleepFlowCard {
                    Text(
                        text = uiState.displayName ?: "Account",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (uiState.email.isNotBlank()) {
                        Text(
                            text = uiState.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    SleepFlowSecondaryButton(
                        text = "Edit interests",
                        onClick = onEditInterestsClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    SleepFlowSecondaryButton(
                        text = "Inspect AI interest profile",
                        onClick = onInspectIntelligenceClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    SleepFlowSecondaryButton(
                        text = "Connected apps",
                        onClick = onConnectedAppsClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = "Language",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    AppLanguage.entries.forEach { lang ->
                        SleepFlowSelectableChip(
                            label = lang.nativeLabel,
                            selected = AppLanguage.fromCode(uiState.languageCode) == lang,
                            onClick = { onSelectLanguage(lang.code) },
                        )
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = "Narration style",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    NarrationStyle.entries.forEach { style ->
                        SleepFlowSelectableChip(
                            label = style.displayName,
                            selected = uiState.narrationStyle == style,
                            onClick = { onSelectStyle(style) },
                        )
                    }
                }
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                Text(
                    text = "Deep Sleep uses an ultra-slow, soft, breath-paced voice designed for effortless rest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(SleepFlowSpacing.md))
                SleepFlowCard {
                    Text(
                        text = String.format(Locale.US, "Speaking speed: %.2fx", uiState.narrationSpeed),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Slider(
                        value = uiState.narrationSpeed,
                        onValueChange = onSetSpeed,
                        valueRange = 0.75f..1.50f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.secondary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = "Default timer",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    SleepTimerPreset.entries.forEach { preset ->
                        SleepFlowSelectableChip(
                            label = preset.label,
                            selected = uiState.defaultSessionMinutes == preset.minutes,
                            onClick = { onSelectMinutes(preset.minutes) },
                        )
                    }
                }

                uiState.statusMessage?.let { msg ->
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                uiState.errorMessage?.let { err ->
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                SleepFlowPrimaryButton(
                    text = "Save preferences",
                    onClick = onSaveClick,
                    isLoading = uiState.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(SleepFlowSpacing.lg))
                SleepFlowCard {
                    Text(
                        text = "Privacy & data",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "SleepFlow never listens continuously in the background and does " +
                            "not store raw voice recordings by default. You can delete your " +
                            "account and all personal data anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    SleepFlowSecondaryButton(
                        text = "Sign out",
                        onClick = onSignOutClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    TextButton(onClick = { showDeleteDialog = true }) {
                        Text(
                            text = "Delete account & data",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Spacer(Modifier.height(SleepFlowSpacing.lg))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = SurfaceNavy,
            title = { Text("Delete account?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "This permanently removes your SleepFlow profile, interests, preferences, " +
                        "and session records.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onConfirmDeleteAccount()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.secondary)
                }
            },
        )
    }
}
