package com.sleepflow.features.sleeparc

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceRaised
import com.sleepflow.domain.model.CalmSlopeOption
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SleepArcPlan
import com.sleepflow.domain.repository.RecommendationRepository
import kotlin.math.exp
import kotlin.math.roundToInt

private val ARC_SLOT_COLORS = listOf(
    Color(0xFF9C8CFF),
    Color(0xFF7B9CFF),
    Color(0xFF7EC8C1),
    Color(0xFFB38BFF),
    Color(0xFF8AA8FF),
    Color(0xFFD5B8FF),
)

@Composable
fun SleepArcRoute(
    recommendationRepository: RecommendationRepository,
    onBackClick: () -> Unit,
    onPlaySleepArc: (queue: List<RecommendedStory>, targetMinutes: Int) -> Unit,
) {
    val vm: SleepArcViewModel = viewModel(
        factory = SleepArcViewModel.Factory(recommendationRepository),
    )
    val state by vm.uiState.collectAsState()

    SleepArcScreen(
        state = state,
        onBackClick = onBackClick,
        onTargetMinutesChange = vm::setTargetMinutes,
        onSelectSlope = vm::selectSlope,
        onToggleDpTrace = vm::toggleDpTrace,
        onPlayArc = {
            val queue = state.plan?.slots?.map { it.item }.orEmpty()
            if (queue.isNotEmpty()) {
                onPlaySleepArc(queue, state.targetMinutes)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepArcScreen(
    state: SleepArcUiState,
    onBackClick: () -> Unit,
    onTargetMinutesChange: (Int) -> Unit,
    onSelectSlope: (CalmSlopeOption) -> Unit,
    onToggleDpTrace: () -> Unit,
    onPlayArc: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.xs),
        ) {
            SleepFlowTopBar(
                title = "Sleep-Arc Optimizer",
                onBackClick = onBackClick,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
            ) {
                Text(
                    text = "Solves a 0/1 Knapsack DP to pack your calmest stories tightly into your timer along a monotonic calm-descent curve.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )

                // Duration & Slope Controls
                SleepFlowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Target Window",
                            style = MaterialTheme.typography.titleSmall,
                            color = Lavender,
                        )
                        Text(
                            text = "${state.targetMinutes} min",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SoftWhite,
                        )
                    }
                    Slider(
                        value = state.targetMinutes.toFloat(),
                        onValueChange = { onTargetMinutesChange(it.roundToInt()) },
                        valueRange = 15f..120f,
                        steps = 20,
                        colors = SliderDefaults.colors(
                            thumbColor = Lavender,
                            activeTrackColor = SleepPurple,
                            inactiveTrackColor = SubtleBorder,
                        ),
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "Calm-Descent Slope",
                        style = MaterialTheme.typography.labelLarge,
                        color = MutedText,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        CalmSlopeOption.entries.forEach { slope ->
                            SleepFlowSelectableChip(
                                label = slope.label,
                                selected = state.calmnessSlope == slope,
                                onClick = { onSelectSlope(slope) },
                            )
                        }
                    }
                }

                // Live Exponential Calm-Descent Curve Canvas
                val plan = state.plan
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF070A1A),
                    border = BorderStroke(1.dp, SubtleBorder),
                ) {
                    if (state.isLoading || plan == null) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(color = Lavender)
                        }
                    } else {
                        SleepArcCurveCanvas(
                            plan = plan,
                            slope = state.calmnessSlope,
                        )
                    }
                }

                if (plan != null) {
                    val t = plan.telemetry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
                    ) {
                        ArcMetricPill(
                            value = "${(t.utilizationRatio * 100).roundToInt()}%",
                            label = "${t.plannedDurationMinutes}/${t.targetDurationMinutes}m fill",
                            modifier = Modifier.weight(1f),
                        )
                        ArcMetricPill(
                            value = "${(t.arcSmoothnessScore * 100).roundToInt()}%",
                            label = "Smoothness",
                            modifier = Modifier.weight(1f),
                        )
                        ArcMetricPill(
                            value = "${plan.slots.size}",
                            label = "Stories",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    SleepFlowSelectableChip(
                        label = if (state.showDpTrace) "Hide DP Knapsack Trace" else "Show DP Knapsack Trace",
                        selected = state.showDpTrace,
                        onClick = onToggleDpTrace,
                    )
                    if (state.showDpTrace) {
                        SleepFlowCard {
                            Text(
                                text = t.algorithm,
                                style = MaterialTheme.typography.titleSmall,
                                color = Lavender,
                            )
                            Text(
                                text = "Complexity: ${t.complexity} · Candidates: ${t.candidatesConsidered}\nDP states evaluated: ${t.dpStatesEvaluated}\n${plan.summary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                    }

                    // Play CTA
                    SleepFlowPrimaryButton(
                        text = "Play this Sleep Arc",
                        onClick = onPlayArc,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Timeline Slots
                    Text(
                        text = "Optimized Sequence",
                        style = MaterialTheme.typography.titleSmall,
                        color = Lavender,
                    )
                    plan.slots.forEachIndexed { idx, slot ->
                        val color = ARC_SLOT_COLORS[idx % ARC_SLOT_COLORS.size]
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = color.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(SleepFlowSpacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${slot.startMinute}–${slot.endMinute} min · ${slot.stage.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color,
                                    )
                                    Text(
                                        text = slot.item.content.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = SoftWhite,
                                    )
                                    Text(
                                        text = slot.item.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedText,
                                    )
                                }
                                Text(
                                    text = "${(slot.itemEnergy * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Lavender,
                                    modifier = Modifier.padding(start = SleepFlowSpacing.sm),
                                )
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
private fun SleepArcCurveCanvas(
    plan: SleepArcPlan,
    slope: CalmSlopeOption,
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        val totalMin = maxOf(plan.telemetry.plannedDurationMinutes, plan.telemetry.targetDurationMinutes, 1).toFloat()
        val w = size.width
        val h = size.height

        // Draw subtle horizontal guide lines
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            drawLine(
                color = SubtleBorder.copy(alpha = 0.45f),
                start = Offset(0f, h * frac),
                end = Offset(w, h * frac),
                strokeWidth = 1f,
            )
        }

        // Draw DP-chosen story blocks positioned along [startMinute, endMinute]
        plan.slots.forEachIndexed { idx, slot ->
            val x1 = (slot.startMinute / totalMin) * w + 2f
            val x2 = (slot.endMinute / totalMin) * w - 2f
            val barH = (slot.itemEnergy.coerceIn(0.12f, 1f)) * (h * 0.85f)
            val color = ARC_SLOT_COLORS[idx % ARC_SLOT_COLORS.size]
            drawRoundRect(
                color = color.copy(alpha = 0.28f),
                topLeft = Offset(x1, h - barH),
                size = Size((x2 - x1).coerceAtLeast(6f), barH),
                cornerRadius = CornerRadius(10f, 10f),
            )
            drawRoundRect(
                color = color.copy(alpha = 0.75f),
                topLeft = Offset(x1, h - barH),
                size = Size((x2 - x1).coerceAtLeast(6f), 4f),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }

        // Smooth exponential calm-descent curve E(t) = exp(-k * t)
        val curvePath = Path()
        val fillPath = Path()
        val steps = 48
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val y = h - exp(-slope.decayK * t).toFloat() * (h * 0.88f)
            val x = t * w
            if (i == 0) {
                curvePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                curvePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(SleepPurple.copy(alpha = 0.24f), Color.Transparent),
            ),
        )
        drawPath(
            path = curvePath,
            color = Lavender,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun ArcMetricPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = SurfaceRaised.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, SubtleBorder),
    ) {
        Column(
            modifier = Modifier.padding(vertical = SleepFlowSpacing.sm, horizontal = SleepFlowSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Lavender,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedText,
            )
        }
    }
}
