package com.example

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistStorage
import com.example.data.local.WhitelistDryRunStorage
import com.example.data.model.TestResultState
import com.example.data.model.WhitelistDryRunOutcome
import com.example.data.model.WhitelistMatchKind
import com.example.data.repository.NotificationRepository
import com.example.diagnostics.DiagnosticAppInfo
import com.example.diagnostics.DiagnosticExporter
import com.example.service.ListenerStateTracker
import com.example.service.WhatsAppNotificationExtractor
import com.example.service.WhatsAppNotificationListenerService
import com.example.ui.screens.DeveloperDiagnosticsScreen
import com.example.ui.theme.NoticeCaptureTheme
import com.example.ui.viewmodel.DeveloperDiagnosticsUiState
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppStage2ADryRunRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var dryRunStorage: WhitelistDryRunStorage
    private lateinit var repository: NotificationRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dryRunStorage = WhitelistDryRunStorage(context).apply { clearAll() }
        repository = NotificationRepository(
            notificationDao = db.capturedNotificationDao(),
            diagnosticLogDao = db.diagnosticLogDao(),
            statsDao = db.captureStatsDao(),
            runInTransaction = { block -> db.withTransaction { block() } },
            whitelistDryRunStorage = dryRunStorage
        )
    }

    @After
    fun tearDown() {
        dryRunStorage.clearAll()
        db.close()
    }

    @Test
    fun `extractor inspects shortcutId, tag, and separate group flags without changing capture fields`() {
        val you = Person.Builder().setName("You").build()
        val sender = Person.Builder().setName("Prof. Tariq").build()
        val notif = NotificationCompat.Builder(context, "wa_grp")
            .setShortcutId("120363044449999@g.us")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Machine Learning (CS-6)")
                    .setGroupConversation(true)
                    .addMessage("Lecture slides uploaded", 1_700_000_000_000L, sender)
            )
            .build()

        val sbn = buildSbn("com.whatsapp", 1, "120363044449999@g.us", notif, 1_700_000_000_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertEquals("120363044449999@g.us", payload.shortcutId)
        assertEquals("120363044449999@g.us", payload.tag)
        assertEquals(true, payload.messagingStyleIsGroupConversation)
        assertEquals(true, payload.extraIsGroupConversation)
        assertEquals("Machine Learning (CS-6)", payload.conversationTitleRaw)
        assertTrue(payload.isGroupConversation)

        val rawJson = JSONObject(payload.rawExtrasJson)
        val meta = rawJson.getJSONObject("notificationMeta")
        assertEquals("120363044449999@g.us", meta.getString("shortcutId"))

        val diag = rawJson.getJSONObject("extractionDiagnostics")
        assertEquals(true, diag.getBoolean("messagingStyleIsGroupConversation"))
        assertEquals(true, diag.getBoolean("extraIsGroupConversation"))
        val dryRun = diag.getJSONObject("whitelistDryRun")
        assertEquals(WhitelistDryRunOutcome.MATCHED_APPROVED_GROUP.name, dryRun.getString("outcome"))
        assertEquals(WhitelistMatchKind.EXACT_RAW.name, dryRun.getString("matchKind"))
        assertEquals(4, dryRun.getInt("whitelistSlot"))

        // Check MessagingStyle when EXTRA_IS_GROUP_CONVERSATION key is absent from extras
        val missingFlagNotif = NotificationCompat.Builder(context, "wa_grp")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Machine Learning (CS-6)")
                    .setGroupConversation(true)
                    .addMessage("Key removed test", 1_700_000_002_000L, sender)
            )
            .build()
        missingFlagNotif.extras.remove(Notification.EXTRA_IS_GROUP_CONVERSATION)
        val missingFlagPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 1, "tag_missing", missingFlagNotif, 1_700_000_002_000L)
        )
        assertEquals(false, missingFlagPayload.messagingStyleIsGroupConversation)
        assertEquals(null, missingFlagPayload.extraIsGroupConversation)

        // Check non-MessagingStyle notification with explicit EXTRA_IS_GROUP_CONVERSATION
        val bigTextExtras = Bundle().apply {
            putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, "Advanced DBMS (CS 6th)")
            putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, true)
        }
        val bigTextNotif = NotificationCompat.Builder(context, "wa_big")
            .setShortcutId("sc_dbms")
            .setContentTitle("Advanced DBMS (CS 6th): TA")
            .setContentText("Lab quiz tomorrow")
            .addExtras(bigTextExtras)
            .build()
        val bigTextPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 2, "tag_dbms", bigTextNotif, 1_700_000_005_000L)
        )
        assertEquals(null, bigTextPayload.messagingStyleIsGroupConversation)
        assertEquals(true, bigTextPayload.extraIsGroupConversation)
        assertEquals("sc_dbms", bigTextPayload.shortcutId)
    }

    @Test
    fun `listener evaluates incoming and synced notifications in dry-run mode while enforcing selected-group filter`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiscoveredGroups()
        app.repository.ensureGroupSelectedForMonitoring("CS /AI (student's) Official Group")

        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()

        val approvedNotif = NotificationCompat.Builder(context, "wa_msg")
            .setShortcutId("12036311111@g.us")
            .setGroup("wa_group_all")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS /AI (student\u2019s) Official Group")
                    .setGroupConversation(true)
                    .addMessage("Approved message body", 1_700_000_100_000L, ali)
            )
            .build()
        val approvedSbn = buildSbn("com.whatsapp", 1, "12036311111@g.us", approvedNotif, 1_700_000_100_000L)

        val otherGroupNotif = NotificationCompat.Builder(context, "wa_msg")
            .setShortcutId("12036322222@g.us")
            .setGroup("wa_group_all")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("Weekend Cricket Club")
                    .setGroupConversation(true)
                    .addMessage("Non-whitelisted group body", 1_700_000_101_000L, ali)
            )
            .build()
        val otherGroupSbn = buildSbn("com.whatsapp", 1, "12036322222@g.us", otherGroupNotif, 1_700_000_101_000L)

        val personalNotif = NotificationCompat.Builder(context, "wa_msg")
            .setShortcutId("923001234567@s.whatsapp.net")
            .setGroup("wa_group_all")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setGroupConversation(false)
                    .addMessage("Personal DM body", 1_700_000_102_000L, Person.Builder().setName("Bilal").build())
            )
            .build()
        val personalSbn = buildSbn("com.whatsapp", 1, "923001234567@s.whatsapp.net", personalNotif, 1_700_000_102_000L)

        val summaryNotif = NotificationCompat.Builder(context, "wa_sum")
            .setContentTitle("WhatsApp")
            .setContentText("3 messages from 3 chats")
            .setGroup("wa_group_all")
            .setGroupSummary(true)
            .build()
        val summarySbn = buildSbn("com.whatsapp", 1, null, summaryNotif, 1_700_000_103_000L)

        val statusNotif = NotificationCompat.Builder(context, "wa_sys")
            .setContentTitle("WhatsApp")
            .setContentText("Checking for new messages")
            .build()
        val statusSbn = buildSbn("com.whatsapp", 11, null, statusNotif, 1_700_000_104_000L)

        val controller = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service = controller.create().get()
        // Sync active notifications on bind with 1 selected group already sitting in shade
        service.activeNotificationsProvider = { arrayOf(approvedSbn) }
        service.onListenerConnected()

        // Also receive incoming notifications via onNotificationPosted
        service.onNotificationPosted(otherGroupSbn)
        service.onNotificationPosted(personalSbn)
        service.onNotificationPosted(summarySbn)
        service.onNotificationPosted(statusSbn)
        service.awaitQueuedEventsForTesting()

        // Only selected group message enters captured_notifications; unselected group, personal DM, summary, and status are excluded
        val saved = app.repository.capturedNotifications.first()
        assertEquals(1, saved.size)
        assertTrue(saved.any { it.messageText == "Approved message body" })

        // Dynamic discovery tracks both groups while ignoring personal DM, summary, and status
        val discovered = app.repository.discoveredGroups.first()
        assertEquals(2, discovered.size)
        assertTrue(discovered.any { it.displayName == "CS /AI (student\u2019s) Official Group" && it.isSelected })
        assertTrue(discovered.any { it.displayName == "Weekend Cricket Club" && !it.isSelected })

        val dryRunSummary = app.repository.whitelistDryRunSummary.first()
        assertEquals(5, dryRunSummary.totalEvaluated)
        assertEquals(1, dryRunSummary.syncEvaluated)
        assertEquals(4, dryRunSummary.postedEvaluated)
        assertEquals(1, dryRunSummary.matchedApprovedGroupCount)
        assertEquals(1, dryRunSummary.matchedNormalizedCount)
        assertEquals(1, dryRunSummary.rejectedNonWhitelistedGroupCount)
        assertEquals(1, dryRunSummary.rejectedDirectChatCount)
        assertEquals(1, dryRunSummary.skippedSummaryCount)
        assertEquals(1, dryRunSummary.ignoredNonConversationCount)
        assertEquals(3, dryRunSummary.shortcutIdPresentCount)
        assertEquals(3, dryRunSummary.tagPresentCount)

        val slot2 = dryRunSummary.groupBreakdown.first { it.slot == 2 }
        assertEquals(1, slot2.totalMatches)
        assertEquals(1, slot2.normalizedMatches)
        assertEquals(1, slot2.syncMatches)
        assertEquals(1, slot2.distinctShortcutHashCount)
        assertEquals(1, slot2.distinctTagHashCount)

        // Verify diagnostic logs & export ZIP remain 100% privacy-safe
        val logs = app.repository.diagnosticLogs.first()
        val combinedLogs = logs.joinToString("\n") { "${it.tag}|${it.message}" }
        assertFalse(combinedLogs.contains("Weekend Cricket Club"))
        assertFalse(combinedLogs.contains("Non-whitelisted group body"))
        assertFalse(combinedLogs.contains("Personal DM body"))
        assertFalse(combinedLogs.contains("Bilal"))
        assertFalse(combinedLogs.contains("12036311111@g.us"))
        assertFalse(combinedLogs.contains("923001234567"))

        val exportPayload = app.repository.buildDiagnosticExportPayload { dbStatus ->
            DiagnosticAppInfo(
                applicationId = "com.aistudio.noticecapture.wxlkmp",
                appVersionName = "1.0",
                appVersionCode = 1L,
                androidVersion = "14",
                sdkInt = 34,
                manufacturer = "OnePlus",
                model = "LE2117",
                notificationAccessGranted = true,
                listenerConnected = true,
                listenerConnectedAt = 1_700_000_090_000L,
                listenerDisconnectedAt = null,
                activeWhatsAppShadeCount = 4,
                databaseStatus = dbStatus
            )
        }
        val zipOut = ByteArrayOutputStream()
        DiagnosticExporter.writeZipToStream(exportPayload, zipOut)
        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zipOut.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val combinedZip = entries.values.joinToString("\n")
        assertFalse(combinedZip.contains("Weekend Cricket Club"))
        assertFalse(combinedZip.contains("CS /AI"))
        assertFalse(combinedZip.contains("Approved message body"))
        assertFalse(combinedZip.contains("12036311111@g.us"))
        assertFalse(combinedZip.contains("923001234567"))

        val summaryJson = JSONObject(entries.getValue(DiagnosticExporter.ENTRY_CAPTURE_SUMMARY))
        val dryRunExport = summaryJson.getJSONObject("whitelistDryRun")
        assertEquals(5, dryRunExport.getInt("totalEvaluated"))
        assertEquals(1, dryRunExport.getInt("matchedApprovedGroupCount"))
        assertEquals(1, dryRunExport.getJSONObject("approvedGroupSlotBreakdown").getJSONObject("G2").getInt("totalMatches"))

        controller.destroy()
    }

    @Test
    fun `clearing diagnostic logs preserves dry-run stats while resetWhitelistDryRunStats clears only dry-run counters`() = runBlocking {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        try {
            val checklistStorage = ChecklistStorage(context).apply {
                clearAll()
                saveState(1, TestResultState.PASSED)
            }
            val viewModel = MainViewModel(
                repository = repository,
                listenerStateTracker = ListenerStateTracker(),
                checklistStorage = checklistStorage
            )

            val notif = NotificationCompat.Builder(context, "wa_msg")
                .setShortcutId("g_algo")
                .setStyle(
                    NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                        .setConversationTitle("Analysis of Algorithm (CS-6)")
                        .setGroupConversation(true)
                        .addMessage("Midterm syllabus posted", 1_700_000_200_000L, Person.Builder().setName("Dr. Umar").build())
                )
                .build()
            val sbn = buildSbn("com.whatsapp", 1, "tag_algo", notif, 1_700_000_200_000L)
            repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn))

            val collectorJob = launch(mainDispatcher) {
                viewModel.developerDiagnosticsUiState.collect { }
            }

            suspend fun awaitDiagState(
                predicate: (DeveloperDiagnosticsUiState) -> Boolean
            ): DeveloperDiagnosticsUiState = withTimeout(3_000L) {
                while (true) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    val current = viewModel.developerDiagnosticsUiState.value
                    if (predicate(current)) return@withTimeout current
                    delay(15)
                }
                @Suppress("UNREACHABLE_CODE")
                viewModel.developerDiagnosticsUiState.value
            }

            val initial = awaitDiagState { it.whitelistDryRunSummary.matchedApprovedGroupCount == 1 }
            assertEquals(1, initial.whitelistDryRunSummary.groupBreakdown.first { it.slot == 8 }.totalMatches)

            viewModel.clearDiagnosticLogs()
            val afterClearLogs = awaitDiagState { it.allLogs.isEmpty() }
            assertEquals(1, afterClearLogs.whitelistDryRunSummary.matchedApprovedGroupCount)
            assertEquals(1, repository.capturedNotifications.first().size)

            viewModel.resetWhitelistDryRunStats()
            val afterResetDryRun = awaitDiagState { it.whitelistDryRunSummary.totalEvaluated == 0 }
            assertEquals(0, afterResetDryRun.whitelistDryRunSummary.matchedApprovedGroupCount)
            assertEquals(1, repository.capturedNotifications.first().size)
            assertEquals(TestResultState.PASSED, checklistStorage.loadStates(listOf(1))[1])

            collectorJob.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `DeveloperDiagnosticsScreen displays Stage 2A whitelist dry-run telemetry and all nine groups`() {
        val sampleEval = WhatsAppGroupWhitelistUnitTest().let {
            com.example.data.model.WhatsAppGroupWhitelist.evaluateDryRun(
                com.example.data.model.ExtractedNotificationPayload(
                    packageName = "com.whatsapp",
                    notificationKey = "0|com.whatsapp|1|t|1000",
                    notificationId = 1,
                    tag = "t",
                    groupKey = "g",
                    groupOrConversationName = "NUML CS 6th (Official)",
                    isGroupConversation = true,
                    isGroupSummary = false,
                    postTime = 1_700_000_000_000L,
                    category = Notification.CATEGORY_MESSAGE,
                    visibility = Notification.VISIBILITY_PUBLIC,
                    isHiddenPreview = false,
                    isMultipleMessages = false,
                    isTruncated = false,
                    captureStatus = com.example.data.model.CaptureStatus.NEW,
                    messages = emptyList(),
                    primarySender = "CR",
                    primaryMessageText = "Class at 10 AM",
                    rawExtrasJson = "{}",
                    shortcutId = "sc_1",
                    messagingStyleIsGroupConversation = true,
                    extraIsGroupConversation = true,
                    conversationTitleRaw = "NUML CS 6th (Official)"
                )
            )
        }
        dryRunStorage.recordEvaluation(sampleEval, isSync = false)
        val uiState = DeveloperDiagnosticsUiState(
            whitelistDryRunSummary = dryRunStorage.snapshot()
        )

        composeRule.setContent {
            NoticeCaptureTheme {
                DeveloperDiagnosticsScreen(
                    uiState = uiState,
                    onOpenNotificationSettings = {},
                    onRequestRebind = {},
                    onRefresh = {},
                    onSelectLogFilter = {},
                    onExportDiagnostics = {},
                    onClearLogs = {},
                    onConsumeExportMessage = {},
                    onResetDryRunStats = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("dry_run_section"))
        composeRule.onNodeWithTag("dry_run_section").assertIsDisplayed()

        composeRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("dry_run_stat_matched"))
        composeRule.onNodeWithTag("dry_run_stat_matched").assertIsDisplayed()

        composeRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("dry_run_group_row_1"))
        composeRule.onNodeWithTag("dry_run_group_row_1").assertIsDisplayed()

        composeRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("dry_run_group_row_9"))
        composeRule.onNodeWithTag("dry_run_group_row_9").assertIsDisplayed()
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
