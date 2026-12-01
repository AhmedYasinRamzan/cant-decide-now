package com.example

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistStorage
import com.example.data.model.CaptureStatus
import com.example.data.model.DiagnosticLevel
import com.example.data.model.TestResultState
import com.example.data.repository.NotificationRepository
import com.example.service.ListenerStateTracker
import com.example.service.WhatsAppNotificationExtractor
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppBatch2RegressionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: NotificationRepository
    private lateinit var checklistStorage: ChecklistStorage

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
        checklistStorage = ChecklistStorage(context).also { it.clearAll() }
    }

    @After
    fun tearDown() {
        checklistStorage.clearAll()
        db.close()
    }

    // ==================== FIX 1: Privacy & Diagnostic Logging ====================

    @Test
    fun `fix1 - diagnostic logs exclude message text, sender, group name, phone numbers, and raw key`() = runBlocking {
        val sensitiveGroup = "CS-301 Private Exam Group"
        val sensitiveSender = "Student Bilal"
        val sensitiveBody = "Secret quiz code 994411"
        val sensitiveJidTag = "923001234567@s.whatsapp.net"

        val notif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle(sensitiveGroup)
                    .setGroupConversation(true)
                    .addMessage(sensitiveBody, 1_700_000_000_000L, Person.Builder().setName(sensitiveSender).build())
            )
            .build()

        val sbn = buildSbn("com.whatsapp", 88, sensitiveJidTag, notif, 1_700_000_000_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        repository.recordPostedNotification(payload)
        repository.markNotificationRemoved(sbn.key, "USER_DISMISSED")

        val logs = repository.diagnosticLogs.first()
        assertTrue(logs.size >= 2)
        val joined = logs.joinToString("\n") { "${it.tag}: ${it.message}" }

        assertFalse(joined.contains(sensitiveGroup))
        assertFalse(joined.contains(sensitiveSender))
        assertFalse(joined.contains(sensitiveBody))
        assertFalse(joined.contains("923001234567"))
        assertFalse(joined.contains(sbn.key))

        assertTrue(joined.contains("com.whatsapp"))
        assertTrue(joined.contains("keyHash=${NotificationRepository.anonymizeKey(sbn.key)}"))
        assertTrue(joined.contains("USER_DISMISSED"))
    }

    // ==================== FIX 2: Clear All Data ====================

    @Test
    fun `fix2 - clearAllCapturedData wipes notifications, diagnostic logs, and stats atomically while keeping checklist`() = runBlocking {
        val notif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Assignment 1 posted", 1_700_000_000_000L, Person.Builder().setName("Ali").build())
            )
            .build()
        val sbn = buildSbn("com.whatsapp", 91, "cs301", notif, 1_700_000_000_000L)
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn))
        repository.addDiagnosticLog(DiagnosticLevel.INFO, "TestTag", "Pre-clear diagnostic entry")

        val tracker = ListenerStateTracker()
        val viewModel = MainViewModel(repository, tracker, checklistStorage)
        viewModel.onSearchQueryChanged("Assignment")
        viewModel.setTestResult(1, TestResultState.PASSED)

        assertEquals(1, repository.capturedNotifications.first().size)
        assertTrue(repository.diagnosticLogs.first().isNotEmpty())
        assertEquals(1, repository.captureStats.first().totalNotificationsCaptured)

        viewModel.clearAllCapturedData()
        delay(100)

        assertTrue(repository.capturedNotifications.first().isEmpty())
        assertTrue(repository.diagnosticLogs.first().isEmpty())
        assertEquals(0, repository.uniqueMessageCount.first())
        val resetStats = repository.captureStats.first()
        assertEquals(0, resetStats.totalNotificationsCaptured)
        assertEquals(0, resetStats.duplicatesFiltered)
        assertEquals(0, resetStats.updatesProcessed)
        assertEquals(0, resetStats.removalsTracked)
        assertEquals("", viewModel.dashboardUiState.first().searchQuery)
        assertEquals(
            TestResultState.PASSED,
            viewModel.testChecklist.first().first { it.id == 1 }.state
        )
    }

    // ==================== FIX 5: Title Parsing Edge Cases ====================

    @Test
    fun `fix5 - 1-on-1 contact name containing colon-space is not split as a group`() {
        val notif = NotificationCompat.Builder(context, "wa_dm")
            .setContentTitle("TA: Hamza")
            .setContentText("Meet at lab 2")
            .build()

        val sbn = buildSbn("com.whatsapp", 101, "dm_colon", notif, 1_700_000_010_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertFalse(payload.isGroupConversation)
        assertEquals("TA: Hamza", payload.groupOrConversationName)
        assertEquals("TA: Hamza", payload.primarySender)
        assertEquals("Meet at lab 2", payload.primaryMessageText)
    }

    @Test
    fun `fix5 - group name containing colon-space preserves full group title and extracts sender`() {
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, "CS-301: Operating Systems")
            putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, true)
        }
        val notif = NotificationCompat.Builder(context, "wa_grp")
            .setContentTitle("CS-301: Operating Systems: Ali")
            .setContentText("Quiz moved to Monday")
            .addExtras(extras)
            .build()

        val sbn = buildSbn("com.whatsapp", 102, "grp_colon", notif, 1_700_000_020_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertTrue(payload.isGroupConversation)
        assertEquals("CS-301: Operating Systems", payload.groupOrConversationName)
        assertEquals("Ali", payload.primarySender)
        assertEquals("Quiz moved to Monday", payload.primaryMessageText)
    }

    @Test
    fun `fix5 - 1-on-1 contact name containing at-symbol is not split as sender at group`() {
        val notif = NotificationCompat.Builder(context, "wa_dm")
            .setContentTitle("Ali @ Campus")
            .setContentText("Notes uploaded")
            .build()

        val sbn = buildSbn("com.whatsapp", 103, "dm_at", notif, 1_700_000_030_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertFalse(payload.isGroupConversation)
        assertEquals("Ali @ Campus", payload.groupOrConversationName)
        assertEquals("Ali @ Campus", payload.primarySender)
        assertEquals("Notes uploaded", payload.primaryMessageText)
    }

    @Test
    fun `fix5 - group name containing at-symbol preserves full group title and extracts sender`() {
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, "Study @ Library")
            putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, true)
        }
        val notif = NotificationCompat.Builder(context, "wa_grp")
            .setContentTitle("Ali @ Study @ Library")
            .setContentText("Table near window")
            .addExtras(extras)
            .build()

        val sbn = buildSbn("com.whatsapp", 104, "grp_at", notif, 1_700_000_040_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertTrue(payload.isGroupConversation)
        assertEquals("Study @ Library", payload.groupOrConversationName)
        assertEquals("Ali", payload.primarySender)
        assertEquals("Table near window", payload.primaryMessageText)
    }

    @Test
    fun `fix5 - ambiguous summary lines do not invent sender or group splits`() {
        val summaryNotif = NotificationCompat.Builder(context, "wa_summary")
            .setContentTitle("WhatsApp")
            .setContentText("2 new messages")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .addLine("Ali @ Campus: See you at 4")
                    .addLine("CS: 301: TA: Hamza: Bring laptop")
            )
            .setGroupSummary(true)
            .build()

        val sbn = buildSbn("com.whatsapp", 0, "summary_ambiguous", summaryNotif, 1_700_000_050_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn, hasSiblingChildNotifications = false)

        assertEquals(2, payload.messages.size)
        assertFalse(payload.messages[0].isGroupConversation ?: false)
        assertEquals("Summary", payload.messages[0].senderName)
        assertEquals("WhatsApp Summary", payload.messages[0].groupOrConversationName)
        assertEquals("Ali @ Campus: See you at 4", payload.messages[0].messageText)

        assertFalse(payload.messages[1].isGroupConversation ?: false)
        assertEquals("Summary", payload.messages[1].senderName)
        assertEquals("WhatsApp Summary", payload.messages[1].groupOrConversationName)
        assertEquals("CS: 301: TA: Hamza: Bring laptop", payload.messages[1].messageText)
    }

    @Test
    fun `fix5 - normal group and 1-on-1 MessagingStyle notifications classify cleanly`() {
        val you = Person.Builder().setName("You").build()
        val sara = Person.Builder().setName("Sara").build()

        val groupNotif = NotificationCompat.Builder(context, "wa_grp")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Lecture cancelled", 1_700_000_060_000L, sara)
            )
            .build()
        val dmNotif = NotificationCompat.Builder(context, "wa_dm")
            .setContentTitle("Sara")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setGroupConversation(false)
                    .addMessage("Send slides please", 1_700_000_061_000L, sara)
            )
            .build()

        val groupPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 105, "grp_norm", groupNotif, 1_700_000_060_000L)
        )
        val dmPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 106, "dm_norm", dmNotif, 1_700_000_061_000L)
        )

        assertTrue(groupPayload.isGroupConversation)
        assertEquals("CS-301", groupPayload.groupOrConversationName)
        assertEquals("Sara", groupPayload.primarySender)

        assertFalse(dmPayload.isGroupConversation)
        assertEquals("Sara", dmPayload.groupOrConversationName)
        assertEquals("Sara", dmPayload.primarySender)
        assertNull(groupPayload.messages.first().mimeType)
    }

    // ==================== FIX 6: MessagingStyle & EXTRA_BIG_TEXT ====================

    @Test
    fun `fix6 - MessagingStyle and matching EXTRA_BIG_TEXT do not duplicate content`() {
        val body = "Midterm covers lectures 1 through 6 and lab exercises 1 and 2."
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_BIG_TEXT, body)
        }
        val notif = NotificationCompat.Builder(context, "wa_grp")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage(body, 1_700_000_070_000L, Person.Builder().setName("Ali").build())
            )
            .addExtras(extras)
            .build()

        val payload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 201, "ms_big_same", notif, 1_700_000_070_000L)
        )

        assertEquals(1, payload.messages.size)
        assertEquals(body, payload.primaryMessageText)
        assertFalse(payload.isTruncated)
    }

    @Test
    fun `fix6 - longer EXTRA_BIG_TEXT upgrades truncated single MessagingStyle message`() {
        val fullBody = "Reminder: Lab 4 submission deadline has been extended until Friday 11:59 PM on LMS."
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_BIG_TEXT, fullBody)
        }
        val notif = NotificationCompat.Builder(context, "wa_grp")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("OS Lab")
                    .setGroupConversation(true)
                    .addMessage("Reminder: Lab 4 submission...", 1_700_000_080_000L, Person.Builder().setName("TA Hamza").build())
            )
            .addExtras(extras)
            .build()

        val payload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 202, "ms_big_longer", notif, 1_700_000_080_000L)
        )

        assertEquals(1, payload.messages.size)
        assertEquals(fullBody, payload.primaryMessageText)
        assertTrue(payload.messages[0].fromMessagingStyle)
        assertFalse(payload.isTruncated)
    }

    @Test
    fun `fix6 - truncated previews with ellipsis are flagged in both EXTRA_TEXT and MessagingStyle`() {
        val textOnlyTruncated = NotificationCompat.Builder(context, "wa_dm")
            .setContentTitle("Dr. Khan")
            .setContentText("Please read chapter 5 before...")
            .build()
        val msTruncated = NotificationCompat.Builder(context, "wa_grp")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Exam seating chart…", 1_700_000_090_000L, Person.Builder().setName("Ali").build())
            )
            .build()

        val payload1 = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 203, "trunc_1", textOnlyTruncated, 1_700_000_090_000L)
        )
        val payload2 = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 204, "trunc_2", msTruncated, 1_700_000_091_000L)
        )

        assertTrue(payload1.isTruncated)
        assertTrue(payload2.isTruncated)
    }

    @Test
    fun `fix6 - notification without MessagingStyle uses EXTRA_BIG_TEXT as untruncated`() {
        val bigBody = "Quiz 3 will be held in Auditorium B at 10:00 AM sharp. Bring calculators."
        val notif = NotificationCompat.Builder(context, "wa_dm")
            .setContentTitle("Dr. Khan")
            .setContentText("Quiz 3 will be held...")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigBody))
            .build()

        val payload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 205, "big_only", notif, 1_700_000_100_000L)
        )

        assertEquals(bigBody, payload.primaryMessageText)
        assertFalse(payload.isTruncated)
    }

    @Test
    fun `fix6 - hidden preview is classified safely without reporting truncation or inventing text`() {
        val hiddenTextNotif = NotificationCompat.Builder(context, "wa_hidden")
            .setContentTitle("WhatsApp")
            .setContentText("Sensitive notification content hidden")
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()

        val payloadWithPlaceholderText = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 206, "hidden_1", hiddenTextNotif, 1_700_000_110_000L)
        )

        assertTrue(payloadWithPlaceholderText.isHiddenPreview)
        assertEquals(CaptureStatus.HIDDEN_PREVIEW, payloadWithPlaceholderText.captureStatus)
        assertFalse(payloadWithPlaceholderText.isTruncated)
        assertEquals("Sensitive notification content hidden", payloadWithPlaceholderText.primaryMessageText)

        val bodylessPrivateNotif = NotificationCompat.Builder(context, "wa_hidden_blank")
            .setContentTitle("WhatsApp")
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()

        val payloadBodyless = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 207, "hidden_2", bodylessPrivateNotif, 1_700_000_111_000L)
        )

        assertTrue(payloadBodyless.isHiddenPreview)
        assertEquals(CaptureStatus.HIDDEN_PREVIEW, payloadBodyless.captureStatus)
        assertFalse(payloadBodyless.isTruncated)
        assertEquals("[Preview hidden or locked by notification privacy settings]", payloadBodyless.primaryMessageText)
    }

    // ==================== FIX 8: Checklist Persistence ====================

    @Test
    fun `fix8 - checklist states persist across ViewModel recreation and survive clearAllCapturedData`() = runBlocking {
        val tracker = ListenerStateTracker()
        val vm1 = MainViewModel(repository, tracker, checklistStorage)
        vm1.setTestResult(2, TestResultState.PASSED)
        vm1.setTestResult(5, TestResultState.FAILED)

        val vm2 = MainViewModel(repository, tracker, checklistStorage)
        val restored = vm2.testChecklist.first()
        assertEquals(TestResultState.PASSED, restored.first { it.id == 2 }.state)
        assertEquals(TestResultState.FAILED, restored.first { it.id == 5 }.state)
        assertEquals(TestResultState.UNTESTED, restored.first { it.id == 1 }.state)

        vm2.clearAllCapturedData()
        delay(50)

        val vm3 = MainViewModel(repository, tracker, checklistStorage)
        val afterClear = vm3.testChecklist.first()
        assertEquals(TestResultState.PASSED, afterClear.first { it.id == 2 }.state)
        assertEquals(TestResultState.FAILED, afterClear.first { it.id == 5 }.state)

        vm3.resetChecklist()
        val afterReset = vm3.testChecklist.first()
        assertTrue(afterReset.all { it.state == TestResultState.UNTESTED })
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
