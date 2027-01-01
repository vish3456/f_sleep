package com.sleepflow.features.constellation

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.QuietError
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.domain.repository.IntelligenceRepository
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val CLUSTER_COLORS = listOf(
    Color(0xFF9C8CFF), // Cosmic violet
    Color(0xFF7EC8C1), // Ocean teal
    Color(0xFF8AA8FF), // Starlight blue
    Color(0xFFE8C696), // Warm lantern amber
    Color(0xFFB38BFF), // Dream lavender
)

private val BRIDGE_GOLD = Color(0xFFF3D59B)

@Composable
fun ConstellationRoute(
    intelligenceRepository: IntelligenceRepository,
    onBackClick: () -> Unit,
    onPlayTopicStory: (prompt: String, styleKey: String?) -> Unit,
) {
    val vm: ConstellationViewModel = viewModel(
        factory = ConstellationViewModel.Factory(intelligenceRepository),
    )
    val state by vm.uiState.collectAsState()

    ConstellationScreen(
        state = state,
        onBackClick = onBackClick,
        onToggleBridgeMode = vm::toggleBridgeMode,
        onToggleTelemetry = vm::toggleTelemetry,
        onTapNode = vm::onTapNode,
        onDragStart = vm::onDragStart,
        onDragNode = vm::onDragNode,
        onDragEnd = vm::onDragEnd,
        onBoostTopic = vm::boostTopic,
        onToggleAvoidTopic = vm::toggleAvoidTopic,
        onSelectBridgePreset = vm::selectBridgePreset,
        onPlayPrompt = { prompt -> onPlayTopicStory(prompt, "calm") },
        onRefresh = vm::loadConstellation,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConstellationScreen(
    state: ConstellationUiState,
    onBackClick: () -> Unit,
    onToggleBridgeMode: () -> Unit,
    onToggleTelemetry: () -> Unit,
    onTapNode: (String) -> Unit,
    onDragStart: (String) -> Unit,
    onDragNode: (String, Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onBoostTopic: (String) -> Unit,
    onToggleAvoidTopic: (String) -> Unit,
    onSelectBridgePreset: (ConstellationBridge) -> Unit,
    onPlayPrompt: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.xs),
        ) {
            SleepFlowTopBar(
                title = "Mind Constellation",
                onBackClick = onBackClick,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                Text(
                    text = "Drag stars to reshape your universe. Tap two stars in Bridge mode to compute their shortest semantic path.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    SleepFlowSelectableChip(
                        label = "Explore Stars",
                        selected = !state.isBridgeMode,
                        onClick = { if (state.isBridgeMode) onToggleBridgeMode() },
                    )
                    SleepFlowSelectableChip(
                        label = "Dijkstra Bridge",
                        selected = state.isBridgeMode,
                        onClick = { if (!state.isBridgeMode) onToggleBridgeMode() },
                    )
                    SleepFlowSelectableChip(
                        label = "Algorithm Stats",
                        selected = state.showTelemetry,
                        onClick = onToggleTelemetry,
                    )
                }

                // Interactive Starfield Graph Canvas
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF060916),
                    border = BorderStroke(1.dp, SubtleBorder),
                ) {
                    if (state.isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Lavender)
                        }
                    } else {
                        InteractiveConstellationCanvas(
                            nodes = state.nodes,
                            edges = state.edges,
                            selectedTopic = state.selectedTopic,
                            bridgePath = state.activeBridgePath,
                            onTapNode = onTapNode,
                            onDragStart = onDragStart,
                            onDragNode = onDragNode,
                            onDragEnd = onDragEnd,
                        )
                    }
                }

                state.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = Lavender,
                    )
                }

                // Selected node OR Bridge Inspector
                if (state.activeBridgePath.size >= 2 && (state.isBridgeMode || state.activeBridgePrompt != null)) {
                    val labelMap = state.nodes.associate { it.topic to it.label }
                    SleepFlowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Shortest Semantic Bridge",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = BRIDGE_GOLD,
                            )
                            Text(
                                text = "${(state.activeBridgeCoherence * 100).roundToInt()}% coherence",
                                style = MaterialTheme.typography.labelSmall,
                                color = Lavender,
                            )
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = state.activeBridgePath.joinToString("  →  ") { labelMap[it] ?: it },
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftWhite,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        SleepFlowPrimaryButton(
                            text = "Weave story along this bridge",
                            onClick = {
                                val prompt = state.activeBridgePrompt
                                    ?: "A calm bedtime story weaving " + state.activeBridgePath.joinToString(" to ")
                                onPlayPrompt(prompt)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                state.selectedNode?.let { node ->
                    val clusterColor = CLUSTER_COLORS[node.clusterId % CLUSTER_COLORS.size]
                    SleepFlowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = node.label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = SoftWhite,
                                )
                                Text(
                                    text = "PageRank ${(node.pagerankScore * 100).roundToInt()}% · Cluster #${node.clusterId + 1} · ${node.horizon.replace('_', ' ')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (node.isAvoided) QuietError else clusterColor,
                                )
                            }
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        ) {
                            SleepFlowSecondaryButton(
                                text = "Play star",
                                onClick = { onPlayPrompt("A calm bedtime story about ${node.label}") },
                                modifier = Modifier.weight(1f),
                            )
                            SleepFlowSecondaryButton(
                                text = "Boost",
                                onClick = { onBoostTopic(node.topic) },
                                modifier = Modifier.weight(1f),
                            )
                            SleepFlowSecondaryButton(
                                text = if (node.isAvoided) "Restore" else "Quiet",
                                onClick = { onToggleAvoidTopic(node.topic) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (state.bridges.isNotEmpty()) {
                    Text(
                        text = "Discovered Bridges",
                        style = MaterialTheme.typography.titleSmall,
                        color = Lavender,
                    )
                    val labelMap = state.nodes.associate { it.topic to it.label }
                    state.bridges.forEach { bridge ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = SurfaceNavy.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, SubtleBorder),
                            onClick = { onSelectBridgePreset(bridge) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(SleepFlowSpacing.sm),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = bridge.path.joinToString(" → ") { labelMap[it] ?: it },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(bridge.coherenceScore * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BRIDGE_GOLD,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }

                if (state.showTelemetry && state.telemetry != null) {
                    val t = state.telemetry
                    SleepFlowCard {
                        Text(
                            text = "Graph Algorithm Telemetry",
                            style = MaterialTheme.typography.titleSmall,
                            color = Lavender,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = "${t.algorithm}\nNodes: ${t.nodeCount} · Edges: ${t.edgeCount} · DSU Clusters: ${t.clusterCount}\nPPR α=${t.dampingFactor} · Converged in ${t.pprIterations} iters (Δ=${t.convergenceDelta})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText,
                        )
                        TextButton(onClick = onRefresh) {
                            Text("Re-run PageRank", color = Lavender)
                        }
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
            }
        }
    }
}

@Composable
private fun InteractiveConstellationCanvas(
    nodes: List<ConstellationNode>,
    edges: List<ConstellationEdge>,
    selectedTopic: String?,
    bridgePath: List<String>,
    onTapNode: (String) -> Unit,
    onDragStart: (String) -> Unit,
    onDragNode: (String, Float, Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var draggingTopic by remember { mutableStateOf<String?>(null) }

    val pulseTransition = rememberInfiniteTransition(label = "constellation_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_phase",
    )

    val bridgeEdgePairs = remember(bridgePath) {
        if (bridgePath.size < 2) emptySet()
        else bridgePath.zipWithNext().flatMap { (a, b) -> listOf(a to b, b to a) }.toSet()
    }
    val bridgeNodeSet = remember(bridgePath) { bridgePath.toSet() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF141836), Color(0xFF060916)),
                ),
            )
            .onSizeChanged { canvasSize = it }
            .pointerInput(nodes) {
                detectTapGestures { tapOffset ->
                    if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                    val hit = findNearestNode(nodes, tapOffset, canvasSize, maxPx = 72f)
                    if (hit != null) onTapNode(hit.topic)
                }
            }
            .pointerInput(nodes) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val hit = findNearestNode(nodes, startOffset, canvasSize, maxPx = 80f)
                        draggingTopic = hit?.topic
                        hit?.let { onDragStart(it.topic) }
                    },
                    onDragEnd = {
                        draggingTopic = null
                        onDragEnd()
                    },
                    onDragCancel = {
                        draggingTopic = null
                        onDragEnd()
                    },
                    onDrag = { change, _ ->
                        val active = draggingTopic ?: return@detectDragGestures
                        if (canvasSize.width == 0 || canvasSize.height == 0) return@detectDragGestures
                        change.consume()
                        val nx = (change.position.x / canvasSize.width.toFloat()).coerceIn(0.08f, 0.92f)
                        val ny = (change.position.y / canvasSize.height.toFloat()).coerceIn(0.08f, 0.92f)
                        onDragNode(active, nx, ny)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val nodePos = nodes.associate { it.topic to Offset(it.x * size.width, it.y * size.height) }

            // Draw regular graph edges
            for (edge in edges) {
                val p1 = nodePos[edge.source] ?: continue
                val p2 = nodePos[edge.target] ?: continue
                val isBridge = (edge.source to edge.target) in bridgeEdgePairs
                if (isBridge) continue
                drawLine(
                    color = SubtleBorder.copy(alpha = 0.25f + edge.weight * 0.35f),
                    start = p1,
                    end = p2,
                    strokeWidth = 1.2f + edge.weight * 1.4f,
                    cap = StrokeCap.Round,
                )
            }

            // Draw glowing Dijkstra bridge edges on top
            for (i in 0 until (bridgePath.size - 1)) {
                val p1 = nodePos[bridgePath[i]] ?: continue
                val p2 = nodePos[bridgePath[i + 1]] ?: continue
                val shimmer = 0.7f + 0.3f * sin(pulse + i)
                drawLine(
                    color = BRIDGE_GOLD.copy(alpha = 0.28f * shimmer),
                    start = p1,
                    end = p2,
                    strokeWidth = 10f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = BRIDGE_GOLD.copy(alpha = 0.95f),
                    start = p1,
                    end = p2,
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round,
                )
            }

            // Draw nodes scaled by Personalized PageRank
            nodes.forEachIndexed { idx, node ->
                val center = nodePos[node.topic] ?: return@forEachIndexed
                val baseColor = when {
                    node.isAvoided -> QuietError.copy(alpha = 0.45f)
                    node.topic in bridgeNodeSet -> BRIDGE_GOLD
                    else -> CLUSTER_COLORS[node.clusterId % CLUSTER_COLORS.size]
                }
                val isSelected = node.topic == selectedTopic
                val radius = (10f + node.pagerankScore * 90f).coerceIn(9f, 26f)
                val breath = 0.85f + 0.15f * sin(pulse + idx * 0.6f)

                // Soft aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(baseColor.copy(alpha = if (isSelected) 0.55f else 0.28f * breath), Color.Transparent),
                        center = center,
                        radius = radius * (if (isSelected) 2.5f else 1.9f),
                    ),
                    center = center,
                    radius = radius * (if (isSelected) 2.5f else 1.9f),
                )

                // Selection halo ring
                if (isSelected) {
                    drawCircle(
                        color = SoftWhite.copy(alpha = 0.85f),
                        radius = radius + 6f,
                        center = center,
                        style = Stroke(width = 2.2f),
                    )
                }

                // Core star
                drawCircle(
                    color = baseColor,
                    radius = radius * 0.62f,
                    center = center,
                )
                drawCircle(
                    color = SoftWhite.copy(alpha = if (node.isAvoided) 0.2f else 0.85f),
                    radius = radius * 0.24f,
                    center = center,
                )
            }
        }
    }
}

private fun findNearestNode(
    nodes: List<ConstellationNode>,
    offset: Offset,
    size: IntSize,
    maxPx: Float,
): ConstellationNode? {
    if (size.width <= 0 || size.height <= 0) return null
    return nodes
        .map { node ->
            val nx = node.x * size.width.toFloat()
            val ny = node.y * size.height.toFloat()
            node to hypot(offset.x - nx, offset.y - ny)
        }
        .filter { it.second <= maxPx }
        .minByOrNull { it.second }
        ?.first
}
