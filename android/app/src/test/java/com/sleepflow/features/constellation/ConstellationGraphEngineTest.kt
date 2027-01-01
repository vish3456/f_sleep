package com.sleepflow.features.constellation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConstellationGraphEngineTest {

    @Test
    fun `force layout separates overlapping nodes and keeps pinned node invariant`() {
        val nodes = listOf(
            ConstellationNode("a", "A", "space", 0.1f, 0.8f, "long_term", false, true, 0, 0.50f, 0.50f),
            ConstellationNode("b", "B", "space", 0.1f, 0.5f, "discovered", false, false, 0, 0.50f, 0.50f),
            ConstellationNode("c", "C", "history", 0.08f, 0.4f, "discovered", false, false, 1, 0.52f, 0.50f),
        )
        val edges = listOf(
            ConstellationEdge("a", "b", 0.8f, "link"),
            ConstellationEdge("b", "c", 0.7f, "link"),
        )
        val moved = ConstellationGraphEngine.stepForceLayout(
            nodes = nodes,
            edges = edges,
            pinnedNodeId = "a",
            temperature = 0.04f,
            iterations = 5,
        )
        val nodeA = moved.first { it.topic == "a" }
        assertEquals(0.50f, nodeA.x, 0.0001f)
        assertEquals(0.50f, nodeA.y, 0.0001f)
        assertTrue(moved.all { it.x in 0.09f..0.91f && it.y in 0.09f..0.91f })
    }

    @Test
    fun `dijkstra bridge skips avoided intermediate nodes`() {
        val graph = ConstellationGraphEngine.buildFallbackConstellation()
        val withAll = ConstellationGraphEngine.findShortestBridgePath(
            nodes = graph.nodes,
            edges = graph.edges,
            sourceTopic = "space_and_astronomy",
            targetTopic = "rainy_forest",
        )
        assertTrue(withAll.path.size >= 2)
        assertEquals("space_and_astronomy", withAll.path.first())
        assertEquals("rainy_forest", withAll.path.last())
        assertTrue(withAll.coherenceScore > 0f)

        val avoidedNodes = graph.nodes.map {
            if (it.topic == "starlight_myth" || it.topic == "ancient_observatories") it.copy(isAvoided = true) else it
        }
        val rerouted = ConstellationGraphEngine.findShortestBridgePath(
            nodes = avoidedNodes,
            edges = graph.edges,
            sourceTopic = "space_and_astronomy",
            targetTopic = "rainy_forest",
        )
        assertFalse("starlight_myth" in rerouted.path)
        assertFalse("ancient_observatories" in rerouted.path)
    }
}
