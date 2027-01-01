package com.sleepflow.core.dsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DreamJourneyDagTest {

    @Test
    fun `dag branches cleanly and preserves trail order`() {
        val dag = DreamJourneyDag()
        dag.addRoot(DreamNode("r1", "Starlight Cove", "space_and_astronomy", "intro"))
        assertTrue(dag.branchFrom("r1", DreamNode("c1", "Saturn's Rings", "space_and_astronomy", "rings")))
        assertTrue(dag.branchFrom("c1", DreamNode("c2", "Ancient Observatory", "history", "obs")))

        assertEquals(3, dag.nodeCount())
        assertEquals(2, dag.edgeCount())
        assertEquals(listOf("Starlight Cove", "Saturn's Rings", "Ancient Observatory"), dag.currentPath().map { it.title })
    }

    @Test
    fun `dag rejects self loops and cycles`() {
        val dag = DreamJourneyDag()
        dag.addRoot(DreamNode("r1", "Root", "mystery", "intro"))
        dag.branchFrom("r1", DreamNode("c1", "Branch 1", "mystery", "b1"))
        dag.branchFrom("c1", DreamNode("c2", "Branch 2", "mystery", "b2"))

        assertFalse(dag.branchFrom("c2", DreamNode("c2", "Self", "mystery", "self")))
        assertFalse(dag.branchFrom("c2", DreamNode("r1", "Root", "mystery", "cycle")))
        assertEquals(2, dag.edgeCount())
    }

    @Test
    fun `calm fork generator returns three contextual options`() {
        val forks = DreamJourneyDag.generateCalmForksFor(
            title = "Voyager Drift",
            category = "space_and_astronomy",
            currentChunkText = "Soft starlight glows across quiet dark oceans.",
        )
        assertEquals(3, forks.size)
        assertTrue(forks.all { it.label.isNotBlank() && it.topicPrompt.isNotBlank() })
    }
}
