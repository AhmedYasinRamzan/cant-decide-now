package com.example

import android.app.Notification
import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CapturedNotificationEntity
import com.example.data.model.AcademicExtractionEngine
import com.example.data.model.AcademicExtractionInput
import com.example.data.model.AcademicExtractionResult
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.AcademicReviewReason
import com.example.data.model.CaptureStatus
import com.example.data.model.DueDateKind
import com.example.data.model.ExtractedMessageItem
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.LocalRuleBasedAcademicExtractor
import com.example.data.model.SourceRelationType
import com.example.data.repository.NotificationRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppStage2AcademicEngineTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: NotificationRepository
    private val extractor = LocalRuleBasedAcademicExtractor()

    // Anchor: Friday, 2026-12-04 10:00 Asia/Karachi
    private val anchorTimestampMs: Long =
        ZonedDateTime.parse("2026-12-04T10:00:00+05:00[Asia/Karachi]").toInstant().toEpochMilli()
    private val testZone = "Asia/Karachi"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NotificationRepository(
            notificationDao = db.capturedNotificationDao(),
            diagnosticLogDao = db.diagnosticLogDao(),
            statsDao = db.captureStatsDao(),
            discoveredGroupDao = db.discoveredGroupDao(),
            runInTransaction = { block -> db.withTransaction { block() } },
            enforceSelectedGroupFilter = true,
            academicItemDao = db.academicItemDao(),
            academicSourceRecordDao = db.academicSourceRecordDao(),
            academicItemSourceDao = db.academicItemSourceDao(),
            academicExtractionEngine = extractor
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `extractor distinguishes all 9 academic categories and separates actionable tasks from informational items`() = runBlocking {
        val cases = listOf(
            "Assignment 3 uploaded on LMS, submit before 18 Dec 11:59 PM" to (AcademicItemType.ASSIGNMENT to true),
            "Quiz 2 tomorrow at 9:30 AM from Chapter 4" to (AcademicItemType.QUIZ to true),
            "Midterm exam datesheet attached [Attachment: image/jpeg]" to (AcademicItemType.EXAM to true),
            "Project presentations will start on 20 Dec" to (AcademicItemType.PRESENTATION to true),
            "Semester project proposal due 22 Dec" to (AcademicItemType.PROJECT to true),
            "Tomorrow's lecture will be online on Zoom at 10 AM" to (AcademicItemType.ANNOUNCEMENT to false),
            "Lecture 7 slides: https://docs.google.com/presentation/d/abc123" to (AcademicItemType.RESOURCE to false),
            "Today's lab is off" to (AcademicItemType.CANCELLATION to false),
            "Assignment 3 deadline extended to 21 Dec" to (AcademicItemType.DEADLINE_CHANGE to false)
        )

        for ((text, expected) in cases) {
            val result = extractor.extract(makeInput(text))
            assertEquals("Expected 1 candidate for: $text", 1, result.candidates.size)
            assertEquals("Wrong type for: $text", expected.first, result.candidates[0].itemType)
            assertEquals("Wrong actionability for: $text", expected.second, result.candidates[0].isActionableTask)
        }
    }

    @Test
    fun `extractor rejects casual student questions, Roman Urdu chatter, stickers, voice notes, and deleted placeholders`() = runBlocking {
        val noiseMessages = listOf(
            "ok",
            "thanks",
            "noted",
            "Did anyone submit Assignment 2?",
            "Is there a quiz tomorrow?",
            "Anyone has the midterm syllabus?",
            "Sir assignment kab submit krni hai?",
            "Quiz kab hoga?",
            "Kisi ke pass lecture slides hain?",
            "Class timing kya hai?",
            "[Attachment: image/webp]",
            "[Attachment: audio/ogg; codecs=opus]",
            "This message was deleted"
        )

        for (msg in noiseMessages) {
            val result = extractor.extract(makeInput(msg))
            assertTrue("Should ignore noise/question: $msg", result.candidates.isEmpty())
        }
    }

    @Test
    fun `extractor handles WhatsApp polls conservatively and recognizes document filenames without opening URIs`() = runBlocking {
        val academicPoll = extractor.extract(makeInput("📊 Poll: Should we hold Quiz 2 on Tuesday or Thursday?"))
        assertEquals(1, academicPoll.candidates.size)
        assertEquals(AcademicItemType.ANNOUNCEMENT, academicPoll.candidates[0].itemType)
        assertFalse(academicPoll.candidates[0].isActionableTask)
        assertTrue(academicPoll.candidates[0].needsReview)

        val nonAcademicPoll = extractor.extract(makeInput("📊 Poll: Biryani or Pulao for dinner?"))
        assertTrue(nonAcademicPoll.candidates.isEmpty())

        val docResource = extractor.extract(makeInput("📄 Week7_Algorithms_Notes.pdf"))
        assertEquals(1, docResource.candidates.size)
        assertEquals(AcademicItemType.RESOURCE, docResource.candidates[0].itemType)
        assertFalse(docResource.candidates[0].isActionableTask)

        val formLink = extractor.extract(makeInput("Fill out project group form by 15 Dec: https://forms.gle/xyz123"))
        assertEquals(1, formLink.candidates.size)
        assertEquals("2026-12-15", formLink.candidates[0].dateInfo.dueDateLocal)
    }

    @Test
    fun `extractor parses civil dates without fabricating times and flags ambiguous weekdays, dates, and truncation`() = runBlocking {
        // Date-only: dueTimeLocal MUST be null
        val dateOnly = extractor.extract(makeInput("Assignment 3 due 18 Dec")).candidates.single()
        assertEquals("2026-12-18", dateOnly.dateInfo.dueDateLocal)
        assertNull(dateOnly.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_ONLY, dateOnly.dateInfo.dueDateKind)
        assertFalse(dateOnly.needsReview)

        // Date + explicit time anchored to Friday 2026-12-04 -> tomorrow = 2026-12-05
        val dateAndTime = extractor.extract(makeInput("Quiz 2 tomorrow at 9:30 AM")).candidates.single()
        assertEquals("2026-12-05", dateAndTime.dateInfo.dueDateLocal)
        assertEquals("09:30", dateAndTime.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_AND_TIME, dateAndTime.dateInfo.dueDateKind)
        assertFalse(dateAndTime.needsReview)

        // Same weekday as anchor (Friday sent on Friday) -> ambiguous, never guess
        val sameWeekday = extractor.extract(makeInput("Quiz 3 on Friday")).candidates.single()
        assertNull(sameWeekday.dateInfo.dueDateLocal)
        assertEquals(DueDateKind.AMBIGUOUS_TEXT_ONLY, sameWeekday.dateInfo.dueDateKind)
        assertTrue(sameWeekday.needsReview)
        assertEquals(AcademicReviewReason.AMBIGUOUS_WEEKDAY, sameWeekday.reviewReason)

        // "next Monday" -> ambiguous
        val nextWeekday = extractor.extract(makeInput("Assignment 4 due next Monday")).candidates.single()
        assertNull(nextWeekday.dateInfo.dueDateLocal)
        assertTrue(nextWeekday.needsReview)
        assertEquals(AcademicReviewReason.AMBIGUOUS_WEEKDAY, nextWeekday.reviewReason)

        // Ambiguous numeric date 04/05 -> never guess DD/MM vs MM/DD
        val ambiguousNumeric = extractor.extract(makeInput("Assignment 5 due 04/05/2026")).candidates.single()
        assertNull(ambiguousNumeric.dateInfo.dueDateLocal)
        assertTrue(ambiguousNumeric.needsReview)
        assertEquals(AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE, ambiguousNumeric.reviewReason)

        // Truncated message -> always flagged TRUNCATED_SOURCE_MESSAGE
        val truncated = extractor.extract(
            makeInput("Assignment 6 due 19 Dec: implement the distributed...", isTruncated = true)
        ).candidates.single()
        assertTrue(truncated.needsReview)
        assertEquals(AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE, truncated.reviewReason)
    }

    @Test
    fun `midnight is never fabricated as 23_59 and distinguishes ambiguous, clear end-of-day, dateless, and explicit clock times`() = runBlocking {
        // 1. Midnight with an explicit date but ambiguous start-vs-end interpretation -> preserve raw phrase, no fabricated time, flag for review
        val ambiguousDateMidnight = extractor.extract(
            makeInput("Assignment 7 due 18 Dec at midnight")
        ).candidates.single()
        assertEquals("2026-12-18", ambiguousDateMidnight.dateInfo.dueDateLocal)
        assertNull(ambiguousDateMidnight.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_ONLY, ambiguousDateMidnight.dateInfo.dueDateKind)
        assertTrue(ambiguousDateMidnight.dateInfo.dueTextRaw.orEmpty().contains("midnight", ignoreCase = true))
        assertTrue(ambiguousDateMidnight.needsReview)
        assertEquals(AcademicReviewReason.AMBIGUOUS_RELATIVE_DATE, ambiguousDateMidnight.reviewReason)

        // 2. Midnight at the end of a stated deadline date where context clearly establishes end-of-day
        val clearTonightMidnight = extractor.extract(
            makeInput("Assignment 8 due tonight at midnight")
        ).candidates.single()
        assertEquals("2026-12-04", clearTonightMidnight.dateInfo.dueDateLocal)
        assertNull(clearTonightMidnight.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_ONLY, clearTonightMidnight.dateInfo.dueDateKind)
        assertTrue(clearTonightMidnight.dateInfo.dueTextRaw.orEmpty().contains("midnight", ignoreCase = true))
        assertFalse(clearTonightMidnight.needsReview)

        val clearDateNightMidnight = extractor.extract(
            makeInput("Assignment 8 due 18 Dec night at midnight")
        ).candidates.single()
        assertEquals("2026-12-18", clearDateNightMidnight.dateInfo.dueDateLocal)
        assertNull(clearDateNightMidnight.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_ONLY, clearDateNightMidnight.dateInfo.dueDateKind)
        assertTrue(clearDateNightMidnight.dateInfo.dueTextRaw.orEmpty().contains("midnight", ignoreCase = true))
        assertFalse(clearDateNightMidnight.needsReview)

        // 3. Midnight without a date -> no fabricated date or time, flagged MISSING_DUE_DATE
        val datelessMidnight = extractor.extract(
            makeInput("Assignment 9 due at midnight")
        ).candidates.single()
        assertNull(datelessMidnight.dateInfo.dueDateLocal)
        assertNull(datelessMidnight.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.AMBIGUOUS_TEXT_ONLY, datelessMidnight.dateInfo.dueDateKind)
        assertEquals("midnight", datelessMidnight.dateInfo.dueTextRaw)
        assertTrue(datelessMidnight.needsReview)
        assertEquals(AcademicReviewReason.MISSING_DUE_DATE, datelessMidnight.reviewReason)

        // 4. Existing explicit clock time expressions remain exact and unambiguous
        val explicit1159Pm = extractor.extract(
            makeInput("Assignment 10 due 18 Dec 11:59 PM")
        ).candidates.single()
        assertEquals("2026-12-18", explicit1159Pm.dateInfo.dueDateLocal)
        assertEquals("23:59", explicit1159Pm.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_AND_TIME, explicit1159Pm.dateInfo.dueDateKind)
        assertFalse(explicit1159Pm.needsReview)

        val explicit1200Am = extractor.extract(
            makeInput("Assignment 11 due 18 Dec 12:00 AM")
        ).candidates.single()
        assertEquals("2026-12-18", explicit1200Am.dateInfo.dueDateLocal)
        assertEquals("00:00", explicit1200Am.dateInfo.dueTimeLocal)
        assertEquals(DueDateKind.DATE_AND_TIME, explicit1200Am.dateInfo.dueDateKind)
        assertFalse(explicit1200Am.needsReview)
    }

    @Test
    fun `single compound message produces multiple academic items sharing one authoritative source record`() = runBlocking {
        repository.ensureGroupSelectedForMonitoring("Computer Networks (CS-6)")

        val payload = makeGroupPayload(
            notificationId = 10,
            groupName = "Computer Networks (CS-6)",
            sender = "Dr. Kamran",
            text = "1. Quiz 2 on Tuesday\n2. Assignment 3 due 18 Dec",
            postTime = anchorTimestampMs
        )
        repository.recordPostedNotification(payload)

        val items = db.academicItemDao().observeAll().first()
        assertEquals(2, items.size)
        assertEquals(1, db.academicSourceRecordDao().getCount())
        assertEquals(2, db.academicItemSourceDao().getCount())

        val quiz = items.first { it.itemType == AcademicItemType.QUIZ.name }
        val assignment = items.first { it.itemType == AcademicItemType.ASSIGNMENT.name }
        assertEquals(quiz.primarySourceRecordId, assignment.primarySourceRecordId)

        // Deleting one item preserves the shared source for the other
        repository.deleteAcademicItem(quiz.id)
        assertEquals(1, db.academicSourceRecordDao().getCount())
        assertEquals(1, db.academicItemSourceDao().getSourcesForItem(assignment.id).size)
    }

    @Test
    fun `follow-up deadline extension and cancellation link cleanly while respecting user-edited fields`() = runBlocking {
        repository.ensureGroupSelectedForMonitoring("Advanced DBMS (CS 6th)")

        // 1. Original Assignment 4 posted
        repository.recordPostedNotification(
            makeGroupPayload(
                notificationId = 20,
                groupName = "Advanced DBMS (CS 6th)",
                sender = "Prof. Bilal",
                text = "Assignment 4 uploaded on LMS, due 15 Dec",
                postTime = anchorTimestampMs
            )
        )
        val initial = db.academicItemDao().observeActionableTasks().first().single()
        assertEquals("2026-12-15", initial.dueDateLocal)
        assertNull(initial.dueTimeLocal)

        // 2. Follow-up deadline extension updates due date and links source
        repository.recordPostedNotification(
            makeGroupPayload(
                notificationId = 21,
                groupName = "Advanced DBMS (CS 6th)",
                sender = "Prof. Bilal",
                text = "Assignment 4 deadline extended to 20 Dec 11:59 PM",
                postTime = anchorTimestampMs + 60_000L
            )
        )
        val afterExtension = db.academicItemDao().getById(initial.id)!!
        assertEquals("2026-12-20", afterExtension.dueDateLocal)
        assertEquals("23:59", afterExtension.dueTimeLocal)
        assertTrue(afterExtension.needsReview)
        assertEquals(AcademicReviewReason.UPDATED_FROM_FOLLOWUP.name, afterExtension.reviewReason)

        val linksAfterExt = db.academicItemSourceDao().getSourcesForItem(initial.id)
        assertEquals(2, linksAfterExt.size)
        assertEquals(SourceRelationType.ORIGIN.name, linksAfterExt[0].relationType)
        assertEquals(SourceRelationType.DEADLINE_UPDATE.name, linksAfterExt[1].relationType)

        // 3. User manually edits due date -> subsequent automated extension MUST NOT overwrite it
        repository.updateAcademicItemManual(
            itemId = initial.id,
            dueDateLocal = "2026-12-22",
            dueTimeLocal = "18:00",
            updateDueDate = true
        )
        repository.recordPostedNotification(
            makeGroupPayload(
                notificationId = 22,
                groupName = "Advanced DBMS (CS 6th)",
                sender = "TA Hamza",
                text = "Assignment 4 deadline extended to 25 Dec",
                postTime = anchorTimestampMs + 120_000L
            )
        )
        val afterProtected = db.academicItemDao().getById(initial.id)!!
        assertEquals("2026-12-22", afterProtected.dueDateLocal)
        assertEquals("18:00", afterProtected.dueTimeLocal)

        // 4. Cancellation updates status when user has not edited status
        repository.recordPostedNotification(
            makeGroupPayload(
                notificationId = 23,
                groupName = "Advanced DBMS (CS 6th)",
                sender = "Prof. Bilal",
                text = "Assignment 4 cancelled",
                postTime = anchorTimestampMs + 180_000L
            )
        )
        val afterCancel = db.academicItemDao().getById(initial.id)!!
        assertEquals(AcademicItemStatus.CANCELLED.name, afterCancel.status)
    }

    @Test
    fun `historical backfill strictly processes selected groups, skips legacy DMs and calls, is idempotent, and migrates completions`() = runBlocking {
        repository.ensureGroupSelectedForMonitoring("Machine Learning (CS-6)")
        repository.ensureGroupSelectedForMonitoring("Muted Lab Group")

        val notifDao = db.capturedNotificationDao()

        // 1. Eligible selected group assignment
        val selectedAssignId = notifDao.insertIgnore(
            makeLegacyCapturedEntity(
                fingerprint = "fp_sel_1",
                groupName = "Machine Learning (CS-6)",
                isGroup = true,
                sender = "Dr. Tariq",
                text = "Assignment 1 due 15 Dec",
                timestamp = anchorTimestampMs
            )
        )
        // 2. Eligible muted group announcement
        notifDao.insertIgnore(
            makeLegacyCapturedEntity(
                fingerprint = "fp_muted_1",
                groupName = "Muted Lab Group",
                isGroup = true,
                sender = "Lab TA",
                text = "Quiz 1 tomorrow at 11:00 AM",
                timestamp = anchorTimestampMs + 10_000L
            )
        )
        // 3. Unselected group -> MUST be skipped
        notifDao.insertIgnore(
            makeLegacyCapturedEntity(
                fingerprint = "fp_unsel_1",
                groupName = "Hostel Cricket Club",
                isGroup = true,
                sender = "Ali",
                text = "Assignment 9 due tomorrow",
                timestamp = anchorTimestampMs + 20_000L
            )
        )
        // 4. Legacy personal DM -> MUST be skipped
        notifDao.insertIgnore(
            makeLegacyCapturedEntity(
                fingerprint = "fp_dm_1",
                groupName = "Usman",
                isGroup = false,
                sender = "Usman",
                text = "Assignment 1 due 15 Dec",
                timestamp = anchorTimestampMs + 30_000L
            )
        )
        // 5. Legacy call notification -> MUST be skipped
        notifDao.insertIgnore(
            makeLegacyCapturedEntity(
                fingerprint = "fp_call_1",
                groupName = "Machine Learning (CS-6)",
                isGroup = true,
                sender = "WhatsApp",
                text = "Incoming voice call",
                category = "call",
                timestamp = anchorTimestampMs + 40_000L
            )
        )

        val firstRun = repository.runHistoricalAcademicBackfill(
            legacyCompletedNotificationIds = setOf(selectedAssignId),
            timezoneId = testZone
        )
        assertEquals(5, firstRun.scannedNotifications)
        assertEquals(2, firstRun.eligibleNotifications)
        assertEquals(3, firstRun.skippedIneligible)
        assertEquals(2, firstRun.createdItems)
        assertEquals(1, firstRun.migratedCompletions)

        // Second run MUST be 100% idempotent (zero duplicate items or sources)
        val secondRun = repository.runHistoricalAcademicBackfill(
            legacyCompletedNotificationIds = setOf(selectedAssignId),
            timezoneId = testZone
        )
        assertEquals(0, secondRun.createdItems)
        assertEquals(2, db.academicItemDao().getCount())
        assertEquals(2, db.academicSourceRecordDao().getCount())

        val items = db.academicItemDao().observeAll().first()
        val assign1 = items.first { it.title.contains("Assignment 1") }
        assertEquals(AcademicItemStatus.COMPLETED.name, assign1.status)
        assertEquals(anchorTimestampMs, assign1.createdAt)
    }

    @Test
    fun `clearing captured WhatsApp data preserves manual and extracted academic items while clearAllAcademicData removes only academic tables`() = runBlocking {
        repository.ensureGroupSelectedForMonitoring("Analysis of Algorithm (CS-6)")

        repository.recordPostedNotification(
            makeGroupPayload(
                notificationId = 30,
                groupName = "Analysis of Algorithm (CS-6)",
                sender = "Dr. Umar",
                text = "Assignment 2 due 19 Dec",
                postTime = anchorTimestampMs
            )
        )
        val manualId = repository.createManualAcademicItem(
            title = "Prepare slides for FYP",
            itemType = AcademicItemType.PRESENTATION,
            courseOrGroupName = "FYP",
            dueDateLocal = "2026-12-24"
        )
        assertTrue(manualId > 0L)
        assertEquals(2, db.academicItemDao().getCount())
        assertEquals(1, db.capturedNotificationDao().getUniqueCount())

        // Action 1: Clear Captured WhatsApp Data -> preserves academic items, sources, and discovered groups
        repository.clearCapturedWhatsAppData()
        assertEquals(0, db.capturedNotificationDao().getUniqueCount())
        assertEquals(2, db.academicItemDao().getCount())
        assertEquals(1, db.academicSourceRecordDao().getCount())
        assertEquals(1, db.discoveredGroupDao().getTotalCount())

        val extractedItem = db.academicItemDao().observeAll().first()
            .first { it.originType == AcademicItemOrigin.WHATSAPP_EXTRACTED.name }
        val detachedSources = db.academicItemSourceDao().getSourcesForItem(extractedItem.id)
        assertEquals(1, detachedSources.size)
        assertNull(detachedSources[0].notificationId)
        assertEquals("Assignment 2 due 19 Dec", detachedSources[0].messageText)

        // Action 2: Explicitly destructive Clear All Academic Data -> removes academic tables only
        repository.clearAllAcademicData()
        assertEquals(0, db.academicItemDao().getCount())
        assertEquals(0, db.academicSourceRecordDao().getCount())
        assertEquals(0, db.academicItemSourceDao().getCount())
        assertEquals(1, db.discoveredGroupDao().getTotalCount())
    }

    @Test
    fun `extraction failure is isolated from Stage 1 capture and logs remain strictly privacy-safe`() = runBlocking {
        val failingEngine = object : AcademicExtractionEngine {
            override val engineId: String = "failing_test_engine"
            override suspend fun extract(input: AcademicExtractionInput): AcademicExtractionResult {
                throw IllegalStateException("SECRET_LEAK_BODY_${input.messageText}_${input.senderName}")
            }
        }
        val isolatedRepo = NotificationRepository(
            notificationDao = db.capturedNotificationDao(),
            diagnosticLogDao = db.diagnosticLogDao(),
            statsDao = db.captureStatsDao(),
            discoveredGroupDao = db.discoveredGroupDao(),
            runInTransaction = { block -> db.withTransaction { block() } },
            enforceSelectedGroupFilter = true,
            academicItemDao = db.academicItemDao(),
            academicSourceRecordDao = db.academicSourceRecordDao(),
            academicItemSourceDao = db.academicItemSourceDao(),
            academicExtractionEngine = failingEngine
        )
        isolatedRepo.ensureGroupSelectedForMonitoring("Secret Course Group")

        // Stage 1 capture MUST still succeed even when extraction throws
        isolatedRepo.recordPostedNotification(
            makeGroupPayload(
                notificationId = 40,
                groupName = "Secret Course Group",
                sender = "Private Professor",
                text = "CONFIDENTIAL_ASSIGNMENT_TEXT due 18 Dec",
                postTime = anchorTimestampMs
            )
        )

        assertEquals(1, db.capturedNotificationDao().getUniqueCount())
        assertEquals(0, db.academicItemDao().getCount())

        val logs = db.diagnosticLogDao().getRecentSnapshot()
        val combined = logs.joinToString("\n") { "${it.tag}|${it.message}" }
        assertTrue(logs.any { it.tag == "AcademicProcessor" && it.message.contains("IllegalStateException") })
        assertFalse(combined.contains("CONFIDENTIAL_ASSIGNMENT_TEXT"))
        assertFalse(combined.contains("Secret Course Group"))
        assertFalse(combined.contains("Private Professor"))
    }

    private fun makeInput(
        text: String,
        isTruncated: Boolean = false
    ): AcademicExtractionInput {
        return AcademicExtractionInput(
            groupName = "Machine Learning (CS-6)",
            groupNormalizedName = "machine learning (cs-6)",
            senderName = "Prof. Tariq",
            messageText = text,
            messageTimestamp = anchorTimestampMs,
            isTruncated = isTruncated,
            timezoneId = testZone
        )
    }

    private fun makeGroupPayload(
        notificationId: Int,
        groupName: String,
        sender: String,
        text: String,
        postTime: Long
    ): ExtractedNotificationPayload {
        return ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|$notificationId|tag_$notificationId|1000",
            notificationId = notificationId,
            tag = "tag_$notificationId",
            groupKey = "gk_$notificationId",
            groupOrConversationName = groupName,
            isGroupConversation = true,
            isGroupSummary = false,
            postTime = postTime,
            category = Notification.CATEGORY_MESSAGE,
            visibility = Notification.VISIBILITY_PRIVATE,
            isHiddenPreview = false,
            isMultipleMessages = false,
            isTruncated = false,
            captureStatus = CaptureStatus.NEW,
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

    private fun makeLegacyCapturedEntity(
        fingerprint: String,
        groupName: String,
        isGroup: Boolean,
        sender: String,
        text: String,
        category: String = "msg",
        timestamp: Long
    ): CapturedNotificationEntity {
        return CapturedNotificationEntity(
            fingerprint = fingerprint,
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|1|$fingerprint|1000",
            notificationId = 1,
            groupKey = "gk",
            groupOrConversationName = groupName,
            isGroupConversation = isGroup,
            isGroupSummary = false,
            senderName = sender,
            messageText = text,
            notificationTimestamp = timestamp,
            capturedAt = timestamp + 500L,
            category = category,
            captureStatus = CaptureStatus.NEW.name,
            isMultipleMessages = false,
            bundleMessageCount = 1,
            isHiddenPreview = false,
            isTruncated = false,
            rawExtrasJson = "{}"
        )
    }
}
