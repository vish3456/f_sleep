package com.sleepflow.features.onboarding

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.ContentMode
import com.sleepflow.domain.model.NarrationStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NarrationPreferencesScreen(
    viewModel: OnboardingPreferencesViewModel,
    onBackClick: () -> Unit,
    onContinueClick: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(title = "Step 2 of 3", onBackClick = onBackClick)
            Spacer(Modifier.height(SleepFlowSpacing.md))
            Text(
                text = "How should stories feel?",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(SleepFlowSpacing.lg))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "Language",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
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
                            onClick = { viewModel.selectLanguage(lang.code) },
                        )
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.lg))
                Text(
                    text = "Narration style",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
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
                            onClick = { viewModel.selectNarrationStyle(style) },
                        )
                    }
                }
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                Text(
                    text = "Deep Sleep uses an ultra-slow, soft, breath-paced voice designed for effortless rest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(SleepFlowSpacing.lg))
                SleepFlowCard {
                    Text(
                        text = String.format(Locale.US, "Speaking speed: %.2fx", uiState.narrationSpeed),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Slider(
                        value = uiState.narrationSpeed,
                        onValueChange = viewModel::setNarrationSpeed,
                        valueRange = 0.75f..1.50f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.secondary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                    Text(
                        text = "Tip: Deep Sleep & Calm automatically slow down further as your session winds down.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(SleepFlowSpacing.lg))
                Text(
                    text = "Content mix",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    ContentMode.entries.forEach { mode ->
                        SleepFlowSelectableChip(
                            label = mode.displayName,
                            selected = uiState.contentMode == mode,
                            onClick = { viewModel.selectContentMode(mode) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(SleepFlowSpacing.md))
            SleepFlowPrimaryButton(
                text = "Continue",
                onClick = onContinueClick,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.md))
        }
    }
}
