package com.example.data.ai

import com.example.model.ArtifactItem
import com.example.model.ArtifactType
import com.example.model.StructuredAiResponse
import java.util.UUID

/**
 * Parses fast, natural Markdown AI output into structured UI blocks
 * (collapsible reasoning, prose summary, code/formula cards, and zebra-striped tables).
 * Also rescues legacy raw JSON responses so old saved chats never show raw braces.
 */
object MarkdownResponseParser {
    private val REASONING_REGEX = Regex("(?s)<reasoning>(.*?)</reasoning>")
    private val FENCE_REGEX = Regex("(?s)```([a-zA-Z0-9_+#.-]*)\\s*\\n(.*?)```")
    private val UNCLOSED_FENCE_REGEX = Regex("(?s)```([a-zA-Z0-9_+#.-]*)\\s*\\n(.*)$")
    private val TABLE_SEPARATOR_REGEX = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?\\s*$")
    private val CLARIFY_REGEX = Regex("(?im)^(?:\\*\\*)?(?:clarification|follow-up question|quick question)(?:\\*\\*)?\\s*[:：]\\s*(.+)$")

    fun parse(rawInput: String, fallbackTitle: String = "AbhiFlow Response"): StructuredAiResponse {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return StructuredAiResponse(title = fallbackTitle, summary = "")
        }

        // Rescue legacy raw JSON strings from older versions of the app
        if (trimmed.startsWith("{") && (trimmed.contains("\"summary\"") || trimmed.contains("\"artifacts\""))) {
            StructuredJsonCodec.parse(trimmed)?.let { return it }
            extractLooseJsonFields(trimmed)?.let { return it }
        }

        var working = trimmed

        // 1. Extract optional <reasoning>...</reasoning>
        var reasoningText = ""
        val reasoningMatch = REASONING_REGEX.find(working)
        if (reasoningMatch != null) {
            reasoningText = reasoningMatch.groupValues[1].trim()
            working = working.replace(reasoningMatch.value, "").trim()
        } else if (working.contains("<reasoning>")) {
            val idx = working.indexOf("<reasoning>")
            reasoningText = working.substring(idx + "<reasoning>".length).trim()
            working = working.substring(0, idx).trim()
        }

        // 2. Extract optional clarifying question and remove duplicate line from prose
        var followUp = ""
        val clarifyMatch = CLARIFY_REGEX.find(working)
        if (clarifyMatch != null) {
            followUp = clarifyMatch.groupValues[1].trim()
            working = working.replace(clarifyMatch.value, "").trim()
        }

        // 3. Extract fenced code/formula/email/tally blocks into structured Artifacts
        val artifacts = mutableListOf<ArtifactItem>()
        val textWithoutFences = StringBuilder()
        var lastIndex = 0

        for (match in FENCE_REGEX.findAll(working)) {
            textWithoutFences.append(working, lastIndex, match.range.first)
            val langTag = match.groupValues[1].trim()
            val body = match.groupValues[2].trim()
            if (body.isNotEmpty()) {
                val (type, label) = classifyFence(langTag, body)
                artifacts.add(
                    ArtifactItem(
                        id = UUID.randomUUID().toString(),
                        type = type,
                        title = label,
                        language = langTag.ifBlank { type.displayLabel },
                        content = body
                    )
                )
            }
            lastIndex = match.range.last + 1
        }
        val tail = working.substring(lastIndex)
        val unclosedMatch = UNCLOSED_FENCE_REGEX.find(tail)
        if (unclosedMatch != null) {
            textWithoutFences.append(tail, 0, unclosedMatch.range.first)
            val langTag = unclosedMatch.groupValues[1].trim()
            val body = unclosedMatch.groupValues[2].trim()
            if (body.isNotEmpty()) {
                val (type, label) = classifyFence(langTag, body)
                artifacts.add(
                    ArtifactItem(
                        id = UUID.randomUUID().toString(),
                        type = type,
                        title = label,
                        language = langTag.ifBlank { type.displayLabel },
                        content = body
                    )
                )
            }
        } else {
            textWithoutFences.append(tail)
        }

        // 4. Extract Markdown tables from remaining prose
        val lines = textWithoutFences.toString().lines()
        val proseLines = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val next = lines.getOrNull(i + 1)
            if (line.contains("|") && next != null && TABLE_SEPARATOR_REGEX.matches(next)) {
                val headers = splitMarkdownRow(line)
                val rows = mutableListOf<List<String>>()
                var j = i + 2
                while (j < lines.size && lines[j].contains("|") && lines[j].isNotBlank()) {
                    val row = splitMarkdownRow(lines[j])
                    if (row.isNotEmpty()) rows.add(row)
                    j++
                }
                if (headers.size >= 2 && rows.isNotEmpty()) {
                    val tableTitle = guessTableTitle(proseLines, artifacts.size)
                    artifacts.add(
                        ArtifactItem(
                            id = UUID.randomUUID().toString(),
                            type = ArtifactType.TABLE,
                            title = tableTitle,
                            language = "Table",
                            tableHeaders = headers,
                            tableRows = rows
                        )
                    )
                    i = j
                    continue
                }
            }
            proseLines.add(line)
            i++
        }

        // 5. Extract crisp title if the first line is a markdown heading
        var title = fallbackTitle
        val cleanedProseLines = proseLines.toMutableList()
        while (cleanedProseLines.isNotEmpty() && cleanedProseLines.first().isBlank()) {
            cleanedProseLines.removeAt(0)
        }
        if (cleanedProseLines.isNotEmpty()) {
            val first = cleanedProseLines.first().trim()
            if (first.startsWith("#")) {
                title = first.trimStart('#', ' ').replace("**", "").take(64).ifBlank { fallbackTitle }
                cleanedProseLines.removeAt(0)
            }
        }

        val finalSummary = cleanedProseLines
            .joinToString("\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        return StructuredAiResponse(
            title = title,
            summary = finalSummary.ifBlank {
                if (artifacts.isNotEmpty()) "Here is the structured output:" else working.trim()
            },
            reasoning = reasoningText,
            showReasoningByDefault = false,
            followUpQuestion = followUp,
            artifacts = artifacts
        )
    }

    /**
     * Hides completed or still-streaming `<reasoning>` blocks during live preview so
     * raw internal thought tags never flicker inside the chat bubble.
     */
    fun cleanForLiveStream(rawStream: String): String {
        var cleaned = rawStream.trimStart().replace(REASONING_REGEX, "")
        val openIdx = cleaned.indexOf("<reasoning>")
        if (openIdx >= 0) {
            cleaned = cleaned.substring(0, openIdx)
        }
        return cleaned.replace("</reasoning>", "").trimStart()
    }

    private fun classifyFence(langTag: String, body: String): Pair<ArtifactType, String> {
        val lang = langTag.lowercase()
        val trimmed = body.trim()
        return when {
            lang in listOf("excel", "sheets", "gsheets", "formula", "xlsx") ||
                trimmed.startsWith("=XLOOKUP", ignoreCase = true) ||
                trimmed.startsWith("=SUMIFS", ignoreCase = true) ||
                trimmed.startsWith("=INDEX", ignoreCase = true) ||
                trimmed.startsWith("=VLOOKUP", ignoreCase = true) ||
                trimmed.startsWith("=IF(", ignoreCase = true) -> {
                ArtifactType.FORMULA to "Formula"
            }
            lang in listOf("tally", "gst", "voucher", "accounting") -> {
                ArtifactType.TALLY_NOTE to "Tally / GST Note"
            }
            lang in listOf("email", "mail", "draft", "letter") ||
                trimmed.startsWith("Subject:", ignoreCase = true) -> {
                ArtifactType.EMAIL_DRAFT to "Email Draft"
            }
            lang in listOf("checklist", "todo") -> {
                ArtifactType.CHECKLIST to "Checklist"
            }
            else -> {
                val label = if (langTag.isNotBlank()) "${langTag.uppercase()} Block" else "Snippet"
                ArtifactType.CODE to label
            }
        }
    }

    private fun splitMarkdownRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|")) s = s.substring(0, s.length - 1)
        return s.split("|").map { cell -> cell.trim().replace("**", "") }
    }

    private fun guessTableTitle(precedingLines: List<String>, existingCount: Int): String {
        val candidate = precedingLines.asReversed()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.trimStart('#', '-', '*', ' ')
            ?.trimEnd(':')
            ?.replace("**", "")
        return if (!candidate.isNullOrBlank() && candidate.length in 3..46) {
            candidate
        } else {
            "Table ${existingCount + 1}"
        }
    }

    private fun extractLooseJsonFields(brokenJson: String): StructuredAiResponse? {
        val titleRegex = Regex("\"title\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val summaryRegex = Regex("\"summary\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val title = titleRegex.find(brokenJson)?.groupValues?.get(1)?.unescapeJson() ?: "AbhiFlow Response"
        val summary = summaryRegex.find(brokenJson)?.groupValues?.get(1)?.unescapeJson() ?: return null
        if (summary.isBlank()) return null
        return StructuredAiResponse(title = title, summary = summary)
    }

    private fun String.unescapeJson(): String = this
        .replace("\\n", "\n")
        .replace("\\t", "\t")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
}
