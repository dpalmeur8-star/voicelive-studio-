package com.example.data.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Stay safely below 20MB inline request cap
private const val MAX_EXTRACTED_CHARS = 30_000

data class LoadedDocument(
    val fileName: String,
    val mimeType: String,
    val rawBytes: ByteArray?,
    val extractedText: String?
)

object DocumentTextExtractor {
    suspend fun loadFromUri(context: Context, uri: Uri): LoadedDocument = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val fileName = resolveFileName(context, uri)
        val detectedMime = resolver.getType(uri) ?: inferMimeFromName(fileName)

        val bytes = resolver.openInputStream(uri)?.use { stream ->
            stream.readBytes()
        } ?: throw IllegalStateException("Impossible de lire le fichier sélectionné.")

        if (bytes.size > MAX_INLINE_BYTES) {
            throw IllegalArgumentException("Le fichier dépasse la limite de 18 Mo.")
        }

        val lowerName = fileName.lowercase()
        return@withContext when {
            detectedMime == "application/pdf" || lowerName.endsWith(".pdf") -> {
                LoadedDocument(
                    fileName = fileName,
                    mimeType = "application/pdf",
                    rawBytes = bytes,
                    extractedText = null
                )
            }
            detectedMime.startsWith("text/") || lowerName.endsWith(".txt") || lowerName.endsWith(".csv") -> {
                LoadedDocument(
                    fileName = fileName,
                    mimeType = "text/plain",
                    rawBytes = bytes,
                    extractedText = bytes.toString(Charsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                )
            }
            lowerName.endsWith(".docx") || detectedMime.contains("wordprocessingml") -> {
                val text = extractXmlTextFromZip(bytes) { entryName ->
                    entryName == "word/document.xml" || entryName.startsWith("word/header") || entryName.startsWith("word/footer")
                }
                LoadedDocument(
                    fileName = fileName,
                    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    rawBytes = null,
                    extractedText = text.ifBlank { "Document Word vide ou protégé." }
                )
            }
            lowerName.endsWith(".xlsx") || detectedMime.contains("spreadsheetml") -> {
                val text = extractXmlTextFromZip(bytes) { entryName ->
                    entryName == "xl/sharedStrings.xml" || entryName.startsWith("xl/worksheets/sheet")
                }
                LoadedDocument(
                    fileName = fileName,
                    mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    rawBytes = null,
                    extractedText = text.ifBlank { "Classeur Excel vide ou sans texte lisible." }
                )
            }
            lowerName.endsWith(".pptx") || detectedMime.contains("presentationml") -> {
                val text = extractXmlTextFromZip(bytes) { entryName ->
                    entryName.startsWith("ppt/slides/slide") && entryName.endsWith(".xml")
                }
                LoadedDocument(
                    fileName = fileName,
                    mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    rawBytes = null,
                    extractedText = text.ifBlank { "Présentation PowerPoint vide." }
                )
            }
            else -> {
                throw IllegalArgumentException("Format non pris en charge ($fileName). Utilisez PDF, DOCX, XLSX, PPTX ou TXT.")
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document"
    }

    private fun inferMimeFromName(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            lower.endsWith(".xlsx") -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            lower.endsWith(".pptx") -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            lower.endsWith(".csv") -> "text/csv"
            else -> "text/plain"
        }
    }

    private fun extractXmlTextFromZip(bytes: ByteArray, entryPredicate: (String) -> Boolean): String {
        val builder = StringBuilder()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && builder.length < MAX_EXTRACTED_CHARS) {
                if (!entry.isDirectory && entryPredicate(entry.name)) {
                    val entryBytes = zis.readBytes()
                    parseXmlTextNodes(entryBytes, builder)
                    builder.append('\n')
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return builder.toString().trim().take(MAX_EXTRACTED_CHARS)
    }

    private fun parseXmlTextNodes(xmlBytes: ByteArray, out: StringBuilder) {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && out.length < MAX_EXTRACTED_CHARS) {
            if (eventType == XmlPullParser.TEXT) {
                val t = parser.text?.trim()
                if (!t.isNullOrEmpty()) {
                    if (out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
                    out.append(t)
                }
            }
            eventType = parser.next()
        }
    }
}
