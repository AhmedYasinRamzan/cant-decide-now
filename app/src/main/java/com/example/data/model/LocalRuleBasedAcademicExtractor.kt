package com.example.data.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.util.Locale

class LocalRuleBasedAcademicExtractor : AcademicExtractionEngine {

    override val engineId: String = ENGINE_ID

    override suspend fun extract(input: AcademicExtractionInput): AcademicExtractionResult {
        if (!isEligibleInput(input)) {
            return AcademicExtractionResult(engineId = engineId, candidates = emptyList())
        }

        val rawText = input.messageText.trim()
        if (rawText.isEmpty()) {
            return AcademicExtractionResult(engineId = engineId, candidates = emptyList())
        }

        val attachmentMeta = parseAttachmentMarkers(rawText)
        val cleanText = attachmentMeta.textWithoutAttachmentTags.trim()

        if (cleanText.isEmpty()) {
            // Pure sticker, voice note, photo, or media without any caption text -> never invent a task
            return AcademicExtractionResult(engineId = engineId, candidates = emptyList())
        }

        val cleanLower = cleanText.lowercase(Locale.ROOT)
        if (deletedMessagePatterns.any { it.containsMatchIn(cleanLower) }) {
            return AcademicExtractionResult(engineId = engineId, candidates = emptyList())
        }
        if (isShortNoise(cleanLower)) {
            return AcademicExtractionResult(engineId = engineId, candidates = emptyList())
        }

        // Poll handling: polls are proposals/votes, never finalized actionable tasks
        if (isPollMessage(cleanText, cleanLower)) {
            val pollCandidate = extractPollCandidate(cleanText, cleanLower, input)
            return AcademicExtractionResult(
                engineId = engineId,
                candidates = listOfNotNull(pollCandidate)
            )
        }

        val clauses = splitIntoClauses(cleanText)
        val multiClause = clauses.size > 1
        val zoneId = runCatching { ZoneId.of(input.timezoneId) }.getOrElse { ZoneId.systemDefault() }
        // Never fall back to System.currentTimeMillis() when messageTimestamp is invalid/missing (<= 0L)
        val anchorDateTime = input.messageTimestamp.takeIf { it > 0L }
            ?.let { Instant.ofEpochMilli(it).atZone(zoneId) }
        val anchorDate = anchorDateTime?.toLocalDate()
        val anchorTime = anchorDateTime?.toLocalTime()

        if (isRollNumberRoster(cleanText, cleanLower)) {
            return AcademicExtractionResult(engineId = engineId, candidates = emptyList())
        }

        val candidates = clauses.mapNotNull { clause ->
            extractClauseCandidate(
                clause = clause,
                fullMessage = cleanText,
                input = input,
                anchorDate = anchorDate,
                anchorTime = anchorTime,
                isMultiClause = multiClause,
                hasMediaAttachment = attachmentMeta.hasImageOrDocAttachment
            )
        }

        return AcademicExtractionResult(engineId = engineId, candidates = candidates)
    }

    private fun isEligibleInput(input: AcademicExtractionInput): Boolean {
        if (input.captureStatus in ineligibleStatuses) return false
        val cat = input.category?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cat.isNotEmpty() && cat in ineligibleCategories) return false
        return true
    }

    private fun parseAttachmentMarkers(text: String): AttachmentInfo {
        var hasNonNoiseAttachment = false
        val mimes = attachmentTagRegex.findAll(text).map { it.groupValues[1].trim().lowercase(Locale.ROOT) }.toList()
        for (mime in mimes) {
            if (!mime.startsWith("image/webp") && !mime.startsWith("audio/")) {
                hasNonNoiseAttachment = true
            }
        }
        var cleaned = text
            .replace("\u2068", "")
            .replace("\u2069", "")
            .replace("\u200E", "")
            .replace("\u200F", "")
            .replace(editedSuffixRegex, "")
            .replace(mediaOmittedRegex, "")
        if (mediaFileAttachedRegex.containsMatchIn(cleaned)) {
            hasNonNoiseAttachment = true
            cleaned = mediaFileAttachedRegex.replace(cleaned, "")
        }
        cleaned = genericFileAttachedSuffixRegex.replace(cleaned, "")
        val stripped = attachmentTagRegex.replace(cleaned, " ")
            .lines()
            .joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
            .trim()
        return AttachmentInfo(
            textWithoutAttachmentTags = stripped,
            hasImageOrDocAttachment = hasNonNoiseAttachment
        )
    }

    private fun isRollNumberRoster(cleanText: String, cleanLower: String): Boolean {
        val hasSubmissionOrDeadlineDirective = Regex(
            "\\b(?:due\\s+date|last\\s+date|deadline|submit\\s+(?:before|by|on|till|until|to)|submission\\s*:|will\\s+be\\s+held)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(cleanLower)
        if (hasSubmissionOrDeadlineDirective) return false

        val lines = cleanText.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return false

        val bodyAfterHeader = lines.drop(1).joinToString(" ")
        val tokens = bodyAfterHeader.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }
        if (tokens.size < 4) return false

        val rollTokens = tokens.count { token ->
            val digits = token.removePrefix("+")
            digits.length in 2..4 && digits.all { it.isDigit() } && (digits.toIntOrNull() ?: 0) !in 2020..2035
        }
        val ratio = rollTokens.toDouble() / tokens.size.toDouble()
        return rollTokens >= 4 && ratio >= 0.5
    }

    private fun isShortNoise(lower: String): Boolean {
        val normalized = lower.replace(Regex("[^a-z0-9\\s]"), "").trim()
        if (normalized.isEmpty()) return true
        if (normalized in shortNoiseTokens) return true
        if (normalized.length <= 15 && !hasAnyAcademicKeyword(lower) && !documentFileRegex.containsMatchIn(lower) && !academicUrlRegex.containsMatchIn(lower)) {
            return true
        }
        return false
    }

    private fun isPollMessage(text: String, lower: String): Boolean {
        return text.contains("📊") ||
            lower.startsWith("poll:") ||
            lower.startsWith("poll ") ||
            Regex("\\bpoll\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private fun extractPollCandidate(
        cleanText: String,
        cleanLower: String,
        input: AcademicExtractionInput
    ): ExtractedAcademicCandidate? {
        if (!hasAnyAcademicKeyword(cleanLower)) return null
        val title = buildConciseTitle(cleanText.removePrefix("📊").trim())
        return ExtractedAcademicCandidate(
            itemType = AcademicItemType.ANNOUNCEMENT,
            isActionableTask = false,
            title = title,
            details = cleanText.takeIf { it != title },
            anchorKey = extractAnchorKey(cleanLower),
            dateInfo = ExtractedDateInfo(),
            priority = AcademicPriority.LOW,
            confidence = AcademicConfidence.LOW,
            needsReview = true,
            reviewReason = if (input.isTruncated) {
                AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
            } else {
                AcademicReviewReason.UNCERTAIN_CLASSIFICATION
            },
            extractedSnippet = cleanText.take(180),
            dedupKeyHint = "poll|${title.lowercase(Locale.ROOT)}"
        )
    }

    private fun splitIntoClauses(cleanText: String): List<String> {
        val rawLines = cleanText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
        if (rawLines.size <= 1) return listOf(cleanText)

        val listLines = rawLines.filter { listPrefixRegex.containsMatchIn(it) }
        if (listLines.size >= 2) {
            return listLines.map { listPrefixRegex.replace(it, "").trim() }.filter { it.isNotBlank() }
        }

        // Also split multi-line messages when 2+ lines independently carry distinct academic item signals
        val academicLines = rawLines.filter { line ->
            val l = line.lowercase(Locale.ROOT)
            hasAnyAcademicKeyword(l) || documentFileRegex.containsMatchIn(l) || academicUrlRegex.containsMatchIn(l)
        }
        val distinctCategories = academicLines.mapNotNull { classifyPrimaryNounCategory(it.lowercase(Locale.ROOT)) }.distinct()
        if (academicLines.size >= 2 && (distinctCategories.size >= 2 || academicLines.mapNotNull { extractAnchorKey(it.lowercase(Locale.ROOT)) }.distinct().size >= 2)) {
            return academicLines
        }

        return listOf(cleanText)
    }

    private fun extractClauseCandidate(
        clause: String,
        fullMessage: String,
        input: AcademicExtractionInput,
        anchorDate: LocalDate?,
        anchorTime: java.time.LocalTime? = null,
        isMultiClause: Boolean,
        hasMediaAttachment: Boolean
    ): ExtractedAcademicCandidate? {
        val rawLower = clause.lowercase(Locale.ROOT)
        val lower = urlRegex.replace(rawLower, " ")

        // Precision over recall: reject casual student questions & Roman Urdu chatter
        if (isCasualQuestionOrChatter(clause, lower)) {
            return null
        }

        val hasDocFile = documentFileRegex.containsMatchIn(rawLower) || clause.contains("📄")
        val hasAcademicUrl = academicUrlRegex.containsMatchIn(rawLower)
        val anchorKey = extractAnchorKey(lower)
        val dateInfo = extractDateInfo(clause, anchorDate, anchorTime)
        val hasDirectiveOrSchedule = directiveCueRegex.containsMatchIn(lower) ||
            dateInfo.dueDateLocal != null ||
            dateInfo.dueTimeLocal != null ||
            dateInfo.dueTextRaw != null ||
            hasAcademicUrl ||
            hasDocFile ||
            hasMediaAttachment

        // 1. Cancellation (non-actionable update/notice)
        if (cancellationRegex.containsMatchIn(lower)) {
            val targetType = classifyPrimaryNounCategory(lower)
            val title = buildConciseTitle(clause)
            val reviewReason = when {
                input.isTruncated -> AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
                dateInfo.reviewReason != null -> dateInfo.reviewReason
                else -> null
            }
            return ExtractedAcademicCandidate(
                itemType = AcademicItemType.CANCELLATION,
                isActionableTask = false,
                title = title,
                details = clause.takeIf { it != title },
                anchorKey = anchorKey,
                targetItemTypeHint = targetType,
                dateInfo = dateInfo,
                priority = AcademicPriority.HIGH,
                confidence = AcademicConfidence.HIGH,
                needsReview = reviewReason != null,
                reviewReason = reviewReason,
                extractedSnippet = if (isMultiClause) clause.take(180) else null,
                dedupKeyHint = "cancel|${anchorKey ?: title.lowercase(Locale.ROOT)}"
            )
        }

        // 2. Deadline change (non-actionable update/notice)
        if (deadlineChangeRegex.containsMatchIn(lower)) {
            val targetType = classifyPrimaryNounCategory(lower)
            val title = buildConciseTitle(clause)
            val reviewReason = when {
                input.isTruncated -> AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
                dateInfo.reviewReason != null -> dateInfo.reviewReason
                else -> null
            }
            return ExtractedAcademicCandidate(
                itemType = AcademicItemType.DEADLINE_CHANGE,
                isActionableTask = false,
                title = title,
                details = clause.takeIf { it != title },
                anchorKey = anchorKey,
                targetItemTypeHint = targetType,
                dateInfo = dateInfo,
                priority = AcademicPriority.HIGH,
                confidence = if (dateInfo.dueDateLocal != null) AcademicConfidence.HIGH else AcademicConfidence.MEDIUM,
                needsReview = reviewReason != null || dateInfo.dueDateLocal == null,
                reviewReason = reviewReason ?: if (dateInfo.dueDateLocal == null) AcademicReviewReason.MISSING_DUE_DATE else null,
                extractedSnippet = if (isMultiClause) clause.take(180) else null,
                dedupKeyHint = "deadline_change|${anchorKey ?: title.lowercase(Locale.ROOT)}|${dateInfo.dueDateLocal ?: dateInfo.dueTextRaw.orEmpty()}"
            )
        }

        // 2b. Informational syllabus / paper pattern / grading observation (not an actionable task)
        if (informationalNoticeOverrideRegex.containsMatchIn(lower) &&
            dateInfo.dueDateLocal == null &&
            !Regex("\\b(?:submit|submission|due|deadline|will\\s+be\\s+held|will\\s+start)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        ) {
            val title = buildConciseTitle(clause)
            val reviewReason = if (input.isTruncated) AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE else null
            return ExtractedAcademicCandidate(
                itemType = AcademicItemType.ANNOUNCEMENT,
                isActionableTask = false,
                title = title,
                details = clause.takeIf { it != title },
                anchorKey = anchorKey,
                dateInfo = dateInfo,
                priority = AcademicPriority.MEDIUM,
                confidence = AcademicConfidence.HIGH,
                needsReview = reviewReason != null,
                reviewReason = reviewReason,
                extractedSnippet = if (isMultiClause) clause.take(180) else null,
                dedupKeyHint = "announcement|${normalizeTitleForDedup(title)}"
            )
        }

        // 3. Actionable task types: EXAM, QUIZ, PRESENTATION, PROJECT, ASSIGNMENT
        val taskCategory = classifyPrimaryNounCategory(lower)
        if (taskCategory != null) {
            // Precision check: require directive/schedule/deliverable cue so casual mentions don't become tasks
            if (!hasDirectiveOrSchedule && anchorKey == null) {
                return null
            }
            val confidence = when {
                hasDirectiveOrSchedule && (dateInfo.dueDateLocal != null || anchorKey != null) -> AcademicConfidence.HIGH
                hasDirectiveOrSchedule -> AcademicConfidence.MEDIUM
                else -> AcademicConfidence.LOW
            }
            val reviewReason = when {
                input.isTruncated -> AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
                dateInfo.reviewReason != null -> dateInfo.reviewReason
                dateInfo.dueDateLocal == null -> AcademicReviewReason.MISSING_DUE_DATE
                confidence == AcademicConfidence.LOW -> AcademicReviewReason.UNCERTAIN_CLASSIFICATION
                else -> null
            }
            val priority = computePriority(taskCategory, lower, dateInfo, anchorDate)
            val title = buildConciseTitle(clause)
            val details = when {
                isMultiClause -> clause.takeIf { it != title }
                fullMessage != title -> fullMessage
                else -> null
            }
            return ExtractedAcademicCandidate(
                itemType = taskCategory,
                isActionableTask = true,
                title = title,
                details = details,
                anchorKey = anchorKey,
                targetItemTypeHint = taskCategory,
                dateInfo = dateInfo,
                priority = priority,
                confidence = confidence,
                needsReview = reviewReason != null,
                reviewReason = reviewReason,
                extractedSnippet = if (isMultiClause) clause.take(180) else null,
                dedupKeyHint = "${taskCategory.name.lowercase(Locale.ROOT)}|${anchorKey ?: normalizeTitleForDedup(title)}"
            )
        }

        // 4. Resource (non-actionable academic material)
        if (hasDocFile || hasAcademicUrl || resourceRegex.containsMatchIn(lower)) {
            // Exclude pure non-academic social links unless paired with resource keyword
            val title = buildConciseTitle(clause)
            val reviewReason = if (input.isTruncated) AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE else null
            return ExtractedAcademicCandidate(
                itemType = AcademicItemType.RESOURCE,
                isActionableTask = false,
                title = title,
                details = clause.takeIf { it != title },
                anchorKey = anchorKey,
                dateInfo = dateInfo,
                priority = AcademicPriority.LOW,
                confidence = if (hasDocFile || hasAcademicUrl) AcademicConfidence.HIGH else AcademicConfidence.MEDIUM,
                needsReview = reviewReason != null,
                reviewReason = reviewReason,
                extractedSnippet = if (isMultiClause) clause.take(180) else null,
                dedupKeyHint = "resource|${normalizeTitleForDedup(title)}"
            )
        }

        // 5. Academic Announcement (non-actionable logistics/schedule notice)
        if (announcementRegex.containsMatchIn(lower)) {
            val title = buildConciseTitle(clause)
            val reviewReason = when {
                input.isTruncated -> AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
                dateInfo.reviewReason != null -> dateInfo.reviewReason
                else -> null
            }
            return ExtractedAcademicCandidate(
                itemType = AcademicItemType.ANNOUNCEMENT,
                isActionableTask = false,
                title = title,
                details = clause.takeIf { it != title },
                anchorKey = anchorKey,
                dateInfo = dateInfo,
                priority = if (urgentRegex.containsMatchIn(lower)) AcademicPriority.HIGH else AcademicPriority.MEDIUM,
                confidence = AcademicConfidence.MEDIUM,
                needsReview = reviewReason != null,
                reviewReason = reviewReason,
                extractedSnippet = if (isMultiClause) clause.take(180) else null,
                dedupKeyHint = "announcement|${normalizeTitleForDedup(title)}"
            )
        }

        return null
    }

    private fun isCasualQuestionOrChatter(clause: String, lower: String): Boolean {
        val withoutUrls = urlRegex.replace(clause, " ").trim()
        val hasQuestionMark = withoutUrls.contains("?")
        if (englishQuestionRegex.containsMatchIn(lower) || romanUrduQuestionRegex.containsMatchIn(lower)) {
            return true
        }
        if (hasQuestionMark && !authoritativeNoticeRegex.containsMatchIn(lower)) {
            return true
        }
        return false
    }

    private fun classifyPrimaryNounCategory(lower: String): AcademicItemType? {
        return when {
            examNounRegex.containsMatchIn(lower) -> AcademicItemType.EXAM
            quizNounRegex.containsMatchIn(lower) -> AcademicItemType.QUIZ
            presentationNounRegex.containsMatchIn(lower) -> AcademicItemType.PRESENTATION
            projectNounRegex.containsMatchIn(lower) -> AcademicItemType.PROJECT
            assignmentNounRegex.containsMatchIn(lower) -> AcademicItemType.ASSIGNMENT
            else -> null
        }
    }

    private fun hasAnyAcademicKeyword(lower: String): Boolean {
        return classifyPrimaryNounCategory(lower) != null ||
            cancellationRegex.containsMatchIn(lower) ||
            deadlineChangeRegex.containsMatchIn(lower) ||
            resourceRegex.containsMatchIn(lower) ||
            announcementRegex.containsMatchIn(lower)
    }

    private fun extractAnchorKey(lower: String): String? {
        numberedAnchorRegex.find(lower)?.let { match ->
            val kind = match.groupValues[1].replace(Regex("\\s+"), " ").trim()
            val num = match.groupValues[2].trim()
            return "$kind $num"
        }
        return when {
            Regex("\\bmid[-\\s]?term\\b").containsMatchIn(lower) -> "midterm"
            Regex("\\bfinal\\s+exam\\b").containsMatchIn(lower) -> "final exam"
            Regex("\\bsemester\\s+project\\b").containsMatchIn(lower) -> "semester project"
            Regex("\\bfyp\\b").containsMatchIn(lower) -> "fyp"
            else -> null
        }
    }

    internal fun extractDateInfo(
        text: String,
        anchorDate: LocalDate?,
        anchorTime: java.time.LocalTime? = null
    ): ExtractedDateInfo {
        val lower = text.lowercase(Locale.ROOT)
        val timeInfo = extractTimeInfo(lower, anchorTime)
        val dueTimeLocal = timeInfo.dueTimeLocal
        val rawTimeText = timeInfo.rawTimeText

        // 1. ISO date YYYY-MM-DD
        isoDateRegex.find(text)?.let { m ->
            val parsed = runCatching { LocalDate.parse(m.value) }.getOrNull()
            if (parsed != null) {
                return buildResolvedDate(parsed, timeInfo, m.value)
            }
        }

        // 2. Named month date: "15 Dec", "15 Dec 2026", "Dec 15", "December 15th"
        dayMonthRegex.find(lower)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            val month = parseMonth(m.groupValues[2])
            val explicitYear = m.groupValues[3].toIntOrNull()
            val parsed = resolveDayMonthYear(day, month, explicitYear, anchorDate)
            if (parsed != null) {
                return buildResolvedDate(parsed, timeInfo, m.value)
            } else if (explicitYear == null && anchorDate == null) {
                return ExtractedDateInfo(
                    dueDateLocal = null,
                    dueTimeLocal = dueTimeLocal,
                    dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                    dueTextRaw = combineRaw(m.value, rawTimeText),
                    reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
                )
            }
        }
        monthDayRegex.find(lower)?.let { m ->
            val month = parseMonth(m.groupValues[1])
            val day = m.groupValues[2].toIntOrNull()
            val explicitYear = m.groupValues[3].toIntOrNull()
            val parsed = resolveDayMonthYear(day, month, explicitYear, anchorDate)
            if (parsed != null) {
                return buildResolvedDate(parsed, timeInfo, m.value)
            } else if (explicitYear == null && anchorDate == null) {
                return ExtractedDateInfo(
                    dueDateLocal = null,
                    dueTimeLocal = dueTimeLocal,
                    dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                    dueTextRaw = combineRaw(m.value, rawTimeText),
                    reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
                )
            }
        }

        // 3. Numeric date DD/MM(/YYYY) or MM/DD(/YYYY) — conservative!
        numericDateRegex.find(text)?.let { m ->
            val a = m.groupValues[1].toIntOrNull()
            val b = m.groupValues[2].toIntOrNull()
            val yRaw = m.groupValues[3].toIntOrNull()
            if (a != null && b != null) {
                val year = when {
                    yRaw != null && yRaw < 100 -> 2000 + yRaw
                    yRaw != null -> yRaw
                    anchorDate != null -> anchorDate.year
                    else -> null
                }
                if (year == null) {
                    return ExtractedDateInfo(
                        dueDateLocal = null,
                        dueTimeLocal = dueTimeLocal,
                        dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                        dueTextRaw = combineRaw(m.value, rawTimeText),
                        reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
                    )
                }
                if (a in 13..31 && b in 1..12) {
                    val parsed = runCatching { LocalDate.of(year, b, a) }.getOrNull()
                    if (parsed != null) {
                        return buildResolvedDate(parsed, timeInfo, m.value)
                    }
                } else if (b in 13..31 && a in 1..12) {
                    val parsed = runCatching { LocalDate.of(year, a, b) }.getOrNull()
                    if (parsed != null) {
                        return buildResolvedDate(parsed, timeInfo, m.value)
                    }
                } else if (a == b && a in 1..12) {
                    val parsed = runCatching { LocalDate.of(year, a, a) }.getOrNull()
                    if (parsed != null) {
                        return buildResolvedDate(parsed, timeInfo, m.value)
                    }
                } else if (a in 1..12 && b in 1..12) {
                    return ExtractedDateInfo(
                        dueDateLocal = null,
                        dueTimeLocal = dueTimeLocal,
                        dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                        dueTextRaw = combineRaw(m.value, rawTimeText),
                        reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
                    )
                }
            }
        }

        // 4. Clear short-horizon relatives: today, tonight, tomorrow (require a valid anchorDate)
        if (Regex("\\b(today|tonight)\\b").containsMatchIn(lower)) {
            val raw = Regex("\\b(today|tonight)\\b").find(lower)!!.value
            return if (anchorDate != null) {
                buildResolvedDate(anchorDate, timeInfo, raw)
            } else {
                ExtractedDateInfo(
                    dueDateLocal = null,
                    dueTimeLocal = dueTimeLocal,
                    dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                    dueTextRaw = combineRaw(raw, rawTimeText),
                    reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
                )
            }
        }
        if (Regex("\\btomorrow\\b").containsMatchIn(lower)) {
            return if (anchorDate != null) {
                buildResolvedDate(anchorDate.plusDays(1), timeInfo, "tomorrow")
            } else {
                ExtractedDateInfo(
                    dueDateLocal = null,
                    dueTimeLocal = dueTimeLocal,
                    dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                    dueTextRaw = combineRaw("tomorrow", rawTimeText),
                    reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
                )
            }
        }

        // 5. Ambiguous "next <weekday>" — never guess between this coming week vs following week
        nextWeekdayRegex.find(lower)?.let { m ->
            return ExtractedDateInfo(
                dueDateLocal = null,
                dueTimeLocal = dueTimeLocal,
                dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                dueTextRaw = combineRaw(m.value, rawTimeText),
                reviewReason = AcademicReviewReason.AMBIGUOUS_WEEKDAY
            )
        }

        // 6. Vague relative phrases ("next week", "after mids", "soon", etc.)
        vagueRelativeRegex.find(lower)?.let { m ->
            return ExtractedDateInfo(
                dueDateLocal = null,
                dueTimeLocal = dueTimeLocal,
                dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                dueTextRaw = combineRaw(m.value, rawTimeText),
                reviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE
            )
        }

        // 7. Explicit weekday ("Friday", "on Tuesday", "this Monday") — requires valid anchorDate
        weekdayRegex.find(lower)?.let { m ->
            val targetDow = parseDayOfWeek(m.groupValues[1])
            if (targetDow != null) {
                if (anchorDate == null || targetDow == anchorDate.dayOfWeek) {
                    return ExtractedDateInfo(
                        dueDateLocal = null,
                        dueTimeLocal = dueTimeLocal,
                        dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                        dueTextRaw = combineRaw(m.value, rawTimeText),
                        reviewReason = AcademicReviewReason.AMBIGUOUS_WEEKDAY
                    )
                }
                var candidate = anchorDate.plusDays(1)
                while (candidate.dayOfWeek != targetDow) {
                    candidate = candidate.plusDays(1)
                }
                return buildResolvedDate(candidate, timeInfo, m.value)
            }
        }

        // 8. Time or midnight mentioned without any date -> only resolve to anchorDate when
        // immediate same-day context (e.g. "will start at 9.25 sharp") clearly establishes today
        if (dueTimeLocal != null && timeInfo.impliesSameDay && anchorDate != null) {
            return buildResolvedDate(anchorDate, timeInfo, rawTimeText ?: dueTimeLocal)
        }
        if (dueTimeLocal != null || rawTimeText != null) {
            return ExtractedDateInfo(
                dueDateLocal = null,
                dueTimeLocal = dueTimeLocal,
                dueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY,
                dueTextRaw = rawTimeText,
                reviewReason = AcademicReviewReason.MISSING_DUE_DATE
            )
        }

        return ExtractedDateInfo()
    }

    private fun buildResolvedDate(
        date: LocalDate,
        timeInfo: TimeExtractionResult,
        dateRawText: String
    ): ExtractedDateInfo {
        val rawCombined = combineRaw(dateRawText, timeInfo.rawTimeText)
        return ExtractedDateInfo(
            dueDateLocal = date.toString(),
            dueTimeLocal = timeInfo.dueTimeLocal,
            dueDateKind = if (timeInfo.dueTimeLocal != null) DueDateKind.DATE_AND_TIME else DueDateKind.DATE_ONLY,
            dueTextRaw = rawCombined,
            reviewReason = if (timeInfo.hasAmbiguousMidnight) AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE else null
        )
    }

    private fun combineRaw(dateRaw: String, timeRaw: String?): String {
        return if (!timeRaw.isNullOrBlank() && !dateRaw.contains(timeRaw, ignoreCase = true)) {
            "$dateRaw $timeRaw"
        } else {
            dateRaw
        }
    }

    private fun extractTimeInfo(
        lower: String,
        anchorTime: java.time.LocalTime? = null
    ): TimeExtractionResult {
        amPmTimeRegex.find(lower)?.let { m ->
            val rawHour = m.groupValues[1].toIntOrNull() ?: return@let
            val minute = m.groupValues[2].takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
            val meridiem = m.groupValues[3].lowercase(Locale.ROOT)
            if (rawHour in 1..12 && minute in 0..59) {
                val hour24 = when {
                    meridiem == "am" && rawHour == 12 -> 0
                    meridiem == "am" -> rawHour
                    meridiem == "pm" && rawHour == 12 -> 12
                    else -> rawHour + 12
                }
                return TimeExtractionResult(
                    dueTimeLocal = String.format(Locale.ROOT, "%02d:%02d", hour24, minute),
                    rawTimeText = m.value
                )
            }
        }
        if (Regex("\\bnoon\\b").containsMatchIn(lower)) {
            return TimeExtractionResult(dueTimeLocal = "12:00", rawTimeText = "noon")
        }
        twentyFourHourTimeRegex.find(lower)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return@let
            val min = m.groupValues[2].toIntOrNull() ?: return@let
            if (h in 0..23 && min in 0..59) {
                return TimeExtractionResult(
                    dueTimeLocal = String.format(Locale.ROOT, "%02d:%02d", h, min),
                    rawTimeText = m.value
                )
            }
        }
        dotClockTimeRegex.find(lower)?.let { m ->
            val rawH = m.groupValues[1].toIntOrNull() ?: return@let
            val min = m.groupValues[2].toIntOrNull() ?: return@let
            val meridiem = m.groupValues[3].lowercase(Locale.ROOT)
            val hasSharp = m.groupValues[4].isNotBlank()
            if (rawH in 1..23 && min in 0..59) {
                val hour24 = when {
                    meridiem == "am" && rawH == 12 -> 0
                    meridiem == "am" -> rawH
                    meridiem == "pm" && rawH == 12 -> 12
                    meridiem == "pm" && rawH < 12 -> rawH + 12
                    rawH >= 13 -> rawH
                    // Unambiguous imminent same-day time (e.g. sent 09:14, "will start at 9.25 sharp")
                    hasSharp && anchorTime != null -> {
                        val amCandidate = java.time.LocalTime.of(if (rawH == 12) 0 else rawH, min)
                        val pmCandidate = java.time.LocalTime.of(if (rawH == 12) 12 else rawH + 12, min)
                        val amDiff = java.time.Duration.between(anchorTime, amCandidate).toMinutes()
                        val pmDiff = java.time.Duration.between(anchorTime, pmCandidate).toMinutes()
                        when {
                            amDiff in 0..180 && pmDiff !in 0..180 -> amCandidate.hour
                            pmDiff in 0..180 && amDiff !in 0..180 -> pmCandidate.hour
                            else -> return@let
                        }
                    }
                    else -> return@let
                }
                return TimeExtractionResult(
                    dueTimeLocal = String.format(Locale.ROOT, "%02d:%02d", hour24, min),
                    rawTimeText = m.value.trim(),
                    impliesSameDay = hasSharp && immediateStartRegex.containsMatchIn(lower)
                )
            }
        }
        if (Regex("\\bmidnight\\b").containsMatchIn(lower)) {
            // Never fabricate 23:59 for "midnight". Only treat end-of-day as unambiguous when
            // wording explicitly establishes night/end-of-day on the stated date (e.g. "tonight at midnight",
            // "18 Dec night at midnight", "end of 18 Dec midnight"); otherwise flag for user review.
            val clearEndOfDay = clearEndOfDayMidnightContextRegex.containsMatchIn(lower)
            return TimeExtractionResult(
                dueTimeLocal = null,
                rawTimeText = "midnight",
                hasAmbiguousMidnight = !clearEndOfDay
            )
        }
        return TimeExtractionResult(dueTimeLocal = null, rawTimeText = null)
    }

    private fun resolveDayMonthYear(
        day: Int?,
        month: Month?,
        explicitYear: Int?,
        anchorDate: LocalDate?
    ): LocalDate? {
        if (day == null || month == null || day !in 1..31) return null
        if (explicitYear != null) {
            val year = if (explicitYear < 100) 2000 + explicitYear else explicitYear
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        if (anchorDate == null) return null
        val sameYear = runCatching { LocalDate.of(anchorDate.year, month, day) }.getOrNull() ?: return null
        return if (sameYear.isBefore(anchorDate.minusDays(60))) {
            runCatching { LocalDate.of(anchorDate.year + 1, month, day) }.getOrNull() ?: sameYear
        } else {
            sameYear
        }
    }

    private fun parseMonth(token: String): Month? = when (token.lowercase(Locale.ROOT).take(3)) {
        "jan" -> Month.JANUARY
        "feb" -> Month.FEBRUARY
        "mar" -> Month.MARCH
        "apr" -> Month.APRIL
        "may" -> Month.MAY
        "jun" -> Month.JUNE
        "jul" -> Month.JULY
        "aug" -> Month.AUGUST
        "sep" -> Month.SEPTEMBER
        "oct" -> Month.OCTOBER
        "nov" -> Month.NOVEMBER
        "dec" -> Month.DECEMBER
        else -> null
    }

    private fun parseDayOfWeek(token: String): DayOfWeek? = when (token.lowercase(Locale.ROOT).take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun computePriority(
        category: AcademicItemType,
        lower: String,
        dateInfo: ExtractedDateInfo,
        anchorDate: LocalDate?
    ): AcademicPriority {
        if (category == AcademicItemType.EXAM || urgentRegex.containsMatchIn(lower)) {
            return AcademicPriority.HIGH
        }
        val dueDate = dateInfo.dueDateLocal?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (anchorDate != null && dueDate != null && !dueDate.isAfter(anchorDate.plusDays(2))) {
            return AcademicPriority.HIGH
        }
        return when (category) {
            AcademicItemType.ASSIGNMENT, AcademicItemType.QUIZ, AcademicItemType.PRESENTATION, AcademicItemType.PROJECT ->
                AcademicPriority.MEDIUM
            else -> AcademicPriority.LOW
        }
    }

    private fun buildConciseTitle(text: String): String {
        val nonBlankLines = text.lineSequence()
            .map { stripWhatsAppMarkdown(it.trim()) }
            .filter { it.isNotBlank() }
            .toList()
        val firstLine = nonBlankLines.firstOrNull() ?: stripWhatsAppMarkdown(text.trim())
        val combined = if (
            nonBlankLines.size >= 2 &&
            (firstLine.endsWith(":") || firstLine.length <= 22) &&
            !urlRegex.containsMatchIn(firstLine)
        ) {
            val secondLine = nonBlankLines[1]
            val thirdLine = nonBlankLines.getOrNull(2)
            val base = "${firstLine.trimEnd(':')} — ${secondLine.trimEnd(':')}"
            if (secondLine.endsWith(":") && !thirdLine.isNullOrBlank() && base.length < 48) {
                "$base: $thirdLine"
            } else {
                base
            }
        } else {
            firstLine
        }
        val collapsed = combined.replace(Regex("\\s+"), " ").trim()
        return if (collapsed.length <= MAX_TITLE_LENGTH) {
            collapsed
        } else {
            collapsed.take(MAX_TITLE_LENGTH - 1).trimEnd() + "…"
        }
    }

    private fun stripWhatsAppMarkdown(line: String): String {
        return line
            .replace(Regex("[*~]+"), "")
            .replace(Regex("(?<![A-Za-z0-9])_([^_\\n]+)_(?![A-Za-z0-9])"), "$1")
            .trim()
    }

    private fun normalizeTitleForDedup(title: String): String {
        return title.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(64)
    }

    private data class AttachmentInfo(
        val textWithoutAttachmentTags: String,
        val hasImageOrDocAttachment: Boolean
    )

    private data class TimeExtractionResult(
        val dueTimeLocal: String?,
        val rawTimeText: String?,
        val hasAmbiguousMidnight: Boolean = false,
        val impliesSameDay: Boolean = false
    )

    companion object {
        const val ENGINE_ID = "local_rules_v1"
        private const val MAX_TITLE_LENGTH = 90

        private val ineligibleStatuses = setOf(
            CaptureStatus.SYSTEM_STATUS,
            CaptureStatus.EMPTY,
            CaptureStatus.HIDDEN_PREVIEW,
            CaptureStatus.UNSUPPORTED_FORMAT
        )

        private val ineligibleCategories = setOf(
            "call",
            "missed_call",
            "progress",
            "sys",
            "service",
            "status"
        )

        private val attachmentTagRegex = Regex("\\[Attachment:\\s*([^\\]]+)\\]", RegexOption.IGNORE_CASE)
        private val editedSuffixRegex = Regex("\\s*<This message was edited>\\s*", RegexOption.IGNORE_CASE)
        private val mediaOmittedRegex = Regex("^\\s*<Media omitted>\\s*$", RegexOption.IGNORE_CASE)
        private val mediaFileAttachedRegex = Regex(
            "(?:IMG|VID|PTT|AUD|STK)-\\d{8}-WA\\d+\\.[a-z0-9]+\\s*\\(file attached\\)",
            RegexOption.IGNORE_CASE
        )
        private val genericFileAttachedSuffixRegex = Regex("\\s*\\(file attached\\)", RegexOption.IGNORE_CASE)
        private val listPrefixRegex = Regex("^\\s*(?:\\d+[.)]|[-•*])\\s+")
        private val urlRegex = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
        private val academicUrlRegex = Regex(
            "https?://(?:[a-z0-9.-]*\\.)?(?:docs\\.google\\.com|drive\\.google\\.com|forms\\.gle|classroom\\.google\\.com|zoom\\.us|meet\\.google\\.com|teams\\.microsoft\\.com|github\\.com)\\S*",
            RegexOption.IGNORE_CASE
        )
        private val documentFileRegex = Regex("\\b\\S+\\.(?:pdf|docx?|pptx?|xlsx?)\\b", RegexOption.IGNORE_CASE)

        private val deletedMessagePatterns = listOf(
            Regex("\\bthis message was deleted\\b"),
            Regex("\\byou deleted this message\\b")
        )

        private val shortNoiseTokens = setOf(
            "ok", "okay", "kk", "k", "yes", "no", "yep", "nope", "sure", "done", "noted",
            "thanks", "thank you", "thx", "ty", "jazakallah", "inshallah", "alhamdulillah",
            "same", "true", "right", "fine", "great", "good", "ji", "han", "haan", "g", "acha", "theek"
        )

        private val englishQuestionRegex = Regex(
            "\\b(?:did anyone|has anyone|anyone know|anyone has|anyone got|is there a|is there any|when is|what is the|can someone|could someone|please send|plz send|send me|who has|do we have|did you finish|have you submitted)\\b",
            RegexOption.IGNORE_CASE
        )

        private val romanUrduQuestionRegex = Regex(
            "\\b(?:kab\\s+(?:hai|h|hoga|hogi|submit|dena|deni|krna|krni|karna|karni)|kya\\s+(?:hai|scene|hua|hui|syllabus|timing)|kahan\\s+(?:hai|h|hogi|hoga)|kitne\\s+baje|bata\\s+(?:do|dein|den)|send\\s+(?:kr|kar)\\s+do|share\\s+(?:kr|kar)\\s+do|kisi\\s+(?:ke|k)\\s+pa+s|koi\\s+bata)\\b",
            RegexOption.IGNORE_CASE
        )

        private val authoritativeNoticeRegex = Regex(
            "\\b(?:assignment\\s+\\d+|quiz\\s+\\d+|midterm|final\\s+exam|deadline|submit\\s+before|submitted\\s+by|uploaded\\s+on\\s+lms|cancelled|canceled|extended\\s+to|rescheduled\\s+to)\\b",
            RegexOption.IGNORE_CASE
        )

        private val cancellationRegex = Regex(
            "\\b(?:cancelled|canceled|no\\s+class|class\\s+(?:(?:is|will\\s+be|would\\s+be|would\\s+b|hai|hogi)\\s+)?off|class\\s+(?:nahi|nhi)\\s+ho\\s*gi|lab\\s+(?:(?:is|will\\s+be|would\\s+be|would\\s+b)\\s+)?off|lecture\\s+(?:is\\s+)?off|postponed\\s+indefinitely|will\\s+not\\s+be\\s+held|won't\\s+be\\s+held|stand\\s+cancelled)\\b",
            RegexOption.IGNORE_CASE
        )

        private val informationalNoticeOverrideRegex = Regex(
            "\\b(?:mid[-\\s]?term\\s+syllabus|final(?:\\s+term)?\\s+syllabus|paper\\s+pattern|assignment/quiz\\s+observation|topics\\s+that\\s+we\\s+covered)\\b",
            RegexOption.IGNORE_CASE
        )

        private val deadlineChangeRegex = Regex(
            "\\b(?:deadline\\s+(?:has\\s+been\\s+|is\\s+)?extended|extended\\s+(?:to|till|until)|submission\\s+extended|rescheduled\\s+(?:to|for)|postponed\\s+(?:to|till|until)|shifted\\s+to|moved\\s+to|new\\s+deadline|pushed\\s+to)\\b",
            RegexOption.IGNORE_CASE
        )

        private val examNounRegex = Regex(
            "\\b(?:mid[-\\s]?term|final\\s+exam|finals|exam|viva|practical\\s+exam|datesheet|date\\s+sheet|sessional)\\b",
            RegexOption.IGNORE_CASE
        )
        private val quizNounRegex = Regex(
            "\\b(?:pop\\s+quiz|quiz|mcq\\s+test|class\\s+test|surprise\\s+test)\\b",
            RegexOption.IGNORE_CASE
        )
        private val presentationNounRegex = Regex(
            "\\b(?:presentations?|project\\s+defense|demo\\s+day|project\\s+demo|seminar\\s+presentation)\\b",
            RegexOption.IGNORE_CASE
        )
        private val projectNounRegex = Regex(
            "\\b(?:semester\\s+project|term\\s+project|fyp|proj(?:ect)?\\s+proposal|proj(?:ect)?\\s+submission|proj(?:ect)?\\s+milestone|proj(?:ect)?\\s+report)\\b",
            RegexOption.IGNORE_CASE
        )
        private val assignmentNounRegex = Regex(
            "\\b(?:assignment|homework|hw\\b|lab\\s+(?:\\d+\\s+)?(?:task|report)|submission)\\b",
            RegexOption.IGNORE_CASE
        )

        private val resourceRegex = Regex(
            "\\b(?:lecture\\s+slides|slides\\s+uploaded|notes\\s+uploaded|lecture\\s+notes|recording\\s+uploaded|reading\\s+material|book\\s+pdf|uploaded\\s+on\\s+lms|slides\\s+attached|rubric\\s+pdf|material\\s+uploaded)\\b",
            RegexOption.IGNORE_CASE
        )

        private val announcementRegex = Regex(
            "\\b(?:room\\s+changed|new\\s+room|class\\s+timing|makeup\\s+class|make-up\\s+class|online\\s+class|class\\s+will\\s+be|lecture\\s+will\\s+be|attendance|syllabus|timetable|office\\s+hours|important\\s+notice|announcement)\\b",
            RegexOption.IGNORE_CASE
        )

        private val directiveCueRegex = Regex(
            "\\b(?:due|deadline|submit|submission|upload|uploaded|posted|assigned|scheduled|will\\s+be\\s+held|will\\s+start|is\\s+on|prepare|bring|attached|complete|fill\\s+(?:out|the)|before|till|until|by\\s+\\w+|lms|classroom)\\b",
            RegexOption.IGNORE_CASE
        )

        private val urgentRegex = Regex(
            "\\b(?:today|tonight|tomorrow|urgent|last\\s+date|final\\s+reminder|mandatory)\\b",
            RegexOption.IGNORE_CASE
        )

        private val numberedAnchorRegex = Regex(
            "\\b(assignment|quiz|lab\\s*task|lab\\s*report|lab|hw|homework|presentation|project|milestone|sessional)\\s*(?:#|no\\.?\\s*)?(\\d+)\\b",
            RegexOption.IGNORE_CASE
        )

        private val isoDateRegex = Regex("\\b(20\\d{2}-\\d{2}-\\d{2})\\b")
        private val dayMonthRegex = Regex(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?:[,\\s]+(20\\d{2}))?\\b",
            RegexOption.IGNORE_CASE
        )
        private val monthDayRegex = Regex(
            "\\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:[,\\s]+(20\\d{2}))?\\b",
            RegexOption.IGNORE_CASE
        )
        private val numericDateRegex = Regex("\\b(\\d{1,2})[/-](\\d{1,2})(?:[/-](20\\d{2}|\\d{2}))?\\b")
        private val nextWeekdayRegex = Regex(
            "\\bnext\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun)\\b",
            RegexOption.IGNORE_CASE
        )
        private val vagueRelativeRegex = Regex(
            "\\b(next\\s+week|this\\s+week|after\\s+mids|after\\s+midterms?|soon|later\\s+this\\s+week|coming\\s+week)\\b",
            RegexOption.IGNORE_CASE
        )
        private val weekdayRegex = Regex(
            "\\b(?:(?:this|on|by)\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
            RegexOption.IGNORE_CASE
        )
        private val amPmTimeRegex = Regex(
            "\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b",
            RegexOption.IGNORE_CASE
        )
        private val twentyFourHourTimeRegex = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b")
        private val dotClockTimeRegex = Regex(
            "\\b(?:at|by|till|until|before)\\s+(\\d{1,2})\\.([0-5]\\d)(?:\\s*(am|pm))?(?:\\s*(sharp))?\\b",
            RegexOption.IGNORE_CASE
        )
        private val immediateStartRegex = Regex(
            "\\b(?:will\\s+start|starts?|starting|begins?|sharp)\\b",
            RegexOption.IGNORE_CASE
        )
        private val clearEndOfDayMidnightContextRegex = Regex(
            "\\b(?:tonight|night|end\\s+of(?:\\s+the)?\\s+day|end\\s+of)\\b",
            RegexOption.IGNORE_CASE
        )
    }
}
