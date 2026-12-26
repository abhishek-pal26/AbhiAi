package com.example.security

data class PiiFinding(
    val label: String,
    val count: Int
)

object PiiGuard {
    private data class Rule(
        val label: String,
        val regex: Regex,
        val replacement: String
    )

    private val rules = listOf(
        Rule(
            label = "PAN",
            regex = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b"),
            replacement = "[REDACTED_PAN]"
        ),
        Rule(
            label = "Aadhaar",
            regex = Regex("\\b[2-9][0-9]{3}[ -]?[0-9]{4}[ -]?[0-9]{4}\\b"),
            replacement = "[REDACTED_AADHAAR]"
        ),
        Rule(
            label = "IFSC",
            regex = Regex("\\b[A-Z]{4}0[A-Z0-9]{6}\\b"),
            replacement = "[REDACTED_IFSC]"
        ),
        Rule(
            label = "Card Number",
            regex = Regex("\\b(?:\\d[ -]*?){13,16}\\b"),
            replacement = "[REDACTED_CARD]"
        ),
        Rule(
            label = "Bank A/C",
            regex = Regex("(?i)\\b(?:a/c|acct|account)\\s*(?:no\\.?|number|#|:)?\\s*[:#-]?\\s*[0-9]{9,18}\\b"),
            replacement = "[REDACTED_ACCOUNT]"
        ),
        Rule(
            label = "Password/Secret",
            regex = Regex("(?i)\\b(?:password|passwd|pwd|otp|pin|api[_ -]?key|secret)\\s*[:=]\\s*\\S+"),
            replacement = "[REDACTED_SECRET]"
        ),
        Rule(
            label = "API Key",
            regex = Regex("\\b(?:AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z_-]{20,}|ghp_[0-9A-Za-z]{20,})\\b"),
            replacement = "[REDACTED_API_KEY]"
        ),
        Rule(
            label = "Email",
            regex = Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"),
            replacement = "[REDACTED_EMAIL]"
        ),
        Rule(
            label = "Phone",
            regex = Regex("(?:\\+91[-\\s]?)?\\b[6-9][0-9]{9}\\b"),
            replacement = "[REDACTED_PHONE]"
        )
    )

    fun scan(text: String): List<PiiFinding> {
        if (text.isBlank()) return emptyList()
        return rules.mapNotNull { rule ->
            val count = rule.regex.findAll(text).count()
            if (count > 0) PiiFinding(label = rule.label, count = count) else null
        }
    }

    fun redact(text: String): String {
        var sanitized = text
        for (rule in rules) {
            sanitized = rule.regex.replace(sanitized, rule.replacement)
        }
        return sanitized
    }

    fun estimateTokens(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return ((trimmed.length + 3) / 4).coerceAtLeast(1)
    }
}
