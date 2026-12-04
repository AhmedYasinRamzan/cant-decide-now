package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "discovered_groups",
    indices = [
        Index(value = ["normalizedName"], unique = true),
        Index(value = ["isSelected"])
    ]
)
data class DiscoveredGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val normalizedName: String,
    val displayName: String,
    val isSelected: Boolean = false,
    val firstDiscoveredAt: Long,
    val lastSeenAt: Long,
    val seenNotificationCount: Int = 1,
    val shortcutIdHash: String? = null,
    val tagHash: String? = null,
    val lastDiscoverySource: String = "onNotificationPosted"
)
