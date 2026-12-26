package com.example.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object FileParser {
    const val MAX_FILES = 6
    const val MAX_FILE_BYTES = 10L * 1024L * 1024L // 10 MB per file for safe inline processing
    private const val MAX_EXTRACTED_CHARS = 18_000
    private const val MAX_PREVIEW_ROWS = 25

    suspend fun parseUri(context: Context, uri: Uri): Result<AttachedFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                var name = "attachment"
                var size = 0L

                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                                name = cursor.getString(nameIdx)
                            }
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                size = cursor.getLong(sizeIdx)
                            }
                        }
                    }

                if (size > MAX_FILE_BYTES) {
                    throw IllegalArgumentException(
                        "$name exceeds the 10 MB local processing limit."
                    )
                }

                val rawMime = resolver.getType(uri).orEmpty().lowercase()
                val ext = name.substringAfterLast('.', "").lowercase()
                val category = detectCategory(rawMime, ext)
                val mimeType = resolveMime(rawMime, ext, category)

                when (category) {
                    FileCategory.IMAGE -> parseImage(context, uri, name, mimeType, size)
                    FileCategory.PDF -> parsePdf(context, uri, name, mimeType, size)
                    FileCategory.SPREADSHEET -> {
                        val bytes = readCappedBytes(context, uri)
                        val actualSize = if (size > 0L) size else bytes.size.toLong()
                        if (ext == "xlsx") {
                            parseXlsx(uri, name, mimeType, actualSize, bytes)
                        } else if (ext == "csv" || ext == "tsv" || rawMime.contains("csv")) {
                            parseCsv(uri, name, mimeType, actualSize, bytes, if (ext == "tsv") '\t' else ',')
                        } else {
                            // Legacy .xls binary note
                            AttachedFile(
                                uri = uri,
                                displayName = name,
                                mimeType = mimeType,
                                sizeBytes = actualSize,
                                category = category,
                                extractedText = "Legacy .xls workbook detected ($name). For full row-by-row local extraction, save as .xlsx or .csv and re-attach."
                            )
                        }
                    }
                    FileCategory.DOCUMENT -> {
                        val bytes = readCappedBytes(context, uri)
                        val actualSize = if (size > 0L) size else bytes.size.toLong()
                        if (ext == "docx") {
                            parseDocx(uri, name, mimeType, actualSize, bytes)
                        } else {
                            val text = bytes.toString(Charsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                            AttachedFile(
                                uri = uri,
                                displayName = name,
                                mimeType = mimeType,
                                sizeBytes = actualSize,
                                category = category,
                                extractedText = text
                            )
                        }
                    }
                    FileCategory.DATA -> {
                        val bytes = readCappedBytes(context, uri)
                        val actualSize = if (size > 0L) size else bytes.size.toLong()
                        val text = bytes.toString(Charsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                        AttachedFile(
                            uri = uri,
                            displayName = name,
                            mimeType = mimeType,
                            sizeBytes = actualSize,
                            category = category,
                            extractedText = text
                        )
                    }
                }
            }
        }

    private fun readCappedBytes(context: Context, uri: Uri): ByteArray {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")
        stream.use { input ->
            val data = input.readBytes()
            if (data.size > MAX_FILE_BYTES) {
                throw IllegalArgumentException("File exceeds the 10 MB local processing limit.")
            }
            return data
        }
    }

    private fun detectCategory(mime: String, ext: String): FileCategory = when {
        mime.startsWith("image/") || ext in listOf("png", "jpg", "jpeg", "webp") -> FileCategory.IMAGE
        mime == "application/pdf" || ext == "pdf" -> FileCategory.PDF
        ext in listOf("xlsx", "xls", "csv", "tsv") ||
            mime.contains("spreadsheet") ||
            mime.contains("csv") ||
            mime.contains("excel") -> FileCategory.SPREADSHEET
        ext in listOf("docx", "doc") || mime.contains("wordprocessing") -> FileCategory.DOCUMENT
        else -> FileCategory.DATA
    }

    private fun resolveMime(rawMime: String, ext: String, category: FileCategory): String {
        if (rawMime.isNotBlank() && rawMime != "application/octet-stream") return rawMime
        return when (ext) {
            "pdf" -> "application/pdf"
            "csv" -> "text/csv"
            "tsv" -> "text/tab-separated-values"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "json" -> "application/json"
            "md" -> "text/markdown"
            "txt" -> "text/plain"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "jpg", "jpeg" -> "image/jpeg"
            else -> if (category == FileCategory.IMAGE) "image/jpeg" else "text/plain"
        }
    }

    private fun parseImage(
        context: Context,
        uri: Uri,
        name: String,
        mimeType: String,
        size: Long
    ): AttachedFile {
        val aiBitmap = decodeScaledBitmap(context, uri, maxDimension = 1600)
            ?: throw IllegalStateException("Could not decode image $name.")
        val thumbBitmap = decodeScaledBitmap(context, uri, maxDimension = 320)
        return AttachedFile(
            uri = uri,
            displayName = name,
            mimeType = mimeType,
            sizeBytes = size,
            category = FileCategory.IMAGE,
            previewBitmap = thumbBitmap ?: aiBitmap,
            imageBitmapForAi = aiBitmap,
            extractedText = "Image ready for OCR & visual analysis (${aiBitmap.width}×${aiBitmap.height}px)."
        )
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) return null

        var sampleSize = 1
        while (width / sampleSize > maxDimension * 2 || height / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= maxDimension) return decoded
        val scale = maxDimension.toFloat() / maxSide.toFloat()
        return decoded.scale(
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun parsePdf(
        context: Context,
        uri: Uri,
        name: String,
        mimeType: String,
        size: Long
    ): AttachedFile {
        val bytes = readCappedBytes(context, uri)
        val actualSize = if (size > 0L) size else bytes.size.toLong()
        var pageCount = 0
        var preview: Bitmap? = null

        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    if (pageCount > 0) {
                        val page = renderer.openPage(0)
                        val targetW = 720
                        val targetH = ((page.height.toFloat() / page.width.toFloat()) * targetW)
                            .toInt()
                            .coerceIn(200, 1100)
                        val bmp = createBitmap(targetW, targetH)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        preview = bmp
                    }
                }
            }
        } catch (_: Exception) {
            // Keep bytes attached even if thumbnail preview cannot render
        }

        return AttachedFile(
            uri = uri,
            displayName = name,
            mimeType = "application/pdf",
            sizeBytes = actualSize,
            category = FileCategory.PDF,
            pageCount = pageCount,
            previewBitmap = preview,
            pdfBytes = bytes,
            extractedText = "PDF document ready ($pageCount page${if (pageCount == 1) "" else "s"}). Full PDF is securely attached for Gemini analysis."
        )
    }

    private fun parseCsv(
        uri: Uri,
        name: String,
        mimeType: String,
        size: Long,
        bytes: ByteArray,
        delimiter: Char
    ): AttachedFile {
        val raw = bytes.toString(Charsets.UTF_8)
        val lines = raw.lineSequence()
            .filter { it.isNotBlank() }
            .take(MAX_PREVIEW_ROWS + 1)
            .toList()
        val parsed = lines.map { splitDelimitedLine(it, delimiter) }
        val headers = parsed.firstOrNull().orEmpty()
        val rows = if (parsed.size > 1) parsed.drop(1) else emptyList()

        return AttachedFile(
            uri = uri,
            displayName = name,
            mimeType = mimeType,
            sizeBytes = size,
            category = FileCategory.SPREADSHEET,
            tableHeaders = headers,
            tableRows = rows,
            extractedText = raw.take(MAX_EXTRACTED_CHARS)
        )
    }

    private fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun parseXlsx(
        uri: Uri,
        name: String,
        mimeType: String,
        size: Long,
        bytes: ByteArray
    ): AttachedFile {
        var sharedStringsXml: ByteArray? = null
        var firstSheetXml: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.lowercase()
                when {
                    entryName == "xl/sharedstrings.xml" -> sharedStringsXml = zis.readBytes()
                    firstSheetXml == null && entryName.startsWith("xl/worksheets/sheet") && entryName.endsWith(".xml") -> {
                        firstSheetXml = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = sharedStringsXml?.let { parseSharedStrings(ByteArrayInputStream(it)) }.orEmpty()
        val sheetRows = firstSheetXml?.let { parseWorksheetRows(ByteArrayInputStream(it), sharedStrings) }.orEmpty()
        val headers = sheetRows.firstOrNull().orEmpty()
        val dataRows = if (sheetRows.size > 1) sheetRows.drop(1) else emptyList()

        val textDump = buildString {
            sheetRows.take(60).forEach { row ->
                appendLine(row.joinToString(" | "))
            }
        }.take(MAX_EXTRACTED_CHARS)

        return AttachedFile(
            uri = uri,
            displayName = name,
            mimeType = mimeType,
            sizeBytes = size,
            category = FileCategory.SPREADSHEET,
            tableHeaders = headers,
            tableRows = dataRows.take(MAX_PREVIEW_ROWS),
            extractedText = textDump.ifBlank { "Excel workbook parsed, no cell values found on Sheet 1." }
        )
    }

    private fun parseSharedStrings(input: InputStream): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var inSi = false
        var inT = false
        val current = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> {
                        inSi = true
                        current.clear()
                    }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inSi && inT) {
                    current.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetRows(
        input: InputStream,
        sharedStrings: List<String>
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var inValue = false
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && rows.size < 65) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> cellType = parser.getAttributeValue(null, "t").orEmpty()
                    "v", "t" -> {
                        inValue = true
                        valueBuilder.clear()
                    }
                }
                XmlPullParser.TEXT -> if (inValue) {
                    valueBuilder.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> {
                        inValue = false
                        val raw = valueBuilder.toString()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else {
                            raw
                        }
                        currentRow.add(resolved.trim())
                    }
                    "row" -> if (currentRow.any { it.isNotBlank() }) {
                        rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseDocx(
        uri: Uri,
        name: String,
        mimeType: String,
        size: Long,
        bytes: ByteArray
    ): AttachedFile {
        var docXml: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                    docXml = zis.readBytes()
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val text = docXml?.let { extractWordText(ByteArrayInputStream(it)) }.orEmpty()
            .take(MAX_EXTRACTED_CHARS)

        return AttachedFile(
            uri = uri,
            displayName = name,
            mimeType = mimeType,
            sizeBytes = size,
            category = FileCategory.DOCUMENT,
            extractedText = text.ifBlank { "Word document parsed, no readable text found." }
        )
    }

    private fun extractWordText(input: InputStream): String {
        val sb = StringBuilder()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && sb.length < MAX_EXTRACTED_CHARS) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "t", "w:t" -> inText = true
                }
                XmlPullParser.TEXT -> if (inText) sb.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t", "w:t" -> inText = false
                    "p", "w:p" -> sb.append('\n')
                    "tab", "w:tab" -> sb.append('\t')
                }
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }
}
