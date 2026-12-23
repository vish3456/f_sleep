package com.sleepflow.features.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.sleepflow.domain.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class VoiceInputState(
    val isAvailable: Boolean = true,
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val errorMessage: String? = null,
)

/**
 * User-initiated speech capture contract.
 * SleepFlow never performs background listening or always-on wake-word detection.
 */
interface VoiceInputEngine {
    val state: StateFlow<VoiceInputState>
    fun startListening(
        languageCode: String,
        onTranscript: (primary: String, alternatives: List<String>) -> Unit,
    )
    fun stopListening()
    fun destroy()
}

class AndroidSpeechRecognizerEngine(context: Context) : VoiceInputEngine {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val available = SpeechRecognizer.isRecognitionAvailable(appContext)

    private val _state = MutableStateFlow(VoiceInputState(isAvailable = available))
    override val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private var transcriptCallback: ((String, List<String>) -> Unit)? = null

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (!available) return null
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(
                    object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _state.update {
                                it.copy(isListening = true, partialTranscript = "", errorMessage = null)
                            }
                        }

                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            _state.update { it.copy(isListening = false) }
                        }

                        override fun onError(error: Int) {
                            val message = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                                -> "Didn't catch that. Tap to speak again, or choose a quick command below."

                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                    "Microphone permission is needed for voice commands."

                                SpeechRecognizer.ERROR_NETWORK,
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                                -> "Speech recognition needs a connection right now. You can type or tap a command instead."

                                else -> "Voice input isn't available right now. You can type or tap a command instead."
                            }
                            transcriptCallback = null
                            _state.update { it.copy(isListening = false, errorMessage = message) }
                        }

                        override fun onResults(results: Bundle?) {
                            val matches = results
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.map { it.trim() }
                                ?.filter { it.isNotEmpty() }
                                ?.distinct()
                                .orEmpty()
                            val primary = matches.firstOrNull().orEmpty()
                            val alternatives = matches.drop(1).take(4)
                            val cb = transcriptCallback
                            transcriptCallback = null
                            _state.update {
                                it.copy(
                                    isListening = false,
                                    partialTranscript = primary,
                                    errorMessage = if (primary.isEmpty()) {
                                        "Didn't catch that. Tap to speak again."
                                    } else {
                                        null
                                    },
                                )
                            }
                            if (primary.isNotEmpty()) {
                                cb?.invoke(primary, alternatives)
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val text = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                .orEmpty()
                            if (text.isNotBlank()) {
                                _state.update { it.copy(partialTranscript = text) }
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    },
                )
            }
        }
        return recognizer
    }

    private fun resolveRecognitionLocale(languageCode: String): String =
        when (AppLanguage.fromCode(languageCode)) {
            AppLanguage.HINDI -> "hi-IN"
            AppLanguage.ENGLISH -> {
                if (Locale.getDefault().country.equals("IN", ignoreCase = true)) {
                    "en-IN"
                } else {
                    "en-US"
                }
            }
        }

    override fun startListening(
        languageCode: String,
        onTranscript: (primary: String, alternatives: List<String>) -> Unit,
    ) {
        mainHandler.post {
            if (!available) {
                _state.update {
                    it.copy(
                        isAvailable = false,
                        isListening = false,
                        errorMessage = "Speech recognition isn't available on this device. You can type or tap a command instead.",
                    )
                }
                return@post
            }
            val rec = ensureRecognizer() ?: return@post
            try {
                rec.cancel()
            } catch (_: Exception) {
            }
            transcriptCallback = onTranscript

            val localeTag = resolveRecognitionLocale(languageCode)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            _state.update {
                it.copy(isListening = true, partialTranscript = "", errorMessage = null)
            }
            try {
                rec.startListening(intent)
            } catch (_: Exception) {
                transcriptCallback = null
                _state.update {
                    it.copy(
                        isListening = false,
                        errorMessage = "Could not start voice listening. Try a quick command below.",
                    )
                }
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            transcriptCallback = null
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
            }
            _state.update { it.copy(isListening = false) }
        }
    }

    override fun destroy() {
        mainHandler.post {
            transcriptCallback = null
            try {
                recognizer?.destroy()
            } catch (_: Exception) {
            }
            recognizer = null
            _state.update { it.copy(isListening = false) }
        }
    }
}
