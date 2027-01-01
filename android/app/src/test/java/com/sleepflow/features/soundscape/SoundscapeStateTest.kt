package com.sleepflow.features.soundscape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundscapeStateTest {

    @Test
    fun `initial mix is silent with zero effective gain`() {
        val state = SoundscapeMixState()
        assertFalse(state.isEnabled)
        assertFalse(state.hasActiveChannels())
        assertEquals(0f, state.effectiveGain(), 0.001f)
    }

    @Test
    fun `applying rainy cabin preset enables channels and computes gain`() {
        val state = SoundscapeMixState().applyPreset(SoundscapePreset.RAINY_CABIN)
        assertTrue(state.isEnabled)
        assertEquals(SoundscapePreset.RAINY_CABIN, state.activePreset)
        assertEquals(3, state.activeChannelCount())
        assertTrue(state.effectiveGain() > 0f)
    }

    @Test
    fun `fade multiplier scales effective gain smoothly down to zero`() {
        val base = SoundscapeMixState(masterVolume = 0.8f).applyPreset(SoundscapePreset.PURE_BROWN_NOISE)
        assertEquals(0.8f, base.effectiveGain(), 0.001f)
        val fading = base.withFadeMultiplier(0.25f)
        assertEquals(0.2f, fading.effectiveGain(), 0.001f)
        val silent = base.withFadeMultiplier(0f)
        assertEquals(0f, silent.effectiveGain(), 0.001f)
    }

    @Test
    fun `clamping channel volumes protects bounds and disables when all zero`() {
        var state = SoundscapeMixState().withChannelVolume(SoundscapeChannel.NIGHT_RAIN, 1.5f)
        assertEquals(1.0f, state.volumeOf(SoundscapeChannel.NIGHT_RAIN), 0.001f)
        assertTrue(state.isEnabled)

        state = state.withChannelVolume(SoundscapeChannel.NIGHT_RAIN, 0f)
        assertFalse(state.isEnabled)
        assertEquals(SoundscapePreset.SILENCE, state.activePreset)
    }
}
