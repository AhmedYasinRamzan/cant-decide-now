package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.CaptureStatus

@Entity(
    tableName = "captured_notifications",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["notificationKey"]),
        Index(value = ["notificationTimestamp"])
    ]
)
data class CapturedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fingerprint: String,
    val packageName: String,
    val notificationKey: String,
    val notificationId: Int,
    val groupKey: String?,
    val groupOrConversationName: String,
    val isGroupConversation: Boolean,
    val isGroupSummary: Boolean,
    val senderName: String,
    val messageText: String,
    val notificationTimestamp: Long,
    val capturedAt: Long,
    val category: String,
    val captureStatus: String = CaptureStatus.NEW.name,
    val isMultipleMessages: Boolean,
    val bundleMessageCount: Int,
    val isHiddenPreview: Boolean,
    val isTruncated: Boolean,
    val isRemovedFromShade: Boolean = false,
    val removedAt: Long? = null,
    val removalReason: String? = null,
    val updateCount: Int = 0,
    val rawExtrasJson: String
) {
    fun statusEnum(): CaptureStatus =
        runCatching { CaptureStatus.valueOf(captureStatus) }.getOrDefault(CaptureStatus.NEW)
}
