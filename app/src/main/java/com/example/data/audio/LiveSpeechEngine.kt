package com.example.data.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.domain.model.SupportedLanguage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "LiveSpeechEngine"

data class SpeechState(
    val isAvailable: Boolean = true,
    val isListening: Boolean = false,
    val rmsNormalized: Float = 0f,
    val partialTranscript: String = "",
    val activeSpeakerId: String? = null
)

sealed interface SpeechEvent {
    data class FinalTranscript(val text: String, val speakerId: String?) : SpeechEvent
    data class Error(val code: Int, val message: String, val isRecoverableSilence: Boolean) : SpeechEvent
}

class LiveSpeechEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var currentSpeakerId: String? = null

    private val _state = MutableStateFlow(
        SpeechState(isAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SpeechEvent> = _events.asSharedFlow()

    fun startListening(language: SupportedLanguage, speakerId: String? = null) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.update { it.copy(isAvailable = false, isListening = false) }
                _events.tryEmit(
                    SpeechEvent.Error(
                        code = -1,
                        message = "Reconnaissance vocale système indisponible.",
                        isRecoverableSilence = false
                    )
                )
                return@post
            }

            currentSpeakerId = speakerId
            ensureRecognizer()

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47Tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47Tag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }

            try {
                recognizer?.cancel()
                _state.update {
                    it.copy(
                        isListening = true,
                        partialTranscript = "",
                        rmsNormalized = 0.08f,
                        activeSpeakerId = speakerId
                    )
                }
                recognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start listening", e)
                _state.update {
                    it.copy(isListening = false, rmsNormalized = 0f, activeSpeakerId = null)
                }
                _events.tryEmit(
                    SpeechEvent.Error(
                        code = -2,
                        message = e.localizedMessage ?: "Impossible d'activer le micro.",
                        isRecoverableSilence = false
                    )
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping listening", e)
            }
            _state.update {
                it.copy(isListening = false, rmsNormalized = 0f, activeSpeakerId = null)
            }
        }
    }

    fun cancel() {
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error canceling listening", e)
            }
            _state.update {
                it.copy(
                    isListening = false,
                    rmsNormalized = 0f,
                    partialTranscript = "",
                    activeSpeakerId = null
                )
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            try {
                recognizer?.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "Error destroying SpeechRecognizer", e)
            } finally {
                recognizer = null
            }
        }
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update { it.copy(isListening = true) }
                }

                override fun onBeginningOfSpeech() {
                    _state.update { it.copy(isListening = true) }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                    _state.update { it.copy(rmsNormalized = normalized) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _state.update { it.copy(rmsNormalized = 0.05f) }
                }

                override fun onError(error: Int) {
                    val isSilence = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Erreur d'enregistrement audio."
                        SpeechRecognizer.ERROR_CLIENT -> "Erreur interne du service vocal."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission microphone requise."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Connexion réseau requise pour la dictée vocale."
                        SpeechRecognizer.ERROR_NO_MATCH -> "Aucune parole détectée."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Le moteur vocal est occupé, réessayez."
                        SpeechRecognizer.ERROR_SERVER -> "Service vocal temporairement indisponible."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Temps d'écoute écoulé."
                        else -> "Erreur vocale (code $error)."
                    }
                    _state.update {
                        it.copy(isListening = false, rmsNormalized = 0f, activeSpeakerId = null)
                    }
                    _events.tryEmit(SpeechEvent.Error(error, message, isSilence))
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    val speaker = currentSpeakerId
                    _state.update {
                        it.copy(
                            isListening = false,
                            rmsNormalized = 0f,
                            partialTranscript = best,
                            activeSpeakerId = null
                        )
                    }
                    if (best.isNotEmpty()) {
                        _events.tryEmit(SpeechEvent.FinalTranscript(best, speaker))
                    } else {
                        _events.tryEmit(
                            SpeechEvent.Error(
                                SpeechRecognizer.ERROR_NO_MATCH,
                                "Aucune parole détectée.",
                                isRecoverableSilence = true
                            )
                        )
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotEmpty()) {
                        _state.update { it.copy(partialTranscript = partial) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }
}
