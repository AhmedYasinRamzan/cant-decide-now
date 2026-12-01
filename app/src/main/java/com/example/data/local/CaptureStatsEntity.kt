package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "capture_stats")
data class CaptureStatsEntity(
    @PrimaryKey val id: Int = 1,
    val totalNotificationsCaptured: Int = 0,
    val duplicatesFiltered: Int = 0,
    val updatesProcessed: Int = 0,
    val removalsTracked: Int = 0,
    val lastCapturedAt: Long? = null,
    val lastRemovedAt: Long? = null
)
