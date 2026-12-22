package com.sleepflow.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerPresetTest {

    @Test
    fun presets_matchMasterSpecDurations() {
        assertEquals(
            listOf(15, 30, 45, 60, 90, 120),
            SleepTimerPreset.entries.map { it.minutes },
        )
    }

    @Test
    fun customDurationValidation_enforcesSchemaBounds() {
        assertFalse(SleepTimerPreset.isValidCustomMinutes(4))
        assertTrue(SleepTimerPreset.isValidCustomMinutes(5))
        assertTrue(SleepTimerPreset.isValidCustomMinutes(75))
        assertTrue(SleepTimerPreset.isValidCustomMinutes(240))
        assertFalse(SleepTimerPreset.isValidCustomMinutes(241))
    }

    @Test
    fun categories_includeAllElevenMasterSpecEntries() {
        assertEquals(11, ContentCategory.entries.size)
        assertEquals(4, SessionStage.entries.size)
    }
}
