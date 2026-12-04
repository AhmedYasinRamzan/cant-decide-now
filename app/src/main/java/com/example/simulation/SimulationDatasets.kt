package com.example.simulation

import android.app.Notification
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicReviewReason
import com.example.data.model.CaptureStatus
import com.example.data.model.DueDateKind
import com.example.data.model.ExtractedMessageItem
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.SourceRelationType
import java.time.ZonedDateTime
import kotlin.random.Random

object SimulationDatasets {

    const val DEFAULT_TIMEZONE_ID: String = "Asia/Karachi"

    // Fixed anchor: Friday, 2026-12-04 10:00 Asia/Karachi
    val DEFAULT_ANCHOR_MS: Long =
        ZonedDateTime.parse("2026-12-04T10:00:00+05:00[Asia/Karachi]").toInstant().toEpochMilli()

    fun allPredefinedScenarios(): List<SimulationScenario> = listOf(
        scenario1AllNineCategories(),
        scenario2PrecisionNoiseAndMixedLanguage(),
        scenario3DatesTimesAmbiguousAndTruncated(),
        scenario4MultiItemBundlesAndOrphanCleanup(),
        scenario5FollowUpsDedupAndEditProtection(),
        scenario6GroupGatingMutedDmAndCalls()
    )

    fun scenario1AllNineCategories(): SimulationScenario {
        val t0 = DEFAULT_ANCHOR_MS
        val osGroup = "CS-301 Operating Systems"
        val mlGroup = "CS-302 Machine Learning"
        val algoGroup = "CS-305 Algorithms"

        return SimulationScenario(
            id = "s1_all_nine_categories",
            title = "1. All 9 Academic Categories & Task/Info Split",
            description = "Verifies assignments, quizzes, exams, presentations, projects (actionable) vs. announcements, resources, cancellations, and standalone deadline changes (informational).",
            anchorTimestampMs = t0,
            timezoneId = DEFAULT_TIMEZONE_ID,
            selectedGroups = listOf(osGroup, mlGroup, algoGroup),
            steps = listOf(
                SimulationStep.PostNotification(
                    label = "Assignment with explicit date & time",
                    payload = groupMessage(101, osGroup, "Dr. Tariq", "Assignment 3 uploaded on LMS, submit before 18 Dec 11:59 PM", t0)
                ),
                SimulationStep.PostNotification(
                    label = "Quiz tomorrow with time",
                    payload = groupMessage(102, mlGroup, "Prof. Sara", "Quiz 2 tomorrow at 9:30 AM from Chapter 4", t0 + 10_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Exam datesheet image without date in text",
                    payload = groupMessage(103, osGroup, "CR Hamza", "Midterm exam datesheet attached [Attachment: image/jpeg]", t0 + 20_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Presentation with date only",
                    payload = groupMessage(104, algoGroup, "Dr. Umar", "Project presentations will start on 20 Dec", t0 + 30_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Semester project proposal",
                    payload = groupMessage(105, mlGroup, "Prof. Sara", "Semester project proposal due 22 Dec", t0 + 40_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Online class announcement",
                    payload = groupMessage(106, osGroup, "Dr. Tariq", "Tomorrow's lecture will be online on Zoom at 10 AM", t0 + 50_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Google Slides & PDF resources",
                    payload = groupMessage(107, algoGroup, "TA Zainab", "Lecture 7 slides: https://docs.google.com/presentation/d/sim_slides_7", t0 + 60_000L)
                ),
                SimulationStep.PostNotification(
                    label = "PDF document filename resource",
                    payload = groupMessage(108, mlGroup, "TA Bilal", "📄 Week7_GradientDescent_Notes.pdf", t0 + 70_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Standalone lab cancellation",
                    payload = groupMessage(109, osGroup, "Lab Instructor", "Today's lab is off", t0 + 80_000L)
                ),
                SimulationStep.PostNotification(
                    label = "Standalone deadline change with no prior matching task",
                    payload = groupMessage(110, algoGroup, "Dr. Umar", "Lab 5 deadline extended to 24 Dec", t0 + 90_000L)
                )
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion("s1_assign", "Assignment 3", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-18", expectedDueTimeLocal = "23:59", expectedDueDateKind = DueDateKind.DATE_AND_TIME, expectedNeedsReview = false),
                ExpectedAcademicItemAssertion("s1_quiz", "Quiz 2", AcademicItemType.QUIZ, true, checkDueDate = true, expectedDueDateLocal = "2026-12-05", expectedDueTimeLocal = "09:30", expectedDueDateKind = DueDateKind.DATE_AND_TIME, expectedNeedsReview = false),
                ExpectedAcademicItemAssertion("s1_exam", "Midterm exam", AcademicItemType.EXAM, true, checkDueDate = true, expectedDueDateLocal = null, expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.NONE, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.MISSING_DUE_DATE),
                ExpectedAcademicItemAssertion("s1_pres", "Project presentations", AcademicItemType.PRESENTATION, true, checkDueDate = true, expectedDueDateLocal = "2026-12-20", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedNeedsReview = false),
                ExpectedAcademicItemAssertion("s1_proj", "Semester project", AcademicItemType.PROJECT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-22", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedNeedsReview = false),
                ExpectedAcademicItemAssertion("s1_ann", "Zoom", AcademicItemType.ANNOUNCEMENT, false),
                ExpectedAcademicItemAssertion("s1_res_url", "Lecture 7 slides", AcademicItemType.RESOURCE, false),
                ExpectedAcademicItemAssertion("s1_res_pdf", "Week7_GradientDescent_Notes.pdf", AcademicItemType.RESOURCE, false),
                ExpectedAcademicItemAssertion("s1_cancel", "lab is off", AcademicItemType.CANCELLATION, false, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.AMBIGUOUS_UPDATE_TARGET),
                ExpectedAcademicItemAssertion("s1_dl_chg", "Lab 5 deadline extended", AcademicItemType.DEADLINE_CHANGE, false, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.AMBIGUOUS_UPDATE_TARGET)
            ),
            expectedTotalAcademicItems = 10
        )
    }

    fun scenario2PrecisionNoiseAndMixedLanguage(): SimulationScenario {
        val t0 = DEFAULT_ANCHOR_MS
        val group = "CS-304 Computer Networks"

        return SimulationScenario(
            id = "s2_precision_noise_mixed",
            title = "2. Precision, Noise & Mixed English/Roman Urdu",
            description = "Tests that casual student chatter, English/Roman Urdu questions, stickers, voice notes, deleted placeholders, and non-academic polls are rejected while academic polls stay non-actionable + review-flagged.",
            anchorTimestampMs = t0,
            timezoneId = DEFAULT_TIMEZONE_ID,
            selectedGroups = listOf(group),
            steps = listOf(
                SimulationStep.PostNotification("Short ok", groupMessage(201, group, "Student A", "ok", t0)),
                SimulationStep.PostNotification("Short thanks", groupMessage(202, group, "Student B", "thanks", t0 + 1_000L)),
                SimulationStep.PostNotification("English student question", groupMessage(203, group, "Student C", "Did anyone submit Assignment 2?", t0 + 2_000L)),
                SimulationStep.PostNotification("Roman Urdu assignment question", groupMessage(204, group, "Student D", "Sir assignment kab submit krni hai?", t0 + 3_000L)),
                SimulationStep.PostNotification("Roman Urdu slides request", groupMessage(205, group, "Student E", "Kisi ke pass lecture slides hain?", t0 + 4_000L)),
                SimulationStep.PostNotification("Sticker only", groupMessage(206, group, "Student F", "[Attachment: image/webp]", t0 + 5_000L)),
                SimulationStep.PostNotification("Voice note only", groupMessage(207, group, "Student G", "[Attachment: audio/ogg; codecs=opus]", t0 + 6_000L)),
                SimulationStep.PostNotification("Deleted placeholder", groupMessage(208, group, "Student H", "This message was deleted", t0 + 7_000L)),
                SimulationStep.PostNotification("Non-academic poll", groupMessage(209, group, "CR Ali", "📊 Poll: Cricket match on Saturday or Sunday?", t0 + 8_000L)),
                SimulationStep.PostNotification("Academic poll (must NOT become finalized task)", groupMessage(210, group, "CR Ali", "📊 Poll: Should we hold Quiz 2 on Tuesday or Thursday?", t0 + 9_000L)),
                SimulationStep.PostNotification("Actual lecturer assignment", groupMessage(211, group, "Dr. Kamran", "Assignment 2 posted on Classroom, due 16 Dec", t0 + 10_000L))
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion("s2_poll", "Quiz 2 on Tuesday", AcademicItemType.ANNOUNCEMENT, false, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.UNCERTAIN_CLASSIFICATION),
                ExpectedAcademicItemAssertion("s2_assign", "Assignment 2 posted", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-16", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedNeedsReview = false)
            ),
            expectedTotalAcademicItems = 2,
            forbiddenTitleSubstrings = listOf("Did anyone", "kab submit", "Kisi ke pass", "Cricket match", "This message was deleted", "image/webp", "audio/ogg")
        )
    }

    fun scenario3DatesTimesAmbiguousAndTruncated(): SimulationScenario {
        val t0 = DEFAULT_ANCHOR_MS // Friday, 2026-12-04
        val group = "CS-306 Software Engineering"

        return SimulationScenario(
            id = "s3_dates_ambiguous_truncated",
            title = "3. Dates, Optional Times, Ambiguity & Truncation",
            description = "Verifies civil date-only storage without fabricated times, explicit time parsing, ambiguous weekday/numeric/relative review flags, and truncated notification review flagging.",
            anchorTimestampMs = t0,
            timezoneId = DEFAULT_TIMEZONE_ID,
            selectedGroups = listOf(group),
            steps = listOf(
                SimulationStep.PostNotification("Date-only explicit", groupMessage(301, group, "Dr. Nadia", "Assignment 1 due 18 Dec", t0)),
                SimulationStep.PostNotification("Tomorrow + explicit time", groupMessage(302, group, "Dr. Nadia", "Quiz 1 tomorrow at 9:30 AM", t0 + 5_000L)),
                SimulationStep.PostNotification("Same-weekday ambiguity (Friday on Friday)", groupMessage(303, group, "Dr. Nadia", "Quiz 2 on Friday", t0 + 10_000L)),
                SimulationStep.PostNotification("Next weekday ambiguity", groupMessage(304, group, "Dr. Nadia", "Assignment 2 due next Monday", t0 + 15_000L)),
                SimulationStep.PostNotification("Ambiguous numeric date 04/05", groupMessage(305, group, "Dr. Nadia", "Assignment 3 due 04/05/2026", t0 + 20_000L)),
                SimulationStep.PostNotification("Vague next week", groupMessage(306, group, "Dr. Nadia", "Assignment 4 due next week", t0 + 25_000L)),
                SimulationStep.PostNotification("Truncated message", groupMessage(307, group, "Dr. Nadia", "Assignment 5 due 19 Dec: implement the distributed...", t0 + 30_000L, isTruncated = true))
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion("s3_d1", "Assignment 1", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-18", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedNeedsReview = false),
                ExpectedAcademicItemAssertion("s3_d2", "Quiz 1", AcademicItemType.QUIZ, true, checkDueDate = true, expectedDueDateLocal = "2026-12-05", expectedDueTimeLocal = "09:30", expectedDueDateKind = DueDateKind.DATE_AND_TIME, expectedNeedsReview = false),
                ExpectedAcademicItemAssertion("s3_d3", "Quiz 2", AcademicItemType.QUIZ, true, checkDueDate = true, expectedDueDateLocal = null, expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.AMBIGUOUS_WEEKDAY),
                ExpectedAcademicItemAssertion("s3_d4", "Assignment 2", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = null, expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.AMBIGUOUS_WEEKDAY),
                ExpectedAcademicItemAssertion("s3_d5", "Assignment 3", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = null, expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE),
                ExpectedAcademicItemAssertion("s3_d6", "Assignment 4", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = null, expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.AMBIGUOUS_TEXT_ONLY, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE),
                ExpectedAcademicItemAssertion("s3_d7", "Assignment 5", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-19", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedNeedsReview = true, expectedReviewReason = AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE)
            ),
            expectedTotalAcademicItems = 7
        )
    }

    fun scenario4MultiItemBundlesAndOrphanCleanup(): SimulationScenario {
        val t0 = DEFAULT_ANCHOR_MS
        val group = "CS-307 Distributed Systems"

        val bundledPayload = ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|402|tag_bundle_402|1000",
            notificationId = 402,
            tag = "tag_bundle_402",
            groupKey = "gk_402",
            groupOrConversationName = group,
            isGroupConversation = true,
            isGroupSummary = false,
            postTime = t0 + 30_000L,
            category = Notification.CATEGORY_MESSAGE,
            visibility = Notification.VISIBILITY_PRIVATE,
            isHiddenPreview = false,
            isMultipleMessages = true,
            isTruncated = false,
            captureStatus = CaptureStatus.MULTI_MESSAGE,
            messages = listOf(
                ExtractedMessageItem("Student X", "ok", t0 + 25_000L, fromMessagingStyle = true),
                ExtractedMessageItem("Dr. Salman", "Lab 3 report due 21 Dec", t0 + 28_000L, fromMessagingStyle = true),
                ExtractedMessageItem("Student Y", "thanks", t0 + 30_000L, fromMessagingStyle = true)
            ),
            primarySender = "Student Y",
            primaryMessageText = "thanks",
            rawExtrasJson = "{}",
            extractionStrategy = "MessagingStyle",
            messagingStyleIsGroupConversation = true,
            extraIsGroupConversation = true,
            conversationTitleRaw = group
        )

        return SimulationScenario(
            id = "s4_multi_item_bundles_orphans",
            title = "4. Multi-Item Messages, Bundles & Shared-Source Cleanup",
            description = "Tests 1 compound message producing 2 items sharing 1 authoritative source, a 3-message WhatsApp bundle, and deleting 1 item without removing the shared source record.",
            anchorTimestampMs = t0,
            timezoneId = DEFAULT_TIMEZONE_ID,
            selectedGroups = listOf(group),
            steps = listOf(
                SimulationStep.PostNotification(
                    label = "Compound numbered announcement (2 items, 1 source)",
                    payload = groupMessage(401, group, "Dr. Salman", "1. Quiz 2 on Tuesday\n2. Assignment 3 due 18 Dec", t0)
                ),
                SimulationStep.PostNotification(
                    label = "Bundled 3-message notification (1 task + 2 noise)",
                    payload = bundledPayload
                ),
                SimulationStep.DeleteItem(
                    label = "Delete Quiz 2 (shared source must survive for Assignment 3)",
                    targetTitleContains = "Quiz 2"
                )
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion("s4_assign3", "Assignment 3", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-18", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedSourceRelations = setOf(SourceRelationType.ORIGIN)),
                ExpectedAcademicItemAssertion("s4_lab3", "Lab 3 report", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-21", expectedDueTimeLocal = null, expectedDueDateKind = DueDateKind.DATE_ONLY, expectedSourceRelations = setOf(SourceRelationType.ORIGIN))
            ),
            expectedTotalAcademicItems = 2,
            expectedMaxAcademicSourceRecords = 2,
            forbiddenTitleSubstrings = listOf("Quiz 2")
        )
    }

    fun scenario5FollowUpsDedupAndEditProtection(): SimulationScenario {
        val t0 = DEFAULT_ANCHOR_MS
        val group = "CS-308 Advanced DBMS"

        return SimulationScenario(
            id = "s5_followups_dedup_edits",
            title = "5. Follow-Ups, Dedup, Edit Protection & Clear Survival",
            description = "Tests duplicate corroboration, deadline extension linking, manual edit protection against later extensions, cancellation linking, and survival after clearing captured WhatsApp history.",
            anchorTimestampMs = t0,
            timezoneId = DEFAULT_TIMEZONE_ID,
            selectedGroups = listOf(group),
            steps = listOf(
                SimulationStep.PostNotification("Original Assignment 4", groupMessage(501, group, "Prof. Bilal", "Assignment 4 uploaded on LMS, due 15 Dec", t0)),
                SimulationStep.PostNotification("Duplicate mention by CR", groupMessage(502, group, "CR Fahad", "Reminder: Assignment 4 uploaded on LMS, due 15 Dec", t0 + 15_000L)),
                SimulationStep.PostNotification("Deadline extension", groupMessage(503, group, "Prof. Bilal", "Assignment 4 deadline extended to 20 Dec 11:59 PM", t0 + 30_000L)),
                SimulationStep.ManualEditItem("User manually overrides due date", targetTitleContains = "Assignment 4", newDueDateLocal = "2026-12-22", newDueTimeLocal = "18:00", updateDueDate = true),
                SimulationStep.PostNotification("Second extension (must NOT overwrite user edit)", groupMessage(504, group, "TA Hamza", "Assignment 4 deadline extended to 25 Dec", t0 + 45_000L)),
                SimulationStep.PostNotification("Quiz 1 scheduled", groupMessage(505, group, "Prof. Bilal", "Quiz 1 scheduled on 10 Dec", t0 + 60_000L)),
                SimulationStep.PostNotification("Quiz 1 cancelled", groupMessage(506, group, "Prof. Bilal", "Quiz 1 cancelled", t0 + 75_000L)),
                SimulationStep.ClearCapturedHistory("Clear captured WhatsApp history (academic items & sources must survive)")
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion(
                    id = "s5_assign4",
                    titleContains = "Assignment 4",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    expectedStatus = AcademicItemStatus.ACTIVE,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-12-22",
                    expectedDueTimeLocal = "18:00",
                    expectedSourceRelations = setOf(SourceRelationType.ORIGIN, SourceRelationType.DEADLINE_UPDATE),
                    expectedMinSourceCount = 3
                ),
                ExpectedAcademicItemAssertion(
                    id = "s5_quiz1",
                    titleContains = "Quiz 1",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    expectedStatus = AcademicItemStatus.CANCELLED,
                    expectedNeedsReview = true,
                    expectedReviewReason = AcademicReviewReason.UPDATED_FROM_FOLLOWUP,
                    expectedSourceRelations = setOf(SourceRelationType.ORIGIN, SourceRelationType.CANCELLATION),
                    expectedMinSourceCount = 2
                )
            ),
            expectedTotalAcademicItems = 2,
            expectedCapturedNotificationsAfterRun = 0
        )
    }

    fun scenario6GroupGatingMutedDmAndCalls(): SimulationScenario {
        val t0 = DEFAULT_ANCHOR_MS
        val selectedGroup = "CS-309 Mobile App Dev"
        val mutedSelectedGroup = "CS-309 Lab (Muted)"
        val unselectedGroup = "Hostel Canteen Chat"

        val dmPayload = ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|604|tag_dm_604|1000",
            notificationId = 604,
            tag = "tag_dm_604",
            groupKey = "gk_dm",
            groupOrConversationName = "Ali",
            isGroupConversation = false,
            isGroupSummary = false,
            postTime = t0 + 30_000L,
            category = Notification.CATEGORY_MESSAGE,
            visibility = Notification.VISIBILITY_PRIVATE,
            isHiddenPreview = false,
            isMultipleMessages = false,
            isTruncated = false,
            captureStatus = CaptureStatus.NEW,
            messages = listOf(ExtractedMessageItem("Ali", "Assignment 9 due tomorrow", t0 + 30_000L, fromMessagingStyle = true)),
            primarySender = "Ali",
            primaryMessageText = "Assignment 9 due tomorrow",
            rawExtrasJson = "{}",
            extractionStrategy = "MessagingStyle",
            messagingStyleIsGroupConversation = false,
            extraIsGroupConversation = false,
            conversationTitleRaw = null
        )

        val callPayload = groupMessage(605, selectedGroup, "WhatsApp", "Incoming voice call", t0 + 40_000L, category = Notification.CATEGORY_CALL)

        val umbrellaSummary = ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|0|summary|1000",
            notificationId = 0,
            tag = "summary",
            groupKey = "gk_all",
            groupOrConversationName = "WhatsApp Summary",
            isGroupConversation = false,
            isGroupSummary = true,
            postTime = t0 + 50_000L,
            category = Notification.CATEGORY_MESSAGE,
            visibility = Notification.VISIBILITY_PRIVATE,
            isHiddenPreview = false,
            isMultipleMessages = true,
            isTruncated = false,
            captureStatus = CaptureStatus.SUMMARY_ONLY,
            messages = listOf(ExtractedMessageItem("Summary", "3 new messages from 2 chats", t0 + 50_000L)),
            primarySender = "Summary",
            primaryMessageText = "3 new messages from 2 chats",
            rawExtrasJson = "{}",
            shouldSkipAsRedundantSummary = true,
            extractionStrategy = "EXTRA_TEXT"
        )

        return SimulationScenario(
            id = "s6_group_gating_muted_dm_calls",
            title = "6. Selected/Unselected Groups, Muted Groups, DMs, Calls & Summaries",
            description = "Ensures only selected groups (including muted groups) enter capture and extraction while unselected groups, personal DMs, calls, and umbrella summaries are rejected.",
            anchorTimestampMs = t0,
            timezoneId = DEFAULT_TIMEZONE_ID,
            selectedGroups = listOf(selectedGroup, mutedSelectedGroup),
            unselectedGroups = listOf(unselectedGroup),
            steps = listOf(
                SimulationStep.PostNotification("Selected group assignment", groupMessage(601, selectedGroup, "Dr. Ayesha", "Assignment 1 due 17 Dec", t0)),
                SimulationStep.PostNotification("Muted selected group quiz", groupMessage(602, mutedSelectedGroup, "Lab TA", "Quiz 1 tomorrow at 11:00 AM", t0 + 10_000L)),
                SimulationStep.PostNotification("Unselected group (must be ignored)", groupMessage(603, unselectedGroup, "Usman", "Assignment 8 due tomorrow", t0 + 20_000L)),
                SimulationStep.PostNotification("Personal DM (must be ignored)", dmPayload),
                SimulationStep.PostNotification("Call notification (must be ignored)", callPayload),
                SimulationStep.PostNotification("Umbrella summary (must be skipped)", umbrellaSummary)
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion("s6_assign1", "Assignment 1", AcademicItemType.ASSIGNMENT, true, checkDueDate = true, expectedDueDateLocal = "2026-12-17", expectedDueTimeLocal = null),
                ExpectedAcademicItemAssertion("s6_quiz1", "Quiz 1", AcademicItemType.QUIZ, true, checkDueDate = true, expectedDueDateLocal = "2026-12-05", expectedDueTimeLocal = "11:00")
            ),
            expectedTotalAcademicItems = 2,
            expectedCapturedNotificationsAfterRun = 2,
            forbiddenTitleSubstrings = listOf("Assignment 8", "Assignment 9", "voice call", "Summary")
        )
    }

    fun groupMessage(
        notificationId: Int,
        groupName: String,
        sender: String,
        text: String,
        postTime: Long,
        isTruncated: Boolean = false,
        category: String = Notification.CATEGORY_MESSAGE
    ): ExtractedNotificationPayload {
        return ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|$notificationId|sim_tag_$notificationId|1000",
            notificationId = notificationId,
            tag = "sim_tag_$notificationId",
            groupKey = "sim_gk_$notificationId",
            groupOrConversationName = groupName,
            isGroupConversation = true,
            isGroupSummary = false,
            postTime = postTime,
            category = category,
            visibility = Notification.VISIBILITY_PRIVATE,
            isHiddenPreview = false,
            isMultipleMessages = false,
            isTruncated = isTruncated,
            captureStatus = if (isTruncated) CaptureStatus.TRUNCATED else CaptureStatus.NEW,
            messages = listOf(
                ExtractedMessageItem(
                    senderName = sender,
                    messageText = text,
                    timestamp = postTime,
                    fromMessagingStyle = true
                )
            ),
            primarySender = sender,
            primaryMessageText = text,
            rawExtrasJson = "{}",
            extractionStrategy = "MessagingStyle",
            messagingStyleIsGroupConversation = true,
            extraIsGroupConversation = true,
            conversationTitleRaw = groupName
        )
    }
}

/**
 * Simple, deterministic seeded generator for repeatable synthetic university group conversations.
 */
object SimulationConversationGenerator {

    private val courses = listOf(
        "CS-310 Compiler Construction",
        "CS-311 Artificial Intelligence",
        "CS-312 Information Security",
        "CS-314 Cloud Computing"
    )
    private val lecturers = listOf("Dr. Farhan", "Prof. Hina", "Dr. Kashif", "Prof. Mehwish")
    private val crs = listOf("CR Saad", "CR Amna", "CR Daniyal")
    private val students = listOf("Student A", "Student B", "Student C")

    fun generate(
        seed: Long,
        anchorTimestampMs: Long = SimulationDatasets.DEFAULT_ANCHOR_MS,
        timezoneId: String = SimulationDatasets.DEFAULT_TIMEZONE_ID
    ): SimulationScenario {
        val rng = Random(seed)
        val group = courses[rng.nextInt(courses.size)]
        val lecturer = lecturers[rng.nextInt(lecturers.size)]
        val cr = crs[rng.nextInt(crs.size)]
        val student = students[rng.nextInt(students.size)]

        val assignNum = rng.nextInt(1, 7)
        val quizNum = rng.nextInt(1, 5)
        val assignDay = rng.nextInt(12, 24)
        val extendedDay = assignDay + 3
        val baseId = 9000 + (seed.toInt() and 0x3FF)

        val steps = listOf(
            SimulationStep.PostNotification(
                label = "Lecturer posts assignment",
                payload = SimulationDatasets.groupMessage(
                    notificationId = baseId,
                    groupName = group,
                    sender = lecturer,
                    text = "Assignment $assignNum uploaded on LMS, due $assignDay Dec",
                    postTime = anchorTimestampMs
                )
            ),
            SimulationStep.PostNotification(
                label = "Student Roman Urdu question (noise)",
                payload = SimulationDatasets.groupMessage(
                    notificationId = baseId + 1,
                    groupName = group,
                    sender = student,
                    text = "Sir assignment $assignNum kab submit krni hai?",
                    postTime = anchorTimestampMs + 5_000L
                )
            ),
            SimulationStep.PostNotification(
                label = "Sticker noise",
                payload = SimulationDatasets.groupMessage(
                    notificationId = baseId + 2,
                    groupName = group,
                    sender = student,
                    text = "[Attachment: image/webp]",
                    postTime = anchorTimestampMs + 10_000L
                )
            ),
            SimulationStep.PostNotification(
                label = "CR posts resource link",
                payload = SimulationDatasets.groupMessage(
                    notificationId = baseId + 3,
                    groupName = group,
                    sender = cr,
                    text = "Lecture notes uploaded: https://drive.google.com/file/d/sim_$seed",
                    postTime = anchorTimestampMs + 15_000L
                )
            ),
            SimulationStep.PostNotification(
                label = "Lecturer schedules quiz tomorrow",
                payload = SimulationDatasets.groupMessage(
                    notificationId = baseId + 4,
                    groupName = group,
                    sender = lecturer,
                    text = "Quiz $quizNum tomorrow at 10:30 AM",
                    postTime = anchorTimestampMs + 20_000L
                )
            ),
            SimulationStep.PostNotification(
                label = "Lecturer extends assignment deadline",
                payload = SimulationDatasets.groupMessage(
                    notificationId = baseId + 5,
                    groupName = group,
                    sender = lecturer,
                    text = "Assignment $assignNum deadline extended to $extendedDay Dec 11:59 PM",
                    postTime = anchorTimestampMs + 25_000L
                )
            )
        )

        val expectedExtendedDate = String.format("2026-12-%02d", extendedDay)
        return SimulationScenario(
            id = "generated_seed_$seed",
            title = "Generated Conversation (Seed $seed · $group)",
            description = "Deterministic multi-turn synthetic conversation for $group with assignment, Roman Urdu chatter, sticker noise, resource link, quiz, and deadline extension.",
            anchorTimestampMs = anchorTimestampMs,
            timezoneId = timezoneId,
            selectedGroups = listOf(group),
            steps = steps,
            expectedItems = listOf(
                ExpectedAcademicItemAssertion(
                    id = "gen_assign",
                    titleContains = "Assignment $assignNum",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = expectedExtendedDate,
                    expectedDueTimeLocal = "23:59",
                    expectedDueDateKind = DueDateKind.DATE_AND_TIME,
                    expectedSourceRelations = setOf(SourceRelationType.ORIGIN, SourceRelationType.DEADLINE_UPDATE),
                    expectedMinSourceCount = 2
                ),
                ExpectedAcademicItemAssertion(
                    id = "gen_resource",
                    titleContains = "Lecture notes",
                    expectedType = AcademicItemType.RESOURCE,
                    expectedActionable = false
                ),
                ExpectedAcademicItemAssertion(
                    id = "gen_quiz",
                    titleContains = "Quiz $quizNum",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-12-05",
                    expectedDueTimeLocal = "10:30",
                    expectedDueDateKind = DueDateKind.DATE_AND_TIME
                )
            ),
            expectedTotalAcademicItems = 3,
            forbiddenTitleSubstrings = listOf("kab submit", "image/webp")
        )
    }
}
