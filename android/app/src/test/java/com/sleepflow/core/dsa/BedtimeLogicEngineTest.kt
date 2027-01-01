package com.sleepflow.core.dsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BedtimeLogicEngineTest {

    @Test
    fun `binary priority heap pops elements in strict sorted order`() {
        val minHeap = BinaryPriorityHeap<Int>(compareBy { it })
        listOf(14, 3, 27, 1, 9, 5).forEach(minHeap::push)

        assertEquals(6, minHeap.size)
        assertEquals(1, minHeap.peek())
        assertEquals(listOf(1, 3, 5, 9, 14, 27), minHeap.toSortedList())
        assertEquals(1, minHeap.pop())
        assertEquals(5, minHeap.size)

        val empty = BinaryPriorityHeap<Int>(compareBy { it })
        assertNull(empty.pop())
    }

    @Test
    fun `adaptive speech rate keeps chapter 0 unchanged and decelerates monotonically`() {
        val rates = (0..5).map { idx -> computeAdaptiveSpeechRate(baseSpeed = 1.0f, chapterIndex = idx, totalChapters = 6) }
        assertEquals(1.0f, rates.first(), 0.001f)
        for (i in 1 until rates.size) {
            assertTrue("Expected monotonic slow-down at $i: ${rates[i]} <= ${rates[i - 1]}", rates[i] <= rates[i - 1])
        }
        assertTrue(rates.last() < rates.first())
        assertTrue(computeAdaptiveSpeechRate(0.75f, 9, 10) >= 0.72f)
    }

    @Test
    fun `local reasoner resolves mystery plus exhaustion conflict and avoided collision`() {
        val result = BedtimeLogicEngine.evaluateNightPlanLocally(
            mood = "exhausted",
            energyLevel = 1,
            availableMinutes = 15,
            hourOfDay = 23,
            requestedTopic = "mystery thriller",
            avoidedTopics = setOf("mystery"),
        )
        val conflictTypes = result.resolvedConflicts.map { it.conflictType }.toSet()
        assertTrue("avoided_topic_collision" in conflictTypes)
        assertTrue("arousal_mismatch" in conflictTypes)
        assertEquals("whispered", result.blueprint.narrationStyle)
        assertTrue(result.blueprint.enableNightDim)
    }

    @Test
    fun `local bandit excludes avoided categories and ranks with binary heap`() {
        val res = BedtimeLogicEngine.evaluateLocalBandit(
            context = "late_night",
            explorationTemperature = 0.25f,
            avoidedCategories = setOf("space_and_astronomy"),
        )
        val avoided = res.arms.first { it.category == "space_and_astronomy" }
        assertEquals("avoided", avoided.decisionMode)
        assertTrue(res.selectedCategory != "space_and_astronomy")
        assertTrue(res.explanation.contains("BinaryPriorityHeap"))
    }
}
