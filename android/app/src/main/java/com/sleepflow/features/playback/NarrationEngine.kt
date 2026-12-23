package com.sleepflow.features.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.services.PlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale
import kotlin.math.pow

data class NarrationState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeLanguageCode: String = "en",
    val activeVoiceName: String? = null,
    val isUsingMedia3: Boolean = false,
    val errorMessage: String? = null,
)

data class NarrationVoiceTuning(
    val speechRate: Float,
    val pitch: Float,
    val volume: Float,
    val sentencePauseMs: Long,
    val chunkEndPauseMs: Long,
)

object SleepFadeCalculator {
    const val DEFAULT_FADE_WINDOW_SECONDS = 60

    /**
     * Smooth ease-out volume multiplier applied as the configured sleep timer ends.
     * Returns 1.0 outside the fade window, smoothly tapers down inside the window, and 0.0 at <= 0s.
     */
    fun computeFadeMultiplier(
        remainingSeconds: Int,
        totalSeconds: Int,
        fadeWindowSeconds: Int = DEFAULT_FADE_WINDOW_SECONDS,
    ): Float {
        if (remainingSeconds <= 0) return 0f
        if (totalSeconds <= 0) return 1f
        val effectiveWindow = minOf(fadeWindowSeconds, (totalSeconds / 2).coerceAtLeast(10))
        if (remainingSeconds >= effectiveWindow) return 1f
        val ratio = (remainingSeconds.toFloat() / effectiveWindow.toFloat()).coerceIn(0f, 1f)
        return ratio.pow(1.4f).coerceIn(0.05f, 1f)
    }
}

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
        mediaTitle: String? = null,
        onCompleted: () -> Unit,
    )
    fun setFadeVolume(multiplier: Float) {}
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
    val mediaTitle: String?,
    val onCompleted: () -> Unit,
)

private data class SynthesisRequest(
    val utteranceId: String,
    val outputFile: File,
    val title: String,
    val baseVolume: Float,
    val fallbackText: String,
    val tuning: NarrationVoiceTuning,
)

/**
 * Dual-path bedtime narration engine:
 * - Synthesizes chunks to cached WAV files and plays them through Media3 PlaybackService
 *   for lock-screen/notification controls, background playback, audio focus, and smooth fade.
 * - Falls back automatically to direct sentence-paced TextToSpeech if MediaController is
 *   unavailable or synthesis fails.
 */
class AndroidTtsNarrationEngine(context: Context) : NarrationEngine {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioCacheDir = File(appContext.cacheDir, "sleepflow_narration").apply { mkdirs() }
    private val _state = MutableStateFlow(NarrationState())
    override val state: StateFlow<NarrationState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pending: PendingUtterance? = null
    private var pendingSynthesis: SynthesisRequest? = null
    private var completionCallback: (() -> Unit)? = null
    private var activeUtteranceId: String? = null
    private var activeLanguageCode: String? = null
    private var currentBaseVolume: Float = 0.84f
    private var currentFadeMultiplier: Float = 1.0f

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && activeUtteranceId != null) {
                val cb = completionCallback
                completionCallback = null
                activeUtteranceId = null
                _state.update { it.copy(isSpeaking = false) }
                cb?.invoke()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (activeUtteranceId != null) {
                _state.update { it.copy(isSpeaking = isPlaying) }
            }
        }
    }

    init {
        connectMediaController()
        initTextToSpeech()
    }

    private fun connectMediaController() {
        try {
            val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
            val future = MediaController.Builder(appContext, token).buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    try {
                        val controller = future.get()
                        mediaController = controller
                        controller.addListener(playerListener)
                        controller.volume = (currentBaseVolume * currentFadeMultiplier).coerceIn(0.02f, 1.0f)
                        _state.update { it.copy(isUsingMedia3 = true) }
                    } catch (_: Exception) {
                        mediaController = null
                        _state.update { it.copy(isUsingMedia3 = false) }
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        } catch (_: Exception) {
            _state.update { it.copy(isUsingMedia3 = false) }
        }
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(appContext) { status ->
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
                                    val synth = pendingSynthesis
                                    if (synth != null && utteranceId == "synth_${synth.utteranceId}") {
                                        pendingSynthesis = null
                                        if (utteranceId.removePrefix("synth_") == activeUtteranceId) {
                                            playSynthesizedWithMedia3(synth)
                                        }
                                        return@post
                                    }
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
                                    val synth = pendingSynthesis
                                    if (synth != null && utteranceId == "synth_${synth.utteranceId}") {
                                        pendingSynthesis = null
                                        if (activeUtteranceId == synth.utteranceId) {
                                            speakDirectWithTts(
                                                engine = engine,
                                                text = synth.fallbackText,
                                                utteranceId = synth.utteranceId,
                                                tuning = synth.tuning,
                                            )
                                        }
                                        return@post
                                    }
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
                            mediaTitle = queued.mediaTitle,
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

    private fun playSynthesizedWithMedia3(synth: SynthesisRequest) {
        val controller = mediaController
        val engine = tts
        if (controller == null || !synth.outputFile.exists() || synth.outputFile.length() == 0L) {
            if (engine != null) {
                speakDirectWithTts(engine, synth.fallbackText, synth.utteranceId, synth.tuning)
            }
            return
        }
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(synth.outputFile))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(synth.title)
                    .setArtist("SleepFlow")
                    .build(),
            )
            .build()
        controller.volume = (synth.baseVolume * currentFadeMultiplier).coerceIn(0.02f, 1.0f)
        controller.setMediaItem(mediaItem)
        controller.prepare()
        controller.play()
        _state.update { it.copy(isSpeaking = true, isUsingMedia3 = true, errorMessage = null) }
        pruneOldCacheFiles(keepFile = synth.outputFile)
    }

    private fun pruneOldCacheFiles(keepFile: File) {
        try {
            val files = audioCacheDir.listFiles()?.filter { it != keepFile }?.sortedBy { it.lastModified() }
                ?: return
            if (files.size > 4) {
                files.take(files.size - 4).forEach { it.delete() }
            }
        } catch (_: Exception) {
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

    private fun speakDirectWithTts(
        engine: TextToSpeech,
        text: String,
        utteranceId: String,
        tuning: NarrationVoiceTuning,
    ) {
        val sentences = SleepVoiceProfiles.splitIntoCalmSentences(text)
        if (sentences.isEmpty()) {
            val cb = completionCallback
            completionCallback = null
            activeUtteranceId = null
            cb?.invoke()
            return
        }
        val effectiveVolume = (tuning.volume * currentFadeMultiplier).coerceIn(0.05f, 1.0f)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, effectiveVolume)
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

    override fun speak(
        text: String,
        speed: Float,
        utteranceId: String,
        languageCode: String,
        style: NarrationStyle,
        stage: SessionStage,
        mediaTitle: String?,
        onCompleted: () -> Unit,
    ) {
        if (!_state.value.isReady) {
            pending = PendingUtterance(
                text = text,
                speed = speed,
                utteranceId = utteranceId,
                languageCode = languageCode,
                style = style,
                stage = stage,
                mediaTitle = mediaTitle,
                onCompleted = onCompleted,
            )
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
        currentBaseVolume = tuning.volume
        activeUtteranceId = utteranceId
        completionCallback = onCompleted
        engine.setPitch(tuning.pitch)
        engine.setSpeechRate(tuning.speechRate)

        val controller = mediaController
        if (controller != null) {
            mediaController?.stop()
            val safeName = utteranceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(60)
            val outputFile = File(audioCacheDir, "$safeName.wav")
            val synthRequest = SynthesisRequest(
                utteranceId = utteranceId,
                outputFile = outputFile,
                title = mediaTitle?.ifBlank { null } ?: "SleepFlow",
                baseVolume = tuning.volume,
                fallbackText = text,
                tuning = tuning,
            )
            pendingSynthesis = synthRequest
            _state.update { it.copy(isSpeaking = true, errorMessage = null) }
            val result = engine.synthesizeToFile(
                text,
                Bundle(),
                outputFile,
                "synth_$utteranceId",
            )
            if (result != TextToSpeech.SUCCESS) {
                pendingSynthesis = null
                speakDirectWithTts(engine, text, utteranceId, tuning)
            }
        } else {
            speakDirectWithTts(engine, text, utteranceId, tuning)
        }
    }

    override fun setFadeVolume(multiplier: Float) {
        currentFadeMultiplier = multiplier.coerceIn(0f, 1f)
        mainHandler.post {
            mediaController?.volume = (currentBaseVolume * currentFadeMultiplier).coerceIn(0.02f, 1.0f)
        }
    }

    override fun stop() {
        pending = null
        pendingSynthesis = null
        activeUtteranceId = null
        completionCallback = null
        mediaController?.stop()
        tts?.stop()
        _state.update { it.copy(isSpeaking = false) }
    }

    override fun shutdown() {
        stop()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        tts?.shutdown()
        tts = null
    }
}
