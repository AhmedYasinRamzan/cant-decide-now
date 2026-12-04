package com.example

import android.app.Notification
import com.example.data.model.CaptureStatus
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.WhatsAppGroupWhitelist
import com.example.data.model.WhitelistDryRunOutcome
import com.example.data.model.WhitelistMatchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppGroupWhitelistUnitTest {

    private val expectedNineGroups = listOf(
        "NUML CS 6th (Official)",
        "CS /AI (student's) Official Group",
        "Computer Networks ( CS-6 )",
        "Machine Learning (CS-6)",
        "Technical and business writing (CS-6)",
        "Advanced DBMS (CS 6th)",
        "Mobile App development (CS-6)",
        "Analysis of Algorithm (CS-6)",
        "Computer Networks - Lab(CS-6)"
    )

    @Test
    fun `whitelist contains exactly the nine approved group names`() {
        assertEquals(9, WhatsAppGroupWhitelist.entries.size)
        assertEquals(expectedNineGroups, WhatsAppGroupWhitelist.entries.map { it.canonicalName })
        assertEquals((1..9).toList(), WhatsAppGroupWhitelist.entries.map { it.slot })
    }

    @Test
    fun `exact raw matches succeed for all nine approved groups`() {
        expectedNineGroups.forEachIndexed { index, name ->
            val result = WhatsAppGroupWhitelist.match(name)
            assertTrue("Expected match for $name", result.isMatched)
            assertEquals(WhitelistMatchKind.EXACT_RAW, result.matchKind)
            assertEquals(index + 1, result.entry?.slot)
            assertEquals(name, result.entry?.canonicalName)
        }
    }

    @Test
    fun `safe unicode, bidi, apostrophe, dash, case, and whitespace normalization matches without fuzzy matching`() {
        val variants = mapOf(
            "  \u200ENUML\u00A0CS   6th (Official)\u200F " to 1,
            "CS /AI (student\u2019s) Official Group" to 2,
            "Computer\u200B Networks ( CS\u20136 )" to 3,
            "MACHINE LEARNING （CS-6）" to 4,
            "Technical and Business Writing (CS-6)" to 5,
            "\uFEFFAdvanced   DBMS (CS\u202F6th)" to 6,
            "Mobile App Development (CS-6)" to 7,
            "analysis of algorithm (cs-6)" to 8,
            "Computer Networks \u2014 Lab(CS-6)" to 9
        )

        variants.forEach { (candidate, expectedSlot) ->
            val result = WhatsAppGroupWhitelist.match(candidate)
            assertTrue("Expected normalized match for '$candidate'", result.isMatched)
            assertEquals(WhitelistMatchKind.NORMALIZED_EXACT, result.matchKind)
            assertEquals(expectedSlot, result.entry?.slot)
        }
    }

    @Test
    fun `rejects non-whitelisted, partial, substring, and spacing-mismatched names`() {
        val nonMatching = listOf(
            "",
            "   ",
            "\u200E\u200F",
            "Machine Learning",
            "Machine Learning (CS-6) Unofficial",
            "NUML CS 6th",
            "Computer Networks (CS-6)", // spaces inside parens differ from approved "( CS-6 )"
            "Computer Networks - Lab (CS-6)", // extra space before "(CS-6)"
            "CS / AI (student's) Official Group", // extra space after "/"
            "Family Group",
            "WhatsApp",
            "WhatsApp Summary"
        )

        nonMatching.forEach { candidate ->
            val result = WhatsAppGroupWhitelist.match(candidate)
            assertFalse("Must NOT match '$candidate'", result.isMatched)
            assertEquals(WhitelistMatchKind.NONE, result.matchKind)
            assertNull(result.entry)
        }
    }

    @Test
    fun `evaluateDryRun classifies approved groups, non-whitelisted groups, personal chats, summaries, and system notices`() {
        val approved = buildPayload(
            conversationTitleRaw = "Machine Learning (CS-6)",
            messagingStyleIsGroup = true,
            extraIsGroup = true,
            shortcutId = "1203630111@g.us",
            tag = "tag_ml"
        )
        val approvedEval = WhatsAppGroupWhitelist.evaluateDryRun(approved)
        assertEquals(WhitelistDryRunOutcome.MATCHED_APPROVED_GROUP, approvedEval.outcome)
        assertEquals(4, approvedEval.titleMatch.entry?.slot)
        assertTrue(approvedEval.hasExplicitGroupFlag)
        assertTrue(approvedEval.hasShortcutId)
        assertTrue(approvedEval.hasTag)
        assertFalse(approvedEval.hasTitleOnlyGroupAmbiguity)

        val nonWhitelisted = buildPayload(
            conversationTitleRaw = "Hostel Boys Hangout",
            messagingStyleIsGroup = true,
            extraIsGroup = false
        )
        val nonWhitelistedEval = WhatsAppGroupWhitelist.evaluateDryRun(nonWhitelisted)
        assertEquals(WhitelistDryRunOutcome.REJECTED_NON_WHITELISTED_GROUP, nonWhitelistedEval.outcome)
        assertFalse(nonWhitelistedEval.titleMatch.isMatched)

        val directChatWithSameName = buildPayload(
            conversationTitleRaw = "Machine Learning (CS-6)",
            messagingStyleIsGroup = false,
            extraIsGroup = false
        )
        val directEval = WhatsAppGroupWhitelist.evaluateDryRun(directChatWithSameName)
        assertEquals(WhitelistDryRunOutcome.REJECTED_DIRECT_OR_PERSONAL_CHAT, directEval.outcome)
        assertTrue(directEval.matchedNameWithoutExplicitGroupFlag)
        assertTrue(directEval.hasTitleOnlyGroupAmbiguity)

        val summary = buildPayload(
            conversationTitleRaw = null,
            isGroupSummary = true,
            captureStatus = CaptureStatus.SUMMARY_ONLY
        )
        assertEquals(
            WhitelistDryRunOutcome.SKIPPED_UMBRELLA_OR_SUMMARY,
            WhatsAppGroupWhitelist.evaluateDryRun(summary).outcome
        )

        val systemNotice = buildPayload(
            conversationTitleRaw = null,
            captureStatus = CaptureStatus.SYSTEM_STATUS
        )
        assertEquals(
            WhitelistDryRunOutcome.IGNORED_NON_CONVERSATION,
            WhatsAppGroupWhitelist.evaluateDryRun(systemNotice).outcome
        )
    }

    private fun buildPayload(
        conversationTitleRaw: String?,
        messagingStyleIsGroup: Boolean? = null,
        extraIsGroup: Boolean? = null,
        isGroupSummary: Boolean = false,
        captureStatus: CaptureStatus = CaptureStatus.NEW,
        shortcutId: String? = null,
        tag: String? = null
    ): ExtractedNotificationPayload {
        return ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|1|$tag|1000",
            notificationId = 1,
            tag = tag,
            groupKey = "grp",
            groupOrConversationName = conversationTitleRaw ?: "WhatsApp",
            isGroupConversation = (messagingStyleIsGroup == true) || (extraIsGroup == true) || conversationTitleRaw != null,
            isGroupSummary = isGroupSummary,
            postTime = 1_700_000_000_000L,
            category = Notification.CATEGORY_MESSAGE,
            visibility = Notification.VISIBILITY_PUBLIC,
            isHiddenPreview = captureStatus == CaptureStatus.HIDDEN_PREVIEW,
            isMultipleMessages = false,
            isTruncated = false,
            captureStatus = captureStatus,
            messages = emptyList(),
            primarySender = "Ali",
            primaryMessageText = "Test",
            rawExtrasJson = "{}",
            extractionStrategy = "MessagingStyle",
            shortcutId = shortcutId,
            messagingStyleIsGroupConversation = messagingStyleIsGroup,
            extraIsGroupConversation = extraIsGroup,
            conversationTitleRaw = conversationTitleRaw
        )
    }
}
