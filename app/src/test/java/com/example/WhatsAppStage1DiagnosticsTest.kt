package com.example

import android.app.Notification
import android.content.Context
import android.os.Looper
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistStorage
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.TaskCompletionStorage
import com.example.data.model.AcademicCategory
import com.example.data.model.CaptureStatus
import com.example.data.model.DiagnosticLevel
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.TestResultState
import com.example.data.repository.NotificationRepository
import com.example.diagnostics.DiagnosticAppInfo
import com.example.diagnostics.DiagnosticExportPayload
import com.example.diagnostics.DiagnosticExporter
import com.example.diagnostics.DiagnosticSanitizer
import com.example.service.ListenerStateTracker
import com.example.service.WhatsAppNotificationListenerService
import com.example.ui.viewmodel.DiagnosticLogFilter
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
class WhatsAppStage1DiagnosticsTest {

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
            runInTransaction = { block -> db.withTransaction { block() } }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `DiagnosticSanitizer redacts JIDs, keys, phone numbers, URIs, sensitive fields, and exception messages`() {
        val raw = "Failed for 923001234567@s.whatsapp.net and 12036304444@g.us " +
            "key=0|com.whatsapp|12345|923001234567@s.whatsapp.net|10012 " +
            "phone=+92 300 1234567 alt=03001234567 " +
            "uri=content://com.whatsapp.provider/msg/99 " +
            "sender=\"Ayesha Khan\" message=\"Midterm postponed\" group=\"CS-301\" rawExtras=secret"

        val sanitized = DiagnosticSanitizer.sanitizeText(raw)

        assertFalse(sanitized.contains("923001234567"))
        assertFalse(sanitized.contains("s.whatsapp.net"))
        assertFalse(sanitized.contains("12036304444@g.us"))
        assertFalse(sanitized.contains("0|com.whatsapp|"))
        assertFalse(sanitized.contains("content://"))
        assertFalse(sanitized.contains("Ayesha Khan"))
        assertFalse(sanitized.contains("Midterm postponed"))
        assertFalse(sanitized.contains("CS-301"))
        assertFalse(sanitized.contains("secret"))
        assertTrue(sanitized.contains("[REDACTED_JID]"))
        assertTrue(sanitized.contains("[REDACTED_KEY]"))
        assertTrue(sanitized.contains("[REDACTED_URI]"))
        assertTrue(sanitized.contains("[REDACTED_PHONE]"))
        assertTrue(sanitized.contains("sender=[REDACTED]"))
        assertTrue(sanitized.contains("message=[REDACTED]"))
        assertTrue(sanitized.contains("group=[REDACTED]"))

        val ex = IllegalStateException("Secret WhatsApp text: Quiz tomorrow at 9am for Dr. Ali")
        val sanitizedEx = DiagnosticSanitizer.sanitizeThrowable(ex)
        assertEquals("IllegalStateException", sanitizedEx)
        assertFalse(sanitizedEx.contains("Quiz"))
        assertFalse(sanitizedEx.contains("Ali"))
    }

    @Test
    fun `DiagnosticExporter writes expected four privacy-safe JSON entries into ZIP`() = runBlocking {
        repository.recordPostedNotification(
            ExtractedNotificationPayload(
                packageName = "com.whatsapp",
                notificationKey = "0|com.whatsapp|77|120363999@g.us|10001",
                notificationId = 77,
                tag = "120363999@g.us",
                groupKey = "grp_secret_id",
                groupOrConversationName = "CS-401 Operating Systems",
                isGroupConversation = true,
                isGroupSummary = false,
                postTime = 1_700_000_100_000L,
                category = "msg",
                visibility = Notification.VISIBILITY_PRIVATE,
                isHiddenPreview = false,
                isMultipleMessages = false,
                isTruncated = false,
                captureStatus = CaptureStatus.NEW,
                messages = emptyList(),
                primarySender = "Prof. Bilal",
                primaryMessageText = "CONFIDENTIAL_EXAM_LEAK_TEXT_DO_NOT_EXPORT",
                rawExtrasJson = "{\"android.text\":\"CONFIDENTIAL_EXTRA\"}",
                extractionStrategy = "MESSAGING_STYLE"
            )
        )

        val payload = repository.buildDiagnosticExportPayload { dbStatus ->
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
                listenerConnectedAt = 1_700_000_050_000L,
                listenerDisconnectedAt = null,
                activeWhatsAppShadeCount = 1,
                databaseStatus = dbStatus
            )
        }.copy(
            diagnosticLogs = listOf(
                DiagnosticLogEntity(
                    id = 1L,
                    timestamp = 1_700_000_100_000L,
                    level = "INFO",
                    tag = "CaptureRepo",
                    message = "Unsafe sender=Prof_Bilal jid=120363999@g.us key=0|com.whatsapp|77|120363999@g.us|10001"
                )
            )
        )

        val zipBytes = ByteArrayOutputStream()
        DiagnosticExporter.writeZipToStream(payload, zipBytes)

        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zipBytes.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertEquals(
            setOf(
                DiagnosticExporter.ENTRY_DIAGNOSTICS,
                DiagnosticExporter.ENTRY_CAPTURE_STATS,
                DiagnosticExporter.ENTRY_CAPTURE_SUMMARY,
                DiagnosticExporter.ENTRY_APP_INFO
            ),
            entries.keys
        )

        val combinedJson = entries.values.joinToString("\n")
        assertFalse(combinedJson.contains("CONFIDENTIAL_EXAM_LEAK_TEXT_DO_NOT_EXPORT"))
        assertFalse(combinedJson.contains("CONFIDENTIAL_EXTRA"))
        assertFalse(combinedJson.contains("CS-401 Operating Systems"))
        assertFalse(combinedJson.contains("Prof. Bilal"))
        assertFalse(combinedJson.contains("Prof_Bilal"))
        assertFalse(combinedJson.contains("120363999@g.us"))
        assertFalse(combinedJson.contains("0|com.whatsapp|77|"))

        val summaryJson = JSONObject(entries.getValue(DiagnosticExporter.ENTRY_CAPTURE_SUMMARY))
        val breakdown = summaryJson.getJSONObject("statusBreakdown")
        CaptureStatus.entries.forEach { status ->
            assertTrue("Missing status $status in breakdown", breakdown.has(status.name))
        }
        assertEquals(1, breakdown.getInt(CaptureStatus.NEW.name))

        val appInfoJson = JSONObject(entries.getValue(DiagnosticExporter.ENTRY_APP_INFO))
        assertEquals("OnePlus", appInfoJson.getString("manufacturer"))
        assertEquals("LE2115", appInfoJson.getString("model"))
        assertTrue(appInfoJson.getString("databaseStatus").startsWith("Healthy"))
    }

    @Test
    fun `MainViewModel filters logs cleanly and clearing diagnostic logs preserves notifications, stats, and checklist`() = runBlocking {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        try {
            val checklistStorage = ChecklistStorage(context).apply {
                clearAll()
                saveState(1, TestResultState.PASSED)
            }
            val tracker = ListenerStateTracker()
            val viewModel = MainViewModel(
                repository = repository,
                listenerStateTracker = tracker,
                checklistStorage = checklistStorage
            )

            // Record one captured notification (writes an INFO log + capture record + increments stats)
            repository.recordPostedNotification(
                ExtractedNotificationPayload(
                    packageName = "com.whatsapp",
                    notificationKey = "0|com.whatsapp|10|k1|100",
                    notificationId = 10,
                    tag = "t1",
                    groupKey = "g1",
                    groupOrConversationName = "CS-301",
                    isGroupConversation = true,
                    isGroupSummary = false,
                    postTime = 1_700_000_200_000L,
                    category = "msg",
                    visibility = Notification.VISIBILITY_PUBLIC,
                    isHiddenPreview = false,
                    isMultipleMessages = false,
                    isTruncated = false,
                    captureStatus = CaptureStatus.NEW,
                    messages = emptyList(),
                    primarySender = "Ali",
                    primaryMessageText = "Assignment due Friday",
                    rawExtrasJson = "{}",
                    extractionStrategy = "MESSAGING_STYLE"
                )
            )
            repository.addDiagnosticLog(DiagnosticLevel.WARN, "TestWarn", "Hidden preview detected")
            repository.addDiagnosticLog(DiagnosticLevel.ERROR, "TestErr", "Transient IOError")

            val collectorJob = launch(mainDispatcher) {
                viewModel.developerDiagnosticsUiState.collect { }
            }

            suspend fun awaitDiagState(
                predicate: (com.example.ui.viewmodel.DeveloperDiagnosticsUiState) -> Boolean
            ): com.example.ui.viewmodel.DeveloperDiagnosticsUiState = withTimeout(3_000L) {
                while (true) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    val current = viewModel.developerDiagnosticsUiState.value
                    if (predicate(current)) return@withTimeout current
                    delay(15)
                }
                @Suppress("UNREACHABLE_CODE")
                viewModel.developerDiagnosticsUiState.value
            }

            viewModel.refreshDiagnostics(context)

            val allState = awaitDiagState {
                it.databaseStatus.startsWith("Healthy") &&
                    it.allLogs.size == 3 &&
                    it.statusCounts[CaptureStatus.NEW] == 1
            }
            assertTrue(allState.databaseStatus.startsWith("Healthy"))
            assertEquals(1, allState.statusCounts[CaptureStatus.NEW])
            assertEquals(3, allState.allLogs.size)
            assertEquals(3, allState.filteredLogs.size)

            viewModel.onDiagnosticLogFilterSelected(DiagnosticLogFilter.INFO)
            val infoState = awaitDiagState {
                it.selectedLogFilter == DiagnosticLogFilter.INFO && it.filteredLogs.size == 1
            }
            assertEquals("INFO", infoState.filteredLogs[0].level)

            viewModel.onDiagnosticLogFilterSelected(DiagnosticLogFilter.WARN)
            val warnState = awaitDiagState {
                it.selectedLogFilter == DiagnosticLogFilter.WARN && it.filteredLogs.size == 1
            }
            assertEquals("WARN", warnState.filteredLogs[0].level)

            viewModel.onDiagnosticLogFilterSelected(DiagnosticLogFilter.ERROR)
            val errState = awaitDiagState {
                it.selectedLogFilter == DiagnosticLogFilter.ERROR && it.filteredLogs.size == 1
            }
            assertEquals("ERROR", errState.filteredLogs[0].level)

            // Clear diagnostic logs ONLY
            viewModel.clearDiagnosticLogs()
            viewModel.onDiagnosticLogFilterSelected(DiagnosticLogFilter.ALL)

            val afterClear = awaitDiagState {
                it.selectedLogFilter == DiagnosticLogFilter.ALL && it.allLogs.isEmpty()
            }
            assertTrue(afterClear.allLogs.isEmpty())
            assertEquals(1, repository.capturedNotifications.first().size)
            assertEquals(1, repository.captureStats.first().totalNotificationsCaptured)
            assertEquals(TestResultState.PASSED, checklistStorage.loadStates(listOf(1))[1])
            assertEquals(TestResultState.PASSED, viewModel.testChecklist.value.first { it.id == 1 }.state)

            collectorJob.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `Listener lifecycle events emit sanitized structured logs across connect, capture, removal, and disconnect`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiscoveredGroups()
        app.repository.ensureGroupSelectedForMonitoring("Private Secret Group")

        val controller = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service = controller.create().get()
        service.activeNotificationsProvider = { emptyArray() }
        service.onListenerConnected()

        val msgNotif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("Private Secret Group")
                    .setGroupConversation(true)
                    .addMessage(
                        "PRIVATE_BODY_NEVER_IN_DIAG_LOG",
                        1_700_000_300_000L,
                        Person.Builder().setName("PRIVATE_SENDER_NEVER_IN_DIAG_LOG").build()
                    )
            )
            .build()

        val sbn = buildSbn(
            pkg = "com.whatsapp",
            id = 901,
            tag = "120363000123456@g.us",
            notification = msgNotif,
            postTime = 1_700_000_300_000L
        )
        service.onNotificationPosted(sbn)
        service.onNotificationRemoved(sbn, null, 2)
        service.onListenerDisconnected()
        service.awaitQueuedEventsForTesting()

        val logs = app.repository.diagnosticLogs.first()
        val combinedMessages = logs.joinToString("\n") { "${it.level}|${it.tag}|${it.message}" }

        assertTrue(logs.any { it.tag == "ListenerService" && it.message.contains("Service connected") })
        assertTrue(logs.any { it.tag == "ListenerService" && it.message.contains("Notification received") })
        assertTrue(logs.any { it.tag == "CaptureRepo" && it.message.contains("strategy=MessagingStyle") && it.message.contains("outcome=INSERTED") })
        assertTrue(logs.any { it.tag == "Removal" && it.message.contains("reason=USER_DISMISSED") })
        assertTrue(logs.any { it.tag == "ListenerService" && it.message.contains("Service disconnected") })

        assertFalse(combinedMessages.contains("Private Secret Group"))
        assertFalse(combinedMessages.contains("PRIVATE_BODY_NEVER_IN_DIAG_LOG"))
        assertFalse(combinedMessages.contains("PRIVATE_SENDER_NEVER_IN_DIAG_LOG"))
        assertFalse(combinedMessages.contains("120363000123456@g.us"))

        controller.destroy()
    }

    @Test
    fun `MainViewModel classifies academic tasks, filters by academic category, and persists task completion`() = runBlocking {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        try {
            val taskStorage = TaskCompletionStorage(context).apply { clearAll() }
            val tracker = ListenerStateTracker()
            val viewModel = MainViewModel(
                repository = repository,
                listenerStateTracker = tracker,
                taskCompletionStorage = taskStorage
            )

            repository.recordPostedNotification(
                ExtractedNotificationPayload(
                    packageName = "com.whatsapp",
                    notificationKey = "0|com.whatsapp|201|g_cs301|100",
                    notificationId = 201,
                    tag = "g_cs301",
                    groupKey = "g_cs301",
                    groupOrConversationName = "CS-301 Operating Systems",
                    isGroupConversation = true,
                    isGroupSummary = false,
                    postTime = System.currentTimeMillis(),
                    category = "msg",
                    visibility = Notification.VISIBILITY_PUBLIC,
                    isHiddenPreview = false,
                    isMultipleMessages = false,
                    isTruncated = false,
                    captureStatus = CaptureStatus.NEW,
                    messages = emptyList(),
                    primarySender = "Dr. Sara",
                    primaryMessageText = "Assignment 3 submission deadline is tomorrow midnight",
                    rawExtrasJson = "{}",
                    extractionStrategy = "MessagingStyle"
                )
            )
            repository.recordPostedNotification(
                ExtractedNotificationPayload(
                    packageName = "com.whatsapp",
                    notificationKey = "0|com.whatsapp|202|g_ai|100",
                    notificationId = 202,
                    tag = "g_ai",
                    groupKey = "g_ai",
                    groupOrConversationName = "AI Lab",
                    isGroupConversation = true,
                    isGroupSummary = false,
                    postTime = System.currentTimeMillis() - 1_000L,
                    category = "msg",
                    visibility = Notification.VISIBILITY_PUBLIC,
                    isHiddenPreview = false,
                    isMultipleMessages = false,
                    isTruncated = false,
                    captureStatus = CaptureStatus.NEW,
                    messages = emptyList(),
                    primarySender = "TA Hamza",
                    primaryMessageText = "Quiz 2 tomorrow at 9am sharp",
                    rawExtrasJson = "{}",
                    extractionStrategy = "MessagingStyle"
                )
            )

            val collectorJob = launch(mainDispatcher) {
                viewModel.dashboardUiState.collect { }
            }

            suspend fun awaitDashState(
                predicate: (com.example.ui.viewmodel.DashboardUiState) -> Boolean
            ): com.example.ui.viewmodel.DashboardUiState = withTimeout(3_000L) {
                while (true) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    val current = viewModel.dashboardUiState.value
                    if (predicate(current)) return@withTimeout current
                    delay(15)
                }
                @Suppress("UNREACHABLE_CODE")
                viewModel.dashboardUiState.value
            }

            val loaded = awaitDashState { it.academicTasks.size == 2 }
            assertEquals(2, loaded.uniqueMessagesCount)
            assertEquals(2, loaded.todayCapturedCount)
            assertTrue(loaded.academicTasks.any { it.category == AcademicCategory.ASSIGNMENT && it.isUrgent })
            assertTrue(loaded.academicTasks.any { it.category == AcademicCategory.QUIZ })

            val assignmentTaskId = loaded.academicTasks.first { it.category == AcademicCategory.ASSIGNMENT }.notificationId
            viewModel.toggleTaskCompleted(assignmentTaskId)

            val afterToggle = awaitDashState { state ->
                state.academicTasks.firstOrNull { it.notificationId == assignmentTaskId }?.isCompleted == true
            }
            assertTrue(afterToggle.academicTasks.first { it.notificationId == assignmentTaskId }.isCompleted)
            assertTrue(taskStorage.loadCompletedIds().contains(assignmentTaskId))

            viewModel.onAcademicCategorySelected(AcademicCategory.QUIZ)
            val quizFiltered = awaitDashState {
                it.selectedAcademicCategory == AcademicCategory.QUIZ && it.filteredNotifications.size == 1
            }
            assertEquals("AI Lab", quizFiltered.filteredNotifications.first().groupOrConversationName)

            collectorJob.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun buildSbn(
        pkg: String,
        id: Int,
        tag: String?,
        notification: Notification,
        postTime: Long
    ): StatusBarNotification {
        @Suppress("DEPRECATION")
        return StatusBarNotification(
            pkg,
            pkg,
            id,
            tag,
            10001,
            10001,
            0,
            notification,
            UserHandle.getUserHandleForUid(10001),
            postTime
        )
    }
}
