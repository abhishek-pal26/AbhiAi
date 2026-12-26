package com.example.data.files

import android.graphics.Bitmap
import android.net.Uri
import java.util.Locale
import java.util.UUID

enum class FileCategory(val label: String) {
    SPREADSHEET("Spreadsheet"),
    PDF("PDF"),
    DOCUMENT("Document"),
    IMAGE("Image"),
    DATA("Text / Data")
}

data class AttachedFile(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: FileCategory,
    val extractedText: String = "",
    val tableHeaders: List<String> = emptyList(),
    val tableRows: List<List<String>> = emptyList(),
    val pageCount: Int = 0,
    val previewBitmap: Bitmap? = null,
    val pdfBytes: ByteArray? = null,
    val imageBitmapForAi: Bitmap? = null
) {
    fun formattedSize(): String {
        val kb = sizeBytes / 1024.0
        return when {
            kb < 1 -> "$sizeBytes B"
            kb < 1024 -> String.format(Locale.US, "%.1f KB", kb)
            else -> String.format(Locale.US, "%.1f MB", kb / 1024.0)
        }
    }

    fun structureSummary(): String {
        val sb = StringBuilder()
        sb.append("File: $displayName (${category.label}, ${formattedSize()})")
        if (tableHeaders.isNotEmpty()) {
            sb.append(" | Columns (${tableHeaders.size}): ${tableHeaders.take(12).joinToString(", ")}")
            if (tableRows.isNotEmpty()) {
                sb.append(" | Sample rows: ${tableRows.size}")
            }
        }
        if (pageCount > 0) {
            sb.append(" | Pages: $pageCount")
        }
        return sb.toString()
    }
}
