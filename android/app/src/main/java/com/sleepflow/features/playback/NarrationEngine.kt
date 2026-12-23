package com.sleepflow.features.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class NarrationState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val errorMessage: String? = null,
)

interface NarrationEngine {
    val state: StateFlow<NarrationState>
    fun speak(text: String, speed: Float, utteranceId: String, onCompleted: () -> Unit)
    fun stop()
    fun shutdown()
}

private data class PendingUtterance(
    val text: String,
    val speed: Float,
    val utteranceId: String,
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

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val langResult = tts?.setLanguage(Locale.US)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                        langResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        _state.update {
                            it.copy(
                                isReady = false,
                                errorMessage = "English voice data is unavailable on this device.",
                            )
                        }
                        return@post
                    }
                    tts?.setPitch(0.94f)
                    tts?.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    _state.update { it.copy(isSpeaking = true, errorMessage = null) }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    _state.update { it.copy(isSpeaking = false) }
                                    if (utteranceId == activeUtteranceId) {
                                        val cb = completionCallback
                                        completionCallback = null
                                        activeUtteranceId = null
                                        cb?.invoke()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post {
                                    _state.update {
                                        it.copy(
                                            isSpeaking = false,
                                            errorMessage = "Voice narration encountered an error.",
                                        )
                                    }
                                }
                            }
                        },
                    )
                    _state.update { it.copy(isReady = true, errorMessage = null) }
                    pending?.let { queued ->
                        pending = null
                        speak(queued.text, queued.speed, queued.utteranceId, queued.onCompleted)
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

    override fun speak(text: String, speed: Float, utteranceId: String, onCompleted: () -> Unit) {
        if (!_state.value.isReady) {
            pending = PendingUtterance(text, speed, utteranceId, onCompleted)
            return
        }
        activeUtteranceId = utteranceId
        completionCallback = onCompleted
        tts?.setSpeechRate(speed.coerceIn(0.75f, 1.50f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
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
