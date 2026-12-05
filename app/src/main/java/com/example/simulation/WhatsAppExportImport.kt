package com.example.simulation

import com.example.data.model.AcademicItemType
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

data class ParsedWhatsAppExportMessage(
    val index: Int,
    val timestampMs: Long,
    val rawDateTimeText: String,
    val rawSender: String,
    val messageText: String,
    val activeGroupName: String? = null,
    val periodIndex: Int = 0,
    val isHistoricalPeriod: Boolean = false
)

data class AnonymizedExportMessage(
    val index: Int,
    val timestampMs: Long,
    val rawDateTimeText: String,
    val anonymizedSender: String,
    val anonymizedText: String,
    val activeGroupName: String? = null,
    val periodIndex: Int = 0,
    val isHistoricalPeriod: Boolean = false
)

data class LabeledExportMessage(
    val message: AnonymizedExportMessage,
    val expectedType: AcademicItemType? = null, // null == Noise / Non-academic
    val expectedDueDateLocal: String? = null,
    val expectedDueTimeLocal: String? = null,
    val expectedNeedsReview: Boolean? = null
)

/**
 * Parses WhatsApp "Export Chat (Without Media)" .txt files while preserving chronological order,
 * timestamps, sender boundaries, and multi-line messages. Skips WhatsApp system lines.
 */
object WhatsAppExportParser {

    // Android 12h/24h: "04/12/2026, 14:30 - Sender: Text" or "12/4/26, 2:30 PM - Sender: Text"
    private val androidLineRegex = Regex(
        "^(\\d{1,2}/\\d{1,2}/\\d{2,4}),\\s+(\\d{1,2}:\\d{2}(?::\\d{2})?(?:[\\s\\u202F\\u00A0]*(?:am|pm|AM|PM))?)\\s+-\\s+(.+)$"
    )

    // iOS bracketed: "[04/12/2026, 14:30:12] Sender: Text"
    private val iosLineRegex = Regex(
        "^\\[(\\d{1,2}/\\d{1,2}/\\d{2,4}),\\s+(\\d{1,2}:\\d{2}(?::\\d{2})?(?:[\\s\\u202F\\u00A0]*(?:am|pm|AM|PM))?)\\]\\s+(.+)$"
    )

    private val groupCreatedRegex = Regex("""created group\s+"([^"]+)"""", RegexOption.IGNORE_CASE)
    private val groupRenamedRegex = Regex(
        """changed the (?:group name|subject) from\s+"([^"]+)"\s+to\s+"([^"]+)"""",
        RegexOption.IGNORE_CASE
    )

    private val systemNoticePatterns = listOf(
        Regex("messages and calls are end-to-end encrypted", RegexOption.IGNORE_CASE),
        Regex("created group", RegexOption.IGNORE_CASE),
        Regex("added you", RegexOption.IGNORE_CASE),
        Regex("changed the subject", RegexOption.IGNORE_CASE),
        Regex("changed the group name", RegexOption.IGNORE_CASE),
        Regex("changed this group's icon", RegexOption.IGNORE_CASE),
        Regex("changed this group's settings", RegexOption.IGNORE_CASE),
        Regex("left$", RegexOption.IGNORE_CASE),
        Regex("joined using this group's invite link", RegexOption.IGNORE_CASE),
        Regex("security code .* changed", RegexOption.IGNORE_CASE)
    )

    private val noiseOnlyBodies = setOf(
        "<media omitted>",
        "this message was deleted",
        "you deleted this message",
        "null"
    )

    fun parse(
        rawText: String,
        timezoneId: String = SimulationDatasets.DEFAULT_TIMEZONE_ID,
        preferDayFirst: Boolean = true
    ): List<ParsedWhatsAppExportMessage> {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.systemDefault() }
        val result = mutableListOf<ParsedWhatsAppExportMessage>()

        var currentTs = 0L
        var currentRawDt = ""
        var currentSender: String? = null
        val currentBody = StringBuilder()
        var currentGroupName: String? = null
        var currentPeriodIndex = 0
        var hasObservedRename = false

        fun flushCurrent() {
            val sender = currentSender ?: return
            val body = currentBody.toString().trim()
            if (body.isNotEmpty() && !isSystemText(body) && body.lowercase(Locale.ROOT) !in noiseOnlyBodies) {
                result.add(
                    ParsedWhatsAppExportMessage(
                        index = result.size,
                        timestampMs = currentTs,
                        rawDateTimeText = currentRawDt,
                        rawSender = sender,
                        messageText = body,
                        activeGroupName = currentGroupName,
                        periodIndex = currentPeriodIndex,
                        isHistoricalPeriod = false
                    )
                )
            }
            currentSender = null
            currentBody.clear()
        }

        val normalizedInput = rawText
            .replace("\uFEFF", "")
            .replace("\u200E", "")
            .replace("\u200F", "")
        for (rawLine in normalizedInput.lineSequence()) {
            val line = rawLine.trimEnd('\r')
            val match = androidLineRegex.matchEntire(line) ?: iosLineRegex.matchEntire(line)
            if (match != null) {
                flushCurrent()
                val datePart = match.groupValues[1]
                val timePart = match.groupValues[2]
                val remainder = match.groupValues[3]
                val colonIdx = remainder.indexOf(": ")
                if (colonIdx <= 0) {
                    // Track group creation & rename events to identify multi-semester boundaries
                    groupRenamedRegex.find(remainder)?.let { m ->
                        val newName = m.groupValues[2].trim()
                        if (newName.isNotEmpty() && !newName.equals(currentGroupName, ignoreCase = true)) {
                            currentGroupName = newName
                            currentPeriodIndex += 1
                            hasObservedRename = true
                        }
                    } ?: groupCreatedRegex.find(remainder)?.let { m ->
                        val createdName = m.groupValues[1].trim()
                        if (createdName.isNotEmpty()) {
                            currentGroupName = createdName
                        }
                    }
                    continue
                }
                val sender = remainder.substring(0, colonIdx).trim()
                val msgStart = remainder.substring(colonIdx + 2)
                if (sender.isEmpty() || isSystemText(remainder)) {
                    continue
                }
                currentRawDt = "$datePart, $timePart"
                currentTs = parseDateTimeToEpochMs(datePart, timePart, zone, preferDayFirst)
                currentSender = sender
                currentBody.append(msgStart)
            } else if (currentSender != null) {
                if (currentBody.isNotEmpty()) currentBody.append('\n')
                currentBody.append(line)
            }
        }
        flushCurrent()

        if (!hasObservedRename) {
            return result
        }
        val latestPeriod = currentPeriodIndex
        return result.map { msg ->
            msg.copy(isHistoricalPeriod = msg.periodIndex < latestPeriod)
        }
    }

    private fun isSystemText(text: String): Boolean {
        return systemNoticePatterns.any { it.containsMatchIn(text) }
    }

    private fun parseDateTimeToEpochMs(
        datePart: String,
        timePart: String,
        zone: ZoneId,
        preferDayFirst: Boolean
    ): Long {
        val dateTokens = datePart.split("/")
        val date = if (dateTokens.size == 3) {
            val a = dateTokens[0].toIntOrNull() ?: 1
            val b = dateTokens[1].toIntOrNull() ?: 1
            val rawY = dateTokens[2].toIntOrNull() ?: 2026
            val year = if (rawY < 100) 2000 + rawY else rawY
            val (day, month) = when {
                a > 12 -> a to b
                b > 12 -> b to a
                preferDayFirst -> a to b
                else -> b to a
            }
            runCatching { LocalDate.of(year, month, day) }.getOrElse { LocalDate.now(zone) }
        } else {
            LocalDate.now(zone)
        }

        val cleanedTime = timePart.replace('\u202F', ' ').replace('\u00A0', ' ').trim()
        val time = parseLocalTime(cleanedTime) ?: LocalTime.NOON
        return LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
    }

    private fun parseLocalTime(cleaned: String): LocalTime? {
        val lower = cleaned.lowercase(Locale.ROOT)
        val isPm = lower.endsWith("pm")
        val isAm = lower.endsWith("am")
        val numeric = lower.removeSuffix("am").removeSuffix("pm").trim()
        val parts = numeric.split(":")
        val rawH = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val sec = parts.getOrNull(2)?.toIntOrNull() ?: 0
        val hour24 = when {
            isAm && rawH == 12 -> 0
            isAm -> rawH
            isPm && rawH == 12 -> 12
            isPm -> rawH + 12
            else -> rawH
        }
        return runCatching { LocalTime.of(hour24, min, sec) }.getOrNull()
    }
}

/**
 * Deterministically anonymizes sender names and redacts phone numbers, emails, and WhatsApp JIDs
 * before storing or replaying imported chat transcripts in the isolated simulation sandbox.
 */
object WhatsAppTranscriptAnonymizer {

    private val jidRegex = Regex("""\b[A-Za-z0-9._+\-]+@(?:s\.whatsapp\.net|g\.us|broadcast|lid|c\.us)\b""", RegexOption.IGNORE_CASE)
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
    private val plusPhoneRegex = Regex("""\+\d[\d\s\-()]{6,16}\d""")
    private val formattedPhoneRegex = Regex("""\b\d{3,4}[-\s]\d{3,4}[-\s]\d{3,4}\b""")
    private val longDigitPhoneRegex = Regex("""(?<![A-Za-z0-9_=:])\d{10,15}\b""")

    fun anonymize(messages: List<ParsedWhatsAppExportMessage>): List<AnonymizedExportMessage> {
        val senderMap = linkedMapOf<String, String>()
        return messages.map { msg ->
            val key = msg.rawSender.trim().lowercase(Locale.ROOT)
            val alias = senderMap.getOrPut(key) {
                String.format(Locale.ROOT, "Sender_%02d", senderMap.size + 1)
            }
            AnonymizedExportMessage(
                index = msg.index,
                timestampMs = msg.timestampMs,
                rawDateTimeText = msg.rawDateTimeText,
                anonymizedSender = alias,
                anonymizedText = redactSensitiveTokens(msg.messageText),
                activeGroupName = msg.activeGroupName,
                periodIndex = msg.periodIndex,
                isHistoricalPeriod = msg.isHistoricalPeriod
            )
        }
    }

    fun redactSensitiveTokens(text: String): String {
        var out = text
        out = jidRegex.replace(out, "[REDACTED_JID]")
        out = emailRegex.replace(out, "[REDACTED_EMAIL]")
        out = plusPhoneRegex.replace(out, "[REDACTED_PHONE]")
        out = formattedPhoneRegex.replace(out, "[REDACTED_PHONE]")
        out = longDigitPhoneRegex.replace(out, "[REDACTED_PHONE]")
        return out
    }

    fun buildScenarioFromLabeledTranscript(
        datasetName: String,
        labeledMessages: List<LabeledExportMessage>,
        timezoneId: String = SimulationDatasets.DEFAULT_TIMEZONE_ID,
        excludeHistoricalPeriods: Boolean = false
    ): SimulationScenario {
        val effectiveMessages = if (excludeHistoricalPeriods) {
            labeledMessages.filterNot { it.message.isHistoricalPeriod }
        } else {
            labeledMessages
        }
        val cleanName = datasetName.trim().ifEmpty { "Imported WhatsApp Chat" }
        val groupName = "Sim Import: $cleanName"
        val anchor = effectiveMessages.firstOrNull()?.message?.timestampMs ?: SimulationDatasets.DEFAULT_ANCHOR_MS
        val idHash = MessageDigest.getInstance("SHA-256")
            .digest("$cleanName|${effectiveMessages.size}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(8)

        val steps = effectiveMessages.mapIndexed { idx, entry ->
            SimulationStep.PostNotification(
                label = "Msg #${idx + 1} (${entry.message.anonymizedSender})",
                payload = SimulationDatasets.groupMessage(
                    notificationId = 50_000 + idx,
                    groupName = groupName,
                    sender = entry.message.anonymizedSender,
                    text = entry.message.anonymizedText,
                    postTime = entry.message.timestampMs
                )
            )
        }

        val expectations = effectiveMessages.mapIndexedNotNull { idx, entry ->
            val expectedType = entry.expectedType ?: return@mapIndexedNotNull null
            val snippet = entry.message.anonymizedText
                .lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.take(32)
                ?: return@mapIndexedNotNull null
            ExpectedAcademicItemAssertion(
                id = "imp_${idx + 1}",
                titleContains = snippet,
                expectedType = expectedType,
                expectedActionable = expectedType.isActionableByDefault,
                checkDueDate = entry.expectedDueDateLocal != null || entry.expectedDueTimeLocal != null,
                expectedDueDateLocal = entry.expectedDueDateLocal,
                expectedDueTimeLocal = entry.expectedDueTimeLocal,
                expectedNeedsReview = entry.expectedNeedsReview
            )
        }

        return SimulationScenario(
            id = "imported_$idHash",
            title = "Imported: $cleanName",
            description = "Anonymized WhatsApp .txt export (${labeledMessages.size} messages, ${expectations.size} labeled expectations).",
            anchorTimestampMs = anchor,
            timezoneId = timezoneId,
            selectedGroups = listOf(groupName),
            steps = steps,
            expectedItems = expectations
        )
    }
}
