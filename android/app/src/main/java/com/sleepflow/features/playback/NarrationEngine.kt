package com.sleepflow.features.playback

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SessionStage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class NarrationState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeLanguageCode: String = "en",
    val activeVoiceName: String? = null,
    val errorMessage: String? = null,
)

data class NarrationVoiceTuning(
    val speechRate: Float,
    val pitch: Float,
    val volume: Float,
    val sentencePauseMs: Long,
    val chunkEndPauseMs: Long,
)

object SleepVoiceProfiles {
    private data class StyleBaseline(
        val pitch: Float,
        val speedMultiplier: Float,
        val volume: Float,
        val sentencePauseMs: Long,
        val chunkEndPauseMs: Long,
    )

    private data class StageModulation(
        val rateFactor: Float,
        val pitchOffset: Float,
        val volumeFactor: Float,
        val pauseBonusMs: Long,
    )

    fun resolve(
        userSpeed: Float,
        style: NarrationStyle,
        stage: SessionStage,
    ): NarrationVoiceTuning {
        val base = when (style) {
            NarrationStyle.WHISPERED -> StyleBaseline(
                pitch = 0.78f,
                speedMultiplier = 0.80f,
                volume = 0.72f,
                sentencePauseMs = 950L,
                chunkEndPauseMs = 1500L,
            )

            NarrationStyle.CALM -> StyleBaseline(
                pitch = 0.84f,
                speedMultiplier = 0.86f,
                volume = 0.84f,
                sentencePauseMs = 700L,
                chunkEndPauseMs = 1150L,
            )

            NarrationStyle.WARM -> StyleBaseline(
                pitch = 0.88f,
                speedMultiplier = 0.90f,
                volume = 0.88f,
                sentencePauseMs = 600L,
                chunkEndPauseMs = 1000L,
            )

            NarrationStyle.STORYTELLER -> StyleBaseline(
                pitch = 0.92f,
                speedMultiplier = 0.94f,
                volume = 0.92f,
                sentencePauseMs = 520L,
                chunkEndPauseMs = 900L,
            )

            NarrationStyle.DOCUMENTARY -> StyleBaseline(
                pitch = 0.94f,
                speedMultiplier = 0.96f,
                volume = 0.92f,
                sentencePauseMs = 450L,
                chunkEndPauseMs = 800L,
            )
        }

        val mod = when (stage) {
            SessionStage.BEGINNING -> StageModulation(1.00f, 0.00f, 1.00f, 0L)
            SessionStage.MIDDLE -> StageModulation(0.96f, -0.02f, 0.95f, 120L)
            SessionStage.WIND_DOWN -> StageModulation(0.90f, -0.04f, 0.86f, 260L)
            SessionStage.FINAL -> StageModulation(0.84f, -0.06f, 0.74f, 420L)
        }

        val safeUserSpeed = userSpeed.coerceIn(0.75f, 1.50f)
        return NarrationVoiceTuning(
            speechRate = (safeUserSpeed * base.speedMultiplier * mod.rateFactor).coerceIn(0.62f, 1.35f),
            pitch = (base.pitch + mod.pitchOffset).coerceIn(0.70f, 1.05f),
            volume = (base.volume * mod.volumeFactor).coerceIn(0.45f, 1.0f),
            sentencePauseMs = (base.sentencePauseMs + mod.pauseBonusMs).coerceAtLeast(250L),
            chunkEndPauseMs = (base.chunkEndPauseMs + mod.pauseBonusMs).coerceAtLeast(450L),
        )
    }

    fun splitIntoCalmSentences(text: String): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            current.append(ch)
            val isTerminator = ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '॥' || ch == '…'
            if (isTerminator) {
                // Consume consecutive terminators (e.g. "...", "॥", "?!") as one boundary.
                while (i + 1 < cleaned.length &&
                    (cleaned[i + 1] == '.' || cleaned[i + 1] == '!' || cleaned[i + 1] == '?' ||
                        cleaned[i + 1] == '।' || cleaned[i + 1] == '॥' || cleaned[i + 1] == '…')
                ) {
                    i += 1
                    current.append(cleaned[i])
                }
                val sentence = current.toString().trim()
                if (sentence.isNotEmpty()) {
                    result.add(sentence)
                }
                current.setLength(0)
            }
            i += 1
        }
        val tail = current.toString().trim()
        if (tail.isNotEmpty()) {
            result.add(tail)
        }
        return if (result.isEmpty()) listOf(cleaned) else result
    }

    fun localeForLanguage(languageCode: String): Locale = when (AppLanguage.fromCode(languageCode)) {
        AppLanguage.HINDI -> Locale("hi", "IN")
        AppLanguage.ENGLISH -> Locale.US
    }
}

interface NarrationEngine {
    val state: StateFlow<NarrationState>
    fun speak(
        text: String,
        speed: Float,
        utteranceId: String,
        languageCode: String = "en",
        style: NarrationStyle = NarrationStyle.CALM,
        stage: SessionStage = SessionStage.BEGINNING,
        onCompleted: () -> Unit,
    )
    fun stop()
    fun shutdown()
}

private data class PendingUtterance(
    val text: String,
    val speed: Float,
    val utteranceId: String,
    val languageCode: String,
    val style: NarrationStyle,
    val stage: SessionStage,
    val onCompleted: () -> Unit,
)

class AndroidTtsNarrationEngine(context: Context) : NarrationEngine {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(NarrationState())
    override val state: StateFlow<NarrationState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var pending: PendingUtterance? = null
    private var completionCallback: (() -> Unit)? = null
    private var activeUtteranceId: String? = null
    private var activeLanguageCode: String? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@post
                    engine.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    val active = activeUtteranceId
                                    if (active != null && utteranceId != null && utteranceId.startsWith(active)) {
                                        _state.update { it.copy(isSpeaking = true, errorMessage = null) }
                                    }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId == activeUtteranceId) {
                                        val cb = completionCallback
                                        completionCallback = null
                                        activeUtteranceId = null
                                        _state.update { it.copy(isSpeaking = false) }
                                        cb?.invoke()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post {
                                    val active = activeUtteranceId
                                    if (active != null && utteranceId != null && utteranceId.startsWith(active)) {
                                        _state.update {
                                            it.copy(
                                                isSpeaking = false,
                                                errorMessage = "Voice narration encountered an error.",
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                    configureLanguage(engine, "en")
                    _state.update { it.copy(isReady = true) }
                    pending?.let { queued ->
                        pending = null
                        speak(
                            text = queued.text,
                            speed = queued.speed,
                            utteranceId = queued.utteranceId,
                            languageCode = queued.languageCode,
                            style = queued.style,
                            stage = queued.stage,
                            onCompleted = queued.onCompleted,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            isReady = false,
                            errorMessage = "Text-to-speech could not start on this device.",
                        )
                    }
                }
            }
        }
    }

    private fun selectCalmVoice(engine: TextToSpeech, targetLocale: Locale): Voice? {
        val availableVoices = try {
            engine.voices.orEmpty()
        } catch (_: Exception) {
            return null
        }

        val candidates = availableVoices.filter { voice ->
            val langMatches = voice.locale?.language.equals(targetLocale.language, ignoreCase = true)
            val isInstalled = voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
            langMatches && isInstalled
        }
        if (candidates.isEmpty()) return null

        return candidates.maxByOrNull { voice ->
            val lowerName = voice.name.orEmpty().lowercase(Locale.ROOT)
            val exactRegionBonus = if (
                voice.locale?.country.equals(targetLocale.country, ignoreCase = true)
            ) {
                25
            } else {
                0
            }
            val offlineBonus = if (!voice.isNetworkConnectionRequired) 20 else 0
            val qualityScore = voice.quality / 10
            val latencyBonus = if (voice.latency <= Voice.LATENCY_NORMAL) 5 else 0
            val legacyPenalty = if (
                lowerName.contains("espeak") || lowerName.contains("pico")
            ) {
                -30
            } else {
                0
            }
            exactRegionBonus + offlineBonus + qualityScore + latencyBonus + legacyPenalty
        }
    }

    private fun configureLanguage(engine: TextToSpeech, languageCode: String): Boolean {
        val normalized = AppLanguage.fromCode(languageCode)
        val targetLocale = SleepVoiceProfiles.localeForLanguage(normalized.code)
        val bestVoice = selectCalmVoice(engine, targetLocale)

        val appliedVoiceName: String?
        val supported: Boolean
        if (bestVoice != null) {
            val result = engine.setVoice(bestVoice)
            if (result == TextToSpeech.SUCCESS) {
                appliedVoiceName = bestVoice.name
                supported = true
            } else {
                val langRes = engine.setLanguage(targetLocale)
                appliedVoiceName = null
                supported = langRes != TextToSpeech.LANG_MISSING_DATA &&
                    langRes != TextToSpeech.LANG_NOT_SUPPORTED
            }
        } else {
            val langRes = engine.setLanguage(targetLocale)
            appliedVoiceName = null
            supported = langRes != TextToSpeech.LANG_MISSING_DATA &&
                langRes != TextToSpeech.LANG_NOT_SUPPORTED
        }

        if (!supported) {
            val friendlyMessage = if (normalized == AppLanguage.HINDI) {
                "Hindi voice data is not installed on this device. Install Hindi in Android Settings > Text-to-speech, or switch to English."
            } else {
                "English voice data is unavailable on this device."
            }
            _state.update {
                it.copy(
                    isSpeaking = false,
                    activeLanguageCode = normalized.code,
                    activeVoiceName = null,
                    errorMessage = friendlyMessage,
                )
            }
            return false
        }

        activeLanguageCode = normalized.code
        _state.update {
            it.copy(
                activeLanguageCode = normalized.code,
                activeVoiceName = appliedVoiceName,
                errorMessage = null,
            )
        }
        return true
    }

    override fun speak(
        text: String,
        speed: Float,
        utteranceId: String,
        languageCode: String,
        style: NarrationStyle,
        stage: SessionStage,
        onCompleted: () -> Unit,
    ) {
        if (!_state.value.isReady) {
            pending = PendingUtterance(text, speed, utteranceId, languageCode, style, stage, onCompleted)
            return
        }
        val engine = tts ?: return
        val normalizedCode = AppLanguage.fromCode(languageCode).code
        if (activeLanguageCode != normalizedCode) {
            if (!configureLanguage(engine, normalizedCode)) {
                return
            }
        }

        val tuning = SleepVoiceProfiles.resolve(userSpeed = speed, style = style, stage = stage)
        val sentences = SleepVoiceProfiles.splitIntoCalmSentences(text)
        if (sentences.isEmpty()) {
            onCompleted()
            return
        }

        activeUtteranceId = utteranceId
        completionCallback = onCompleted
        engine.setPitch(tuning.pitch)
        engine.setSpeechRate(tuning.speechRate)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, tuning.volume)
        }

        sentences.forEachIndexed { index, sentence ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(sentence, queueMode, params, "${utteranceId}_s$index")
            if (index < sentences.lastIndex) {
                engine.playSilentUtterance(
                    tuning.sentencePauseMs,
                    TextToSpeech.QUEUE_ADD,
                    "${utteranceId}_p$index",
                )
            }
        }
        engine.playSilentUtterance(
            tuning.chunkEndPauseMs,
            TextToSpeech.QUEUE_ADD,
            utteranceId,
        )
        _state.update { it.copy(isSpeaking = true, errorMessage = null) }
    }

    override fun stop() {
        pending = null
        activeUtteranceId = null
        completionCallback = null
        tts?.stop()
        _state.update { it.copy(isSpeaking = false) }
    }

    override fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
