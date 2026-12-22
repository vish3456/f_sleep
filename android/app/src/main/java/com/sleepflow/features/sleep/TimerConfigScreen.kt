package com.sleepflow.features.sleep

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTextField
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.SleepTimerPreset
import com.sleepflow.features.onboarding.OnboardingPreferencesViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerConfigScreen(
    viewModel: OnboardingPreferencesViewModel,
    onBackClick: () -> Unit,
    onFinished: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.completed) {
        if (uiState.completed) onFinished()
    }

    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(title = "Step 3 of 3", onBackClick = onBackClick)
            Spacer(Modifier.height(SleepFlowSpacing.md))
            Text(
                text = "Default sleep timer",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "SleepFlow fades audio and stops playback when this timer finishes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(SleepFlowSpacing.lg))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    SleepTimerPreset.entries.forEach { preset ->
                        SleepFlowSelectableChip(
                            label = preset.label,
                            selected = uiState.customMinutesInput.isBlank() &&
                                uiState.selectedMinutes == preset.minutes,
                            onClick = { viewModel.selectPresetMinutes(preset.minutes) },
                        )
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.lg))
                SleepFlowTextField(
                    value = uiState.customMinutesInput,
                    onValueChange = viewModel::onCustomMinutesChanged,
                    label = "Or custom minutes (5–240)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )

                Spacer(Modifier.height(SleepFlowSpacing.lg))
                SleepFlowCard {
                    Text(
                        text = "How the timer works",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "When the timer ends, SleepFlow stops audio playback and lets your " +
                            "phone follow its normal screen timeout. It cannot power off or " +
                            "forcibly lock your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(SleepFlowSpacing.md))
            SleepFlowPrimaryButton(
                text = "Finish setup",
                onClick = viewModel::finishOnboarding,
                isLoading = uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.md))
        }
    }
}
