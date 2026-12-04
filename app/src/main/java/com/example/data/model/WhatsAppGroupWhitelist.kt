package com.example.data.model

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

data class ApprovedGroupEntry(
    val slot: Int,
    val canonicalName: String
)

enum class WhitelistMatchKind {
    EXACT_RAW,
    NORMALIZED_EXACT,
    NONE
}

enum class WhitelistDryRunOutcome(val label: String) {
    MATCHED_APPROVED_GROUP("Approved Group"),
    REJECTED_NON_WHITELISTED_GROUP("Non-Whitelisted Group"),
    REJECTED_DIRECT_OR_PERSONAL_CHAT("Direct / Personal Chat"),
    SKIPPED_UMBRELLA_OR_SUMMARY("Summary Notification"),
    IGNORED_NON_CONVERSATION("System / Non-Conversation")
}

data class WhitelistTitleMatch(
    val entry: ApprovedGroupEntry? = null,
    val matchKind: WhitelistMatchKind = WhitelistMatchKind.NONE
) {
    val isMatched: Boolean
        get() = entry != null && matchKind != WhitelistMatchKind.NONE
}

data class WhitelistDryRunEvaluation(
    val outcome: WhitelistDryRunOutcome,
    val titleMatch: WhitelistTitleMatch,
    val hasExplicitGroupFlag: Boolean,
    val hasTitleOnlyGroupAmbiguity: Boolean,
    val matchedNameWithoutExplicitGroupFlag: Boolean,
    val hasShortcutId: Boolean,
    val shortcutIdHash: String?,
    val hasTag: Boolean,
    val tagHash: String?,
    val messagingStyleIsGroupConversation: Boolean?,
    val extraIsGroupConversation: Boolean?
)

data class ApprovedGroupDryRunCount(
    val slot: Int,
    val canonicalName: String,
    val totalMatches: Int = 0,
    val exactMatches: Int = 0,
    val normalizedMatches: Int = 0,
    val postedMatches: Int = 0,
    val syncMatches: Int = 0,
    val shortcutIdSeenCount: Int = 0,
    val distinctShortcutHashCount: Int = 0,
    val tagSeenCount: Int = 0,
    val distinctTagHashCount: Int = 0,
    val lastMatchedAt: Long? = null
)

data class WhitelistDryRunSummary(
    val totalEvaluated: Int = 0,
    val postedEvaluated: Int = 0,
    val syncEvaluated: Int = 0,
    val matchedApprovedGroupCount: Int = 0,
    val matchedExactRawCount: Int = 0,
    val matchedNormalizedCount: Int = 0,
    val rejectedNonWhitelistedGroupCount: Int = 0,
    val rejectedDirectChatCount: Int = 0,
    val skippedSummaryCount: Int = 0,
    val ignoredNonConversationCount: Int = 0,
    val shortcutIdPresentCount: Int = 0,
    val tagPresentCount: Int = 0,
    val messagingStyleGroupTrueCount: Int = 0,
    val messagingStyleGroupFalseCount: Int = 0,
    val extraIsGroupTrueCount: Int = 0,
    val extraIsGroupFalseCount: Int = 0,
    val titleOnlyGroupAmbiguityCount: Int = 0,
    val matchedWithoutExplicitGroupFlagCount: Int = 0,
    val lastEvaluatedAt: Long? = null,
    val groupBreakdown: List<ApprovedGroupDryRunCount> = WhatsAppGroupWhitelist.emptyGroupBreakdown()
)

object WhatsAppGroupWhitelist {

    val entries: List<ApprovedGroupEntry> = listOf(
        ApprovedGroupEntry(slot = 1, canonicalName = "NUML CS 6th (Official)"),
        ApprovedGroupEntry(slot = 2, canonicalName = "CS /AI (student's) Official Group"),
        ApprovedGroupEntry(slot = 3, canonicalName = "Computer Networks ( CS-6 )"),
        ApprovedGroupEntry(slot = 4, canonicalName = "Machine Learning (CS-6)"),
        ApprovedGroupEntry(slot = 5, canonicalName = "Technical and business writing (CS-6)"),
        ApprovedGroupEntry(slot = 6, canonicalName = "Advanced DBMS (CS 6th)"),
        ApprovedGroupEntry(slot = 7, canonicalName = "Mobile App development (CS-6)"),
        ApprovedGroupEntry(slot = 8, canonicalName = "Analysis of Algorithm (CS-6)"),
        ApprovedGroupEntry(slot = 9, canonicalName = "Computer Networks - Lab(CS-6)")
    )

    private val invisibleFormatCharsRegex = Regex("\\p{Cf}+")
    private val curlyApostropheRegex = Regex("[\u2018\u2019\u201A\u201B\u2032\u02BC]")
    private val unicodeDashRegex = Regex("[\u2010\u2011\u2012\u2013\u2014\u2015\u2212]")
    private val whitespaceRunRegex = Regex("[\\s\\p{Zs}]+")

    private val rawExactLookup: Map<String, ApprovedGroupEntry> =
        entries.associateBy { it.canonicalName.trim() }

    private val normalizedExactLookup: Map<String, ApprovedGroupEntry> =
        entries.associateBy { normalizeGroupTitle(it.canonicalName) }

    fun normalizeGroupTitle(rawTitle: String?): String {
        if (rawTitle.isNullOrBlank()) return ""
        val nfkc = Normalizer.normalize(rawTitle, Normalizer.Form.NFKC)
        val withoutInvisible = invisibleFormatCharsRegex.replace(nfkc, "")
        val normalizedApostrophes = curlyApostropheRegex.replace(withoutInvisible, "'")
        val normalizedDashes = unicodeDashRegex.replace(normalizedApostrophes, "-")
        val collapsedWhitespace = whitespaceRunRegex.replace(normalizedDashes, " ").trim()
        return collapsedWhitespace.lowercase(Locale.ROOT)
    }

    fun match(candidateTitle: String?): WhitelistTitleMatch {
        val rawTrimmed = candidateTitle?.trim().orEmpty()
        if (rawTrimmed.isEmpty()) return WhitelistTitleMatch()

        rawExactLookup[rawTrimmed]?.let { entry ->
            return WhitelistTitleMatch(entry = entry, matchKind = WhitelistMatchKind.EXACT_RAW)
        }

        val normalized = normalizeGroupTitle(rawTrimmed)
        if (normalized.isEmpty()) return WhitelistTitleMatch()

        normalizedExactLookup[normalized]?.let { entry ->
            return WhitelistTitleMatch(entry = entry, matchKind = WhitelistMatchKind.NORMALIZED_EXACT)
        }

        return WhitelistTitleMatch()
    }

    fun evaluateDryRun(payload: ExtractedNotificationPayload): WhitelistDryRunEvaluation {
        val candidateTitle = payload.conversationTitleRaw?.takeIf { it.isNotBlank() }
            ?: payload.groupOrConversationName.takeIf { it.isNotBlank() }

        val titleMatch = match(candidateTitle)
        val hasExplicitGroupFlag = (payload.messagingStyleIsGroupConversation == true) ||
            (payload.extraIsGroupConversation == true)
        val hasTitleOnlyAmbiguity = !payload.isGroupSummary &&
            !hasExplicitGroupFlag &&
            !payload.conversationTitleRaw.isNullOrBlank()

        val shortcutIdHash = payload.shortcutId?.takeIf { it.isNotBlank() }?.let(::anonymizeIdentifier)
        val tagHash = payload.tag?.takeIf { it.isNotBlank() }?.let(::anonymizeIdentifier)

        val outcome = when {
            payload.isGroupSummary -> WhitelistDryRunOutcome.SKIPPED_UMBRELLA_OR_SUMMARY
            payload.captureStatus == CaptureStatus.SYSTEM_STATUS ||
                payload.captureStatus == CaptureStatus.EMPTY ||
                payload.captureStatus == CaptureStatus.UNSUPPORTED_FORMAT ||
                payload.captureStatus == CaptureStatus.HIDDEN_PREVIEW -> {
                WhitelistDryRunOutcome.IGNORED_NON_CONVERSATION
            }
            hasExplicitGroupFlag -> {
                if (titleMatch.isMatched) {
                    WhitelistDryRunOutcome.MATCHED_APPROVED_GROUP
                } else {
                    WhitelistDryRunOutcome.REJECTED_NON_WHITELISTED_GROUP
                }
            }
            else -> WhitelistDryRunOutcome.REJECTED_DIRECT_OR_PERSONAL_CHAT
        }

        val matchedWithoutExplicitGroupFlag = outcome == WhitelistDryRunOutcome.REJECTED_DIRECT_OR_PERSONAL_CHAT &&
            titleMatch.isMatched

        return WhitelistDryRunEvaluation(
            outcome = outcome,
            titleMatch = titleMatch,
            hasExplicitGroupFlag = hasExplicitGroupFlag,
            hasTitleOnlyGroupAmbiguity = hasTitleOnlyAmbiguity,
            matchedNameWithoutExplicitGroupFlag = matchedWithoutExplicitGroupFlag,
            hasShortcutId = shortcutIdHash != null,
            shortcutIdHash = shortcutIdHash,
            hasTag = tagHash != null,
            tagHash = tagHash,
            messagingStyleIsGroupConversation = payload.messagingStyleIsGroupConversation,
            extraIsGroupConversation = payload.extraIsGroupConversation
        )
    }

    fun emptyGroupBreakdown(): List<ApprovedGroupDryRunCount> =
        entries.map { ApprovedGroupDryRunCount(slot = it.slot, canonicalName = it.canonicalName) }

    fun anonymizeIdentifier(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(12)
    }
}
