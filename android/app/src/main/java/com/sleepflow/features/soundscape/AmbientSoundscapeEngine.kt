package com.sleepflow.features.soundscape

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

interface SoundscapeEngine {
    val state: StateFlow<SoundscapeMixState>

    fun setChannelVolume(channel: SoundscapeChannel, volume: Float)
    fun applyPreset(preset: SoundscapePreset)
    fun setMasterVolume(volume: Float)
    fun setEnabled(enabled: Boolean)
    fun setFadeMultiplier(multiplier: Float)
    fun togglePlayback()
    fun silenceAll()
    fun release()
}

/**
 * Pure on-device procedural PCM ambient soundscape synthesizer.
 * Generates rain, brown noise, ocean waves, midnight wind, warm drone, and subtle hearth crackle
 * without network calls, external assets, or copyright risk.
 */
class AndroidProceduralSoundscapeEngine : SoundscapeEngine {

    private val _state = MutableStateFlow(SoundscapeMixState())
    override val state: StateFlow<SoundscapeMixState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var synthJob: Job? = null

    override fun setChannelVolume(channel: SoundscapeChannel, volume: Float) {
        _state.update { it.withChannelVolume(channel, volume) }
        syncEngineLoop()
    }

    override fun applyPreset(preset: SoundscapePreset) {
        _state.update { it.applyPreset(preset) }
        syncEngineLoop()
    }

    override fun setMasterVolume(volume: Float) {
        _state.update { it.withMasterVolume(volume) }
    }

    override fun setEnabled(enabled: Boolean) {
        _state.update { current ->
            if (enabled && !current.hasActiveChannels()) {
                current.applyPreset(SoundscapePreset.RAINY_CABIN)
            } else {
                current.copy(isEnabled = enabled)
            }
        }
        syncEngineLoop()
    }

    override fun setFadeMultiplier(multiplier: Float) {
        _state.update { it.withFadeMultiplier(multiplier) }
    }

    override fun togglePlayback() {
        val current = _state.value
        setEnabled(!current.isEnabled)
    }

    override fun silenceAll() {
        _state.update { it.applyPreset(SoundscapePreset.SILENCE) }
        stopLoop()
    }

    override fun release() {
        stopLoop()
    }

    private fun syncEngineLoop() {
        val current = _state.value
        if (current.isEnabled && current.hasActiveChannels()) {
            startLoopIfNeeded()
        } else {
            stopLoop()
        }
    }

    private fun startLoopIfNeeded() {
        if (synthJob?.isActive == true) return
        synthJob = scope.launch {
            val sampleRate = 22050
            val bufferFrames = 2048
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(bufferFrames * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuffer)
                    .build()
            }.getOrNull() ?: return@launch

            val pcm = ShortArray(bufferFrames)
            var brownState = 0.0
            var rainLp = 0.0
            var rainHp = 0.0
            var prevWhite = 0.0
            var wavePhase = 0.0
            var windPhase = 0.0
            var dronePhase1 = 0.0
            var dronePhase2 = 0.0
            var crackleEnv = 0.0
            var windState = 0.0
            var waveState = 0.0
            val rng = Random(42L)

            try {
                track.play()
                while (isActive) {
                    val mix = _state.value
                    val globalGain = mix.effectiveGain()
                    if (globalGain <= 0.001f) {
                        pcm.fill(0)
                        track.write(pcm, 0, pcm.size)
                        continue
                    }

                    val rainVol = mix.volumeOf(SoundscapeChannel.NIGHT_RAIN)
                    val brownVol = mix.volumeOf(SoundscapeChannel.BROWN_NOISE)
                    val oceanVol = mix.volumeOf(SoundscapeChannel.OCEAN_WAVES)
                    val windVol = mix.volumeOf(SoundscapeChannel.MIDNIGHT_WIND)
                    val droneVol = mix.volumeOf(SoundscapeChannel.THETA_DRONE)
                    val fireVol = mix.volumeOf(SoundscapeChannel.FIREPLACE)

                    for (i in 0 until bufferFrames) {
                        val white = rng.nextDouble() * 2.0 - 1.0

                        // Brown noise (integrated white noise with gentle leak)
                        brownState = (brownState + 0.025 * white) / 1.025
                        val brown = (brownState * 3.2).coerceIn(-1.0, 1.0)

                        // Night rain (band-softened pink/white mist)
                        rainLp += 0.24 * (white - rainLp)
                        rainHp = 0.88 * (rainHp + rainLp - prevWhite)
                        prevWhite = rainLp
                        val rain = (rainLp * 0.55 + rainHp * 0.28).coerceIn(-1.0, 1.0)

                        // Ocean waves (slow amplitude-modulated filtered surf)
                        wavePhase += (2.0 * PI * 0.11) / sampleRate
                        if (wavePhase > 2.0 * PI) wavePhase -= 2.0 * PI
                        val waveEnv = 0.30 + 0.70 * ((sin(wavePhase) + 1.0) * 0.5)
                        waveState += 0.06 * (white - waveState)
                        val ocean = (waveState * 2.8 * waveEnv).coerceIn(-1.0, 1.0)

                        // Midnight wind (very slow sweeping breeze)
                        windPhase += (2.0 * PI * 0.07) / sampleRate
                        if (windPhase > 2.0 * PI) windPhase -= 2.0 * PI
                        val windCoef = 0.018 + 0.022 * ((sin(windPhase) + 1.0) * 0.5)
                        windState += windCoef * (white - windState)
                        val wind = (windState * 3.5).coerceIn(-1.0, 1.0)

                        // Warm theta drone (soft detuned harmonic hum at 98 Hz & 103 Hz)
                        dronePhase1 += (2.0 * PI * 98.0) / sampleRate
                        dronePhase2 += (2.0 * PI * 103.0) / sampleRate
                        if (dronePhase1 > 2.0 * PI) dronePhase1 -= 2.0 * PI
                        if (dronePhase2 > 2.0 * PI) dronePhase2 -= 2.0 * PI
                        val drone = (sin(dronePhase1) * 0.55 + sin(dronePhase2) * 0.45) * 0.34

                        // Fireplace (low rumble + occasional soft ember pop)
                        if (rng.nextDouble() < 0.00055) {
                            crackleEnv = 0.5 + rng.nextDouble() * 0.5
                        }
                        crackleEnv *= 0.965
                        val crackle = if (crackleEnv > 0.02) white * crackleEnv * 0.9 else 0.0
                        val fire = (brown * 0.45 + crackle).coerceIn(-1.0, 1.0)

                        val sample = (
                            rain * rainVol * 0.36 +
                                brown * brownVol * 0.42 +
                                ocean * oceanVol * 0.40 +
                                wind * windVol * 0.34 +
                                drone * droneVol * 0.36 +
                                fire * fireVol * 0.38
                            ) * globalGain

                        pcm[i] = (sample.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()
                    }
                    track.write(pcm, 0, pcm.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    private fun stopLoop() {
        synthJob?.cancel()
        synthJob = null
    }
}
