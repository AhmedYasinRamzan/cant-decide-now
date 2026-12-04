package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "academic_source_records",
    indices = [
        Index(value = ["notificationFingerprint"], unique = true),
        Index(value = ["notificationId"]),
        Index(value = ["groupNormalizedName"]),
        Index(value = ["messageTimestamp"])
    ]
)
data class AcademicSourceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val notificationId: Long? = null,
    val notificationFingerprint: String? = null,
    val groupName: String,
    val groupNormalizedName: String,
    val senderName: String,
    val messageText: String,
    val messageTimestamp: Long,
    val isTruncatedSource: Boolean = false,
    val createdAt: Long
)
