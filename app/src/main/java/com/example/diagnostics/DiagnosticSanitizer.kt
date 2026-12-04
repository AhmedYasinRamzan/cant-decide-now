package com.example.diagnostics

import com.example.data.local.DiagnosticLogEntity

object DiagnosticSanitizer {

    private val jidRegex = Regex(
        pattern = """\b[A-Za-z0-9._+\-]+@(?:s\.whatsapp\.net|g\.us|broadcast|lid|c\.us)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val rawNotificationKeyRegex = Regex(
        pattern = """-?\d+\|com\.whatsapp(?:\.[a-z0-9_]+)?\|[^\s,;]+""",
        option = RegexOption.IGNORE_CASE
    )

    private val plusPhoneRegex = Regex("""\+\d[\d\s\-()]{6,16}\d""")
    private val formattedPhoneRegex = Regex("""\b\d{3,4}[-\s]\d{3,4}[-\s]\d{3,4}\b""")
    private val longDigitPhoneRegex = Regex("""(?<![A-Za-z0-9_=:])\d{10,15}\b""")

    private val sensitiveFieldRegex = Regex(
        pattern = """\b(message|messageText|body|sender|senderName|group|groupName|conversation|title|rawExtras|extraText)\s*=\s*(?:"[^"]*"|'[^']*'|[^\s,;]+)""",
        option = RegexOption.IGNORE_CASE
    )

    private val contentOrFileUriRegex = Regex(
        pattern = """\b(?:content|file)://[^\s,;]+""",
        option = RegexOption.IGNORE_CASE
    )

    private const val MAX_MESSAGE_LENGTH = 500
    private const val MAX_TAG_LENGTH = 64

    fun sanitizeText(input: String): String {
        if (input.isBlank()) return ""
        var sanitized = input
        sanitized = jidRegex.replace(sanitized, "[REDACTED_JID]")
        sanitized = rawNotificationKeyRegex.replace(sanitized, "[REDACTED_KEY]")
        sanitized = contentOrFileUriRegex.replace(sanitized, "[REDACTED_URI]")
        sanitized = sensitiveFieldRegex.replace(sanitized) { match ->
            val keyName = match.groupValues[1]
            "$keyName=[REDACTED]"
        }
        sanitized = plusPhoneRegex.replace(sanitized, "[REDACTED_PHONE]")
        sanitized = formattedPhoneRegex.replace(sanitized, "[REDACTED_PHONE]")
        sanitized = longDigitPhoneRegex.replace(sanitized, "[REDACTED_PHONE]")
        return sanitized.trim().take(MAX_MESSAGE_LENGTH)
    }

    fun sanitizeTag(tag: String): String {
        val cleaned = sanitizeText(tag).ifBlank { "App" }
        return cleaned.take(MAX_TAG_LENGTH)
    }

    fun sanitizeThrowable(err: Throwable): String {
        return err.javaClass.simpleName.ifBlank { "Exception" }
    }

    fun sanitizeLogEntry(entry: DiagnosticLogEntity): DiagnosticLogEntity {
        return entry.copy(
            tag = sanitizeTag(entry.tag),
            message = sanitizeText(entry.message)
        )
    }
}
