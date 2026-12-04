package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.data.model.CaptureStatus
import com.example.data.model.ExtractedMessageItem
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.WhatsAppGroupWhitelist
import org.json.JSONArray
import org.json.JSONObject

object WhatsAppNotificationExtractor {

    const val WHATSAPP_PACKAGE = "com.whatsapp"
    private const val SUMMARY_CONVERSATION_LABEL = "WhatsApp Summary"
    private const val SUMMARY_SENDER_LABEL = "Summary"

    private val hiddenPreviewPatterns = listOf(
        Regex("^\\d+\\s+(?:new\\s+)?messages?$", RegexOption.IGNORE_CASE),
        Regex("^new\\s+messages?$", RegexOption.IGNORE_CASE),
        Regex("^\\d+\\s+(?:new\\s+)?messages?\\s+from\\s+\\d+\\s+chats?$", RegexOption.IGNORE_CASE),
        Regex("^contents?\\s+hidden$", RegexOption.IGNORE_CASE),
        Regex("^sensitive\\s+notification\\s+contents?\\s+hidden$", RegexOption.IGNORE_CASE),
        Regex("^notification\\s+content\\s+hidden$", RegexOption.IGNORE_CASE),
        Regex("^you\\s+may\\s+have\\s+new\\s+messages$", RegexOption.IGNORE_CASE)
    )

    private val systemStatusPatterns = listOf(
        Regex("^checking\\s+for\\s+new\\s+messages.*$", RegexOption.IGNORE_CASE),
        Regex("^whatsapp\\s+web\\s+is\\s+currently\\s+active.*$", RegexOption.IGNORE_CASE),
        Regex("^backing\\s+up\\s+messages.*$", RegexOption.IGNORE_CASE),
        Regex("^backup\\s+in\\s+progress.*$", RegexOption.IGNORE_CASE),
        Regex("^restoring\\s+messages.*$", RegexOption.IGNORE_CASE),
        Regex("^finished\\s+backup.*$", RegexOption.IGNORE_CASE)
    )

    fun isWhatsAppNotification(sbn: StatusBarNotification?): Boolean {
        return sbn != null && sbn.packageName == WHATSAPP_PACKAGE
    }

    fun extract(
        sbn: StatusBarNotification,
        hasSiblingChildNotifications: Boolean = false
    ): ExtractedNotificationPayload {
        val notification = sbn.notification
        val extras = notification.extras ?: Bundle.EMPTY

        val extraTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val extraText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val extraBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val extraConversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val extraSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
        val extraSummaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()?.trim()
        val hasExtraIsGroupKey = extras.containsKey(Notification.EXTRA_IS_GROUP_CONVERSATION)
        val extraIsGroupFlag = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val explicitExtraIsGroupFlag: Boolean? = if (hasExtraIsGroupKey) extraIsGroupFlag else null
        val shortcutId = notification.shortcutId?.takeIf { it.isNotBlank() }
        val locusId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            notification.locusId?.id?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val extraTextLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
            ?: emptyList()

        val messagingStyle = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        val messagingStyleIsGroupFlag: Boolean? = messagingStyle?.isGroupConversation

        val styleMessages = extractMessagingStyleMessages(messagingStyle, extras, sbn.postTime)

        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val resolvedConversationTitle = messagingStyle?.conversationTitle?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extraConversationTitle?.takeIf { it.isNotBlank() }

        val hasStructuralMetadata = messagingStyle != null ||
            extraIsGroupFlag ||
            resolvedConversationTitle != null

        val isGroupConversation = if (isGroupSummary) {
            false
        } else if (hasStructuralMetadata) {
            (messagingStyle?.isGroupConversation == true) ||
                extraIsGroupFlag ||
                resolvedConversationTitle != null
        } else {
            false
        }

        val groupOrConversationName = when {
            isGroupSummary && resolvedConversationTitle == null -> SUMMARY_CONVERSATION_LABEL
            resolvedConversationTitle != null -> resolvedConversationTitle
            else -> extraTitle?.takeIf { it.isNotBlank() }
                ?: styleMessages.firstOrNull()?.senderName?.takeIf { it.isNotBlank() }
                ?: extraSubText?.takeIf { it.isNotBlank() }
                ?: "WhatsApp"
        }

        val messages: List<ExtractedMessageItem> = when {
            styleMessages.isNotEmpty() -> {
                val upgradedStyleMessages = upgradeSingleMessagingStyleWithBigText(
                    styleMessages = styleMessages,
                    extraBigText = extraBigText
                )
                upgradedStyleMessages.map { msg ->
                    val resolvedSender = msg.senderName?.takeIf { it.isNotBlank() }
                        ?: resolveFallbackSender(
                            extraTitle = extraTitle,
                            groupName = groupOrConversationName,
                            isGroup = isGroupConversation,
                            isGroupSummary = isGroupSummary
                        )
                    msg.copy(senderName = resolvedSender)
                }
            }
            extraTextLines.isNotEmpty() -> {
                if (isGroupSummary) {
                    extraTextLines.map { line ->
                        parseSummaryTextLineItem(line = line, timestamp = sbn.postTime)
                    }
                } else {
                    extraTextLines.map { line ->
                        parseNonSummaryTextLineItem(
                            line = line,
                            conversationName = groupOrConversationName,
                            fallbackSender = resolveFallbackSender(
                                extraTitle = extraTitle,
                                groupName = groupOrConversationName,
                                isGroup = isGroupConversation,
                                isGroupSummary = isGroupSummary
                            ) ?: extraTitle?.takeIf { it.isNotBlank() },
                            isGroup = isGroupConversation,
                            timestamp = sbn.postTime
                        )
                    }
                }
            }
            else -> {
                val body = selectBestSingleText(extraBigText, extraText, extraSummaryText)
                if (!body.isNullOrBlank()) {
                    val sender = if (isGroupSummary) {
                        SUMMARY_SENDER_LABEL
                    } else {
                        resolveFallbackSender(
                            extraTitle = extraTitle,
                            groupName = groupOrConversationName,
                            isGroup = isGroupConversation,
                            isGroupSummary = isGroupSummary
                        )
                    }
                    listOf(
                        ExtractedMessageItem(
                            senderName = sender,
                            messageText = body,
                            timestamp = notification.`when`.takeIf { it > 0L } ?: sbn.postTime
                        )
                    )
                } else {
                    emptyList()
                }
            }
        }

        val combinedText = when {
            messages.isNotEmpty() -> messages.joinToString("\n") { it.messageText }
            !extraBigText.isNullOrBlank() -> extraBigText
            !extraText.isNullOrBlank() -> extraText
            !extraSummaryText.isNullOrBlank() -> extraSummaryText
            else -> ""
        }

        val isSystemStatus = systemStatusPatterns.any { it.matches(combinedText) } ||
            systemStatusPatterns.any { it.matches(extraTitle.orEmpty()) }

        val matchesHiddenPreviewPattern = hiddenPreviewPatterns.any { it.matches(combinedText) } ||
            (!extraText.isNullOrBlank() && hiddenPreviewPatterns.any { it.matches(extraText) })

        @Suppress("DEPRECATION")
        val hasCustomContentView = notification.contentView != null || notification.bigContentView != null

        val isPrivateWithoutReadableText = combinedText.isBlank() &&
            !hasCustomContentView &&
            (notification.visibility == Notification.VISIBILITY_SECRET ||
                (notification.visibility == Notification.VISIBILITY_PRIVATE && !extraTitle.isNullOrBlank()))

        val isHiddenPreview = !isSystemStatus && (
            matchesHiddenPreviewPattern || isPrivateWithoutReadableText
            )

        val isUnsupportedFormat = !isSystemStatus && !isHiddenPreview &&
            combinedText.isBlank() && hasCustomContentView

        val isEmptyPayload = !isSystemStatus && !isHiddenPreview &&
            !isUnsupportedFormat && combinedText.isBlank()

        val shouldSkipAsRedundantSummary = isGroupSummary &&
            hasSiblingChildNotifications &&
            !isSystemStatus

        val effectiveMessages = if (messages.isEmpty()) {
            val fallbackText = when {
                isSystemStatus -> combinedText.ifBlank { extraTitle ?: "WhatsApp background status" }
                isHiddenPreview -> "[Preview hidden or locked by notification privacy settings]"
                isUnsupportedFormat -> "[Unsupported custom notification layout without readable text extras]"
                else -> "[Empty notification payload without readable text]"
            }
            val fallbackSender = if (isGroupSummary) {
                SUMMARY_SENDER_LABEL
            } else {
                resolveFallbackSender(
                    extraTitle = extraTitle,
                    groupName = groupOrConversationName,
                    isGroup = isGroupConversation,
                    isGroupSummary = isGroupSummary
                )
            }
            listOf(
                ExtractedMessageItem(
                    senderName = fallbackSender,
                    messageText = fallbackText,
                    timestamp = sbn.postTime
                )
            )
        } else {
            messages
        }

        val isMultipleMessages = effectiveMessages.size > 1
        val hasShorterSingleMessagingStyleThanBigText = styleMessages.size == 1 &&
            !extraBigText.isNullOrBlank() &&
            extraBigText.length > effectiveMessages[0].messageText.length
        val isTruncated = !isSystemStatus && !isHiddenPreview && !isEmptyPayload && !isUnsupportedFormat && (
            effectiveMessages.any { looksTruncated(it.messageText) } ||
                hasShorterSingleMessagingStyleThanBigText
            )

        val status = when {
            isSystemStatus -> CaptureStatus.SYSTEM_STATUS
            isHiddenPreview -> CaptureStatus.HIDDEN_PREVIEW
            isUnsupportedFormat -> CaptureStatus.UNSUPPORTED_FORMAT
            isEmptyPayload -> CaptureStatus.EMPTY
            isGroupSummary -> CaptureStatus.SUMMARY_ONLY
            isTruncated -> CaptureStatus.TRUNCATED
            isMultipleMessages -> CaptureStatus.MULTI_MESSAGE
            else -> CaptureStatus.NEW
        }

        val sourceStrategy = when {
            messagingStyle?.messages?.isNotEmpty() == true -> "MessagingStyle"
            styleMessages.isNotEmpty() -> "EXTRA_MESSAGES"
            extraTextLines.isNotEmpty() -> "EXTRA_TEXT_LINES"
            !extraBigText.isNullOrBlank() && (extraText.isNullOrBlank() || extraBigText.length >= extraText.length) -> "EXTRA_BIG_TEXT"
            !extraText.isNullOrBlank() -> "EXTRA_TEXT"
            !extraSummaryText.isNullOrBlank() -> "EXTRA_SUMMARY_TEXT"
            else -> "NONE"
        }

        val primarySender = effectiveMessages.lastOrNull()?.senderName
            ?: if (isGroupSummary) {
                SUMMARY_SENDER_LABEL
            } else {
                resolveFallbackSender(
                    extraTitle = extraTitle,
                    groupName = groupOrConversationName,
                    isGroup = isGroupConversation,
                    isGroupSummary = isGroupSummary
                )
            }

        val primaryMessageText = effectiveMessages.lastOrNull()?.messageText.orEmpty()

        val basePayload = ExtractedNotificationPayload(
            packageName = sbn.packageName,
            notificationKey = sbn.key,
            notificationId = sbn.id,
            tag = sbn.tag,
            groupKey = sbn.groupKey,
            groupOrConversationName = groupOrConversationName,
            isGroupConversation = isGroupConversation,
            isGroupSummary = isGroupSummary,
            postTime = sbn.postTime,
            category = notification.category,
            visibility = notification.visibility,
            isHiddenPreview = isHiddenPreview,
            isMultipleMessages = isMultipleMessages,
            isTruncated = isTruncated,
            captureStatus = status,
            messages = effectiveMessages,
            primarySender = primarySender,
            primaryMessageText = primaryMessageText,
            rawExtrasJson = "",
            shouldSkipAsRedundantSummary = shouldSkipAsRedundantSummary,
            extractionStrategy = sourceStrategy,
            shortcutId = shortcutId,
            locusId = locusId,
            messagingStyleIsGroupConversation = messagingStyleIsGroupFlag,
            extraIsGroupConversation = explicitExtraIsGroupFlag,
            conversationTitleRaw = resolvedConversationTitle
        )

        val dryRunEvaluation = WhatsAppGroupWhitelist.evaluateDryRun(basePayload)

        val rawJson = buildRawExtrasJson(
            sbn = sbn,
            notification = notification,
            extras = extras,
            messagingStyle = messagingStyle,
            extractedMessages = effectiveMessages,
            hasSiblingChildNotifications = hasSiblingChildNotifications,
            shouldSkipAsRedundantSummary = shouldSkipAsRedundantSummary,
            captureStatus = status,
            sourceStrategy = sourceStrategy,
            hasCustomContentView = hasCustomContentView,
            isTruncated = isTruncated,
            shortcutId = shortcutId,
            locusId = locusId,
            explicitExtraIsGroupFlag = explicitExtraIsGroupFlag,
            extraConversationTitlePresent = !extraConversationTitle.isNullOrBlank(),
            derivedIsGroupConversation = isGroupConversation,
            dryRunEvaluation = dryRunEvaluation
        )

        return basePayload.copy(rawExtrasJson = rawJson)
    }

    private fun extractMessagingStyleMessages(
        messagingStyle: NotificationCompat.MessagingStyle?,
        extras: Bundle,
        fallbackTimestamp: Long
    ): List<ExtractedMessageItem> {
        val compatMessages = messagingStyle?.messages.orEmpty()
        if (compatMessages.isNotEmpty()) {
            return compatMessages.mapNotNull { msg ->
                val text = msg.text?.toString()?.trim().orEmpty()
                val mime = msg.dataMimeType?.takeIf { it.isNotBlank() }
                val finalBody = when {
                    text.isNotBlank() && mime != null -> "$text [Attachment: $mime]"
                    text.isNotBlank() -> text
                    mime != null -> "[Attachment: $mime]"
                    else -> null
                } ?: return@mapNotNull null

                ExtractedMessageItem(
                    senderName = msg.person?.name?.toString()?.trim(),
                    messageText = finalBody,
                    timestamp = msg.timestamp.takeIf { it > 0L } ?: fallbackTimestamp,
                    mimeType = mime,
                    fromMessagingStyle = true
                )
            }
        }

        // Fallback direct inspection of EXTRA_MESSAGES Bundle array
        val rawBundles = getParcelableArrayCompat(extras, Notification.EXTRA_MESSAGES)
            ?.filterIsInstance<Bundle>()
            ?: return emptyList()

        return rawBundles.mapNotNull { bundle ->
            val text = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            val sender = extractSenderFromMessageBundle(bundle)
            val ts = bundle.getLong("time", fallbackTimestamp).takeIf { it > 0L } ?: fallbackTimestamp
            val mime = bundle.getString("type")?.takeIf { it.isNotBlank() }
            val finalBody = when {
                text.isNotBlank() && mime != null -> "$text [Attachment: $mime]"
                text.isNotBlank() -> text
                mime != null -> "[Attachment: $mime]"
                else -> null
            } ?: return@mapNotNull null

            ExtractedMessageItem(
                senderName = sender,
                messageText = finalBody,
                timestamp = ts,
                mimeType = mime,
                fromMessagingStyle = true
            )
        }
    }

    private fun extractSenderFromMessageBundle(bundle: Bundle): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val person = getParcelableCompat(bundle, "sender_person", Person::class.java)
            val name = person?.name?.toString()?.trim()
            if (!name.isNullOrBlank()) return name
        }
        return bundle.getCharSequence("sender")?.toString()?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseSummaryTextLineItem(
        line: String,
        timestamp: Long
    ): ExtractedMessageItem {
        val parts = line.split(": ")
        if (parts.size == 3) {
            val group = parts[0].trim()
            val sender = parts[1].trim()
            val body = parts[2].trim()
            if (group.isNotBlank() && sender.isNotBlank() && body.isNotBlank() &&
                !group.all { it.isDigit() } && !sender.all { it.isDigit() }
            ) {
                return ExtractedMessageItem(
                    senderName = sender,
                    messageText = body,
                    timestamp = timestamp,
                    groupOrConversationName = group,
                    isGroupConversation = true
                )
            }
        } else if (parts.size == 2) {
            val left = parts[0].trim()
            val right = parts[1].trim()
            // Only map "Contact: Message" when the left segment does not contain ambiguous " @ " markers.
            if (left.isNotBlank() && right.isNotBlank() &&
                !left.all { it.isDigit() } && !left.contains(" @ ")
            ) {
                return ExtractedMessageItem(
                    senderName = left,
                    messageText = right,
                    timestamp = timestamp,
                    groupOrConversationName = left,
                    isGroupConversation = false
                )
            }
        }

        return ExtractedMessageItem(
            senderName = SUMMARY_SENDER_LABEL,
            messageText = line,
            timestamp = timestamp,
            groupOrConversationName = SUMMARY_CONVERSATION_LABEL,
            isGroupConversation = false
        )
    }

    private fun parseNonSummaryTextLineItem(
        line: String,
        conversationName: String,
        fallbackSender: String?,
        isGroup: Boolean,
        timestamp: Long
    ): ExtractedMessageItem {
        if (conversationName.isNotBlank() && line.startsWith("$conversationName: ")) {
            val remainder = line.removePrefix("$conversationName: ").trim()
            if (isGroup) {
                val nestedColon = remainder.indexOf(": ")
                if (nestedColon in 1..60) {
                    val sender = remainder.substring(0, nestedColon).trim()
                    val body = remainder.substring(nestedColon + 2).trim()
                    if (sender.isNotBlank() && body.isNotBlank() && !sender.all { it.isDigit() }) {
                        return ExtractedMessageItem(senderName = sender, messageText = body, timestamp = timestamp)
                    }
                }
            } else if (remainder.isNotBlank()) {
                return ExtractedMessageItem(senderName = conversationName, messageText = remainder, timestamp = timestamp)
            }
        }

        val colonIndex = line.indexOf(": ")
        if (colonIndex in 1..60) {
            val left = line.substring(0, colonIndex).trim()
            val right = line.substring(colonIndex + 2).trim()

            if (isGroup) {
                if (!left.all { it.isDigit() } && right.isNotBlank()) {
                    return ExtractedMessageItem(senderName = left, messageText = right, timestamp = timestamp)
                }
            } else {
                if ((left == conversationName || left == fallbackSender) && right.isNotBlank()) {
                    return ExtractedMessageItem(senderName = left, messageText = right, timestamp = timestamp)
                }
            }
        }
        return ExtractedMessageItem(senderName = fallbackSender, messageText = line, timestamp = timestamp)
    }

    private fun upgradeSingleMessagingStyleWithBigText(
        styleMessages: List<ExtractedMessageItem>,
        extraBigText: String?
    ): List<ExtractedMessageItem> {
        if (styleMessages.size != 1 || extraBigText.isNullOrBlank()) {
            return styleMessages
        }
        val single = styleMessages[0]
        if (single.mimeType != null || extraBigText.length <= single.messageText.length) {
            return styleMessages
        }

        val cleanPrefix = stripTrailingEllipsis(single.messageText)
        val upgradedBody: String? = when {
            cleanPrefix.isNotBlank() && extraBigText.startsWith(cleanPrefix) -> extraBigText
            !single.senderName.isNullOrBlank() && extraBigText.startsWith("${single.senderName}: ") -> {
                val stripped = extraBigText.removePrefix("${single.senderName}: ").trim()
                if (stripped.length > single.messageText.length &&
                    (cleanPrefix.isBlank() || stripped.startsWith(cleanPrefix))
                ) {
                    stripped
                } else {
                    null
                }
            }
            else -> null
        }

        return if (upgradedBody != null) {
            listOf(single.copy(messageText = upgradedBody))
        } else {
            styleMessages
        }
    }

    private fun stripTrailingEllipsis(text: String): String {
        return text.trimEnd()
            .removeSuffix("...")
            .removeSuffix("…")
            .trim()
    }

    private fun looksTruncated(text: String): Boolean {
        val trimmed = text.trimEnd()
        return trimmed.endsWith("...") || trimmed.endsWith("…")
    }

    private fun selectBestSingleText(
        bigText: String?,
        text: String?,
        summaryText: String?
    ): String? {
        return when {
            !bigText.isNullOrBlank() && (text.isNullOrBlank() || bigText.length >= text.length) -> bigText
            !text.isNullOrBlank() -> text
            !summaryText.isNullOrBlank() -> summaryText
            else -> null
        }
    }

    private fun resolveFallbackSender(
        extraTitle: String?,
        groupName: String,
        isGroup: Boolean,
        isGroupSummary: Boolean
    ): String? {
        if (isGroupSummary) return SUMMARY_SENDER_LABEL
        val title = extraTitle?.takeIf { it.isNotBlank() } ?: return null
        if (!isGroup) {
            return title
        }
        if (title == groupName) return null
        if (title.startsWith("$groupName: ")) {
            return title.removePrefix("$groupName: ").trim().takeIf { it.isNotBlank() }
        }
        if (title.endsWith(" @ $groupName")) {
            return title.removeSuffix(" @ $groupName").trim().takeIf { it.isNotBlank() }
        }
        return title
    }

    private fun buildRawExtrasJson(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        messagingStyle: NotificationCompat.MessagingStyle?,
        extractedMessages: List<ExtractedMessageItem>,
        hasSiblingChildNotifications: Boolean,
        shouldSkipAsRedundantSummary: Boolean,
        captureStatus: CaptureStatus,
        sourceStrategy: String,
        hasCustomContentView: Boolean,
        isTruncated: Boolean,
        shortcutId: String?,
        locusId: String?,
        explicitExtraIsGroupFlag: Boolean?,
        extraConversationTitlePresent: Boolean,
        derivedIsGroupConversation: Boolean,
        dryRunEvaluation: com.example.data.model.WhitelistDryRunEvaluation
    ): String {
        val root = JSONObject()

        val meta = JSONObject().apply {
            put("packageName", sbn.packageName)
            put("key", sbn.key)
            put("id", sbn.id)
            put("tag", sbn.tag ?: JSONObject.NULL)
            put("groupKey", sbn.groupKey ?: JSONObject.NULL)
            put("shortcutId", shortcutId ?: JSONObject.NULL)
            put("locusId", locusId ?: JSONObject.NULL)
            put("postTime", sbn.postTime)
            put("when", notification.`when`)
            put("category", notification.category ?: JSONObject.NULL)
            put("visibility", visibilityLabel(notification.visibility))
            put("flags", notification.flags)
            put("isGroupSummary", (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0)
            put("hasSiblingChildNotifications", hasSiblingChildNotifications)
            put("shouldSkipAsRedundantSummary", shouldSkipAsRedundantSummary)
            put("channelId", notification.channelId ?: JSONObject.NULL)
        }
        root.put("notificationMeta", meta)

        val diagnosticsObj = JSONObject().apply {
            put("captureStatus", captureStatus.name)
            put("sourceStrategy", sourceStrategy)
            put("hasMessagingStyle", messagingStyle != null)
            put("messagingStyleIsGroupConversation", messagingStyle?.isGroupConversation ?: JSONObject.NULL)
            put("extraIsGroupConversation", explicitExtraIsGroupFlag ?: JSONObject.NULL)
            put("extraConversationTitlePresent", extraConversationTitlePresent)
            put("derivedIsGroupConversation", derivedIsGroupConversation)
            put("hasExtraMessages", extras.containsKey(Notification.EXTRA_MESSAGES))
            put("hasBigText", extras.containsKey(Notification.EXTRA_BIG_TEXT))
            put("hasTextLines", extras.containsKey(Notification.EXTRA_TEXT_LINES))
            put("hasCustomContentView", hasCustomContentView)
            put("isTruncated", isTruncated)
            put(
                "whitelistDryRun",
                JSONObject().apply {
                    put("outcome", dryRunEvaluation.outcome.name)
                    put("matchKind", dryRunEvaluation.titleMatch.matchKind.name)
                    put("whitelistSlot", dryRunEvaluation.titleMatch.entry?.slot ?: JSONObject.NULL)
                    put("hasExplicitGroupFlag", dryRunEvaluation.hasExplicitGroupFlag)
                    put("hasTitleOnlyGroupAmbiguity", dryRunEvaluation.hasTitleOnlyGroupAmbiguity)
                    put("matchedNameWithoutExplicitGroupFlag", dryRunEvaluation.matchedNameWithoutExplicitGroupFlag)
                }
            )
        }
        root.put("extractionDiagnostics", diagnosticsObj)

        val styleObj = JSONObject().apply {
            put("hasMessagingStyle", messagingStyle != null)
            put("conversationTitle", messagingStyle?.conversationTitle?.toString() ?: JSONObject.NULL)
            put("isGroupConversation", messagingStyle?.isGroupConversation ?: false)
            put("selfDisplayName", messagingStyle?.user?.name?.toString() ?: JSONObject.NULL)
            val msgsArray = JSONArray()
            extractedMessages.forEach { msg ->
                msgsArray.put(
                    JSONObject().apply {
                        put("sender", msg.senderName ?: JSONObject.NULL)
                        put("text", msg.messageText)
                        put("timestamp", msg.timestamp)
                        put("mimeType", msg.mimeType ?: JSONObject.NULL)
                        put("fromMessagingStyle", msg.fromMessagingStyle)
                        put("groupOrConversationName", msg.groupOrConversationName ?: JSONObject.NULL)
                    }
                )
            }
            put("extractedMessages", msgsArray)
        }
        root.put("messagingStyle", styleObj)

        val extrasObj = JSONObject()
        runCatching {
            for (key in extras.keySet().sorted()) {
                @Suppress("DEPRECATION")
                val value = runCatching { extras.get(key) }.getOrElse { ex ->
                    "<Error reading extra: ${ex.javaClass.simpleName}>"
                }
                extrasObj.put(key, serializeExtraValue(value))
            }
        }.onFailure { err ->
            extrasObj.put("_extrasIterationError", err.javaClass.simpleName)
        }
        root.put("rawExtras", extrasObj)

        return root.toString(2)
    }

    private fun serializeExtraValue(value: Any?): Any {
        return when (value) {
            null -> JSONObject.NULL
            is CharSequence -> value.toString()
            is Number, is Boolean -> value
            is Array<*> -> JSONArray().apply {
                value.forEach { item -> put(serializeExtraValue(item)) }
            }
            is Collection<*> -> JSONArray().apply {
                value.forEach { item -> put(serializeExtraValue(item)) }
            }
            is Bundle -> JSONObject().apply {
                runCatching {
                    for (k in value.keySet().sorted()) {
                        @Suppress("DEPRECATION")
                        put(k, serializeExtraValue(runCatching { value.get(k) }.getOrNull()))
                    }
                }
            }
            is Bitmap, is Icon, is RemoteViews, is PendingIntent -> "<${value.javaClass.simpleName}>"
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && value is Person) {
                    JSONObject().apply {
                        put("name", value.name?.toString() ?: JSONObject.NULL)
                        put("key", value.key ?: JSONObject.NULL)
                        put("uri", value.uri ?: JSONObject.NULL)
                        put("isBot", value.isBot)
                        put("isImportant", value.isImportant)
                    }
                } else {
                    value.toString()
                }
            }
        }
    }

    private fun visibilityLabel(visibility: Int): String = when (visibility) {
        Notification.VISIBILITY_PUBLIC -> "PUBLIC (1)"
        Notification.VISIBILITY_PRIVATE -> "PRIVATE (0)"
        Notification.VISIBILITY_SECRET -> "SECRET (-1)"
        else -> "UNKNOWN ($visibility)"
    }

    @Suppress("DEPRECATION")
    private fun getParcelableArrayCompat(bundle: Bundle, key: String): Array<out Parcelable>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelableArray(key, Parcelable::class.java)
        } else {
            bundle.getParcelableArray(key)
        }
    }

    @Suppress("DEPRECATION")
    private fun <T : Parcelable> getParcelableCompat(bundle: Bundle, key: String, clazz: Class<T>): T? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable(key, clazz)
        } else {
            bundle.getParcelable(key)
        }
    }
}
