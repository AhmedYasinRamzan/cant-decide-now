package com.example

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DiscoveredGroupEntity
import com.example.data.model.CaptureStatus
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.GroupDiscoveryRejectionReason
import com.example.data.model.GroupDiscoveryResult
import com.example.data.model.ListenerStatus
import com.example.data.model.WhatsAppGroupDiscovery
import com.example.data.repository.NotificationRepository
import com.example.diagnostics.DiagnosticAppInfo
import com.example.diagnostics.DiagnosticExporter
import com.example.service.WhatsAppNotificationExtractor
import com.example.service.WhatsAppNotificationListenerService
import com.example.ui.screens.GroupManagementScreen
import com.example.ui.theme.NoticeCaptureTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppStage1MvpFoundationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: NotificationRepository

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
            enforceSelectedGroupFilter = true
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `migration 1 to 2 preserves captured notifications, logs, and stats while creating discovered_groups`(): Unit = runBlocking {
        val dbFile = File(context.cacheDir, "migration_v1_to_v2_test.db")
        if (dbFile.exists()) dbFile.delete()

        val v1Callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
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
                    'fp_legacy_1', 'com.whatsapp', '0|com.whatsapp|1|g|1000', 1, 'gk1',
                    'Legacy Course Group', 1, 0, 'Prof. Ahmad', 'Legacy midterm notice',
                    1700000000000, 1700000001000, 'msg', 'NEW', 0,
                    1, 0, 0, 0, NULL, NULL, 0, '{}'
                )
                """.trimIndent()
            )
            v1Db.execSQL(
                "INSERT INTO diagnostic_logs (timestamp, level, tag, message) VALUES (1700000002000, 'INFO', 'CaptureRepo', 'Legacy log entry')"
            )
            v1Db.execSQL(
                "INSERT INTO capture_stats (id, totalNotificationsCaptured, duplicatesFiltered, updatesProcessed, removalsTracked, lastCapturedAt, lastRemovedAt) VALUES (1, 7, 2, 1, 1, 1700000001000, NULL)"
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
            assertEquals("Legacy Course Group", captured[0].groupOrConversationName)
            assertEquals("Legacy midterm notice", captured[0].messageText)

            val logs = migratedDb.diagnosticLogDao().getRecentSnapshot()
            assertEquals(1, logs.size)
            assertEquals("Legacy log entry", logs[0].message)

            val stats = migratedDb.captureStatsDao().getStats()!!
            assertEquals(7, stats.totalNotificationsCaptured)
            assertEquals(2, stats.duplicatesFiltered)

            assertEquals(0, migratedDb.discoveredGroupDao().getTotalCount())
            val insertedId = migratedDb.discoveredGroupDao().insertIgnore(
                DiscoveredGroupEntity(
                    normalizedName = "computer networks (cs-6)",
                    displayName = "Computer Networks (CS-6)",
                    isSelected = false,
                    firstDiscoveredAt = 1_700_000_050_000L,
                    lastSeenAt = 1_700_000_050_000L
                )
            )
            assertTrue(insertedId > 0L)
            migratedDb.discoveredGroupDao().setSelectedById(insertedId, true)
            assertEquals(1, migratedDb.discoveredGroupDao().getSelectedCount())
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `WhatsAppGroupDiscovery accurately distinguishes groups from DMs, calls, summaries, and title-only ambiguity`() {
        val validGroup = basePayload(
            title = "\u200EMachine Learning\u200F  (CS\u20136) ",
            messagingStyleIsGroup = true,
            extraIsGroup = true
        )
        val validResult = WhatsAppGroupDiscovery.evaluateCandidate(validGroup)
        assertTrue(validResult is GroupDiscoveryResult.Discovered)
        val candidate = (validResult as GroupDiscoveryResult.Discovered).candidate
        assertEquals("Machine Learning (CS\u20136)", candidate.displayName)
        assertEquals("machine learning (cs-6)", candidate.normalizedName)

        val personalDm = basePayload(
            title = "Ali",
            messagingStyleIsGroup = false,
            extraIsGroup = false
        )
        assertEquals(
            GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.MISSING_EXPLICIT_GROUP_METADATA),
            WhatsAppGroupDiscovery.evaluateCandidate(personalDm)
        )

        val titleOnlyAmbiguous = basePayload(
            title = "CS-301",
            messagingStyleIsGroup = false,
            extraIsGroup = null
        )
        assertEquals(
            GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.MISSING_EXPLICIT_GROUP_METADATA),
            WhatsAppGroupDiscovery.evaluateCandidate(titleOnlyAmbiguous)
        )

        val summary = basePayload(
            title = "WhatsApp Summary",
            isGroupSummary = true,
            messagingStyleIsGroup = true
        )
        assertEquals(
            GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.SUMMARY_NOTIFICATION),
            WhatsAppGroupDiscovery.evaluateCandidate(summary)
        )

        val callNotif = basePayload(
            title = "Incoming voice call",
            category = Notification.CATEGORY_CALL,
            messagingStyleIsGroup = true
        )
        assertEquals(
            GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.CALL_NOTIFICATION),
            WhatsAppGroupDiscovery.evaluateCandidate(callNotif)
        )

        val statusNotif = basePayload(
            title = "WhatsApp",
            captureStatus = CaptureStatus.SYSTEM_STATUS,
            messagingStyleIsGroup = true
        )
        assertEquals(
            GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.NON_CONVERSATION_STATUS),
            WhatsAppGroupDiscovery.evaluateCandidate(statusNotif)
        )

        val genericTitle = basePayload(
            title = "WhatsApp",
            messagingStyleIsGroup = true,
            extraIsGroup = true
        )
        assertEquals(
            GroupDiscoveryResult.Rejected(GroupDiscoveryRejectionReason.GENERIC_OR_BLANK_TITLE),
            WhatsAppGroupDiscovery.evaluateCandidate(genericTitle)
        )
    }

    @Test
    fun `group discovery deduplicates normalized variants, preserves selection state, and enforces filter across post and sync`() = runBlocking {
        // 1. First message in Group A arrives before user selects it -> Group A discovered as unselected, message NOT stored
        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()
        val sara = Person.Builder().setName("Sara").build()

        val groupANotif1 = NotificationCompat.Builder(context, "wa_msg")
            .setShortcutId("jid_algo_group")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Analysis of Algorithm (CS-6)")
                    .setGroupConversation(true)
                    .addMessage("Assignment 1 uploaded", 1_700_000_010_000L, ali)
            )
            .build()
        val groupASbn1 = buildSbn("com.whatsapp", 10, "tag_algo", groupANotif1, 1_700_000_010_000L)
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(groupASbn1))

        assertTrue(repository.capturedNotifications.first().isEmpty())
        val groupsAfterFirst = repository.discoveredGroups.first()
        assertEquals(1, groupsAfterFirst.size)
        assertFalse(groupsAfterFirst[0].isSelected)
        assertEquals(1, groupsAfterFirst[0].seenNotificationCount)

        // 2. Invisible bidi/casing variant of Group A arrives -> merges into SAME discovered group row (no duplicate)
        val groupANotifVariant = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle(" \u200Eanalysis of algorithm  (cs\u20136) ")
                    .setGroupConversation(true)
                    .addMessage("Quiz 1 next Tuesday", 1_700_000_020_000L, sara)
            )
            .build()
        val groupASbnVariant = buildSbn("com.whatsapp", 11, "tag_algo_2", groupANotifVariant, 1_700_000_020_000L)
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(groupASbnVariant))

        val groupsAfterVariant = repository.discoveredGroups.first()
        assertEquals(1, groupsAfterVariant.size)
        assertEquals(2, groupsAfterVariant[0].seenNotificationCount)
        assertTrue(repository.capturedNotifications.first().isEmpty())

        // 3. User selects Group A -> subsequent incoming notification IS captured; personal DM & unselected Group B are ignored
        val groupAId = groupsAfterVariant[0].id
        repository.setGroupSelected(groupAId, true)

        val groupANotifSelected = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Analysis of Algorithm (CS-6)")
                    .setGroupConversation(true)
                    .addMessage("Midterm syllabus is Chapter 1 to 4", 1_700_000_030_000L, ali)
            )
            .build()
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(
                buildSbn("com.whatsapp", 12, "tag_algo", groupANotifSelected, 1_700_000_030_000L)
            )
        )

        val groupBNotif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Hostel Canteen Chat")
                    .setGroupConversation(true)
                    .addMessage("Tea is ready", 1_700_000_031_000L, sara)
            )
            .build()
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(
                buildSbn("com.whatsapp", 13, "tag_canteen", groupBNotif, 1_700_000_031_000L)
            )
        )

        val personalNotif = NotificationCompat.Builder(context, "wa_dm")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setGroupConversation(false)
                    .addMessage("Hey are you free for lunch?", 1_700_000_032_000L, Person.Builder().setName("Usman").build())
            )
            .build()
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(
                buildSbn("com.whatsapp", 14, "tag_dm", personalNotif, 1_700_000_032_000L)
            )
        )

        // Sync active batch containing selected Group A + unselected Group B + personal DM
        val syncSelectedGroupANotif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Analysis of Algorithm (CS-6)")
                    .setGroupConversation(true)
                    .addMessage("Project presentation Friday", 1_700_000_040_000L, sara)
            )
            .build()
        repository.syncActiveNotifications(
            listOf(
                WhatsAppNotificationExtractor.extract(
                    buildSbn("com.whatsapp", 15, "tag_algo_sync", syncSelectedGroupANotif, 1_700_000_040_000L)
                ),
                WhatsAppNotificationExtractor.extract(
                    buildSbn("com.whatsapp", 16, "tag_canteen_sync", groupBNotif, 1_700_000_041_000L)
                ),
                WhatsAppNotificationExtractor.extract(
                    buildSbn("com.whatsapp", 17, "tag_dm_sync", personalNotif, 1_700_000_042_000L)
                )
            )
        )

        val captured = repository.capturedNotifications.first()
        assertEquals(2, captured.size)
        assertTrue(captured.all { it.groupOrConversationName.contains("Algorithm", ignoreCase = true) })
        assertFalse(captured.any { it.messageText.contains("Tea is ready") })
        assertFalse(captured.any { it.messageText.contains("lunch") })

        val discoveredFinal = repository.discoveredGroups.first()
        assertEquals(2, discoveredFinal.size)
        assertTrue(discoveredFinal.first { it.id == groupAId }.isSelected)
        assertFalse(discoveredFinal.first { it.displayName == "Hostel Canteen Chat" }.isSelected)

        // Clearing diagnostic logs must NOT erase discovered groups or selection states
        repository.clearDiagnosticLogs()
        assertEquals(2, repository.discoveredGroups.first().size)
        assertEquals(1, repository.selectedGroupCount.first())
    }

    @Test
    fun `listener keeps umbrella summary skipped when sibling children are unselected and hides group names from export`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiscoveredGroups()

        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()

        // Child notification from an unselected group sitting in shade
        val unselectedChildNotif = NotificationCompat.Builder(context, "wa_msg")
            .setGroup("wa_shade_grp")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Private Family Chat")
                    .setGroupConversation(true)
                    .addMessage("Family secret dinner", 1_700_000_100_000L, ali)
            )
            .build()
        val unselectedChildSbn = buildSbn("com.whatsapp", 201, "tag_family", unselectedChildNotif, 1_700_000_100_000L)

        // Umbrella summary sharing groupKey
        val summaryNotif = NotificationCompat.Builder(context, "wa_sum")
            .setContentTitle("WhatsApp")
            .setContentText("1 new message")
            .setStyle(NotificationCompat.InboxStyle().addLine("Private Family Chat: Ali: Family secret dinner"))
            .setGroup("wa_shade_grp")
            .setGroupSummary(true)
            .build()
        val summarySbn = buildSbn("com.whatsapp", 0, "summary", summaryNotif, 1_700_000_100_050L)

        val controller = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service = controller.create().get()
        service.activeNotificationsProvider = { emptyArray() }
        service.onListenerConnected()

        service.onNotificationPosted(unselectedChildSbn)
        service.onNotificationPosted(summarySbn)
        service.awaitQueuedEventsForTesting()

        assertTrue(app.repository.capturedNotifications.first().isEmpty())
        val discovered = app.repository.discoveredGroups.first()
        assertEquals(1, discovered.size)
        assertEquals("Private Family Chat", discovered[0].displayName)
        assertFalse(discovered[0].isSelected)

        val logs = app.repository.diagnosticLogs.first()
        assertTrue(logs.any { it.tag == "CaptureRepo" && it.message.contains("SKIPPED_UMBRELLA_SUMMARY") })
        assertTrue(logs.any { it.tag == "GroupFilter" && it.message.contains("DISCOVERED_GROUP_UNSELECTED") })
        val logText = logs.joinToString("\n") { it.message }
        assertFalse(logText.contains("Private Family Chat"))
        assertFalse(logText.contains("Family secret dinner"))

        val exportPayload = app.repository.buildDiagnosticExportPayload { dbStatus ->
            DiagnosticAppInfo(
                applicationId = "com.aistudio.noticecapture.wxlkmp",
                appVersionName = "1.0",
                appVersionCode = 1L,
                androidVersion = "14",
                sdkInt = 34,
                manufacturer = "OnePlus",
                model = "LE2115",
                notificationAccessGranted = true,
                listenerConnected = true,
                listenerConnectedAt = 1_700_000_090_000L,
                listenerDisconnectedAt = null,
                activeWhatsAppShadeCount = 2,
                databaseStatus = dbStatus
            )
        }
        val zipBytes = ByteArrayOutputStream()
        DiagnosticExporter.writeZipToStream(exportPayload, zipBytes)
        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zipBytes.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val combinedZip = entries.values.joinToString("\n")
        assertFalse(combinedZip.contains("Private Family Chat"))
        assertFalse(combinedZip.contains("Family secret dinner"))

        val summaryJson = JSONObject(entries.getValue(DiagnosticExporter.ENTRY_CAPTURE_SUMMARY))
        val discoveryJson = summaryJson.getJSONObject("groupDiscovery")
        assertEquals(1, discoveryJson.getInt("discoveredGroupCount"))
        assertEquals(0, discoveryJson.getInt("selectedGroupCount"))
        assertEquals(1, discoveryJson.getInt("unselectedGroupCount"))

        controller.destroy()
    }

    @Test
    fun `GroupManagementScreen renders empty state and toggles discovered groups`() {
        composeRule.setContent {
            NoticeCaptureTheme {
                GroupManagementScreen(
                    discoveredGroups = emptyList(),
                    listenerStatus = ListenerStatus(isPermissionGranted = true, isServiceConnected = true),
                    onToggleGroupSelection = { _, _ -> },
                    onOpenNotificationSettings = {},
                    onRequestRebind = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("groups_empty_state").assertIsDisplayed()
    }

    @Test
    fun `GroupManagementScreen displays selected and unselected groups and dispatches selection toggles`() {
        var toggledArgs: Pair<Long, Boolean>? = null
        val groups = listOf(
            DiscoveredGroupEntity(
                id = 10L,
                normalizedName = "machine learning (cs-6)",
                displayName = "Machine Learning (CS-6)",
                isSelected = true,
                firstDiscoveredAt = 1_700_000_000_000L,
                lastSeenAt = 1_700_000_010_000L,
                seenNotificationCount = 4
            ),
            DiscoveredGroupEntity(
                id = 20L,
                normalizedName = "hostel cricket group",
                displayName = "Hostel Cricket Group",
                isSelected = false,
                firstDiscoveredAt = 1_700_000_005_000L,
                lastSeenAt = 1_700_000_015_000L,
                seenNotificationCount = 2
            )
        )

        composeRule.setContent {
            NoticeCaptureTheme {
                GroupManagementScreen(
                    discoveredGroups = groups,
                    listenerStatus = ListenerStatus(isPermissionGranted = true, isServiceConnected = true),
                    onToggleGroupSelection = { id, selected -> toggledArgs = id to selected },
                    onOpenNotificationSettings = {},
                    onRequestRebind = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("groups_count_selected").assertIsDisplayed()
        composeRule.onNodeWithTag("groups_count_discovered").assertIsDisplayed()
        composeRule.onNodeWithTag("groups_count_unselected").assertIsDisplayed()

        composeRule.onNodeWithTag("groups_list")
            .performScrollToNode(hasTestTag("group_card_10"))
        composeRule.onNodeWithText("Machine Learning (CS-6)").assertIsDisplayed()
        composeRule.onNodeWithTag("group_toggle_10").performClick()
        assertEquals(10L to false, toggledArgs)

        composeRule.onNodeWithTag("groups_list")
            .performScrollToNode(hasTestTag("group_card_20"))
        composeRule.onNodeWithText("Hostel Cricket Group").assertIsDisplayed()
        composeRule.onNodeWithTag("group_toggle_20").performClick()
        assertEquals(20L to true, toggledArgs)
    }

    private fun basePayload(
        title: String,
        isGroupSummary: Boolean = false,
        captureStatus: CaptureStatus = CaptureStatus.NEW,
        category: String? = Notification.CATEGORY_MESSAGE,
        messagingStyleIsGroup: Boolean? = null,
        extraIsGroup: Boolean? = null
    ): ExtractedNotificationPayload {
        return ExtractedNotificationPayload(
            packageName = "com.whatsapp",
            notificationKey = "0|com.whatsapp|1|tag|1000",
            notificationId = 1,
            tag = "tag",
            groupKey = "gk",
            groupOrConversationName = title,
            isGroupConversation = (messagingStyleIsGroup == true) || (extraIsGroup == true),
            isGroupSummary = isGroupSummary,
            postTime = 1_700_000_000_000L,
            category = category,
            visibility = Notification.VISIBILITY_PUBLIC,
            isHiddenPreview = captureStatus == CaptureStatus.HIDDEN_PREVIEW,
            isMultipleMessages = false,
            isTruncated = false,
            captureStatus = captureStatus,
            messages = emptyList(),
            primarySender = "Sender",
            primaryMessageText = "Test body",
            rawExtrasJson = "{}",
            messagingStyleIsGroupConversation = messagingStyleIsGroup,
            extraIsGroupConversation = extraIsGroup,
            conversationTitleRaw = title
        )
    }

    @Suppress("DEPRECATION")
    private fun buildSbn(
        pkg: String,
        id: Int,
        tag: String?,
        notification: Notification,
        postTime: Long
    ): StatusBarNotification {
        val user = UserHandle.getUserHandleForUid(0)
        return StatusBarNotification(pkg, pkg, id, tag, 1000, 0, 0, notification, user, postTime)
    }
}
