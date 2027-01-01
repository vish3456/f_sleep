package com.sleepflow.features.breathing

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SurfaceRaised
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BreathingStudioRoute(
    onBackClick: () -> Unit,
    onContinueToStory: () -> Unit,
    vm: BreathingStudioViewModel = viewModel(),
) {
    val state by vm.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(state.phase, state.isRunning) {
        if (state.isRunning && state.hapticsEnabled &&
            (state.phase == BreathingPhase.INHALE || state.phase == BreathingPhase.EXHALE)
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    BreathingStudioScreen(
        state = state,
        onBackClick = onBackClick,
        onPatternSelect = vm::selectPattern,
        onDurationSelect = vm::selectDuration,
        onHapticsToggle = vm::toggleHaptics,
        onStartOrResume = vm::startOrResume,
        onPause = vm::pause,
        onReset = vm::reset,
        onContinueToStory = onContinueToStory,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreathingStudioScreen(
    state: BreathingStudioUiState,
    onBackClick: () -> Unit,
    onPatternSelect: (BreathingPattern) -> Unit,
    onDurationSelect: (Int) -> Unit,
    onHapticsToggle: (Boolean) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onContinueToStory: () -> Unit,
) {
    val animDuration = when (state.phase) {
        BreathingPhase.INHALE -> state.pattern.inhaleSeconds.coerceAtLeast(1) * 1000
        BreathingPhase.EXHALE -> state.pattern.exhaleSeconds.coerceAtLeast(1) * 1000
        else -> 900
    }
    val orbScale by animateFloatAsState(
        targetValue = state.phase.targetOrbScale,
        animationSpec = tween(durationMillis = animDuration, easing = FastOutSlowInEasing),
        label = "breath_orb_scale",
    )

    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SleepFlowSpacing.lg)
                .padding(top = SleepFlowSpacing.md, bottom = SleepFlowSpacing.lg),
        ) {
            SleepFlowTopBar(
                title = "Breathing Studio",
                onBackClick = onBackClick,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
            ) {
                Text(
                    text = state.pattern.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SoftWhite,
                )
                Text(
                    text = state.pattern.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                    textAlign = TextAlign.Center,
                )

                // Multi-petal glowing breathing orb
                Box(
                    modifier = Modifier
                        .size(250.dp)
                        .padding(vertical = SleepFlowSpacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = size.minDimension * 0.46f
                        val coreRadius = maxRadius * orbScale

                        // Outer soft halo
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    SleepPurple.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = maxRadius * (0.85f + 0.15f * orbScale),
                            ),
                            center = center,
                            radius = maxRadius * (0.85f + 0.15f * orbScale),
                        )

                        // Six gently orbiting lotus petals
                        val petalCount = 6
                        val spread = coreRadius * 0.34f
                        for (i in 0 until petalCount) {
                            val angle = (2 * PI * i / petalCount) + orbScale * 0.45
                            val petalCenter = Offset(
                                x = center.x + (cos(angle) * spread).toFloat(),
                                y = center.y + (sin(angle) * spread).toFloat(),
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Lavender.copy(alpha = 0.26f),
                                        SleepPurple.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                    center = petalCenter,
                                    radius = coreRadius * 0.62f,
                                ),
                                center = petalCenter,
                                radius = coreRadius * 0.62f,
                            )
                        }

                        // Core orb
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    SoftWhite.copy(alpha = 0.42f),
                                    Lavender.copy(alpha = 0.38f),
                                    SleepPurple.copy(alpha = 0.55f),
                                ),
                                center = center,
                                radius = coreRadius * 0.68f,
                            ),
                            center = center,
                            radius = coreRadius * 0.68f,
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.phase.label,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = SoftWhite,
                        )
                        if (state.isRunning || state.isPaused) {
                            Text(
                                text = "${state.phaseSecondsRemaining}s",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Light,
                                ),
                                color = SoftWhite,
                            )
                        } else {
                            Text(
                                text = state.pattern.cadenceLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = Lavender,
                            )
                        }
                    }
                }

                Text(
                    text = state.phase.instruction,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Lavender,
                    textAlign = TextAlign.Center,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Time left ${formatBreathingTime(state.totalSecondsRemaining)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MutedText,
                    )
                    Text(
                        text = "Cycles ${state.completedCycles}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MutedText,
                    )
                }

                // Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
                ) {
                    if (state.isRunning && !state.isPaused) {
                        SleepFlowPrimaryButton(
                            text = "Pause",
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        SleepFlowPrimaryButton(
                            text = if (state.isPaused) "Resume" else "Begin breathing",
                            onClick = onStartOrResume,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SleepFlowSecondaryButton(
                        text = "Reset",
                        onClick = onReset,
                    )
                }

                // Pattern & Duration cards
                SleepFlowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm)) {
                        Text(
                            text = "Breathing Pattern",
                            style = MaterialTheme.typography.titleSmall,
                            color = Lavender,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        ) {
                            BreathingPattern.entries.forEach { pattern ->
                                SleepFlowSelectableChip(
                                    label = "${pattern.title} (${pattern.cadenceLabel})",
                                    selected = state.pattern == pattern,
                                    onClick = { onPatternSelect(pattern) },
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = "Duration",
                            style = MaterialTheme.typography.titleSmall,
                            color = Lavender,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        ) {
                            listOf(2, 5, 10).forEach { mins ->
                                SleepFlowSelectableChip(
                                    label = "${mins}m",
                                    selected = state.selectedDurationMinutes == mins,
                                    onClick = { onDurationSelect(mins) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Gentle haptic cues",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SoftWhite,
                                )
                                Text(
                                    text = "Subtle pulse when inhale or exhale begins",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedText,
                                )
                            }
                            Switch(
                                checked = state.hapticsEnabled,
                                onCheckedChange = onHapticsToggle,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SoftWhite,
                                    checkedTrackColor = SleepPurple,
                                    uncheckedThumbColor = MutedText,
                                    uncheckedTrackColor = SurfaceRaised,
                                ),
                            )
                        }
                    }
                }

                SleepFlowSecondaryButton(
                    text = "Continue into bedtime story",
                    onClick = onContinueToStory,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun formatBreathingTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}
