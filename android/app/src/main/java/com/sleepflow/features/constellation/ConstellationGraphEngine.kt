package com.sleepflow.features.constellation

import java.util.PriorityQueue
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin Graph & Physics Engine for SleepFlow's Mind Constellation.
 * Zero android.* imports so all algorithms are directly verifiable on JVM.
 */
data class ConstellationNode(
    val topic: String,
    val label: String,
    val category: String,
    val pagerankScore: Float,
    val userScore: Float,
    val horizon: String,
    val isAvoided: Boolean,
    val isSeed: Boolean,
    val clusterId: Int,
    val x: Float,
    val y: Float,
)

data class ConstellationEdge(
    val source: String,
    val target: String,
    val weight: Float,
    val relation: String,
)

data class ConstellationBridge(
    val source: String,
    val target: String,
    val path: List<String>,
    val totalCost: Float,
    val coherenceScore: Float,
    val suggestedPrompt: String,
)

data class ConstellationTelemetry(
    val algorithm: String,
    val dampingFactor: Float,
    val pprIterations: Int,
    val convergenceDelta: Float,
    val nodeCount: Int,
    val edgeCount: Int,
    val clusterCount: Int,
)

data class ConstellationGraph(
    val nodes: List<ConstellationNode>,
    val edges: List<ConstellationEdge>,
    val bridges: List<ConstellationBridge> = emptyList(),
    val highlightedPath: List<String> = emptyList(),
    val telemetry: ConstellationTelemetry,
)

data class DijkstraPathResult(
    val path: List<String>,
    val totalCost: Float,
    val coherenceScore: Float,
)

object ConstellationGraphEngine {

    /**
     * Fruchterman-Reingold force-directed layout step.
     * - Pairwise electrostatic repulsion: k^2 / d
     * - Edge spring attraction: d^2 / k * weight
     * - Gentle gravity pull toward (0.5, 0.5)
     * - Respects pinnedNodeId strictly invariant under user drag.
     */
    fun stepForceLayout(
        nodes: List<ConstellationNode>,
        edges: List<ConstellationEdge>,
        pinnedNodeId: String? = null,
        temperature: Float = 0.032f,
        iterations: Int = 1,
    ): List<ConstellationNode> {
        if (nodes.size <= 1) return nodes
        val area = 0.72f
        val k = sqrt(area / nodes.size.toFloat())
        var current = nodes

        repeat(iterations.coerceAtLeast(1)) {
            val dispX = FloatArray(current.size)
            val dispY = FloatArray(current.size)
            val indexByTopic = HashMap<String, Int>(current.size)
            current.forEachIndexed { idx, node -> indexByTopic[node.topic] = idx }

            // Pairwise repulsion
            for (i in current.indices) {
                for (j in i + 1 until current.size) {
                    val dx = current[i].x - current[j].x
                    val dy = current[i].y - current[j].y
                    val dist = max(0.015f, sqrt(dx * dx + dy * dy))
                    val rep = (k * k) / dist * 0.22f
                    val rx = (dx / dist) * rep
                    val ry = (dy / dist) * rep
                    dispX[i] += rx
                    dispY[i] += ry
                    dispX[j] -= rx
                    dispY[j] -= ry
                }
            }

            // Edge spring attraction
            for (edge in edges) {
                val u = indexByTopic[edge.source] ?: continue
                val v = indexByTopic[edge.target] ?: continue
                val dx = current[u].x - current[v].x
                val dy = current[u].y - current[v].y
                val dist = max(0.01f, sqrt(dx * dx + dy * dy))
                val attr = ((dist * dist) / k) * (0.45f + 0.55f * edge.weight) * 0.48f
                val ax = (dx / dist) * attr
                val ay = (dy / dist) * attr
                dispX[u] -= ax
                dispY[u] -= ay
                dispX[v] += ax
                dispY[v] += ay
            }

            // Gentle centering gravity + temperature-clamped integration
            current = current.mapIndexed { idx, node ->
                if (node.topic == pinnedNodeId) {
                    node
                } else {
                    val gx = (0.5f - node.x) * 0.035f
                    val gy = (0.5f - node.y) * 0.035f
                    val fx = dispX[idx] + gx
                    val fy = dispY[idx] + gy
                    val mag = max(1e-5f, sqrt(fx * fx + fy * fy))
                    val step = min(mag, temperature)
                    val nx = (node.x + (fx / mag) * step).coerceIn(0.09f, 0.91f)
                    val ny = (node.y + (fy / mag) * step).coerceIn(0.09f, 0.91f)
                    node.copy(x = nx, y = ny)
                }
            }
        }
        return current
    }

    /**
     * Weighted Dijkstra shortest semantic bridge path using -ln(max(weight, 0.05)).
     * Automatically skips any intermediate nodes marked isAvoided.
     */
    fun findShortestBridgePath(
        nodes: List<ConstellationNode>,
        edges: List<ConstellationEdge>,
        sourceTopic: String,
        targetTopic: String,
    ): DijkstraPathResult {
        if (sourceTopic == targetTopic) {
            return DijkstraPathResult(listOf(sourceTopic), 0f, 1f)
        }
        val nodeMap = nodes.associateBy { it.topic }
        if (!nodeMap.containsKey(sourceTopic) || !nodeMap.containsKey(targetTopic)) {
            return DijkstraPathResult(emptyList(), 0f, 0f)
        }

        val adj = HashMap<String, MutableList<Pair<String, Float>>>()
        nodes.forEach { adj[it.topic] = mutableListOf() }
        edges.forEach { e ->
            adj[e.source]?.add(e.target to e.weight)
            adj[e.target]?.add(e.source to e.weight)
        }

        data class Entry(val topic: String, val cost: Double)
        val pq = PriorityQueue<Entry>(compareBy { it.cost })
        val dist = HashMap<String, Double>()
        val prev = HashMap<String, String>()

        dist[sourceTopic] = 0.0
        pq.add(Entry(sourceTopic, 0.0))

        while (pq.isNotEmpty()) {
            val (u, cost) = pq.poll() ?: break
            val best = dist[u] ?: Double.POSITIVE_INFINITY
            if (cost > best + 1e-9) continue
            if (u == targetTopic) break

            for ((v, weight) in adj[u].orEmpty()) {
                val isAvoidedIntermediate = (nodeMap[v]?.isAvoided == true) && v != sourceTopic && v != targetTopic
                if (isAvoidedIntermediate) continue
                val edgeCost = -ln(weight.coerceIn(0.05f, 0.9999f).toDouble())
                val nextCost = cost + edgeCost
                if (nextCost < (dist[v] ?: Double.POSITIVE_INFINITY)) {
                    dist[v] = nextCost
                    prev[v] = u
                    pq.add(Entry(v, nextCost))
                }
            }
        }

        if (!prev.containsKey(targetTopic)) {
            return DijkstraPathResult(emptyList(), 0f, 0f)
        }

        val path = mutableListOf<String>()
        var cursor: String? = targetTopic
        while (cursor != null) {
            path.add(cursor)
            cursor = prev[cursor]
        }
        path.reverse()

        val totalCost = dist[targetTopic] ?: 0.0
        val hops = max(1, path.size - 1)
        val coherence = exp(-totalCost / hops)
        return DijkstraPathResult(
            path = path,
            totalCost = totalCost.toFloat(),
            coherenceScore = coherence.toFloat().coerceIn(0f, 1f),
        )
    }

    /**
     * Offline fallback constellation mirroring backend topology so the interactive
     * starfield works instantaneously even without network access.
     */
    fun buildFallbackConstellation(seedTopics: Set<String> = setOf("space_and_astronomy", "nature_and_wildlife")): ConstellationGraph {
        val rawNodes = listOf(
            Triple("space_and_astronomy", "Space & Astronomy", "space_and_astronomy"),
            Triple("physics_wonder", "Physics Wonder", "science_and_technology"),
            Triple("science_and_technology", "Science & Tech", "science_and_technology"),
            Triple("ancient_observatories", "Ancient Observatories", "history"),
            Triple("history", "History", "history"),
            Triple("mythology", "Mythology", "mythology"),
            Triple("starlight_myth", "Starlight Myths", "mythology"),
            Triple("mystery", "Mystery", "mystery"),
            Triple("lantern_villages", "Lantern Villages", "fiction_and_storytelling"),
            Triple("fiction_and_storytelling", "Fiction & Stories", "fiction_and_storytelling"),
            Triple("philosophy", "Philosophy", "philosophy"),
            Triple("mindful_drift", "Mindful Drift", "psychology"),
            Triple("nature_and_wildlife", "Nature & Wildlife", "nature_and_wildlife"),
            Triple("ocean_drift", "Ocean Drift", "nature_and_wildlife"),
            Triple("rainy_forest", "Rainy Forest", "nature_and_wildlife"),
        )
        val nodes = rawNodes.mapIndexed { idx, (topic, label, cat) ->
            val angle = (2.0 * Math.PI * idx) / rawNodes.size
            val ring = if (topic in seedTopics) 0.22 else 0.34
            val isSeed = topic in seedTopics
            ConstellationNode(
                topic = topic,
                label = label,
                category = cat,
                pagerankScore = if (isSeed) 0.14f else 0.055f,
                userScore = if (isSeed) 0.8f else 0.35f,
                horizon = if (isSeed) "long_term" else "discovered",
                isAvoided = false,
                isSeed = isSeed,
                clusterId = idx % 3,
                x = (0.5 + ring * cos(angle)).toFloat().coerceIn(0.12f, 0.88f),
                y = (0.5 + ring * sin(angle)).toFloat().coerceIn(0.12f, 0.88f),
            )
        }
        val edges = listOf(
            ConstellationEdge("space_and_astronomy", "physics_wonder", 0.90f, "cosmic laws"),
            ConstellationEdge("space_and_astronomy", "ancient_observatories", 0.84f, "stargazing roots"),
            ConstellationEdge("space_and_astronomy", "starlight_myth", 0.78f, "celestial lore"),
            ConstellationEdge("space_and_astronomy", "science_and_technology", 0.82f, "discovery"),
            ConstellationEdge("science_and_technology", "physics_wonder", 0.86f, "foundations"),
            ConstellationEdge("ancient_observatories", "history", 0.88f, "heritage"),
            ConstellationEdge("history", "mythology", 0.80f, "ancient memory"),
            ConstellationEdge("mythology", "starlight_myth", 0.92f, "constellations"),
            ConstellationEdge("starlight_myth", "lantern_villages", 0.63f, "night folklore"),
            ConstellationEdge("mystery", "lantern_villages", 0.81f, "soft intrigue"),
            ConstellationEdge("mystery", "fiction_and_storytelling", 0.84f, "story arcs"),
            ConstellationEdge("lantern_villages", "fiction_and_storytelling", 0.86f, "cozy worlds"),
            ConstellationEdge("lantern_villages", "rainy_forest", 0.74f, "evening mood"),
            ConstellationEdge("philosophy", "mindful_drift", 0.84f, "stillness"),
            ConstellationEdge("mindful_drift", "ocean_drift", 0.76f, "slow cadence"),
            ConstellationEdge("nature_and_wildlife", "ocean_drift", 0.89f, "tides"),
            ConstellationEdge("nature_and_wildlife", "rainy_forest", 0.92f, "canopy calm"),
            ConstellationEdge("ocean_drift", "rainy_forest", 0.79f, "water ambiance"),
            ConstellationEdge("history", "philosophy", 0.64f, "timeless thought"),
        )
        val bridge = findShortestBridgePath(nodes, edges, "space_and_astronomy", "rainy_forest")
        return ConstellationGraph(
            nodes = nodes,
            edges = edges,
            bridges = if (bridge.path.size >= 2) {
                listOf(
                    ConstellationBridge(
                        source = "space_and_astronomy",
                        target = "rainy_forest",
                        path = bridge.path,
                        totalCost = bridge.totalCost,
                        coherenceScore = bridge.coherenceScore,
                        suggestedPrompt = "A calm bedtime story weaving Space & Astronomy to Rainy Forest",
                    ),
                )
            } else emptyList(),
            telemetry = ConstellationTelemetry(
                algorithm = "Offline Force Graph + Dijkstra",
                dampingFactor = 0.85f,
                pprIterations = 0,
                convergenceDelta = 0f,
                nodeCount = nodes.size,
                edgeCount = edges.size,
                clusterCount = 3,
            ),
        )
    }
}
