package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicItemSourceEntity
import com.example.data.local.AcademicSourceRecordEntity
import com.example.data.local.AppDatabase
import com.example.data.local.CapturedNotificationEntity
import com.example.data.model.AcademicConfidence
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.DueDateKind
import com.example.data.model.SourceRelationType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppStage2DatabaseMigrationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `migration 2 to 3 preserves all v2 tables and creates academic tables with indexes and foreign keys`() = runBlocking {
        val dbFile = File(context.cacheDir, "mig_2_3.db")
        if (dbFile.exists()) dbFile.delete()

        val v2Callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createV1Tables(db)
                AppDatabase.MIGRATION_1_2.migrate(db)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(v2Callback)
                .build()
        )
        helper.writableDatabase.use { v2Db ->
            v2Db.execSQL(
                """
                INSERT INTO captured_notifications (
                    fingerprint, packageName, notificationKey, notificationId, groupKey,
                    groupOrConversationName, isGroupConversation, isGroupSummary, senderName, messageText,
                    notificationTimestamp, capturedAt, category, captureStatus, isMultipleMessages,
                    bundleMessageCount, isHiddenPreview, isTruncated, isRemovedFromShade, removedAt,
                    removalReason, updateCount, rawExtrasJson
                ) VALUES (
                    'fp_v2_1', 'com.whatsapp', '0|com.whatsapp|11|g|1000', 11, 'gk11',
                    'Machine Learning (CS-6)', 1, 0, 'Dr. Tariq', 'Assignment 2 due Friday 11:59 PM',
                    1700000010000, 1700000011000, 'msg', 'NEW', 0,
                    1, 0, 0, 0, NULL, NULL, 0, '{}'
                )
                """.trimIndent()
            )
            v2Db.execSQL(
                "INSERT INTO diagnostic_logs (timestamp, level, tag, message) VALUES (1700000012000, 'INFO', 'CaptureRepo', 'Existing v2 log')"
            )
            v2Db.execSQL(
                "INSERT INTO capture_stats (id, totalNotificationsCaptured, duplicatesFiltered, updatesProcessed, removalsTracked, lastCapturedAt, lastRemovedAt) VALUES (1, 12, 3, 2, 1, 1700000011000, NULL)"
            )
            v2Db.execSQL(
                """
                INSERT INTO discovered_groups (
                    normalizedName, displayName, isSelected, firstDiscoveredAt, lastSeenAt,
                    seenNotificationCount, shortcutIdHash, tagHash, lastDiscoverySource
                ) VALUES (
                    'machine learning (cs-6)', 'Machine Learning (CS-6)', 1, 1700000000000, 1700000011000,
                    5, 'abc123', 'def456', 'onNotificationPosted'
                )
                """.trimIndent()
            )
        }
        helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val captured = migratedDb.capturedNotificationDao().observeAll().first()
            assertEquals(1, captured.size)
            assertEquals("Machine Learning (CS-6)", captured[0].groupOrConversationName)

            val groups = migratedDb.discoveredGroupDao().observeAll().first()
            assertEquals(1, groups.size)
            assertTrue(groups[0].isSelected)

            val stats = migratedDb.captureStatsDao().getStats()!!
            assertEquals(12, stats.totalNotificationsCaptured)

            val logs = migratedDb.diagnosticLogDao().getRecentSnapshot()
            assertEquals(1, logs.size)

            val sourceId = migratedDb.academicSourceRecordDao().insertIgnore(
                AcademicSourceRecordEntity(
                    notificationId = captured[0].id,
                    notificationFingerprint = captured[0].fingerprint,
                    groupName = captured[0].groupOrConversationName,
                    groupNormalizedName = "machine learning (cs-6)",
                    senderName = captured[0].senderName,
                    messageText = captured[0].messageText,
                    messageTimestamp = captured[0].notificationTimestamp,
                    isTruncatedSource = false,
                    createdAt = 1700000020000L
                )
            )
            assertTrue(sourceId > 0L)

            val itemId = migratedDb.academicItemDao().insertIgnore(
                AcademicItemEntity(
                    dedupKey = "ml|assignment|assignment 2",
                    originType = AcademicItemOrigin.WHATSAPP_EXTRACTED.name,
                    primarySourceRecordId = sourceId,
                    itemType = AcademicItemType.ASSIGNMENT.name,
                    isActionableTask = true,
                    title = "Assignment 2",
                    courseOrGroupName = "Machine Learning (CS-6)",
                    groupNormalizedName = "machine learning (cs-6)",
                    anchorKey = "assignment 2",
                    dueDateLocal = "2026-12-18",
                    dueTimeLocal = "23:59",
                    dueDateKind = DueDateKind.DATE_AND_TIME.name,
                    dueTextRaw = "Friday 11:59 PM",
                    sourceTimezoneId = "Asia/Karachi",
                    priority = AcademicPriority.HIGH.name,
                    status = AcademicItemStatus.ACTIVE.name,
                    confidence = AcademicConfidence.HIGH.name,
                    createdAt = 1700000020000L,
                    updatedAt = 1700000020000L
                )
            )
            assertTrue(itemId > 0L)

            val linkId = migratedDb.academicItemSourceDao().insertIgnore(
                AcademicItemSourceEntity(
                    academicItemId = itemId,
                    sourceRecordId = sourceId,
                    relationType = SourceRelationType.ORIGIN.name,
                    linkedAt = 1700000020000L
                )
            )
            assertTrue(linkId > 0L)
            assertEquals(1, migratedDb.academicItemDao().getCount())
            assertEquals(1, migratedDb.academicSourceRecordDao().getCount())
            assertEquals(1, migratedDb.academicItemSourceDao().getCount())
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `migration 1 to 3 chain preserves v1 records and initializes v2 and v3 tables`() = runBlocking {
        val dbFile = File(context.cacheDir, "mig_1_3.db")
        if (dbFile.exists()) dbFile.delete()

        val v1Callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createV1Tables(db)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(v1Callback)
                .build()
        )
        helper.writableDatabase.use { v1Db ->
            v1Db.execSQL(
                """
                INSERT INTO captured_notifications (
                    fingerprint, packageName, notificationKey, notificationId, groupKey,
                    groupOrConversationName, isGroupConversation, isGroupSummary, senderName, messageText,
                    notificationTimestamp, capturedAt, category, captureStatus, isMultipleMessages,
                    bundleMessageCount, isHiddenPreview, isTruncated, isRemovedFromShade, removedAt,
                    removalReason, updateCount, rawExtrasJson
                ) VALUES (
                    'fp_v1_chain', 'com.whatsapp', '0|com.whatsapp|5|g|1000', 5, 'gk5',
                    'Algorithms (CS-6)', 1, 0, 'Prof. Umar', 'Quiz 1 on Monday',
                    1700000000000, 1700000001000, 'msg', 'NEW', 0,
                    1, 0, 0, 0, NULL, NULL, 0, '{}'
                )
                """.trimIndent()
            )
        }
        helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            assertEquals(1, migratedDb.capturedNotificationDao().getUniqueCount())
            assertEquals(0, migratedDb.discoveredGroupDao().getTotalCount())
            assertEquals(0, migratedDb.academicItemDao().getCount())
            assertEquals(0, migratedDb.academicSourceRecordDao().getCount())
            assertEquals(0, migratedDb.academicItemSourceDao().getCount())
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `one source producing multiple items preserves shared source until last referencing item is deleted`() = runBlocking {
        val sharedSourceId = db.academicSourceRecordDao().insertIgnore(
            AcademicSourceRecordEntity(
                notificationId = 101L,
                notificationFingerprint = "fp_multi_item_msg",
                groupName = "Computer Networks (CS-6)",
                groupNormalizedName = "computer networks (cs-6)",
                senderName = "Dr. Kamran",
                messageText = "1. Quiz 2 on Tuesday\n2. Assignment 3 due 18 Dec",
                messageTimestamp = 1_700_001_000_000L,
                isTruncatedSource = false,
                createdAt = 1_700_001_001_000L
            )
        )
        assertTrue(sharedSourceId > 0L)

        val quizItemId = db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "cn|quiz|quiz 2",
                primarySourceRecordId = sharedSourceId,
                itemType = AcademicItemType.QUIZ.name,
                isActionableTask = true,
                title = "Quiz 2",
                courseOrGroupName = "Computer Networks (CS-6)",
                groupNormalizedName = "computer networks (cs-6)",
                anchorKey = "quiz 2",
                dueDateLocal = "2026-12-08",
                dueTimeLocal = null,
                dueDateKind = DueDateKind.DATE_ONLY.name,
                dueTextRaw = "Tuesday",
                createdAt = 1_700_001_001_000L,
                updatedAt = 1_700_001_001_000L
            )
        )

        val assignmentItemId = db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "cn|assignment|assignment 3",
                primarySourceRecordId = sharedSourceId,
                itemType = AcademicItemType.ASSIGNMENT.name,
                isActionableTask = true,
                title = "Assignment 3",
                courseOrGroupName = "Computer Networks (CS-6)",
                groupNormalizedName = "computer networks (cs-6)",
                anchorKey = "assignment 3",
                dueDateLocal = "2026-12-18",
                dueTimeLocal = null,
                dueDateKind = DueDateKind.DATE_ONLY.name,
                dueTextRaw = "18 Dec",
                createdAt = 1_700_001_001_000L,
                updatedAt = 1_700_001_001_000L
            )
        )

        db.academicItemSourceDao().insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = quizItemId,
                sourceRecordId = sharedSourceId,
                relationType = SourceRelationType.ORIGIN.name,
                extractedSnippet = "1. Quiz 2 on Tuesday",
                linkedAt = 1_700_001_001_000L
            )
        )
        db.academicItemSourceDao().insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = assignmentItemId,
                sourceRecordId = sharedSourceId,
                relationType = SourceRelationType.ORIGIN.name,
                extractedSnippet = "2. Assignment 3 due 18 Dec",
                linkedAt = 1_700_001_001_000L
            )
        )

        // Delete first item: shared source MUST remain intact for second item
        val deletedQuiz = db.academicItemDao().deleteItemAndCleanupOrphans(quizItemId)
        assertEquals(1, deletedQuiz)
        assertNull(db.academicItemDao().getById(quizItemId))
        assertNotNull(db.academicItemDao().getById(assignmentItemId))
        assertEquals(1, db.academicSourceRecordDao().getCount())
        assertNotNull(db.academicSourceRecordDao().getById(sharedSourceId))

        val remainingSources = db.academicItemSourceDao().getSourcesForItem(assignmentItemId)
        assertEquals(1, remainingSources.size)
        assertEquals("2. Assignment 3 due 18 Dec", remainingSources[0].extractedSnippet)
        assertEquals("Dr. Kamran", remainingSources[0].senderName)

        // Delete second (last) item: now shared source becomes orphaned and MUST be cleaned up
        val deletedAssignment = db.academicItemDao().deleteItemAndCleanupOrphans(assignmentItemId)
        assertEquals(1, deletedAssignment)
        assertEquals(0, db.academicItemDao().getCount())
        assertEquals(0, db.academicItemSourceDao().getCount())
        assertEquals(0, db.academicSourceRecordDao().getCount())
    }

    @Test
    fun `multiple follow-up sources link to one item with typed relations and all clean up when item deleted`() = runBlocking {
        val originSourceId = db.academicSourceRecordDao().insertIgnore(
            AcademicSourceRecordEntity(
                notificationFingerprint = "fp_origin",
                groupName = "Advanced DBMS (CS 6th)",
                groupNormalizedName = "advanced dbms (cs 6th)",
                senderName = "Prof. Bilal",
                messageText = "Assignment 4 uploaded on LMS, due 15 Dec",
                messageTimestamp = 1_700_002_000_000L,
                createdAt = 1_700_002_000_100L
            )
        )
        val extensionSourceId = db.academicSourceRecordDao().insertIgnore(
            AcademicSourceRecordEntity(
                notificationFingerprint = "fp_extension",
                groupName = "Advanced DBMS (CS 6th)",
                groupNormalizedName = "advanced dbms (cs 6th)",
                senderName = "Prof. Bilal",
                messageText = "Assignment 4 deadline extended to 18 Dec 11:59 PM",
                messageTimestamp = 1_700_003_000_000L,
                createdAt = 1_700_003_000_100L
            )
        )
        val resourceSourceId = db.academicSourceRecordDao().insertIgnore(
            AcademicSourceRecordEntity(
                notificationFingerprint = "fp_resource",
                groupName = "Advanced DBMS (CS 6th)",
                groupNormalizedName = "advanced dbms (cs 6th)",
                senderName = "TA Hamza",
                messageText = "Rubric PDF for Assignment 4 attached",
                messageTimestamp = 1_700_004_000_000L,
                createdAt = 1_700_004_000_100L
            )
        )

        val itemId = db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "dbms|assignment|assignment 4",
                primarySourceRecordId = originSourceId,
                itemType = AcademicItemType.ASSIGNMENT.name,
                isActionableTask = true,
                title = "Assignment 4",
                courseOrGroupName = "Advanced DBMS (CS 6th)",
                groupNormalizedName = "advanced dbms (cs 6th)",
                anchorKey = "assignment 4",
                dueDateLocal = "2026-12-18",
                dueTimeLocal = "23:59",
                dueDateKind = DueDateKind.DATE_AND_TIME.name,
                createdAt = 1_700_002_000_100L,
                updatedAt = 1_700_004_000_100L
            )
        )

        db.academicItemSourceDao().insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = itemId,
                sourceRecordId = originSourceId,
                relationType = SourceRelationType.ORIGIN.name,
                linkedAt = 1_700_002_000_100L
            )
        )
        db.academicItemSourceDao().insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = itemId,
                sourceRecordId = extensionSourceId,
                relationType = SourceRelationType.DEADLINE_UPDATE.name,
                linkedAt = 1_700_003_000_100L
            )
        )
        db.academicItemSourceDao().insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = itemId,
                sourceRecordId = resourceSourceId,
                relationType = SourceRelationType.RESOURCE_LINK.name,
                linkedAt = 1_700_004_000_100L
            )
        )

        val linkedSources = db.academicItemSourceDao().getSourcesForItem(itemId)
        assertEquals(3, linkedSources.size)
        assertEquals(SourceRelationType.ORIGIN.name, linkedSources[0].relationType)
        assertEquals(SourceRelationType.DEADLINE_UPDATE.name, linkedSources[1].relationType)
        assertEquals(SourceRelationType.RESOURCE_LINK.name, linkedSources[2].relationType)

        db.academicItemDao().deleteItemAndCleanupOrphans(itemId)
        assertEquals(0, db.academicItemDao().getCount())
        assertEquals(0, db.academicItemSourceDao().getCount())
        assertEquals(0, db.academicSourceRecordDao().getCount())
    }

    @Test
    fun `clearing captured notifications preserves authoritative source records and academic item traceability`() = runBlocking {
        val notifId = db.capturedNotificationDao().insertIgnore(
            CapturedNotificationEntity(
                fingerprint = "fp_clear_test",
                packageName = "com.whatsapp",
                notificationKey = "0|com.whatsapp|99|g|1000",
                notificationId = 99,
                groupKey = "gk99",
                groupOrConversationName = "Mobile App development (CS-6)",
                isGroupConversation = true,
                isGroupSummary = false,
                senderName = "Dr. Sara",
                messageText = "Project demo on 20 Dec",
                notificationTimestamp = 1_700_005_000_000L,
                capturedAt = 1_700_005_001_000L,
                category = "msg",
                isMultipleMessages = false,
                bundleMessageCount = 1,
                isHiddenPreview = false,
                isTruncated = false,
                rawExtrasJson = "{}"
            )
        )

        val sourceId = db.academicSourceRecordDao().insertIgnore(
            AcademicSourceRecordEntity(
                notificationId = notifId,
                notificationFingerprint = "fp_clear_test",
                groupName = "Mobile App development (CS-6)",
                groupNormalizedName = "mobile app development (cs-6)",
                senderName = "Dr. Sara",
                messageText = "Project demo on 20 Dec",
                messageTimestamp = 1_700_005_000_000L,
                createdAt = 1_700_005_002_000L
            )
        )

        val itemId = db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "mad|presentation|project demo",
                primarySourceRecordId = sourceId,
                itemType = AcademicItemType.PRESENTATION.name,
                isActionableTask = true,
                title = "Project demo",
                courseOrGroupName = "Mobile App development (CS-6)",
                groupNormalizedName = "mobile app development (cs-6)",
                dueDateLocal = "2026-12-20",
                dueTimeLocal = null,
                dueDateKind = DueDateKind.DATE_ONLY.name,
                createdAt = 1_700_005_002_000L,
                updatedAt = 1_700_005_002_000L
            )
        )
        db.academicItemSourceDao().insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = itemId,
                sourceRecordId = sourceId,
                relationType = SourceRelationType.ORIGIN.name,
                linkedAt = 1_700_005_002_000L
            )
        )

        // Simulate clearing captured WhatsApp notification history while detaching soft link
        db.capturedNotificationDao().deleteAll()
        val detached = db.academicSourceRecordDao().detachFromCapturedNotifications()

        assertEquals(1, detached)
        assertEquals(0, db.capturedNotificationDao().getUniqueCount())
        val survivingSources = db.academicItemSourceDao().getSourcesForItem(itemId)
        assertEquals(1, survivingSources.size)
        assertNull(survivingSources[0].notificationId)
        assertEquals("Project demo on 20 Dec", survivingSources[0].messageText)
        assertEquals("Dr. Sara", survivingSources[0].senderName)
        assertEquals(1_700_005_000_000L, survivingSources[0].messageTimestamp)
    }

    @Test
    fun `actionable tasks sort by active status then civil date then optional explicit time without fabricating timestamps`() = runBlocking {
        val now = 1_700_010_000_000L
        db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "k_undated",
                itemType = AcademicItemType.ASSIGNMENT.name,
                isActionableTask = true,
                title = "Undated Assignment",
                courseOrGroupName = "CS-6",
                groupNormalizedName = "cs-6",
                dueDateLocal = null,
                dueTimeLocal = null,
                dueDateKind = DueDateKind.NONE.name,
                createdAt = now,
                updatedAt = now
            )
        )
        db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "k_date_only_15",
                itemType = AcademicItemType.QUIZ.name,
                isActionableTask = true,
                title = "Dec 15 Date-Only Quiz",
                courseOrGroupName = "CS-6",
                groupNormalizedName = "cs-6",
                dueDateLocal = "2026-12-15",
                dueTimeLocal = null,
                dueDateKind = DueDateKind.DATE_ONLY.name,
                createdAt = now,
                updatedAt = now
            )
        )
        db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "k_timed_15_morning",
                itemType = AcademicItemType.EXAM.name,
                isActionableTask = true,
                title = "Dec 15 09:00 Exam",
                courseOrGroupName = "CS-6",
                groupNormalizedName = "cs-6",
                dueDateLocal = "2026-12-15",
                dueTimeLocal = "09:00",
                dueDateKind = DueDateKind.DATE_AND_TIME.name,
                createdAt = now,
                updatedAt = now
            )
        )
        db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "k_completed_earlier",
                itemType = AcademicItemType.ASSIGNMENT.name,
                isActionableTask = true,
                title = "Completed Dec 10 Assignment",
                courseOrGroupName = "CS-6",
                groupNormalizedName = "cs-6",
                dueDateLocal = "2026-12-10",
                dueTimeLocal = "12:00",
                dueDateKind = DueDateKind.DATE_AND_TIME.name,
                status = AcademicItemStatus.COMPLETED.name,
                completedAt = now,
                createdAt = now,
                updatedAt = now
            )
        )
        db.academicItemDao().insertIgnore(
            AcademicItemEntity(
                dedupKey = "k_info_notice",
                itemType = AcademicItemType.ANNOUNCEMENT.name,
                isActionableTask = false,
                title = "Room changed to Lab 3",
                courseOrGroupName = "CS-6",
                groupNormalizedName = "cs-6",
                createdAt = now,
                updatedAt = now
            )
        )

        val actionable = db.academicItemDao().observeActionableTasks().first()
        assertEquals(4, actionable.size)
        assertEquals("Dec 15 09:00 Exam", actionable[0].title)
        assertEquals("Dec 15 Date-Only Quiz", actionable[1].title)
        assertNull(actionable[1].dueTimeLocal)
        assertEquals("Undated Assignment", actionable[2].title)
        assertEquals("Completed Dec 10 Assignment", actionable[3].title)

        val informational = db.academicItemDao().observeInformationalItems().first()
        assertEquals(1, informational.size)
        assertEquals("Room changed to Lab 3", informational[0].title)
    }

    private fun createV1Tables(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `captured_notifications` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `fingerprint` TEXT NOT NULL,
                `packageName` TEXT NOT NULL,
                `notificationKey` TEXT NOT NULL,
                `notificationId` INTEGER NOT NULL,
                `groupKey` TEXT,
                `groupOrConversationName` TEXT NOT NULL,
                `isGroupConversation` INTEGER NOT NULL,
                `isGroupSummary` INTEGER NOT NULL,
                `senderName` TEXT NOT NULL,
                `messageText` TEXT NOT NULL,
                `notificationTimestamp` INTEGER NOT NULL,
                `capturedAt` INTEGER NOT NULL,
                `category` TEXT NOT NULL,
                `captureStatus` TEXT NOT NULL,
                `isMultipleMessages` INTEGER NOT NULL,
                `bundleMessageCount` INTEGER NOT NULL,
                `isHiddenPreview` INTEGER NOT NULL,
                `isTruncated` INTEGER NOT NULL,
                `isRemovedFromShade` INTEGER NOT NULL,
                `removedAt` INTEGER,
                `removalReason` TEXT,
                `updateCount` INTEGER NOT NULL,
                `rawExtrasJson` TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_captured_notifications_fingerprint` ON `captured_notifications` (`fingerprint`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_captured_notifications_notificationKey` ON `captured_notifications` (`notificationKey`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_captured_notifications_notificationTimestamp` ON `captured_notifications` (`notificationTimestamp`)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `diagnostic_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `level` TEXT NOT NULL,
                `tag` TEXT NOT NULL,
                `message` TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `capture_stats` (
                `id` INTEGER PRIMARY KEY NOT NULL,
                `totalNotificationsCaptured` INTEGER NOT NULL,
                `duplicatesFiltered` INTEGER NOT NULL,
                `updatesProcessed` INTEGER NOT NULL,
                `removalsTracked` INTEGER NOT NULL,
                `lastCapturedAt` INTEGER,
                `lastRemovedAt` INTEGER
            )
            """.trimIndent()
        )
    }
}
