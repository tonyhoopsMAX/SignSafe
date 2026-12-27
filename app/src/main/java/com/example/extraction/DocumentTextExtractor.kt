package com.example.extraction

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import kotlin.math.ceil
import kotlin.math.max
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class ExtractedDocument(
    val filename: String,
    val text: String,
    val pageCount: Int,
    val mimeOrExtension: String
)

sealed class ExtractionException(message: String) : Exception(message) {
    class EmptyInput : ExtractionException(
        "The document or pasted text is empty. Provide a readable freelance contract."
    )
    class FileTooLarge : ExtractionException(
        "File exceeds the 25 MB limit. Reduce the file size or paste the contract text directly."
    )
    class TooManyPages(pages: Int) : ExtractionException(
        "Document has $pages pages, which exceeds the 20-page limit for SignSafe analysis."
    )
    class UnsupportedFormat(name: String) : ExtractionException(
        "Unsupported file type ($name). Upload a PDF, DOCX, or TXT file, or paste contract text."
    )
    class ScannedImageOnly : ExtractionException(
        "This PDF appears to be a scanned image with no selectable text. SignSafe does not fabricate readings from unreadable scans—please upload a text-based PDF, DOCX, TXT, or paste the contract text."
    )
    class UnreadableDocument(detail: String) : ExtractionException(
        "Could not read document text ($detail). Ensure the file is valid and not password-protected."
    )
}

object DocumentTextExtractor {
    const val MAX_FILE_BYTES: Long = 25L * 1024L * 1024L
    const val MAX_PAGES: Int = 20
    const val MIN_READABLE_CHARS: Int = 40
    const val MAX_EXTRACTED_CHARS: Int = 180_000
    private const val WORDS_PER_PAGE_ESTIMATE = 480.0
    private const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBox(context: Context) {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfBoxInitialized = true
                }
            }
        }
    }

    fun extractFromPastedText(rawText: String, filename: String = "Pasted Contract.txt"): ExtractedDocument {
        val cleaned = normalizeExtractedText(rawText)
        val alphaNumCount = cleaned.count { it.isLetterOrDigit() }
        if (cleaned.isBlank() || alphaNumCount < MIN_READABLE_CHARS) {
            throw ExtractionException.EmptyInput()
        }
        val estimatedPages = estimatePageCount(cleaned)
        if (estimatedPages > MAX_PAGES) {
            throw ExtractionException.TooManyPages(estimatedPages)
        }
        return ExtractedDocument(
            filename = filename.take(120).ifBlank { "Pasted Contract.txt" },
            text = cleaned.take(MAX_EXTRACTED_CHARS),
            pageCount = estimatedPages,
            mimeOrExtension = "text/plain"
        )
    }

    fun extractFromUri(context: Context, uri: Uri): ExtractedDocument {
        val resolver = context.contentResolver
        var displayName = "contract"
        var declaredSize = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx).orEmpty().ifBlank { "contract" }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        declaredSize = cursor.getLong(sizeIdx)
                    }
                }
            }

        if (declaredSize > MAX_FILE_BYTES) {
            throw ExtractionException.FileTooLarge()
        }

        val mimeType = resolver.getType(uri).orEmpty().lowercase()
        val ext = displayName.substringAfterLast('.', "").lowercase()

        val resolvedFormat = resolveFormat(mimeType, ext)
            ?: throw ExtractionException.UnsupportedFormat(ext.ifBlank { mimeType.ifBlank { "unknown" } })

        val bytes = resolver.openInputStream(uri)?.use { stream ->
            readBoundedBytes(stream, MAX_FILE_BYTES)
        } ?: throw ExtractionException.UnreadableDocument("Unable to open selected file")

        if (resolvedFormat == DocumentFormat.PDF) {
            ensurePdfBox(context)
        }

        return extractFromBytes(bytes, resolvedFormat, displayName)
    }

    fun extractFromBytes(
        bytes: ByteArray,
        format: DocumentFormat,
        filename: String
    ): ExtractedDocument {
        if (bytes.isEmpty()) {
            throw ExtractionException.EmptyInput()
        }
        if (bytes.size.toLong() > MAX_FILE_BYTES) {
            throw ExtractionException.FileTooLarge()
        }

        return when (format) {
            DocumentFormat.TXT -> extractTxt(bytes, filename)
            DocumentFormat.DOCX -> extractDocx(bytes, filename)
            DocumentFormat.PDF -> extractPdf(bytes, filename)
        }
    }

    private fun extractTxt(bytes: ByteArray, filename: String): ExtractedDocument {
        // Reject files that look like binary streams (excessive NUL bytes)
        val nulCount = bytes.take(2048).count { it == 0.toByte() }
        if (nulCount > 4) {
            throw ExtractionException.UnreadableDocument("File does not appear to be plain text")
        }
        val text = normalizeExtractedText(String(bytes, StandardCharsets.UTF_8))
        if (text.count { it.isLetterOrDigit() } < MIN_READABLE_CHARS) {
            throw ExtractionException.EmptyInput()
        }
        val estimatedPages = estimatePageCount(text)
        if (estimatedPages > MAX_PAGES) {
            throw ExtractionException.TooManyPages(estimatedPages)
        }
        return ExtractedDocument(
            filename = filename.take(120),
            text = text.take(MAX_EXTRACTED_CHARS),
            pageCount = estimatedPages,
            mimeOrExtension = "text/plain"
        )
    }

    private fun extractDocx(bytes: ByteArray, filename: String): ExtractedDocument {
        val textParts = mutableListOf<String>()
        var declaredPages: Int? = null
        var sawDocumentXml = false

        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase()
                    if (!entry.isDirectory) {
                        when {
                            name == "word/document.xml" -> {
                                sawDocumentXml = true
                                val xmlBytes = readBoundedEntry(zis)
                                textParts.add(parseWordXml(xmlBytes))
                            }
                            name.startsWith("word/header") && name.endsWith(".xml") -> {
                                val xmlBytes = readBoundedEntry(zis)
                                textParts.add(parseWordXml(xmlBytes))
                            }
                            name.startsWith("word/footer") && name.endsWith(".xml") -> {
                                val xmlBytes = readBoundedEntry(zis)
                                textParts.add(parseWordXml(xmlBytes))
                            }
                            name == "docprops/app.xml" -> {
                                val xmlBytes = readBoundedEntry(zis)
                                declaredPages = parseDocxPageCount(xmlBytes)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: ExtractionException) {
            throw e
        } catch (e: Exception) {
            throw ExtractionException.UnreadableDocument(e.message ?: "Invalid DOCX archive")
        }

        if (!sawDocumentXml) {
            throw ExtractionException.UnreadableDocument("Missing DOCX document content")
        }

        val combined = normalizeExtractedText(textParts.joinToString("\n\n"))
        if (combined.count { it.isLetterOrDigit() } < MIN_READABLE_CHARS) {
            throw ExtractionException.EmptyInput()
        }

        val pageCount = max(declaredPages ?: 0, estimatePageCount(combined))
        if (pageCount > MAX_PAGES) {
            throw ExtractionException.TooManyPages(pageCount)
        }

        return ExtractedDocument(
            filename = filename.take(120),
            text = combined.take(MAX_EXTRACTED_CHARS),
            pageCount = pageCount,
            mimeOrExtension = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
    }

    private fun extractPdf(bytes: ByteArray, filename: String): ExtractedDocument {
        return try {
            PDDocument.load(ByteArrayInputStream(bytes)).use { document ->
                if (document.isEncrypted) {
                    throw ExtractionException.UnreadableDocument("PDF is encrypted or password-protected")
                }
                val pageCount = document.numberOfPages
                if (pageCount <= 0) {
                    throw ExtractionException.EmptyInput()
                }
                if (pageCount > MAX_PAGES) {
                    throw ExtractionException.TooManyPages(pageCount)
                }

                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val extracted = normalizeExtractedText(stripper.getText(document))
                val alphaNumCount = extracted.count { it.isLetterOrDigit() }

                if (alphaNumCount < MIN_READABLE_CHARS || (pageCount >= 1 && alphaNumCount / pageCount < 12)) {
                    throw ExtractionException.ScannedImageOnly()
                }

                ExtractedDocument(
                    filename = filename.take(120),
                    text = extracted.take(MAX_EXTRACTED_CHARS),
                    pageCount = pageCount,
                    mimeOrExtension = "application/pdf"
                )
            }
        } catch (e: ExtractionException) {
            throw e
        } catch (e: Exception) {
            throw ExtractionException.UnreadableDocument(e.message ?: "Unable to parse PDF")
        }
    }

    private fun parseWordXml(xmlBytes: ByteArray): String {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), StandardCharsets.UTF_8.name())

        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "t" -> sb.append(parser.nextText())
                        "tab" -> sb.append(" ")
                        "br", "cr" -> sb.append("\n")
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.substringAfter(':') == "p") {
                        sb.append("\n")
                    }
                }
            }
            event = parser.next()
        }
        return sb.toString()
    }

    private fun parseDocxPageCount(xmlBytes: ByteArray): Int? {
        return try {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(ByteArrayInputStream(xmlBytes), StandardCharsets.UTF_8.name())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "Pages") {
                    return parser.nextText().trim().toIntOrNull()
                }
                event = parser.next()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw ExtractionException.FileTooLarge()
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun readBoundedEntry(zis: ZipInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val read = zis.read(buffer)
            if (read == -1) break
            total += read
            if (total > MAX_ZIP_ENTRY_BYTES) {
                throw ExtractionException.UnreadableDocument("DOCX archive entry exceeds safe memory limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun normalizeExtractedText(raw: String): String {
        return raw
            .replace("\u00A0", " ")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun estimatePageCount(text: String): Int {
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        val byWords = ceil(words / WORDS_PER_PAGE_ESTIMATE).toInt()
        val lines = text.lines().size
        val byLines = ceil(lines / 50.0).toInt()
        return max(1, max(byWords, byLines))
    }

    fun resolveFormat(mimeType: String, extension: String): DocumentFormat? = when {
        mimeType == "application/pdf" || extension == "pdf" -> DocumentFormat.PDF
        mimeType == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
            extension == "docx" -> DocumentFormat.DOCX
        mimeType == "text/plain" || extension == "txt" -> DocumentFormat.TXT
        else -> null
    }
}

enum class DocumentFormat {
    PDF,
    DOCX,
    TXT
}
