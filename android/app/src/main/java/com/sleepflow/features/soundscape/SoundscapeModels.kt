package com.sleepflow.features.soundscape

enum class SoundscapeChannel(
    val title: String,
    val subtitle: String,
) {
    NIGHT_RAIN("Night Rain", "Soft filtered rainfall"),
    BROWN_NOISE("Brown Noise", "Warm deep blanket"),
    OCEAN_WAVES("Ocean Waves", "Slow rolling tide"),
    MIDNIGHT_WIND("Midnight Wind", "Gentle distant breeze"),
    THETA_DRONE("Warm Drone", "Soft low-key hum"),
    FIREPLACE("Fireplace", "Subtle hearth crackle"),
}

enum class SoundscapePreset(
    val title: String,
    val subtitle: String,
    val volumes: Map<SoundscapeChannel, Float>,
) {
    SILENCE(
        title = "Silence",
        subtitle = "Narration only",
        volumes = emptyMap(),
    ),
    RAINY_CABIN(
        title = "Rainy Cabin",
        subtitle = "Rain + distant fireplace",
        volumes = mapOf(
            SoundscapeChannel.NIGHT_RAIN to 0.55f,
            SoundscapeChannel.FIREPLACE to 0.30f,
            SoundscapeChannel.MIDNIGHT_WIND to 0.12f,
        ),
    ),
    DEEP_SPACE(
        title = "Deep Space",
        subtitle = "Brown noise + warm drone",
        volumes = mapOf(
            SoundscapeChannel.BROWN_NOISE to 0.38f,
            SoundscapeChannel.THETA_DRONE to 0.28f,
            SoundscapeChannel.MIDNIGHT_WIND to 0.16f,
        ),
    ),
    OCEAN_MIDNIGHT(
        title = "Ocean Midnight",
        subtitle = "Slow waves + night breeze",
        volumes = mapOf(
            SoundscapeChannel.OCEAN_WAVES to 0.62f,
            SoundscapeChannel.MIDNIGHT_WIND to 0.18f,
        ),
    ),
    PURE_BROWN_NOISE(
        title = "Pure Brown",
        subtitle = "Steady low-frequency mask",
        volumes = mapOf(
            SoundscapeChannel.BROWN_NOISE to 0.65f,
        ),
    ),
}

data class SoundscapeMixState(
    val volumes: Map<SoundscapeChannel, Float> = emptyMap(),
    val masterVolume: Float = 0.72f,
    val isEnabled: Boolean = false,
    val activePreset: SoundscapePreset = SoundscapePreset.SILENCE,
    val fadeMultiplier: Float = 1f,
) {
    fun volumeOf(channel: SoundscapeChannel): Float = (volumes[channel] ?: 0f).coerceIn(0f, 1f)

    fun hasActiveChannels(): Boolean =
        SoundscapeChannel.entries.any { volumeOf(it) > 0.01f }

    fun activeChannelCount(): Int =
        SoundscapeChannel.entries.count { volumeOf(it) > 0.01f }

    fun withChannelVolume(channel: SoundscapeChannel, rawVolume: Float): SoundscapeMixState {
        val clamped = rawVolume.coerceIn(0f, 1f)
        val updated = volumes.toMutableMap()
        if (clamped <= 0.01f) {
            updated.remove(channel)
        } else {
            updated[channel] = clamped
        }
        val matchingPreset = SoundscapePreset.entries.firstOrNull { preset ->
            SoundscapeChannel.entries.all { ch ->
                val target = preset.volumes[ch] ?: 0f
                val actual = updated[ch] ?: 0f
                kotlin.math.abs(target - actual) < 0.02f
            }
        } ?: SoundscapePreset.SILENCE
        val anyActive = updated.values.any { it > 0.01f }
        return copy(
            volumes = updated,
            isEnabled = anyActive,
            activePreset = if (anyActive) matchingPreset else SoundscapePreset.SILENCE,
        )
    }

    fun applyPreset(preset: SoundscapePreset): SoundscapeMixState {
        val anyActive = preset.volumes.values.any { it > 0.01f }
        return copy(
            volumes = preset.volumes.mapValues { (_, v) -> v.coerceIn(0f, 1f) },
            isEnabled = anyActive,
            activePreset = preset,
        )
    }

    fun withMasterVolume(rawVolume: Float): SoundscapeMixState =
        copy(masterVolume = rawVolume.coerceIn(0f, 1f))

    fun withFadeMultiplier(rawFade: Float): SoundscapeMixState =
        copy(fadeMultiplier = rawFade.coerceIn(0f, 1f))

    fun effectiveGain(): Float =
        if (!isEnabled || !hasActiveChannels()) 0f
        else (masterVolume * fadeMultiplier).coerceIn(0f, 1f)
}
