package com.example.data.model

import android.app.Notification

data class GroupDiscoveryCandidate(
    val normalizedName: String,
    val displayName: String,
    val shortcutIdHash: String?,
    val tagHash: String?
)

enum class GroupDiscoveryRejectionReason {
    SUMMARY_NOTIFICATION,
    NON_CONVERSATION_STATUS,
    CALL_NOTIFICATION,
    MISSING_EXPLICIT_GROUP_METADATA,
    GENERIC_OR_BLANK_TITLE
}

sealed class GroupDiscoveryResult {
    data class Discovered(val candidate: GroupDiscoveryCandidate) : GroupDiscoveryResult()
    data class Rejected(val reason: GroupDiscoveryRejectionReason) : GroupDiscoveryResult()
}

object WhatsAppGroupDiscovery {

    private val invisibleFormatCharsRegex = Regex("\\p{Cf}+")
    private val whitespaceRunRegex = Regex("[\\s\\p{Zs}]+")

    private val ignoredGenericTitles = setOf(
        "whatsapp",
        "whatsapp summary",
        "summary",
        "you"
    )

    private val callTitlePatterns = listOf(
        Regex("^(?:incoming|ongoing|missed)\\s+(?:voice|video|group)?\\s*call.*$", RegexOption.IGNORE_CASE),
        Regex("^whatsapp\\s+(?:voice|video)\\s+call.*$", RegexOption.IGNORE_CASE)
    )

    private val ignoredCategories = setOf(
        Notification.CATEGORY_CALL,
        "missed_call",
        Notification.CATEGORY_PROGRESS,
        Notification.CATEGORY_SYSTEM,
        Notification.CATEGORY_SERVICE,
        Notification.CATEGORY_STATUS
    )

    fun sanitizeDisplayName(rawTitle: String?): String {
        if (rawTitle.isNullOrBlank()) return ""
        val withoutInvisible = invisibleFormatCharsRegex.replace(rawTitle, "")
        return whitespaceRunRegex.replace(withoutInvisible, " ").trim()
    }

    fun evaluateCandidate(payload: ExtractedNotificationPayload): GroupDiscoveryResult {
        if (payload.isGroupSummary || payload.shouldSkipAsRedundantSummary) {
            return GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.SUMMARY_NOTIFICATION)
        }

        if (payload.captureStatus == CaptureStatus.SYSTEM_STATUS ||
            payload.captureStatus == CaptureStatus.EMPTY ||
            payload.captureStatus == CaptureStatus.UNSUPPORTED_FORMAT ||
            payload.captureStatus == CaptureStatus.HIDDEN_PREVIEW
        ) {
            return GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.NON_CONVERSATION_STATUS)
        }

        val normalizedCategory = payload.category?.trim()?.lowercase().orEmpty()
        if (normalizedCategory.isNotEmpty() && normalizedCategory in ignoredCategories) {
            return GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.CALL_NOTIFICATION)
        }

        // Require explicit group conversation signals so 1-on-1 personal chats are never
        // promoted into discovered groups merely by title heuristics.
        val hasExplicitGroupFlag = (payload.messagingStyleIsGroupConversation == true) ||
            (payload.extraIsGroupConversation == true)
        if (!hasExplicitGroupFlag) {
            return GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.MISSING_EXPLICIT_GROUP_METADATA)
        }

        val rawTitle = payload.conversationTitleRaw?.takeIf { it.isNotBlank() }
            ?: payload.groupOrConversationName.takeIf { it.isNotBlank() }
        val displayName = sanitizeDisplayName(rawTitle)
        val normalizedName = WhatsAppGroupWhitelist.normalizeGroupTitle(displayName)

        if (displayName.isEmpty() ||
            normalizedName.isEmpty() ||
            normalizedName in ignoredGenericTitles ||
            callTitlePatterns.any { it.matches(displayName) }
        ) {
            return GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.GENERIC_OR_BLANK_TITLE)
        }

        val shortcutIdHash = payload.shortcutId?.takeIf { it.isNotBlank() }?.let(WhatsAppGroupWhitelist::anonymizeIdentifier)
        val tagHash = payload.tag?.takeIf { it.isNotBlank() }?.let(WhatsAppGroupWhitelist::anonymizeIdentifier)

        return GroupDiscoveryResult.Discovered(
            GroupDiscoveryCandidate(
                normalizedName = normalizedName,
                displayName = displayName,
                shortcutIdHash = shortcutIdHash,
                tagHash = tagHash
            )
        )
    }
}
