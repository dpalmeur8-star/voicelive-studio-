package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.DocumentAnalysisOutcome
import com.example.data.ai.DocumentTextExtractor
import com.example.data.ai.GeminiAiService
import com.example.data.ai.LoadedDocument
import com.example.data.ai.MapsExplorationOutcome
import com.example.data.ai.TranslationStreamState
import com.example.data.audio.LiveSpeechEngine
import com.example.data.audio.NativeTtsEngine
import com.example.data.audio.SpeechEvent
import com.example.data.audio.SpeechState
import com.example.data.audio.TtsEvent
import com.example.data.audio.TtsState
import com.example.data.firebase.DocumentAnalysisRecord
import com.example.data.firebase.FirestoreRepository
import com.example.data.firebase.TranslationRecord
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.domain.model.LanguageCatalog
import com.example.domain.model.QuickPhrase
import com.example.domain.model.SupportedLanguage
import com.google.firebase.ai.type.LatLng
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "VocaLiveVM"
private const val STOP_TIMEOUT_MILLIS = 5_000L

enum class SpeakerSide {
    A, B
}

data class DialogueTurn(
    val id: String = UUID.randomUUID().toString(),
    val speaker: SpeakerSide,
    val sourceLang: SupportedLanguage,
    val targetLang: SupportedLanguage,
    val sourceText: String,
    val translatedText: String,
    val isStreaming: Boolean = false
)

sealed interface LiveTranslationUiState {
    data object Idle : LiveTranslationUiState
    data object Translating : LiveTranslationUiState
    data class Streaming(val partialText: String) : LiveTranslationUiState
    data class Ready(
        val translatedText: String,
        val latencyMs: Long,
        val savedDocId: String? = null,
        val favorite: Boolean = false
    ) : LiveTranslationUiState
    data class Error(val message: String) : LiveTranslationUiState
}

sealed interface DocAnalyzerUiState {
    data object Idle : DocAnalyzerUiState
    data object LoadingFile : DocAnalyzerUiState
    data object Analyzing : DocAnalyzerUiState
    data class Success(val doc: LoadedDocument, val outcome: DocumentAnalysisOutcome) : DocAnalyzerUiState
    data class Error(val message: String) : DocAnalyzerUiState
}

sealed interface MapsExploreUiState {
    data object Idle : MapsExploreUiState
    data object Loading : MapsExploreUiState
    data class Success(val outcome: MapsExplorationOutcome) : MapsExploreUiState
    data class Error(val message: String) : MapsExploreUiState
}

sealed interface FirestoreListUiState<out T> {
    data object Loading : FirestoreListUiState<Nothing>
    data class Success<T>(val data: T) : FirestoreListUiState<T>
    data class Error(val message: String) : FirestoreListUiState<Nothing>
}

data class CityAnchor(
    val label: String,
    val latLng: LatLng?
)

object CityAnchorCatalog {
    val presets: List<CityAnchor> = listOf(
        CityAnchor("Automatique", null),
        CityAnchor("Paris", LatLng(48.8566, 2.3522)),
        CityAnchor("Abidjan", LatLng(5.3600, -4.0083)),
        CityAnchor("Londres", LatLng(51.5072, -0.1276)),
        CityAnchor("New York", LatLng(40.7128, -74.0060)),
        CityAnchor("Tokyo", LatLng(35.6762, 139.6503))
    )
}

data class VocaLiveUiState(
    val sourceLanguage: SupportedLanguage = LanguageCatalog.FR,
    val targetLanguage: SupportedLanguage = LanguageCatalog.EN,
    val sourceInputText: String = "",
    val isKeyboardInputMode: Boolean = false,
    val autoSpeakEnabled: Boolean = true,
    val continuousListening: Boolean = false,
    val speechRate: Float = 1.0f,
    val darkTheme: Boolean = true,
    val translationState: LiveTranslationUiState = LiveTranslationUiState.Idle,
    val speechState: SpeechState = SpeechState(),
    val ttsState: TtsState = TtsState(),
    val speechErrorBanner: String? = null,
    val dialogueTurns: List<DialogueTurn> = emptyList(),
    val isTopPanelFlipped: Boolean = false,
    val activeDialogueSpeaker: SpeakerSide? = null,
    val loadedDoc: LoadedDocument? = null,
    val docQuestion: String = "",
    val docState: DocAnalyzerUiState = DocAnalyzerUiState.Idle,
    val mapsQuery: String = "",
    val selectedCityAnchor: CityAnchor = CityAnchorCatalog.presets.first(),
    val mapsState: MapsExploreUiState = MapsExploreUiState.Idle
)

class VocaLiveViewModel(
    private val currentUserId: String,
    private val firestoreRepository: FirestoreRepository,
    private val aiService: GeminiAiService,
    private val speechEngine: LiveSpeechEngine,
    private val ttsEngine: NativeTtsEngine,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _localState = MutableStateFlow(VocaLiveUiState())

    val uiState: StateFlow<VocaLiveUiState> = combine(
        _localState,
        preferencesRepository.settingsFlow,
        speechEngine.state,
        ttsEngine.state
    ) { local, settings: UserSettings, speech, tts ->
        local.copy(
            sourceLanguage = LanguageCatalog.findByCode(settings.sourceLangCode),
            targetLanguage = LanguageCatalog.findByCode(settings.targetLangCode),
            autoSpeakEnabled = settings.autoSpeakEnabled,
            continuousListening = settings.continuousListening,
            speechRate = settings.speechRate,
            darkTheme = settings.darkTheme,
            speechState = speech,
            ttsState = tts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = _localState.value
    )

    val historyState: StateFlow<FirestoreListUiState<List<TranslationRecord>>> =
        firestoreRepository.observeTranslations(currentUserId)
            .map<List<TranslationRecord>, FirestoreListUiState<List<TranslationRecord>>> {
                FirestoreListUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing translations", rootError)
                emit(FirestoreListUiState.Error(rootError.localizedMessage ?: "Erreur Firestore."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = FirestoreListUiState.Loading
            )

    val docAnalysesState: StateFlow<FirestoreListUiState<List<DocumentAnalysisRecord>>> =
        firestoreRepository.observeDocAnalyses(currentUserId)
            .map<List<DocumentAnalysisRecord>, FirestoreListUiState<List<DocumentAnalysisRecord>>> {
                FirestoreListUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing document analyses", rootError)
                emit(FirestoreListUiState.Error(rootError.localizedMessage ?: "Erreur Firestore."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = FirestoreListUiState.Loading
            )

    private var translationJob: Job? = null
    private var debounceJob: Job? = null
    private var continuousActiveInLiveScreen = false

    init {
        observeSettingsForTts()
        observeSpeechEvents()
        observeTtsEvents()
    }

    private fun observeSettingsForTts() {
        viewModelScope.launch {
            preferencesRepository.settingsFlow.collect { settings ->
                val target = LanguageCatalog.findByCode(settings.targetLangCode)
                ttsEngine.setTargetLanguage(target)
                ttsEngine.setSpeechRate(settings.speechRate)
            }
        }
    }

    private fun observeSpeechEvents() {
        viewModelScope.launch {
            speechEngine.events.collect { event ->
                when (event) {
                    is SpeechEvent.FinalTranscript -> {
                        _localState.update { it.copy(speechErrorBanner = null) }
                        when (event.speakerId) {
                            SPEAKER_A_ID -> handleDialogueTranscript(SpeakerSide.A, event.text)
                            SPEAKER_B_ID -> handleDialogueTranscript(SpeakerSide.B, event.text)
                            else -> {
                                _localState.update { it.copy(sourceInputText = event.text) }
                                translateAndMaybeSpeak(
                                    text = event.text,
                                    sourceLang = uiState.value.sourceLanguage,
                                    targetLang = uiState.value.targetLanguage,
                                    autoSpeak = uiState.value.autoSpeakEnabled,
                                    saveToCloud = true
                                )
                            }
                        }
                    }

                    is SpeechEvent.Error -> {
                        val current = uiState.value
                        if (event.isRecoverableSilence &&
                            continuousActiveInLiveScreen &&
                            current.continuousListening &&
                            !current.ttsState.isSpeaking
                        ) {
                            delay(300L)
                            if (continuousActiveInLiveScreen) {
                                speechEngine.startListening(current.sourceLanguage)
                            }
                        } else {
                            continuousActiveInLiveScreen = false
                            _localState.update {
                                it.copy(
                                    activeDialogueSpeaker = null,
                                    speechErrorBanner = event.message
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun observeTtsEvents() {
        viewModelScope.launch {
            ttsEngine.events.collect { event ->
                if (event is TtsEvent.Finished) {
                    val current = uiState.value
                    if (continuousActiveInLiveScreen &&
                        current.continuousListening &&
                        !current.speechState.isListening
                    ) {
                        delay(350L)
                        if (continuousActiveInLiveScreen && !uiState.value.ttsState.isSpeaking) {
                            speechEngine.startListening(uiState.value.sourceLanguage)
                        }
                    }
                }
            }
        }
    }

    fun startLiveMic() {
        val current = uiState.value
        ttsEngine.stop()
        continuousActiveInLiveScreen = current.continuousListening
        _localState.update {
            it.copy(
                speechErrorBanner = null,
                isKeyboardInputMode = false,
                activeDialogueSpeaker = null
            )
        }
        speechEngine.startListening(current.sourceLanguage)
    }

    fun stopLiveMic() {
        continuousActiveInLiveScreen = false
        speechEngine.stopListening()
    }

    fun toggleLiveMic() {
        if (uiState.value.speechState.isListening) stopLiveMic() else startLiveMic()
    }

    fun toggleKeyboardMode() {
        if (uiState.value.speechState.isListening) stopLiveMic()
        _localState.update { it.copy(isKeyboardInputMode = !it.isKeyboardInputMode) }
    }

    fun onSourceTextChanged(newText: String) {
        _localState.update { it.copy(sourceInputText = newText, speechErrorBanner = null) }
        debounceJob?.cancel()
        if (newText.isBlank()) {
            translationJob?.cancel()
            _localState.update { it.copy(translationState = LiveTranslationUiState.Idle) }
            return
        }
        debounceJob = viewModelScope.launch {
            delay(500L)
            val current = uiState.value
            translateAndMaybeSpeak(
                text = newText,
                sourceLang = current.sourceLanguage,
                targetLang = current.targetLanguage,
                autoSpeak = false,
                saveToCloud = false
            )
        }
    }

    fun submitTypedTranslation() {
        debounceJob?.cancel()
        val current = uiState.value
        val text = current.sourceInputText.trim()
        if (text.isEmpty()) return
        translateAndMaybeSpeak(
            text = text,
            sourceLang = current.sourceLanguage,
            targetLang = current.targetLanguage,
            autoSpeak = current.autoSpeakEnabled,
            saveToCloud = true
        )
    }

    fun selectQuickPhrase(phrase: QuickPhrase) {
        debounceJob?.cancel()
        val current = uiState.value
        val text = phrase.textFor(current.sourceLanguage)
        _localState.update { it.copy(sourceInputText = text, speechErrorBanner = null) }
        translateAndMaybeSpeak(
            text = text,
            sourceLang = current.sourceLanguage,
            targetLang = current.targetLanguage,
            autoSpeak = current.autoSpeakEnabled,
            saveToCloud = true
        )
    }

    fun clearLiveSession() {
        debounceJob?.cancel()
        translationJob?.cancel()
        continuousActiveInLiveScreen = false
        speechEngine.cancel()
        ttsEngine.stop()
        _localState.update {
            it.copy(
                sourceInputText = "",
                speechErrorBanner = null,
                translationState = LiveTranslationUiState.Idle
            )
        }
    }

    private fun translateAndMaybeSpeak(
        text: String,
        sourceLang: SupportedLanguage,
        targetLang: SupportedLanguage,
        autoSpeak: Boolean,
        saveToCloud: Boolean
    ) {
        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            try {
                aiService.translateStream(text, sourceLang, targetLang).collect { state ->
                    when (state) {
                        is TranslationStreamState.Loading -> {
                            _localState.update { it.copy(translationState = LiveTranslationUiState.Translating) }
                        }
                        is TranslationStreamState.Streaming -> {
                            _localState.update {
                                it.copy(translationState = LiveTranslationUiState.Streaming(state.partialText))
                            }
                        }
                        is TranslationStreamState.Completed -> {
                            val outcome = state.outcome
                            val docId = if (saveToCloud) {
                                firestoreRepository.saveTranslation(
                                    sourceText = text.trim(),
                                    translatedText = outcome.translatedText,
                                    sourceLangCode = sourceLang.code,
                                    targetLangCode = targetLang.code,
                                    mode = "LIVE"
                                ).getOrNull()
                            } else {
                                null
                            }

                            _localState.update {
                                it.copy(
                                    translationState = LiveTranslationUiState.Ready(
                                        translatedText = outcome.translatedText,
                                        latencyMs = outcome.latencyMs,
                                        savedDocId = docId,
                                        favorite = false
                                    )
                                )
                            }

                            if (autoSpeak && outcome.translatedText.isNotBlank()) {
                                if (uiState.value.speechState.isListening) {
                                    speechEngine.stopListening()
                                }
                                ttsEngine.speak(outcome.translatedText, targetLang)
                            }
                        }
                        is TranslationStreamState.Error -> {
                            _localState.update {
                                it.copy(translationState = LiveTranslationUiState.Error(state.message))
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Translation failed", e)
                _localState.update {
                    it.copy(
                        translationState = LiveTranslationUiState.Error(
                            e.localizedMessage ?: "Erreur lors de la traduction."
                        )
                    )
                }
            }
        }
    }

    fun speakCurrentTranslation() {
        val state = uiState.value
        val ready = state.translationState as? LiveTranslationUiState.Ready ?: return
        ttsEngine.speak(ready.translatedText, state.targetLanguage)
    }

    fun stopSpeaking() {
        ttsEngine.stop()
    }

    fun speakTextInLanguage(
        text: String,
        language: SupportedLanguage,
        utteranceId: String = UUID.randomUUID().toString()
    ) {
        ttsEngine.speak(text, language, utteranceId)
    }

    fun swapLanguages() {
        val current = uiState.value
        viewModelScope.launch {
            preferencesRepository.setLanguages(current.targetLanguage.code, current.sourceLanguage.code)
            val ready = current.translationState as? LiveTranslationUiState.Ready
            if (ready != null && ready.translatedText.isNotBlank()) {
                _localState.update { it.copy(sourceInputText = ready.translatedText) }
                translateAndMaybeSpeak(
                    text = ready.translatedText,
                    sourceLang = current.targetLanguage,
                    targetLang = current.sourceLanguage,
                    autoSpeak = current.autoSpeakEnabled,
                    saveToCloud = false
                )
            }
        }
    }

    fun setSourceLanguage(language: SupportedLanguage) {
        val current = uiState.value
        viewModelScope.launch {
            if (language.code == current.targetLanguage.code) {
                preferencesRepository.setLanguages(language.code, current.sourceLanguage.code)
            } else {
                preferencesRepository.setLanguages(language.code, current.targetLanguage.code)
            }
        }
    }

    fun setTargetLanguage(language: SupportedLanguage) {
        val current = uiState.value
        viewModelScope.launch {
            if (language.code == current.sourceLanguage.code) {
                preferencesRepository.setLanguages(current.targetLanguage.code, language.code)
            } else {
                preferencesRepository.setLanguages(current.sourceLanguage.code, language.code)
            }
            val input = current.sourceInputText.trim()
            if (input.isNotEmpty()) {
                translateAndMaybeSpeak(
                    text = input,
                    sourceLang = current.sourceLanguage,
                    targetLang = language,
                    autoSpeak = false,
                    saveToCloud = false
                )
            }
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoSpeak(enabled)
            if (!enabled) ttsEngine.stop()
        }
    }

    fun setContinuousListening(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setContinuousListening(enabled)
            if (!enabled) continuousActiveInLiveScreen = false
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            preferencesRepository.setSpeechRate(rate)
            ttsEngine.setSpeechRate(rate)
        }
    }

    fun setDarkTheme(dark: Boolean) {
        viewModelScope.launch { preferencesRepository.setDarkTheme(dark) }
    }

    fun toggleCurrentFavorite() {
        val ready = uiState.value.translationState as? LiveTranslationUiState.Ready ?: return
        val docId = ready.savedDocId ?: return
        val nextFav = !ready.favorite
        viewModelScope.launch {
            firestoreRepository.setFavorite(docId, nextFav).onSuccess {
                _localState.update { state ->
                    val currentReady = state.translationState as? LiveTranslationUiState.Ready
                    if (currentReady?.savedDocId == docId) {
                        state.copy(translationState = currentReady.copy(favorite = nextFav))
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun toggleRecordFavorite(record: TranslationRecord) {
        if (record.id.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.setFavorite(record.id, !record.favorite)
        }
    }

    fun deleteRecord(record: TranslationRecord) {
        if (record.id.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.deleteTranslation(record.id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            firestoreRepository.clearAllTranslations()
        }
    }

    // --- Dialogue Mode ---
    fun startDialogueMic(speaker: SpeakerSide) {
        val current = uiState.value
        continuousActiveInLiveScreen = false
        ttsEngine.stop()
        val lang = if (speaker == SpeakerSide.A) current.sourceLanguage else current.targetLanguage
        val speakerId = if (speaker == SpeakerSide.A) SPEAKER_A_ID else SPEAKER_B_ID
        _localState.update { it.copy(activeDialogueSpeaker = speaker, speechErrorBanner = null) }
        speechEngine.startListening(lang, speakerId)
    }

    fun stopDialogueMic() {
        speechEngine.stopListening()
        _localState.update { it.copy(activeDialogueSpeaker = null) }
    }

    fun toggleFlipTopPanel() {
        _localState.update { it.copy(isTopPanelFlipped = !it.isTopPanelFlipped) }
    }

    fun clearDialogue() {
        _localState.update { it.copy(dialogueTurns = emptyList()) }
    }

    private fun handleDialogueTranscript(speaker: SpeakerSide, text: String) {
        val current = uiState.value
        val sourceLang = if (speaker == SpeakerSide.A) current.sourceLanguage else current.targetLanguage
        val targetLang = if (speaker == SpeakerSide.A) current.targetLanguage else current.sourceLanguage
        val turnId = UUID.randomUUID().toString()

        val initialTurn = DialogueTurn(
            id = turnId,
            speaker = speaker,
            sourceLang = sourceLang,
            targetLang = targetLang,
            sourceText = text,
            translatedText = "",
            isStreaming = true
        )

        _localState.update {
            it.copy(
                activeDialogueSpeaker = null,
                dialogueTurns = listOf(initialTurn) + it.dialogueTurns
            )
        }

        viewModelScope.launch {
            try {
                aiService.translateStream(text, sourceLang, targetLang).collect { state ->
                    when (state) {
                        is TranslationStreamState.Streaming -> {
                            updateDialogueTurn(turnId) { it.copy(translatedText = state.partialText, isStreaming = true) }
                        }
                        is TranslationStreamState.Completed -> {
                            val translated = state.outcome.translatedText
                            updateDialogueTurn(turnId) { it.copy(translatedText = translated, isStreaming = false) }
                            firestoreRepository.saveTranslation(
                                sourceText = text,
                                translatedText = translated,
                                sourceLangCode = sourceLang.code,
                                targetLangCode = targetLang.code,
                                mode = "DIALOGUE"
                            )
                            if (uiState.value.autoSpeakEnabled && translated.isNotBlank()) {
                                ttsEngine.speak(translated, targetLang, turnId)
                            }
                        }
                        is TranslationStreamState.Error -> {
                            updateDialogueTurn(turnId) { it.copy(translatedText = state.message, isStreaming = false) }
                        }
                        TranslationStreamState.Loading -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Dialogue translation failed", e)
            }
        }
    }

    private fun updateDialogueTurn(turnId: String, transform: (DialogueTurn) -> DialogueTurn) {
        _localState.update { state ->
            state.copy(dialogueTurns = state.dialogueTurns.map { if (it.id == turnId) transform(it) else it })
        }
    }

    // --- Document & File Analyzer ---
    fun onDocQuestionChanged(question: String) {
        _localState.update { it.copy(docQuestion = question) }
    }

    fun loadAndAnalyzeDocument(context: Context, uri: Uri) {
        viewModelScope.launch {
            _localState.update { it.copy(docState = DocAnalyzerUiState.LoadingFile) }
            try {
                val doc = DocumentTextExtractor.loadFromUri(context, uri)
                _localState.update { it.copy(loadedDoc = doc) }
                analyzeCurrentDocument()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load document", e)
                _localState.update {
                    it.copy(docState = DocAnalyzerUiState.Error(e.localizedMessage ?: "Erreur de lecture du fichier."))
                }
            }
        }
    }

    fun analyzeCurrentDocument() {
        val current = uiState.value
        val doc = current.loadedDoc ?: return
        viewModelScope.launch {
            _localState.update { it.copy(docState = DocAnalyzerUiState.Analyzing) }
            try {
                val outcome = aiService.analyzeDocument(
                    doc = doc,
                    question = current.docQuestion.trim(),
                    targetLang = current.targetLanguage
                )
                _localState.update { it.copy(docState = DocAnalyzerUiState.Success(doc, outcome)) }
                firestoreRepository.saveDocAnalysis(
                    fileName = doc.fileName,
                    mimeType = doc.mimeType,
                    targetLangCode = current.targetLanguage.code,
                    summary = outcome.summary,
                    translatedSummary = outcome.translatedSummary
                )
                if (current.autoSpeakEnabled && outcome.translatedSummary.isNotBlank()) {
                    ttsEngine.speak(outcome.translatedSummary, current.targetLanguage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis failed", e)
                _localState.update {
                    it.copy(docState = DocAnalyzerUiState.Error(e.localizedMessage ?: "Échec de l'analyse Gemini."))
                }
            }
        }
    }

    fun deleteDocAnalysis(record: DocumentAnalysisRecord) {
        if (record.id.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.deleteDocAnalysis(record.id)
        }
    }

    // --- Google Maps Grounding Explorer ---
    fun onMapsQueryChanged(query: String) {
        _localState.update { it.copy(mapsQuery = query) }
    }

    fun selectCityAnchor(anchor: CityAnchor) {
        _localState.update { it.copy(selectedCityAnchor = anchor) }
    }

    fun searchWithGoogleMaps() {
        val current = uiState.value
        val query = current.mapsQuery.trim()
        if (query.isEmpty()) return

        viewModelScope.launch {
            _localState.update { it.copy(mapsState = MapsExploreUiState.Loading) }
            try {
                val outcome = aiService.exploreWithGoogleMaps(
                    query = query,
                    targetLang = current.targetLanguage,
                    latLng = current.selectedCityAnchor.latLng
                )
                _localState.update { it.copy(mapsState = MapsExploreUiState.Success(outcome)) }
                firestoreRepository.saveTranslation(
                    sourceText = query,
                    translatedText = outcome.translatedAnswer,
                    sourceLangCode = current.sourceLanguage.code,
                    targetLangCode = current.targetLanguage.code,
                    mode = "MAPS"
                )
                if (current.autoSpeakEnabled && outcome.translatedAnswer.isNotBlank()) {
                    ttsEngine.speak(outcome.translatedAnswer, current.targetLanguage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Maps grounding failed", e)
                _localState.update {
                    it.copy(mapsState = MapsExploreUiState.Error(e.localizedMessage ?: "Erreur Google Maps Gemini."))
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechEngine.destroy()
        ttsEngine.shutdown()
    }

    companion object {
        private const val SPEAKER_A_ID = "speaker_a"
        private const val SPEAKER_B_ID = "speaker_b"
    }
}
