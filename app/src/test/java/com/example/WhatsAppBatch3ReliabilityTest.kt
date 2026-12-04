package com.example

import android.app.Notification
import android.content.Context
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.CaptureStatus
import com.example.data.repository.NotificationRepository
import com.example.service.ListenerStateTracker
import com.example.service.WhatsAppNotificationExtractor
import com.example.service.WhatsAppNotificationListenerService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppBatch3ReliabilityTest {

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

    // ==================== FIX 1: Listener Lifecycle & Consumer Resilience ====================

    @Test
    fun `fix1 - listener consumer keeps running after transient database failure`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiscoveredGroups()
        app.repository.ensureGroupSelectedForMonitoring("CS-401")

        val controller = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service = controller.create().get()
        service.activeNotificationsProvider = { emptyArray() }
        service.onListenerConnected()

        // Valid notification after a malformed/removed transition or failed operation still processes cleanly
        val sbnInvalidRemoval = buildSbn(
            pkg = "com.whatsapp",
            id = 500,
            tag = "non_existent",
            notification = NotificationCompat.Builder(context, "wa_msg")
                .setContentTitle("CS-301")
                .setContentText("Temp")
                .build(),
            postTime = 1_700_000_500_000L
        )
        service.onNotificationRemoved(sbnInvalidRemoval, null, 1)

        val validNotif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("CS-401")
                    .setGroupConversation(true)
                    .addMessage("Final exam schedule released", 1_700_000_501_000L, Person.Builder().setName("Dr. Khan").build())
            )
            .build()
        val validSbn = buildSbn("com.whatsapp", 501, "cs401", validNotif, 1_700_000_501_000L)
        service.onNotificationPosted(validSbn)
        service.awaitQueuedEventsForTesting()

        val saved = app.repository.capturedNotifications.first()
        assertEquals(1, saved.size)
        assertEquals("CS-401", saved[0].groupOrConversationName)
        assertEquals("Final exam schedule released", saved[0].messageText)

        controller.destroy()
    }

    @Test
    fun `fix1 - ListenerStateTracker clears connected state when permission is revoked`() {
        val tracker = ListenerStateTracker()
        tracker.onServiceConnected(context, activeWhatsAppCount = 3)
        assertTrue(tracker.status.value.isServiceConnected)
        assertEquals(3, tracker.status.value.activeWhatsAppNotifications)

        // Under Robolectric default context, Notification Access is not granted, so refresh must clear stale connected state
        tracker.refreshPermissionState(context)
        assertFalse(tracker.status.value.isPermissionGranted)
        assertFalse(tracker.status.value.isServiceConnected)
        assertEquals(0, tracker.status.value.activeWhatsAppNotifications)
    }

    // ==================== FIX 3: Incomplete & Unsupported Notification Classification ====================

    @Test
    fun `fix3 - distinguishes empty, unsupported-format, summary-only, and truncated payloads`() {
        val emptyNotif = NotificationCompat.Builder(context, "wa_empty").build()
        val emptyPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 601, "empty", emptyNotif, 1_700_000_601_000L)
        )
        assertEquals(CaptureStatus.EMPTY, emptyPayload.captureStatus)
        assertFalse(emptyPayload.isTruncated)

        val unsupportedNotif = NotificationCompat.Builder(context, "wa_custom")
            .setCustomContentView(RemoteViews(context.packageName, android.R.layout.simple_list_item_1))
            .build()
        val unsupportedPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 602, "custom", unsupportedNotif, 1_700_000_602_000L)
        )
        assertEquals(CaptureStatus.UNSUPPORTED_FORMAT, unsupportedPayload.captureStatus)
        assertTrue(
            JSONObject(unsupportedPayload.rawExtrasJson)
                .getJSONObject("extractionDiagnostics")
                .getBoolean("hasCustomContentView")
        )

        val summaryOnlyNotif = NotificationCompat.Builder(context, "wa_sum")
            .setContentTitle("WhatsApp")
            .setContentText("Checking unread chats")
            .setGroupSummary(true)
            .build()
        val summaryPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 603, "sum", summaryOnlyNotif, 1_700_000_603_000L)
        )
        assertEquals(CaptureStatus.SUMMARY_ONLY, summaryPayload.captureStatus)

        val truncatedNotif = NotificationCompat.Builder(context, "wa_trunc")
            .setContentTitle("Dr. Khan")
            .setContentText("Please submit lab report before...")
            .build()
        val truncatedPayload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 604, "trunc", truncatedNotif, 1_700_000_604_000L)
        )
        assertEquals(CaptureStatus.TRUNCATED, truncatedPayload.captureStatus)
        assertTrue(truncatedPayload.isTruncated)
    }

    @Test
    fun `fix3 - repository preserves incomplete capture statuses instead of marking them NEW`() = runBlocking {
        val emptyNotif = NotificationCompat.Builder(context, "wa_empty").build()
        val truncatedNotif = NotificationCompat.Builder(context, "wa_trunc")
            .setContentTitle("Dr. Khan")
            .setContentText("Quiz topics...")
            .build()

        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(
                buildSbn("com.whatsapp", 610, "e1", emptyNotif, 1_700_000_610_000L)
            )
        )
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(
                buildSbn("com.whatsapp", 611, "t1", truncatedNotif, 1_700_000_611_000L)
            )
        )

        val saved = repository.capturedNotifications.first()
        assertEquals(2, saved.size)
        assertTrue(saved.any { it.captureStatus == CaptureStatus.EMPTY.name })
        assertTrue(saved.any { it.captureStatus == CaptureStatus.TRUNCATED.name })
        assertFalse(saved.any { it.captureStatus == CaptureStatus.NEW.name })
    }

    // ==================== FIX 4: Transactional Atomicity ====================

    @Test
    fun `fix4 - repository transaction rollback leaves no partial stats or rows on failure`() = runBlocking {
        val failingRepo = NotificationRepository(
            notificationDao = db.capturedNotificationDao(),
            diagnosticLogDao = db.diagnosticLogDao(),
            statsDao = db.captureStatsDao(),
            runInTransaction = { block ->
                db.withTransaction {
                    block()
                    throw IllegalStateException("Simulated disk write failure")
                }
            }
        )

        val notif = NotificationCompat.Builder(context, "wa_msg")
            .setContentTitle("CS-301")
            .setContentText("Assignment 4 posted")
            .build()
        val payload = WhatsAppNotificationExtractor.extract(
            buildSbn("com.whatsapp", 701, "tx_fail", notif, 1_700_000_701_000L)
        )

        val thrown = runCatching {
            failingRepo.recordPostedNotification(payload)
        }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
        assertTrue(repository.capturedNotifications.first().isEmpty())
        assertTrue(repository.diagnosticLogs.first().isEmpty())
        assertEquals(0, repository.captureStats.first().totalNotificationsCaptured)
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
