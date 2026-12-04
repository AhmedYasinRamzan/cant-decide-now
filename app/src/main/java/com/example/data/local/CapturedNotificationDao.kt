package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class CaptureStatusCount(
    val captureStatus: String,
    val count: Int
)

data class CaptureCategoryCount(
    val category: String,
    val count: Int
)

@Dao
interface CapturedNotificationDao {

    @Query("SELECT * FROM captured_notifications ORDER BY notificationTimestamp DESC, id DESC")
    fun observeAll(): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT * FROM captured_notifications ORDER BY notificationTimestamp ASC, id ASC")
    suspend fun getAllChronological(): List<CapturedNotificationEntity>

    @Query("SELECT * FROM captured_notifications WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CapturedNotificationEntity?>

    @Query("SELECT COUNT(*) FROM captured_notifications")
    fun observeUniqueCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM captured_notifications")
    suspend fun getUniqueCount(): Int

    @Query("SELECT captureStatus, COUNT(*) AS count FROM captured_notifications GROUP BY captureStatus")
    fun observeStatusBreakdown(): Flow<List<CaptureStatusCount>>

    @Query("SELECT captureStatus, COUNT(*) AS count FROM captured_notifications GROUP BY captureStatus")
    suspend fun getStatusBreakdown(): List<CaptureStatusCount>

    @Query("SELECT category, COUNT(*) AS count FROM captured_notifications GROUP BY category")
    fun observeCategoryBreakdown(): Flow<List<CaptureCategoryCount>>

    @Query("SELECT category, COUNT(*) AS count FROM captured_notifications GROUP BY category")
    suspend fun getCategoryBreakdown(): List<CaptureCategoryCount>

    @Query("SELECT EXISTS(SELECT 1 FROM captured_notifications WHERE notificationKey = :key AND isRemovedFromShade = 0)")
    suspend fun existsActiveByNotificationKey(key: String): Boolean

    @Query("SELECT * FROM captured_notifications WHERE notificationKey = :key AND isRemovedFromShade = 0")
    suspend fun getActiveByNotificationKey(key: String): List<CapturedNotificationEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM captured_notifications WHERE fingerprint = :fingerprint)")
    suspend fun existsByFingerprint(fingerprint: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: CapturedNotificationEntity): Long

    @Query(
        """
        UPDATE captured_notifications
        SET updateCount = updateCount + 1,
            isRemovedFromShade = 0,
            removedAt = NULL,
            removalReason = NULL
        WHERE fingerprint = :fingerprint
        """
    )
    suspend fun touchDuplicateByFingerprint(fingerprint: String)

    @Query(
        """
        UPDATE captured_notifications
        SET updateCount = updateCount + 1
        WHERE id = :id
        """
    )
    suspend fun incrementUpdateCountById(id: Long)

    @Query(
        """
        DELETE FROM captured_notifications
        WHERE isGroupSummary = 1
          AND isRemovedFromShade = 0
          AND groupOrConversationName = :groupName
          AND senderName = :senderName
          AND messageText = :messageText
        """
    )
    suspend fun deleteMatchingActiveSummarySnippet(
        groupName: String,
        senderName: String,
        messageText: String
    ): Int

    @Query(
        """
        UPDATE captured_notifications
        SET isRemovedFromShade = 1,
            removedAt = :removedAt,
            removalReason = :reason
        WHERE notificationKey = :notificationKey AND isRemovedFromShade = 0
        """
    )
    suspend fun markRemovedByKey(notificationKey: String, removedAt: Long, reason: String): Int

    @Query("DELETE FROM captured_notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM captured_notifications")
    suspend fun deleteAll()
}
