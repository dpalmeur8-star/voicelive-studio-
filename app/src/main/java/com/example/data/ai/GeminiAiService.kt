package com.example.data.ai

import android.util.Log
import com.example.domain.model.SupportedLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.retrievalConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class TranslationOutcome(
    val translatedText: String,
    val latencyMs: Long
)

sealed interface TranslationStreamState {
    data object Loading : TranslationStreamState
    data class Streaming(val partialText: String) : TranslationStreamState
    data class Completed(val outcome: TranslationOutcome) : TranslationStreamState
    data class Error(val message: String) : TranslationStreamState
}

data class DocumentAnalysisOutcome(
    val summary: String,
    val translatedSummary: String,
    val keyPoints: List<String>,
    val answer: String
)

data class MapsPlaceSource(
    val title: String,
    val uri: String,
    val placeId: String?
)

data class MapsExplorationOutcome(
    val answerText: String,
    val translatedAnswer: String,
    val sources: List<MapsPlaceSource>
)

class GeminiAiService {
    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. Live Streaming Translation ---
    private val translationInstruction = content {
        text(
            "You are a real-time simultaneous interpreter. Output ONLY the natural, accurate translation " +
                "in the requested target language without any preamble, quotes, notes, or markdown."
        )
    }

    private val primaryTranslationModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = translationInstruction
        )
    }

    private val fallbackTranslationModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = translationInstruction
        )
    }

    fun translateStream(
        text: String,
        sourceLang: SupportedLanguage,
        targetLang: SupportedLanguage
    ): Flow<TranslationStreamState> = flow {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            emit(TranslationStreamState.Error("Aucun texte à traduire."))
            return@flow
        }
        if (sourceLang.code == targetLang.code) {
            emit(TranslationStreamState.Completed(TranslationOutcome(cleaned, 10L)))
            return@flow
        }

        emit(TranslationStreamState.Loading)
        val startMs = System.currentTimeMillis()
        val prompt = "Translate from ${sourceLang.frenchName} (${sourceLang.bcp47Tag}) to " +
            "${targetLang.frenchName} (${targetLang.bcp47Tag}):\n$cleaned"

        try {
            val fullText = runWithFallback(primaryTranslationModel, fallbackTranslationModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(TranslationStreamState.Streaming(buffer.toString()))
                    }
                }
                buffer.toString().trim()
            }
            if (fullText.isNotBlank()) {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                emit(TranslationStreamState.Completed(TranslationOutcome(fullText, elapsed)))
            } else {
                emit(TranslationStreamState.Error("Le modèle a retourné une réponse vide."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation timed out after fallback", e)
            emit(TranslationStreamState.Error("Délai dépassé pour la traduction. Réessayez."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Translation failed", e)
            emit(TranslationStreamState.Error(e.localizedMessage ?: "Erreur de traduction Gemini."))
        }
    }

    // --- 2. Multimodal Document & File Analysis (Structured JSON) ---
    private val docAnalysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise summary in French of the document"),
            "translatedSummary" to Schema.string(description = "Summary translated into the requested target language"),
            "keyPoints" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 structured bullet points extracted from the document"
            ),
            "answer" to Schema.string(description = "Direct grounded answer to the user's question, or empty if no question was asked")
        )
    )

    private fun docAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = docAnalysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryDocModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = docAnalysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackDocModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = docAnalysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun analyzeDocument(
        doc: LoadedDocument,
        question: String,
        targetLang: SupportedLanguage
    ): DocumentAnalysisOutcome {
        val questionLine = if (question.isBlank()) {
            "No specific question was asked; provide a helpful executive overview in answer."
        } else {
            "Answer this user question grounded strictly in the document: $question"
        }
        val promptText = """
            Analyze the attached file "${doc.fileName}" (${doc.mimeType}).
            1. Write a clear summary in French (`summary`).
            2. Translate that summary naturally into ${targetLang.frenchName} (${targetLang.bcp47Tag}) (`translatedSummary`).
            3. Extract 3 to 6 concrete key points or structured data items (`keyPoints`).
            4. $questionLine (`answer`).
        """.trimIndent()

        val requestContent = content {
            if (doc.mimeType == "application/pdf" && doc.rawBytes != null) {
                inlineData(doc.rawBytes, "application/pdf")
            } else if (!doc.extractedText.isNullOrBlank()) {
                text("Document content (${doc.fileName}):\n${doc.extractedText}\n\n")
            } else if (doc.rawBytes != null) {
                inlineData(doc.rawBytes, doc.mimeType)
            }
            text(promptText)
        }

        val jsonString = runWithFallback(primaryDocModel, fallbackDocModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Le modèle n'a renvoyé aucune donnée JSON.")
        }

        val json = JSONObject(jsonString)
        val keyPointsArr = json.optJSONArray("keyPoints")
        val keyPoints = if (keyPointsArr != null) {
            (0 until keyPointsArr.length()).mapNotNull { idx ->
                keyPointsArr.optString(idx)?.takeIf { it.isNotBlank() }
            }
        } else {
            emptyList()
        }

        return DocumentAnalysisOutcome(
            summary = json.optString("summary", "").ifBlank { "Résumé indisponible." },
            translatedSummary = json.optString("translatedSummary", "").ifBlank { "—" },
            keyPoints = keyPoints,
            answer = json.optString("answer", "")
        )
    }

    // --- 3. Google Maps Grounded Place Discovery ---
    suspend fun exploreWithGoogleMaps(
        query: String,
        targetLang: SupportedLanguage,
        latLng: LatLng? = null
    ): MapsExplorationOutcome {
        val toolConfig = latLng?.let {
            ToolConfig(
                retrievalConfig = retrievalConfig {
                    this.latLng = it
                    this.languageCode = targetLang.bcp47Tag
                }
            )
        }

        val primaryMapsModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            tools = listOf(Tool.googleMaps()),
            toolConfig = toolConfig
        )

        val fallbackMapsModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            tools = listOf(Tool.googleMaps()),
            toolConfig = toolConfig
        )

        val response = runWithFallback(primaryMapsModel, fallbackMapsModel) { model ->
            model.generateContent(
                "Answer this location query using Google Maps data. " +
                    "Respond clearly in ${targetLang.frenchName} (${targetLang.bcp47Tag}) so it can be read aloud naturally:\n$query"
            )
        }

        val text = response.text?.trim().orEmpty()
            .ifBlank { "Aucun résultat Google Maps trouvé pour cette requête." }

        val sources = response.candidates.firstOrNull()
            ?.groundingMetadata
            ?.groundingChunks
            ?.mapNotNull { chunk ->
                val maps = chunk.maps ?: return@mapNotNull null
                val title = maps.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val uri = maps.uri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                MapsPlaceSource(
                    title = title,
                    uri = uri,
                    placeId = maps.placeId
                )
            }
            ?.distinctBy { it.uri }
            ?: emptyList()

        return MapsExplorationOutcome(
            answerText = text,
            translatedAnswer = text,
            sources = sources
        )
    }
}
