package com.sleepflow.features.architect

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTextField
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.QuietError
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceRaised
import com.sleepflow.core.dsa.BanditArm
import com.sleepflow.core.dsa.NightBlueprint
import com.sleepflow.domain.repository.IntelligenceRepository
import com.sleepflow.domain.repository.RecommendationRepository
import com.sleepflow.features.soundscape.SoundscapeEngine
import com.sleepflow.features.soundscape.SoundscapePreset
import kotlin.math.roundToInt

private val MOOD_OPTIONS = listOf("exhausted", "overthinking", "curious", "restless")
private val AMBER_CONFLICT = Color(0xFFF3C982)
private val TEAL_EXPLORE = Color(0xFF7EC8C1)

@Composable
fun CognitiveArchitectRoute(
    intelligenceRepository: IntelligenceRepository,
    recommendationRepository: RecommendationRepository,
    soundscapeEngine: SoundscapeEngine,
    onBackClick: () -> Unit,
    onLaunchBlueprint: (NightBlueprint) -> Unit,
) {
    val vm: CognitiveArchitectViewModel = viewModel(
        factory = CognitiveArchitectViewModel.Factory(
            intelligenceRepository = intelligenceRepository,
            recommendationRepository = recommendationRepository,
        ),
    )
    val state by vm.uiState.collectAsState()

    CognitiveArchitectScreen(
        state = state,
        onBackClick = onBackClick,
        onSelectMood = vm::selectMood,
        onSelectEnergy = vm::selectEnergy,
        onMinutesChange = vm::setMinutes,
        onTopicChange = vm::onTopicChange,
        onTemperatureChange = vm::setExplorationTemperature,
        onToggleProof = vm::toggleProofTrace,
        onReasonClick = vm::reasonMyNight,
        onApplyAndLaunch = { bp ->
            val preset = SoundscapePreset.entries.firstOrNull {
                it.name.equals(bp.soundscapePreset, ignoreCase = true)
            } ?: SoundscapePreset.RAINY_CABIN
            soundscapeEngine.applyPreset(preset)
            onLaunchBlueprint(bp)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CognitiveArchitectScreen(
    state: CognitiveArchitectUiState,
    onBackClick: () -> Unit,
    onSelectMood: (String) -> Unit,
    onSelectEnergy: (Int) -> Unit,
    onMinutesChange: (Int) -> Unit,
    onTopicChange: (String) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onToggleProof: () -> Unit,
    onReasonClick: () -> Unit,
    onApplyAndLaunch: (NightBlueprint) -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.xs),
        ) {
            SleepFlowTopBar(
                title = "Cognitive Architect",
                onBackClick = onBackClick,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
            ) {
                Text(
                    text = "Combines a forward-chaining Logic Rule Solver (R1–R8) with a Beta-Bernoulli Contextual Bandit to synthesize a conflict-free bedtime blueprint.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )

                // Inputs Card
                SleepFlowCard {
                    Text("Mood", style = MaterialTheme.typography.titleSmall, color = Lavender)
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        MOOD_OPTIONS.forEach { mood ->
                            SleepFlowSelectableChip(
                                label = mood.replaceFirstChar { it.uppercase() },
                                selected = state.selectedMood == mood,
                                onClick = { onSelectMood(mood) },
                            )
                        }
                    }

                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Text("Energy Level (${state.energyLevel}/5)", style = MaterialTheme.typography.titleSmall, color = Lavender)
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs)) {
                        (1..5).forEach { lvl ->
                            SleepFlowSelectableChip(
                                label = "$lvl",
                                selected = state.energyLevel == lvl,
                                onClick = { onSelectEnergy(lvl) },
                            )
                        }
                    }

                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Time Window", style = MaterialTheme.typography.labelLarge, color = MutedText)
                        Text("${state.availableMinutes} min", style = MaterialTheme.typography.labelLarge, color = SoftWhite)
                    }
                    Slider(
                        value = state.availableMinutes.toFloat(),
                        onValueChange = { onMinutesChange(it.roundToInt()) },
                        valueRange = 15f..120f,
                        steps = 20,
                        colors = SliderDefaults.colors(
                            thumbColor = Lavender,
                            activeTrackColor = SleepPurple,
                            inactiveTrackColor = SubtleBorder,
                        ),
                    )

                    SleepFlowTextField(
                        value = state.requestedTopic,
                        onValueChange = onTopicChange,
                        label = "Optional topic (try 'mystery' while exhausted)",
                    )

                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Bandit Exploration", style = MaterialTheme.typography.labelLarge, color = MutedText)
                        Text(
                            text = when {
                                state.explorationTemperature < 0.25f -> "Exploit Favorites"
                                state.explorationTemperature > 0.65f -> "Curious Explore"
                                else -> "Balanced (${"%.2f".format(state.explorationTemperature)})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TEAL_EXPLORE,
                        )
                    }
                    Slider(
                        value = state.explorationTemperature,
                        onValueChange = onTemperatureChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = TEAL_EXPLORE,
                            activeTrackColor = TEAL_EXPLORE,
                            inactiveTrackColor = SubtleBorder,
                        ),
                    )

                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    SleepFlowPrimaryButton(
                        text = if (state.isLoading) "Reasoning..." else "Reason My Night",
                        onClick = onReasonClick,
                        isLoading = state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                state.statusMessage?.let { msg ->
                    Text(text = msg, style = MaterialTheme.typography.labelSmall, color = Lavender)
                }

                if (state.isLoading && state.reasonResult == null) {
                    CircularProgressIndicator(
                        color = Lavender,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }

                // Resolved Contradictions
                state.reasonResult?.resolvedConflicts?.forEach { conflict ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = AMBER_CONFLICT.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AMBER_CONFLICT.copy(alpha = 0.48f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(SleepFlowSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "Conflict Resolved · ${conflict.conflictType.replace('_', ' ').uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AMBER_CONFLICT,
                            )
                            Text(text = conflict.description, style = MaterialTheme.typography.bodySmall, color = SoftWhite)
                            Text(text = "→ ${conflict.resolution}", style = MaterialTheme.typography.bodySmall, color = Lavender)
                        }
                    }
                }

                // Executable Night Prescription Card
                state.reasonResult?.let { reason ->
                    val bp = reason.blueprint
                    SleepFlowCard {
                        Text(
                            text = "Executable Night Blueprint",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SoftWhite,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = "Voice: ${bp.narrationStyle} (${bp.narrationSpeed}x) · Timer: ${bp.timerMinutes}m · Dim: ${if (bp.enableNightDim) "ON" else "OFF"}\n" +
                                "Soundscape: ${bp.soundscapePreset.replace('_', ' ')}\n" +
                                if (bp.breathingMinutes > 0) "Breathing: ${bp.breathingMinutes}m ${bp.breathingPattern}\n" else "" +
                                "Prompt: \"${bp.storyPrompt}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.md))
                        SleepFlowPrimaryButton(
                            text = "Apply & Launch Full Night",
                            onClick = { onApplyAndLaunch(bp) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(text = reason.disclaimer, style = MaterialTheme.typography.labelSmall, color = MutedText)
                    }
                }

                // Live Bayesian Bandit Posterior Uncertainty Chart
                state.banditResult?.let { bandit ->
                    SleepFlowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Bayesian Bandit Posteriors (μ ± σ)",
                                style = MaterialTheme.typography.titleSmall,
                                color = Lavender,
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = (if (bandit.decisionMode == "explore") TEAL_EXPLORE else SleepPurple).copy(alpha = 0.2f),
                            ) {
                                Text(
                                    text = bandit.decisionMode.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (bandit.decisionMode == "explore") TEAL_EXPLORE else Lavender,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(text = bandit.explanation, style = MaterialTheme.typography.bodySmall, color = MutedText)
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        bandit.arms.take(6).forEach { arm ->
                            BanditPosteriorRow(arm = arm, isWinner = arm.category == bandit.selectedCategory)
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }

                // Forward-Chaining Proof Trace
                state.reasonResult?.let { reason ->
                    SleepFlowSelectableChip(
                        label = if (state.showProofTrace) "Hide Logic Proof (R1–R8)" else "Show Logic Proof (R1–R8)",
                        selected = state.showProofTrace,
                        onClick = onToggleProof,
                    )
                    if (state.showProofTrace) {
                        SleepFlowCard {
                            Text(
                                text = "Forward-Chaining Proof Trace",
                                style = MaterialTheme.typography.titleSmall,
                                color = Lavender,
                            )
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            reason.firedRules.forEach { rule ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        text = "${rule.ruleId} · ${rule.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SoftWhite,
                                    )
                                    Text(
                                        text = "IF ${rule.premise}\nTHEN ${rule.conclusion}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedText,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
            }
        }
    }
}

@Composable
private fun BanditPosteriorRow(arm: BanditArm, isWinner: Boolean) {
    val barColor = when {
        arm.decisionMode == "avoided" -> QuietError.copy(alpha = 0.55f)
        isWinner && arm.decisionMode == "explore" -> TEAL_EXPLORE
        isWinner -> Lavender
        else -> SleepPurple.copy(alpha = 0.7f)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = arm.label + if (isWinner) " ★" else "",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (isWinner) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (arm.decisionMode == "avoided") MutedText else SoftWhite,
            )
            Text(
                text = if (arm.decisionMode == "avoided") "AVOIDED" else "μ=${"%.2f".format(arm.posteriorMean)} ±${"%.2f".format(arm.uncertainty)}",
                style = MaterialTheme.typography.labelSmall,
                color = barColor,
            )
        }
        Spacer(Modifier.height(3.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
        ) {
            val y = size.height / 2f
            drawLine(
                color = SurfaceRaised,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            val lo = (arm.posteriorMean - arm.uncertainty).coerceIn(0f, 1f) * size.width
            val hi = (arm.posteriorMean + arm.uncertainty).coerceIn(0f, 1f) * size.width
            val muX = arm.posteriorMean.coerceIn(0f, 1f) * size.width
            drawLine(
                color = barColor.copy(alpha = 0.45f),
                start = Offset(lo, y),
                end = Offset(hi, y),
                strokeWidth = 8f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = barColor,
                radius = 5.5f,
                center = Offset(muX, y),
            )
        }
    }
}
