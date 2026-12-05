package com.example.simulation

import com.example.data.model.AcademicItemType
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

enum class ExportPeriodClassification {
    HISTORICAL,
    LATEST_IN_EXPORT,
    UNCERTAIN
}

enum class TimestampParseStatus {
    VALID,
    INVALID_DATE,
    INVALID_TIME,
    INVALID_DATE_AND_TIME
}

enum class ExportLabelState {
    UNREVIEWED,
    NOISE,
    ACADEMIC
}

enum class ExportDateExpectation {
    UNREVIEWED,
    EXPECT_NONE,
    EXPECT_VALUE
}

data class ParsedWhatsAppExportMessage(
    val index: Int,
    val timestampMs: Long?,
    val timestampStatus: TimestampParseStatus = TimestampParseStatus.VALID,
    val requiresReview: Boolean = timestampStatus != TimestampParseStatus.VALID,
    val rawDateTimeText: String,
    val rawSender: String,
    val messageText: String,
    val activeGroupName: String? = null,
    val periodIndex: Int = 0,
    val periodClassification: ExportPeriodClassification = ExportPeriodClassification.UNCERTAIN
) {
    val isHistoricalPeriod: Boolean
        get() = periodClassification == ExportPeriodClassification.HISTORICAL
}

data class AnonymizedExportMessage(
    val index: Int,
    val timestampMs: Long?,
    val timestampStatus: TimestampParseStatus = TimestampParseStatus.VALID,
    val requiresReview: Boolean = timestampStatus != TimestampParseStatus.VALID,
    val rawDateTimeText: String,
    val anonymizedSender: String,
    val anonymizedText: String,
    val activeGroupName: String? = null,
    val periodIndex: Int = 0,
    val periodClassification: ExportPeriodClassification = ExportPeriodClassification.UNCERTAIN
) {
    val isHistoricalPeriod: Boolean
        get() = periodClassification == ExportPeriodClassification.HISTORICAL
}

data class LabeledExportMessage(
    val message: AnonymizedExportMessage,
    val labelState: ExportLabelState = ExportLabelState.UNREVIEWED,
    val expectedType: AcademicItemType? = null,
    val dueDateExpectation: ExportDateExpectation = ExportDateExpectation.UNREVIEWED,
    val expectedDueDateLocal: String? = null,
    val dueTimeExpectation: ExportDateExpectation = ExportDateExpectation.UNREVIEWED,
    val expectedDueTimeLocal: String? = null,
    val expectedNeedsReview: Boolean? = null
)

/**
 * Parses WhatsApp "Export Chat (Without Media)" .txt files while preserving chronological order,
 * timestamps, sender boundaries, multi-line messages, and multi-semester group rename boundaries.
 * Never fabricates timestamps when date/time parsing fails.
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

    data class TimestampParseResult(
        val epochMs: Long?,
        val status: TimestampParseStatus
    )

    fun parse(
        rawText: String,
        timezoneId: String = SimulationDatasets.DEFAULT_TIMEZONE_ID,
        preferDayFirst: Boolean = true
    ): List<ParsedWhatsAppExportMessage> {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.systemDefault() }
        val result = mutableListOf<ParsedWhatsAppExportMessage>()

        var currentTsResult = TimestampParseResult(null, TimestampParseStatus.INVALID_DATE_AND_TIME)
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
                        timestampMs = currentTsResult.epochMs,
                        timestampStatus = currentTsResult.status,
                        requiresReview = currentTsResult.status != TimestampParseStatus.VALID,
                        rawDateTimeText = currentRawDt,
                        rawSender = sender,
                        messageText = body,
                        activeGroupName = currentGroupName,
                        periodIndex = currentPeriodIndex,
                        periodClassification = ExportPeriodClassification.UNCERTAIN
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
                        val oldName = m.groupValues[1].trim()
                        val newName = m.groupValues[2].trim()
                        if (currentGroupName == null && oldName.isNotEmpty()) {
                            // Retroactively label earlier period-0 messages if group creation line wasn't in export
                            for (i in result.indices) {
                                if (result[i].periodIndex == 0 && result[i].activeGroupName == null) {
                                    result[i] = result[i].copy(activeGroupName = oldName)
                                }
                            }
                        }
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
                currentTsResult = parseDateTimeStrict(datePart, timePart, zone, preferDayFirst)
                currentSender = sender
                currentBody.append(msgStart)
            } else if (currentSender != null) {
                if (currentBody.isNotEmpty()) currentBody.append('\n')
                currentBody.append(line)
            }
        }
        flushCurrent()

        if (!hasObservedRename) {
            // Without an observed rename boundary, do not automatically declare the export CURRENT.
            return result.map { it.copy(periodClassification = ExportPeriodClassification.UNCERTAIN) }
        }
        val latestPeriod = currentPeriodIndex
        return result.map { msg ->
            val classification = if (msg.periodIndex < latestPeriod) {
                ExportPeriodClassification.HISTORICAL
            } else {
                ExportPeriodClassification.LATEST_IN_EXPORT
            }
            msg.copy(periodClassification = classification)
        }
    }

    private fun isSystemText(text: String): Boolean {
        return systemNoticePatterns.any { it.containsMatchIn(text) }
    }

    internal fun parseDateTimeStrict(
        datePart: String,
        timePart: String,
        zone: ZoneId,
        preferDayFirst: Boolean
    ): TimestampParseResult {
        val dateTokens = datePart.split("/")
        val date: LocalDate? = if (dateTokens.size == 3) {
            val a = dateTokens[0].toIntOrNull()
            val b = dateTokens[1].toIntOrNull()
            val rawY = dateTokens[2].toIntOrNull()
            if (a == null || b == null || rawY == null) {
                null
            } else {
                val year = if (rawY < 100) 2000 + rawY else rawY
                val (day, month) = when {
                    a > 12 -> a to b
                    b > 12 -> b to a
                    preferDayFirst -> a to b
                    else -> b to a
                }
                runCatching { LocalDate.of(year, month, day) }.getOrNull()
            }
        } else {
            null
        }

        val cleanedTime = timePart.replace('\u202F', ' ').replace('\u00A0', ' ').trim()
        val time: LocalTime? = parseLocalTimeStrict(cleanedTime)

        return when {
            date != null && time != null -> TimestampParseResult(
                epochMs = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli(),
                status = TimestampParseStatus.VALID
            )
            date == null && time == null -> TimestampParseResult(
                epochMs = null,
                status = TimestampParseStatus.INVALID_DATE_AND_TIME
            )
            date == null -> TimestampParseResult(
                epochMs = null,
                status = TimestampParseStatus.INVALID_DATE
            )
            else -> TimestampParseResult(
                epochMs = null,
                status = TimestampParseStatus.INVALID_TIME
            )
        }
    }

    private fun parseLocalTimeStrict(cleaned: String): LocalTime? {
        val lower = cleaned.lowercase(Locale.ROOT)
        val isPm = lower.endsWith("pm")
        val isAm = lower.endsWith("am")
        val numeric = lower.removeSuffix("am").removeSuffix("pm").trim()
        val parts = numeric.split(":")
        if (parts.size !in 2..3) return null
        val rawH = parts[0].toIntOrNull() ?: return null
        val min = parts[1].toIntOrNull() ?: return null
        val sec = if (parts.size == 3) (parts[2].toIntOrNull() ?: return null) else 0
        if (min !in 0..59 || sec !in 0..59) return null
        val hour24 = when {
            isAm || isPm -> {
                if (rawH !in 1..12) return null
                when {
                    isAm && rawH == 12 -> 0
                    isAm -> rawH
                    isPm && rawH == 12 -> 12
                    else -> rawH + 12
                }
            }
            else -> {
                if (rawH !in 0..23) return null
                rawH
            }
        }
        return runCatching { LocalTime.of(hour24, min, sec) }.getOrNull()
    }
}

/**
 * Deterministically anonymizes sender names and redacts phone numbers (including local and
 * international Pakistani mobile formats), emails, and WhatsApp JIDs before storing or replaying
 * imported chat transcripts in the isolated simulation sandbox.
 */
object WhatsAppTranscriptAnonymizer {

    private val jidRegex = Regex("""\b[A-Za-z0-9._+\-]+@(?:s\.whatsapp\.net|g\.us|broadcast|lid|c\.us)\b""", RegexOption.IGNORE_CASE)
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")

    // Pakistani international & local mobile formats: +92 300 1234567, +92-300-1234567, 00923001234567, 0300-1234567, 0300 1234567, 03001234567
    private val pakIntlPhoneRegex = Regex("""(?:\+92|0092|(?<![A-Za-z0-9_\-/])92)[-\s]?3\d{2}[-\s]?\d{7}\b""")
    private val pakLocalMobileRegex = Regex("""(?<![A-Za-z0-9_\-/])03\d{2}[-\s]?\d{7}\b""")

    // Generic international & formatted phone numbers (avoiding dates like 20/10/2026 and short roll numbers)
    private val plusPhoneRegex = Regex("""\+\d[\d\s\-()]{6,16}\d""")
    private val formattedPhoneRegex = Regex("""\b\d{3,4}[-\s]\d{3,4}[-\s]\d{3,4}\b""")
    private val longDigitPhoneRegex = Regex("""(?<![A-Za-z0-9_=:/\-])\d{10,15}\b""")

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
                timestampStatus = msg.timestampStatus,
                requiresReview = msg.requiresReview,
                rawDateTimeText = msg.rawDateTimeText,
                anonymizedSender = alias,
                anonymizedText = redactSensitiveTokens(msg.messageText),
                activeGroupName = msg.activeGroupName,
                periodIndex = msg.periodIndex,
                periodClassification = msg.periodClassification
            )
        }
    }

    fun redactSensitiveTokens(text: String): String {
        var out = text
        out = jidRegex.replace(out, "[REDACTED_JID]")
        out = emailRegex.replace(out, "[REDACTED_EMAIL]")
        out = pakIntlPhoneRegex.replace(out, "[REDACTED_PHONE]")
        out = pakLocalMobileRegex.replace(out, "[REDACTED_PHONE]")
        out = plusPhoneRegex.replace(out, "[REDACTED_PHONE]")
        out = formattedPhoneRegex.replace(out, "[REDACTED_PHONE]")
        out = longDigitPhoneRegex.replace(out, "[REDACTED_PHONE]")
        return out
    }

    fun periodGroupIdentity(datasetName: String, message: AnonymizedExportMessage): String {
        val cleanName = datasetName.trim().ifEmpty { "Imported WhatsApp Chat" }
        val activeLabel = message.activeGroupName?.trim()?.takeIf { it.isNotEmpty() }
            ?: cleanName
        return "Sim Import: $activeLabel [P${message.periodIndex + 1} · ${message.periodClassification.name}]"
    }

    fun sourceKeyForMessage(groupName: String, sender: String, timestampMs: Long): String {
        return "${groupName.trim().lowercase(Locale.ROOT)}|${sender.trim().lowercase(Locale.ROOT)}|$timestampMs"
    }

    fun buildScenarioFromLabeledTranscript(
        datasetName: String,
        labeledMessages: List<LabeledExportMessage>,
        timezoneId: String = SimulationDatasets.DEFAULT_TIMEZONE_ID,
        excludeHistoricalPeriods: Boolean = false
    ): SimulationScenario {
        val effectiveMessages = if (excludeHistoricalPeriods) {
            labeledMessages.filterNot { it.message.periodClassification == ExportPeriodClassification.HISTORICAL }
        } else {
            labeledMessages
        }
        val cleanName = datasetName.trim().ifEmpty { "Imported WhatsApp Chat" }
        val firstValidTs = effectiveMessages.firstNotNullOfOrNull { it.message.timestampMs }
        val anchor = firstValidTs ?: SimulationDatasets.DEFAULT_ANCHOR_MS

        val idHash = MessageDigest.getInstance("SHA-256")
            .digest("$cleanName|${effectiveMessages.size}|$excludeHistoricalPeriods".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(8)

        val selectedGroups = linkedSetOf<String>()
        val unreviewedSourceKeys = linkedSetOf<String>()
        val invalidTimestampSourceKeys = linkedSetOf<String>()

        val steps = effectiveMessages.mapIndexed { idx, entry ->
            val groupName = periodGroupIdentity(cleanName, entry.message)
            selectedGroups.add(groupName)
            // Never fabricate or pass a synthetic timestamp into production extraction.
            // Invalid/missing source timestamps stay 0L so relative deadlines are never
            // resolved against a fabricated clock; chronological order is preserved by step order.
            val sourceTs = entry.message.timestampMs ?: 0L
            val sourceKey = sourceKeyForMessage(groupName, entry.message.anonymizedSender, sourceTs)

            if (entry.message.timestampMs == null) {
                invalidTimestampSourceKeys.add(sourceKey)
            }
            if (entry.labelState == ExportLabelState.UNREVIEWED) {
                unreviewedSourceKeys.add(sourceKey)
            }

            SimulationStep.PostNotification(
                label = "Msg #${idx + 1} [P${entry.message.periodIndex + 1}] (${entry.message.anonymizedSender})",
                payload = SimulationDatasets.groupMessage(
                    notificationId = 50_000 + idx,
                    groupName = groupName,
                    sender = entry.message.anonymizedSender,
                    text = entry.message.anonymizedText,
                    postTime = sourceTs
                )
            )
        }

        val expectations = effectiveMessages.mapIndexedNotNull { idx, entry ->
            if (entry.labelState != ExportLabelState.ACADEMIC) return@mapIndexedNotNull null
            val expectedType = entry.expectedType ?: return@mapIndexedNotNull null
            val snippet = entry.message.anonymizedText
                .lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.replace(Regex("[*~]+"), "")
                ?.take(32)
                ?: return@mapIndexedNotNull null

            val checkDueDate = entry.dueDateExpectation != ExportDateExpectation.UNREVIEWED
            val expectedDate = if (entry.dueDateExpectation == ExportDateExpectation.EXPECT_VALUE) {
                entry.expectedDueDateLocal?.trim()?.ifEmpty { null }
            } else {
                null
            }
            val checkDueTime = entry.dueTimeExpectation != ExportDateExpectation.UNREVIEWED
            val expectedTime = if (entry.dueTimeExpectation == ExportDateExpectation.EXPECT_VALUE) {
                entry.expectedDueTimeLocal?.trim()?.ifEmpty { null }
            } else {
                null
            }

            ExpectedAcademicItemAssertion(
                id = "imp_${idx + 1}",
                titleContains = snippet,
                expectedType = expectedType,
                expectedActionable = expectedType.isActionableByDefault,
                checkDueDate = checkDueDate,
                expectedDueDateLocal = expectedDate,
                checkDueTime = checkDueTime,
                expectedDueTimeLocal = expectedTime,
                expectedNeedsReview = entry.expectedNeedsReview
            )
        }

        val noiseCount = effectiveMessages.count { it.labelState == ExportLabelState.NOISE }
        val unreviewedCount = effectiveMessages.count { it.labelState == ExportLabelState.UNREVIEWED }

        return SimulationScenario(
            id = "imported_$idHash",
            title = "Imported: $cleanName",
            description = "Anonymized WhatsApp .txt export (${effectiveMessages.size} msgs across ${selectedGroups.size} period(s): ${expectations.size} academic, $noiseCount noise, $unreviewedCount unreviewed).",
            anchorTimestampMs = anchor,
            timezoneId = timezoneId,
            selectedGroups = selectedGroups.toList(),
            steps = steps,
            expectedItems = expectations,
            unreviewedSourceKeys = unreviewedSourceKeys,
            invalidTimestampSourceKeys = invalidTimestampSourceKeys
        )
    }
}
