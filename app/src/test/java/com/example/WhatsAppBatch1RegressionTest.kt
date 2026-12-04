package com.example

import android.app.Notification
import android.content.Context
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.CaptureStatus
import com.example.data.repository.NotificationRepository
import com.example.service.WhatsAppNotificationExtractor
import com.example.service.WhatsAppNotificationListenerService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class WhatsAppBatch1RegressionTest {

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
            statsDao = db.captureStatsDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ==================== FIX 1: Group Summary Handling ====================

    @Test
    fun `fix1 - group summary with sibling child notifications is skipped without duplicates`() = runBlocking {
        val childNotif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Quiz tomorrow", 1_700_000_000_000L, Person.Builder().setName("Ali").build())
            )
            .setGroup("wa_group_key")
            .build()

        val summaryNotif = NotificationCompat.Builder(context, "wa_summary")
            .setContentTitle("WhatsApp")
            .setContentText("1 new message from 1 chat")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .addLine("CS-301: Ali: Quiz tomorrow")
            )
            .setGroup("wa_group_key")
            .setGroupSummary(true)
            .build()

        val childSbn = buildSbn("com.whatsapp", 101, null, childNotif, 1_700_000_000_000L)
        val summarySbn = buildSbn("com.whatsapp", 0, "summary", summaryNotif, 1_700_000_000_050L)

        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(childSbn, hasSiblingChildNotifications = false)
        )
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(summarySbn, hasSiblingChildNotifications = true)
        )

        val saved = repository.capturedNotifications.first()
        val stats = repository.captureStats.first()
        assertEquals(1, saved.size)
        assertEquals("CS-301", saved[0].groupOrConversationName)
        assertEquals("Ali", saved[0].senderName)
        assertEquals("Quiz tomorrow", saved[0].messageText)
        assertEquals(1, stats.totalNotificationsCaptured)
    }

    @Test
    fun `fix1 - summary arriving before child is upgraded without leaving duplicate`() = runBlocking {
        val summaryNotif = NotificationCompat.Builder(context, "wa_summary")
            .setContentTitle("WhatsApp")
            .setContentText("1 new message from 1 chat")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .addLine("CS-301: Ali: Quiz tomorrow")
            )
            .setGroup("wa_group_key")
            .setGroupSummary(true)
            .build()

        val childNotif = NotificationCompat.Builder(context, "wa_msg")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Quiz tomorrow", 1_700_000_000_000L, Person.Builder().setName("Ali").build())
            )
            .setGroup("wa_group_key")
            .build()

        val summarySbn = buildSbn("com.whatsapp", 0, "summary", summaryNotif, 1_700_000_000_000L)
        val childSbn = buildSbn("com.whatsapp", 101, null, childNotif, 1_700_000_000_020L)

        // Summary arrives slightly before child
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(summarySbn, hasSiblingChildNotifications = false)
        )
        repository.recordPostedNotification(
            WhatsAppNotificationExtractor.extract(childSbn, hasSiblingChildNotifications = false)
        )

        val saved = repository.capturedNotifications.first()
        assertEquals(1, saved.size)
        assertEquals("CS-301", saved[0].groupOrConversationName)
        assertEquals("Ali", saved[0].senderName)
        assertEquals("Quiz tomorrow", saved[0].messageText)
        assertFalse(saved[0].isGroupSummary)
    }

    @Test
    fun `fix1 - summary without child notifications preserves EXTRA_TEXT_LINES snippets accurately`() = runBlocking {
        val summaryNotif = NotificationCompat.Builder(context, "wa_summary")
            .setContentTitle("WhatsApp")
            .setContentText("2 messages from 2 chats")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .addLine("CS-301: Ali: Quiz tomorrow")
                    .addLine("Dr. Khan: Office hours at 3 PM")
            )
            .setGroupSummary(true)
            .build()

        val summarySbn = buildSbn("com.whatsapp", 0, "summary", summaryNotif, 1_700_000_000_000L)
        val payload = WhatsAppNotificationExtractor.extract(summarySbn, hasSiblingChildNotifications = false)
        repository.recordPostedNotification(payload)

        val saved = repository.capturedNotifications.first()
        assertEquals(2, saved.size)

        val groupItem = saved.first { it.groupOrConversationName == "CS-301" }
        assertTrue(groupItem.isGroupConversation)
        assertEquals("Ali", groupItem.senderName)
        assertEquals("Quiz tomorrow", groupItem.messageText)

        val directItem = saved.first { it.groupOrConversationName == "Dr. Khan" }
        assertFalse(directItem.isGroupConversation)
        assertEquals("Dr. Khan", directItem.senderName)
        assertEquals("Office hours at 3 PM", directItem.messageText)
    }

    @Test
    fun `fix1 - summary without unique text and hidden preview patterns are safely classified`() {
        val patterns = listOf(
            "2 messages from 1 chat",
            "2 new messages from 1 chat",
            "3 new messages from 2 chats"
        )

        patterns.forEachIndexed { idx, text ->
            val summaryNotif = NotificationCompat.Builder(context, "wa_summary")
                .setContentTitle("WhatsApp")
                .setContentText(text)
                .setGroupSummary(true)
                .build()
            val sbn = buildSbn("com.whatsapp", idx, "summary_$idx", summaryNotif, 1_700_000_000_000L + idx)
            val payload = WhatsAppNotificationExtractor.extract(sbn, hasSiblingChildNotifications = false)

            assertTrue("Expected hidden preview for '$text'", payload.isHiddenPreview)
            assertEquals(CaptureStatus.HIDDEN_PREVIEW, payload.captureStatus)
            assertEquals("WhatsApp Summary", payload.groupOrConversationName)
            assertEquals("Summary", payload.primarySender)
        }
    }

    @Test
    fun `fix1 - EXTRA_TEXT_LINES on 1-on-1 chat is not assumed to be a group`() {
        val directInbox = NotificationCompat.Builder(context, "wa_dm")
            .setContentTitle("Dr. Khan")
            .setContentText("2 new messages")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .addLine("Note: Bring your student ID")
                    .addLine("Dr. Khan: Room changed to 204")
            )
            .build()

        val sbn = buildSbn("com.whatsapp", 200, "dm_khan", directInbox, 1_700_000_000_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertFalse(payload.isGroupConversation)
        assertEquals("Dr. Khan", payload.groupOrConversationName)
        assertEquals(2, payload.messages.size)
        assertEquals("Dr. Khan", payload.messages[0].senderName)
        assertEquals("Note: Bring your student ID", payload.messages[0].messageText)
        assertEquals("Dr. Khan", payload.messages[1].senderName)
        assertEquals("Room changed to 204", payload.messages[1].messageText)
    }

    // ==================== FIX 2: Message Deduplication ====================

    @Test
    fun `fix2 - preserves two identical messages from same sender within 2 seconds`() = runBlocking {
        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()

        // First "Present" at t = ...000_100
        val notif1 = NotificationCompat.Builder(context, "wa_group")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Present", 1_700_000_000_100L, ali)
            )
            .build()

        // Second "Present" 250ms later at t = ...000_350, plus same-ms case
        val notif2 = NotificationCompat.Builder(context, "wa_group")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Present", 1_700_000_000_100L, ali)
                    .addMessage("Present", 1_700_000_000_350L, ali)
                    .addMessage("Present", 1_700_000_000_350L, ali)
            )
            .build()

        val sbn1 = buildSbn("com.whatsapp", 10, "cs301", notif1, 1_700_000_000_100L)
        val sbn2 = buildSbn("com.whatsapp", 10, "cs301", notif2, 1_700_000_000_350L)

        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn1))
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn2))

        val saved = repository.capturedNotifications.first()
        val stats = repository.captureStats.first()

        assertEquals(3, saved.size)
        assertEquals(3, saved.count { it.messageText == "Present" && it.senderName == "Ali" })
        assertEquals(1, stats.duplicatesFiltered) // Only the first "Present" carried over in bundle was filtered
    }

    @Test
    fun `fix2 - deduplicates identical message on bundle update and listener reconnection`() = runBlocking {
        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()
        val sara = Person.Builder().setName("Sara").build()

        val notif1 = NotificationCompat.Builder(context, "wa_group")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Assignment 2 posted", 1_700_000_005_000L, ali)
            )
            .build()

        val notif2 = NotificationCompat.Builder(context, "wa_group")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Assignment 2 posted", 1_700_000_005_000L, ali)
                    .addMessage("Thanks!", 1_700_000_009_000L, sara)
            )
            .build()

        val sbn1 = buildSbn("com.whatsapp", 11, "cs301", notif1, 1_700_000_005_000L)
        val sbn2 = buildSbn("com.whatsapp", 11, "cs301", notif2, 1_700_000_009_000L)

        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn1))
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn2))

        // Reconnect sync with sbn2 still in shade
        repository.syncActiveNotifications(listOf(WhatsAppNotificationExtractor.extract(sbn2)))

        val saved = repository.capturedNotifications.first()
        val stats = repository.captureStats.first()

        assertEquals(2, saved.size)
        assertEquals(2, stats.totalNotificationsCaptured) // Not inflated by sync
        assertEquals(1, stats.duplicatesFiltered) // Not inflated by sync
    }

    @Test
    fun `fix2 - preserves identical text from different senders at same timestamp`() = runBlocking {
        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()
        val sara = Person.Builder().setName("Sara").build()

        val notif = NotificationCompat.Builder(context, "wa_group")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("CS-301")
                    .setGroupConversation(true)
                    .addMessage("Present", 1_700_000_010_000L, ali)
                    .addMessage("Present", 1_700_000_010_000L, sara)
            )
            .build()

        val sbn = buildSbn("com.whatsapp", 12, "cs301", notif, 1_700_000_010_000L)
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn))

        val saved = repository.capturedNotifications.first()
        assertEquals(2, saved.size)
        assertTrue(saved.any { it.senderName == "Ali" && it.messageText == "Present" })
        assertTrue(saved.any { it.senderName == "Sara" && it.messageText == "Present" })
    }

    @Test
    fun `fix2 - deduplicates reposted non-MessagingStyle notifications while preserving post-removal message`() = runBlocking {
        val baseNotif = NotificationCompat.Builder(context, "wa_plain")
            .setContentTitle("CS-301: Ali")
            .setContentText("Lab at 2 PM")
            .build()

        val sbn1 = buildSbn("com.whatsapp", 30, "plain_cs301", baseNotif, 1_700_000_020_000L)
        val sbnRepost = buildSbn("com.whatsapp", 30, "plain_cs301", baseNotif, 1_700_000_024_000L) // +4s repost

        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbn1))
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbnRepost))

        assertEquals(1, repository.uniqueMessageCount.first())
        assertEquals(1, repository.captureStats.first().duplicatesFiltered)

        // Now mark removed, then same text arrives again -> must NOT be dropped as active repost
        repository.markNotificationRemoved(sbn1.key, "USER_DISMISSED")
        val sbnAfterRemoval = buildSbn("com.whatsapp", 30, "plain_cs301", baseNotif, 1_700_000_025_000L)
        repository.recordPostedNotification(WhatsAppNotificationExtractor.extract(sbnAfterRemoval))

        val saved = repository.capturedNotifications.first()
        assertEquals(2, saved.size)
        assertEquals(CaptureStatus.NEW.name, saved.first { !it.isRemovedFromShade }.captureStatus)
    }

    // ==================== FIX 3: FIFO Event Processing & Sync ====================

    @Test
    fun `fix3 - listener processes rapid post followed immediately by removal in strict FIFO order`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiagnosticLogs()
        app.repository.clearDiscoveredGroups()
        app.repository.ensureGroupSelectedForMonitoring("SE-202")

        val controller = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service = controller.create().get()
        service.activeNotificationsProvider = { emptyArray() }
        service.onListenerConnected()

        val notif = NotificationCompat.Builder(context, "wa_fifo")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("SE-202")
                    .setGroupConversation(true)
                    .addMessage("Midterm date announced", 1_700_000_030_000L, Person.Builder().setName("Hina").build())
            )
            .build()
        val sbn = buildSbn("com.whatsapp", 40, "se202", notif, 1_700_000_030_000L)

        // Fire post followed immediately by removal on the binder/main thread
        service.onNotificationPosted(sbn)
        service.onNotificationRemoved(sbn, null, NotificationListenerService.REASON_CANCEL)

        service.awaitQueuedEventsForTesting()

        val saved = app.repository.capturedNotifications.first()
        val stats = app.repository.captureStats.first()

        assertEquals(1, saved.size)
        assertTrue(saved[0].isRemovedFromShade)
        assertEquals("USER_DISMISSED", saved[0].removalReason)
        assertEquals(1, stats.totalNotificationsCaptured)
        assertEquals(1, stats.removalsTracked)

        controller.destroy()
    }

    @Test
    fun `fix3 - listener reconnect with existing active notifications does not inflate capture or duplicate counts`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiagnosticLogs()
        app.repository.clearDiscoveredGroups()
        app.repository.ensureGroupSelectedForMonitoring("AI-401")

        val notif = NotificationCompat.Builder(context, "wa_reconn")
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
                    .setConversationTitle("AI-401")
                    .setGroupConversation(true)
                    .addMessage("Project proposal due Monday", 1_700_000_040_000L, Person.Builder().setName("Bilal").build())
            )
            .build()
        val sbn = buildSbn("com.whatsapp", 41, "ai401", notif, 1_700_000_040_000L)

        val controller1 = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service1 = controller1.create().get()
        service1.activeNotificationsProvider = { emptyArray() }
        service1.onListenerConnected()
        service1.onNotificationPosted(sbn)
        service1.awaitQueuedEventsForTesting()

        val statsAfterPost = app.repository.captureStats.first()
        assertEquals(1, statsAfterPost.totalNotificationsCaptured)
        assertEquals(0, statsAfterPost.duplicatesFiltered)

        controller1.destroy()

        // Simulate service reconnection with sbn still sitting active in the shade
        val controller2 = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service2 = controller2.create().get()
        service2.activeNotificationsProvider = { arrayOf(sbn) }
        service2.onListenerConnected()
        service2.awaitQueuedEventsForTesting()

        val savedAfterReconnect = app.repository.capturedNotifications.first()
        val statsAfterReconnect = app.repository.captureStats.first()

        assertEquals(1, savedAfterReconnect.size)
        assertEquals(1, statsAfterReconnect.totalNotificationsCaptured)
        assertEquals(0, statsAfterReconnect.duplicatesFiltered)

        controller2.destroy()
    }

    @Test
    fun `fix3 - rapid multi-update sequence preserves ordering and transitions`(): Unit = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearAllCapturedData()
        app.repository.clearDiagnosticLogs()
        app.repository.clearDiscoveredGroups()
        app.repository.ensureGroupSelectedForMonitoring("DB-302")

        val controller = Robolectric.buildService(WhatsAppNotificationListenerService::class.java)
        val service = controller.create().get()
        service.activeNotificationsProvider = { emptyArray() }
        service.onListenerConnected()

        val you = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()

        val notif1 = NotificationCompat.Builder(context, "wa_rapid")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("DB-302")
                    .setGroupConversation(true)
                    .addMessage("Msg 1", 1_700_000_050_100L, ali)
            )
            .build()
        val notif2 = NotificationCompat.Builder(context, "wa_rapid")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("DB-302")
                    .setGroupConversation(true)
                    .addMessage("Msg 1", 1_700_000_050_100L, ali)
                    .addMessage("Msg 2", 1_700_000_050_200L, ali)
            )
            .build()

        val sbn1 = buildSbn("com.whatsapp", 42, "db302", notif1, 1_700_000_050_100L)
        val sbn2 = buildSbn("com.whatsapp", 42, "db302", notif2, 1_700_000_050_200L)

        // Post 1 -> Post 2 -> Remove -> Post 3 (new after removal)
        val notif3 = NotificationCompat.Builder(context, "wa_rapid")
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .setConversationTitle("DB-302")
                    .setGroupConversation(true)
                    .addMessage("Msg 3", 1_700_000_051_000L, ali)
            )
            .build()
        val sbn3 = buildSbn("com.whatsapp", 42, "db302", notif3, 1_700_000_051_000L)

        service.onNotificationPosted(sbn1)
        service.onNotificationPosted(sbn2)
        service.onNotificationRemoved(sbn2, null, NotificationListenerService.REASON_APP_CANCEL)
        service.onNotificationPosted(sbn3)
        service.awaitQueuedEventsForTesting()

        val saved = app.repository.capturedNotifications.first()
        val stats = app.repository.captureStats.first()

        assertEquals(3, saved.size)
        val msg1 = saved.first { it.messageText == "Msg 1" }
        val msg2 = saved.first { it.messageText == "Msg 2" }
        val msg3 = saved.first { it.messageText == "Msg 3" }

        assertTrue(msg1.isRemovedFromShade)
        assertTrue(msg2.isRemovedFromShade)
        assertEquals("WHATSAPP_CANCELED", msg2.removalReason)

        assertFalse(msg3.isRemovedFromShade)
        assertEquals(CaptureStatus.NEW.name, msg3.captureStatus) // Reused key after removal is NEW!
        assertEquals(3, stats.totalNotificationsCaptured)
        assertEquals(1, stats.duplicatesFiltered)
        assertEquals(1, stats.updatesProcessed)
        assertEquals(1, stats.removalsTracked)

        controller.destroy()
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
