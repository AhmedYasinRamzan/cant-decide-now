package com.example

import android.app.Notification
import android.content.Context
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.CaptureStatus
import com.example.data.repository.NotificationRepository
import com.example.service.WhatsAppNotificationExtractor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppCaptureRobolectricTest {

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

    @Test
    fun `filters strictly for com whatsapp package`() {
        val whatsappNotif = NotificationCompat.Builder(context, "wa_msg")
            .setContentTitle("CS-301")
            .setContentText("Quiz tomorrow")
            .build()
        val gmailNotif = NotificationCompat.Builder(context, "gmail")
            .setContentTitle("Gmail")
            .setContentText("New email")
            .build()

        val waSbn = buildSbn("com.whatsapp", 10, "0|com.whatsapp|10|null|1000", whatsappNotif, 10_000L)
        val gmailSbn = buildSbn("com.google.android.gm", 11, "0|com.google.android.gm|11|null|1001", gmailNotif, 10_000L)

        assertTrue(WhatsAppNotificationExtractor.isWhatsAppNotification(waSbn))
        assertFalse(WhatsAppNotificationExtractor.isWhatsAppNotification(gmailSbn))
        assertFalse(WhatsAppNotificationExtractor.isWhatsAppNotification(null))
    }

    @Test
    fun `extracts MessagingStyle bundled group messages and deduplicates updates`() = runBlocking {
        val user = Person.Builder().setName("You").build()
        val ali = Person.Builder().setName("Ali").build()
        val sara = Person.Builder().setName("Sara").build()

        val firstStyle = NotificationCompat.MessagingStyle(user)
            .setConversationTitle("CS-301 Operating Systems")
            .setGroupConversation(true)
            .addMessage("Quiz 2 moved to Friday 9 AM", 1_700_000_002_000L, ali)

        val firstNotif = NotificationCompat.Builder(context, "wa_group")
            .setStyle(firstStyle)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()

        val key = "0|com.whatsapp|1|group_cs301|10123"
        val firstSbn = buildSbn("com.whatsapp", 1, key, firstNotif, 1_700_000_002_000L)
        val firstPayload = WhatsAppNotificationExtractor.extract(firstSbn)

        assertEquals("CS-301 Operating Systems", firstPayload.groupOrConversationName)
        assertTrue(firstPayload.isGroupConversation)
        assertEquals(1, firstPayload.messages.size)
        assertEquals("Ali", firstPayload.messages[0].senderName)

        repository.recordPostedNotification(firstPayload)

        // Now simulate WhatsApp updating the same notification with a bundled 2nd message
        val secondStyle = NotificationCompat.MessagingStyle(user)
            .setConversationTitle("CS-301 Operating Systems")
            .setGroupConversation(true)
            .addMessage("Quiz 2 moved to Friday 9 AM", 1_700_000_002_000L, ali)
            .addMessage("Syllabus is chapters 4 and 5.", 1_700_000_010_000L, sara)

        val secondNotif = NotificationCompat.Builder(context, "wa_group")
            .setStyle(secondStyle)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()

        val secondSbn = buildSbn("com.whatsapp", 1, key, secondNotif, 1_700_000_010_000L)
        val secondPayload = WhatsAppNotificationExtractor.extract(secondSbn)

        assertTrue(secondPayload.isMultipleMessages)
        assertEquals(2, secondPayload.messages.size)
        assertEquals(CaptureStatus.MULTI_MESSAGE, secondPayload.captureStatus)

        repository.recordPostedNotification(secondPayload)

        val saved = repository.capturedNotifications.first()
        val stats = repository.captureStats.first()
        val uniqueCount = repository.uniqueMessageCount.first()

        assertEquals(2, uniqueCount)
        assertEquals(2, saved.size)
        assertEquals(2, stats.totalNotificationsCaptured)
        assertEquals(1, stats.duplicatesFiltered)
        assertEquals(1, stats.updatesProcessed)
        assertTrue(saved.any { it.senderName == "Ali" && it.messageText == "Quiz 2 moved to Friday 9 AM" })
        assertTrue(saved.any { it.senderName == "Sara" && it.messageText == "Syllabus is chapters 4 and 5." })
    }

    @Test
    fun `detects hidden preview notifications and tracks removal without deleting data`() = runBlocking {
        val hiddenNotif = NotificationCompat.Builder(context, "wa_hidden")
            .setContentTitle("WhatsApp")
            .setContentText("2 new messages")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()

        val sbn = buildSbn("com.whatsapp", 55, "ignored", hiddenNotif, 1_700_000_100_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertTrue(payload.isHiddenPreview)
        assertEquals(CaptureStatus.HIDDEN_PREVIEW, payload.captureStatus)

        repository.recordPostedNotification(payload)
        repository.markNotificationRemoved(sbn.key, "USER_DISMISSED")

        val saved = repository.capturedNotifications.first()
        val stats = repository.captureStats.first()

        assertEquals(1, saved.size)
        assertTrue(saved[0].isRemovedFromShade)
        assertEquals("USER_DISMISSED", saved[0].removalReason)
        assertEquals(1, stats.removalsTracked)

        repository.clearAllCapturedData()
        assertEquals(0, repository.uniqueMessageCount.first())
    }

    @Test
    fun `extracts full untruncated text from BigTextStyle`() {
        val fullAnnouncement = "Reminder: Lab Assignment 3 on Process Synchronization is due Sunday at 11:59 PM. Submit PDF + source code on LMS."
        val extras = android.os.Bundle().apply {
            putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, "OS Lab Fall 2026")
            putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, true)
        }
        val notif = NotificationCompat.Builder(context, "wa_big")
            .setContentTitle("OS Lab Fall 2026: TA Hamza")
            .setContentText("Reminder: Lab Assignment 3...")
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullAnnouncement))
            .addExtras(extras)
            .build()

        val sbn = buildSbn("com.whatsapp", 77, "0|com.whatsapp|77|lab|10123", notif, 1_700_000_200_000L)
        val payload = WhatsAppNotificationExtractor.extract(sbn)

        assertEquals("OS Lab Fall 2026", payload.groupOrConversationName)
        assertEquals("TA Hamza", payload.primarySender)
        assertEquals(fullAnnouncement, payload.primaryMessageText)
        assertFalse(payload.isTruncated)
    }

    @Suppress("DEPRECATION")
    private fun buildSbn(
        pkg: String,
        id: Int,
        key: String,
        notification: Notification,
        postTime: Long
    ): StatusBarNotification {
        val user = UserHandle.getUserHandleForUid(0)
        return StatusBarNotification(pkg, pkg, id, null, 1000, 0, 0, notification, user, postTime).also { sbn ->
            assertTrue(sbn.key.contains(pkg))
        }
    }
}
