package com.example.data.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.domain.model.SupportedLanguage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

private const val TAG = "NativeTtsEngine"

enum class TtsLanguageStatus {
    INITIALIZING,
    AVAILABLE,
    MISSING_DATA,
    UNSUPPORTED
}

data class TtsState(
    val isInitialized: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeUtteranceId: String? = null,
    val spokenRange: IntRange? = null,
    val languageStatus: TtsLanguageStatus = TtsLanguageStatus.INITIALIZING,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val lastError: String? = null
)

sealed interface TtsEvent {
    data class Finished(val utteranceId: String) : TtsEvent
    data class Error(val utteranceId: String, val message: String) : TtsEvent
}

class NativeTtsEngine(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var pendingLanguage: SupportedLanguage? = null
    private var pendingSpeakRequest: Triple<String, SupportedLanguage, String>? = null

    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<TtsEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<TtsEvent> = _events.asSharedFlow()

    init {
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to instantiate TextToSpeech", e)
            _state.update {
                it.copy(
                    isInitialized = false,
                    languageStatus = TtsLanguageStatus.UNSUPPORTED,
                    lastError = e.localizedMessage ?: "Moteur vocal indisponible."
                )
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _state.update {
                        it.copy(
                            isSpeaking = true,
                            activeUtteranceId = utteranceId,
                            spokenRange = null,
                            lastError = null
                        )
                    }
                }

                override fun onDone(utteranceId: String?) {
                    _state.update {
                        it.copy(
                            isSpeaking = false,
                            activeUtteranceId = null,
                            spokenRange = null
                        )
                    }
                    if (utteranceId != null) {
                        _events.tryEmit(TtsEvent.Finished(utteranceId))
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handleUtteranceError(utteranceId, "Erreur de synthèse vocale.")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleUtteranceError(utteranceId, "Erreur vocale (code $errorCode).")
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    if (start >= 0 && end >= start) {
                        _state.update {
                            it.copy(spokenRange = start until end)
                        }
                    }
                }
            })

            _state.update { it.copy(isInitialized = true, lastError = null) }

            pendingLanguage?.let { applyLanguageInternal(it) }
            pendingSpeakRequest?.let { (text, lang, id) ->
                pendingSpeakRequest = null
                speak(text, lang, id)
            }
        } else {
            Log.e(TAG, "TextToSpeech initialization failed with status=$status")
            _state.update {
                it.copy(
                    isInitialized = false,
                    languageStatus = TtsLanguageStatus.UNSUPPORTED,
                    lastError = "Impossible d'initialiser la synthèse vocale."
                )
            }
        }
    }

    private fun handleUtteranceError(utteranceId: String?, message: String) {
        Log.e(TAG, "TTS utterance error: $message (id=$utteranceId)")
        _state.update {
            it.copy(
                isSpeaking = false,
                activeUtteranceId = null,
                spokenRange = null,
                lastError = message
            )
        }
        if (utteranceId != null) {
            _events.tryEmit(TtsEvent.Error(utteranceId, message))
        }
    }

    fun setTargetLanguage(language: SupportedLanguage) {
        pendingLanguage = language
        if (_state.value.isInitialized) {
            applyLanguageInternal(language)
        }
    }

    private fun applyLanguageInternal(language: SupportedLanguage): TtsLanguageStatus {
        val engine = tts ?: return TtsLanguageStatus.UNSUPPORTED
        val locale = language.toLocale()
        val availability = engine.isLanguageAvailable(locale)
        val status = when (availability) {
            TextToSpeech.LANG_AVAILABLE,
            TextToSpeech.LANG_COUNTRY_AVAILABLE,
            TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE -> {
                engine.language = locale
                TtsLanguageStatus.AVAILABLE
            }
            TextToSpeech.LANG_MISSING_DATA -> {
                engine.language = locale
                TtsLanguageStatus.MISSING_DATA
            }
            else -> TtsLanguageStatus.UNSUPPORTED
        }
        _state.update { it.copy(languageStatus = status) }
        return status
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.8f)
        _state.update { it.copy(speechRate = clamped) }
        tts?.setSpeechRate(clamped)
    }

    fun speak(
        text: String,
        language: SupportedLanguage,
        utteranceId: String = UUID.randomUUID().toString()
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        if (!_state.value.isInitialized) {
            pendingLanguage = language
            pendingSpeakRequest = Triple(cleanText, language, utteranceId)
            return
        }

        val engine = tts ?: return
        val status = applyLanguageInternal(language)
        if (status == TtsLanguageStatus.UNSUPPORTED) {
            _state.update {
                it.copy(
                    isSpeaking = false,
                    lastError = "Voix ${language.frenchName} non prise en charge sur cet appareil."
                )
            }
            return
        }

        engine.setSpeechRate(_state.value.speechRate)
        engine.setPitch(_state.value.pitch)

        val result = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            Log.e(TAG, "TextToSpeech.speak returned ERROR")
            _state.update {
                it.copy(
                    isSpeaking = false,
                    lastError = "Échec de la lecture vocale."
                )
            }
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        _state.update {
            it.copy(
                isSpeaking = false,
                activeUtteranceId = null,
                spokenRange = null
            )
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            tts = null
        }
    }
}
