package com.sleepflow.features.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepFadeCalculatorTest {

    @Test
    fun beforeFadeWindow_returnsFullVolume() {
        assertEquals(1.0f, SleepFadeCalculator.computeFadeMultiplier(180, 1800), 0.001f)
        assertEquals(1.0f, SleepFadeCalculator.computeFadeMultiplier(60, 1800), 0.001f)
    }

    @Test
    fun insideFadeWindow_decreasesSmoothlyAndStopsAtZero() {
        val v45 = SleepFadeCalculator.computeFadeMultiplier(45, 1800)
        val v30 = SleepFadeCalculator.computeFadeMultiplier(30, 1800)
        val v10 = SleepFadeCalculator.computeFadeMultiplier(10, 1800)
        val v1 = SleepFadeCalculator.computeFadeMultiplier(1, 1800)
        val v0 = SleepFadeCalculator.computeFadeMultiplier(0, 1800)

        assertTrue(v45 < 1.0f && v45 > v30)
        assertTrue(v30 > v10 && v10 > v1)
        assertTrue(v1 >= 0.05f)
        assertEquals(0.0f, v0, 0.001f)
    }
}
