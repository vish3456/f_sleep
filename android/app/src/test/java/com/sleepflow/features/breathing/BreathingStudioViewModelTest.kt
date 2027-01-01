package com.sleepflow.features.breathing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BreathingStudioViewModelTest {

    @Test
    fun `4-7-8 pattern transitions inhale to hold to exhale and increments cycle`() {
        var state = BreathingStudioUiState(
            pattern = BreathingPattern.RELAX_478,
            selectedDurationMinutes = 1,
            isRunning = true,
            phase = BreathingPhase.INHALE,
            phaseSecondsRemaining = 4,
            phaseTotalSeconds = 4,
            totalSecondsRemaining = 60,
        )

        repeat(4) { state = computeNextBreathingStep(state) }
        assertEquals(BreathingPhase.HOLD_IN, state.phase)
        assertEquals(7, state.phaseSecondsRemaining)

        repeat(7) { state = computeNextBreathingStep(state) }
        assertEquals(BreathingPhase.EXHALE, state.phase)
        assertEquals(8, state.phaseSecondsRemaining)

        repeat(8) { state = computeNextBreathingStep(state) }
        assertEquals(BreathingPhase.INHALE, state.phase)
        assertEquals(1, state.completedCycles)
    }

    @Test
    fun `box calm pattern includes hold out phase`() {
        val phases = BreathingPattern.BOX_CALM.sequence().map { it.phase }
        assertEquals(
            listOf(
                BreathingPhase.INHALE,
                BreathingPhase.HOLD_IN,
                BreathingPhase.EXHALE,
                BreathingPhase.HOLD_OUT,
            ),
            phases,
        )
    }

    @Test
    fun `session completes cleanly when total timer reaches zero`() {
        val state = BreathingStudioUiState(
            pattern = BreathingPattern.COHERENT_SLOW,
            isRunning = true,
            phase = BreathingPhase.EXHALE,
            phaseSecondsRemaining = 2,
            phaseTotalSeconds = 5,
            totalSecondsRemaining = 1,
            completedCycles = 3,
        )
        val next = computeNextBreathingStep(state)
        assertFalse(next.isRunning)
        assertEquals(BreathingPhase.COMPLETED, next.phase)
        assertEquals(0, next.totalSecondsRemaining)
        assertEquals(4, next.completedCycles)
    }

    @Test
    fun `paused state does not advance`() {
        val state = BreathingStudioUiState(
            isRunning = true,
            isPaused = true,
            phase = BreathingPhase.INHALE,
            phaseSecondsRemaining = 3,
            totalSecondsRemaining = 50,
        )
        assertEquals(state, computeNextBreathingStep(state))
        assertTrue(state.isPaused)
    }
}
