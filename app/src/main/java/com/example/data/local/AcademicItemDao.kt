package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class AcademicTypeCount(
    val itemType: String,
    val count: Int
)

data class AcademicStatusCount(
    val status: String,
    val count: Int
)

@Dao
interface AcademicItemDao {

    @Query(
        """
        SELECT * FROM academic_items
        ORDER BY
            CASE WHEN status = 'ACTIVE' THEN 0 WHEN status = 'COMPLETED' THEN 1 ELSE 2 END ASC,
            CASE WHEN dueDateLocal IS NULL THEN 1 ELSE 0 END ASC,
            dueDateLocal ASC,
            CASE WHEN dueTimeLocal IS NULL THEN '99:99' ELSE dueTimeLocal END ASC,
            updatedAt DESC,
            id DESC
        """
    )
    fun observeAll(): Flow<List<AcademicItemEntity>>

    @Query(
        """
        SELECT * FROM academic_items
        WHERE isActionableTask = 1
        ORDER BY
            CASE WHEN status = 'ACTIVE' THEN 0 WHEN status = 'COMPLETED' THEN 1 ELSE 2 END ASC,
            CASE WHEN dueDateLocal IS NULL THEN 1 ELSE 0 END ASC,
            dueDateLocal ASC,
            CASE WHEN dueTimeLocal IS NULL THEN '99:99' ELSE dueTimeLocal END ASC,
            updatedAt DESC,
            id DESC
        """
    )
    fun observeActionableTasks(): Flow<List<AcademicItemEntity>>

    @Query(
        """
        SELECT * FROM academic_items
        WHERE isActionableTask = 0
        ORDER BY updatedAt DESC, id DESC
        """
    )
    fun observeInformationalItems(): Flow<List<AcademicItemEntity>>

    @Query("SELECT COUNT(*) FROM academic_items WHERE needsReview = 1 AND status = 'ACTIVE'")
    fun observeNeedsReviewCount(): Flow<Int>

    @Query("SELECT * FROM academic_items WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<AcademicItemEntity?>

    @Query("SELECT * FROM academic_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AcademicItemEntity?

    @Query("SELECT * FROM academic_items WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun getByDedupKey(dedupKey: String): AcademicItemEntity?

    @Query(
        """
        SELECT * FROM academic_items
        WHERE groupNormalizedName = :groupNormalizedName AND status = 'ACTIVE'
        ORDER BY updatedAt DESC, id DESC
        """
    )
    suspend fun getActiveByGroup(groupNormalizedName: String): List<AcademicItemEntity>

    @Query(
        """
        SELECT * FROM academic_items
        WHERE groupNormalizedName = :groupNormalizedName AND itemType = :itemType AND status = 'ACTIVE'
        ORDER BY updatedAt DESC, id DESC
        """
    )
    suspend fun getActiveByGroupAndType(
        groupNormalizedName: String,
        itemType: String
    ): List<AcademicItemEntity>

    @Query("SELECT COUNT(*) FROM academic_items")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM academic_items WHERE originType = 'USER_MANUAL'")
    suspend fun getManualCount(): Int

    @Query("SELECT itemType, COUNT(*) AS count FROM academic_items GROUP BY itemType")
    suspend fun getTypeBreakdown(): List<AcademicTypeCount>

    @Query("SELECT status, COUNT(*) AS count FROM academic_items GROUP BY status")
    suspend fun getStatusBreakdown(): List<AcademicStatusCount>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: AcademicItemEntity): Long

    @Update
    suspend fun update(entity: AcademicItemEntity): Int

    @Query(
        """
        UPDATE academic_items
        SET status = :status,
            completedAt = :completedAt,
            updatedAt = :updatedAt,
            isUserEdited = :isUserEdited,
            userEditedFieldsMask = :editedMask
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: String,
        completedAt: Long?,
        updatedAt: Long,
        isUserEdited: Boolean,
        editedMask: Int
    ): Int

    @Query(
        """
        UPDATE academic_items
        SET needsReview = 0,
            reviewReason = NULL,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun markReviewed(id: Long, updatedAt: Long): Int

    @Query("DELETE FROM academic_items WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM academic_item_sources WHERE academicItemId = :itemId")
    suspend fun deleteSourceLinksForItem(itemId: Long): Int

    @Query(
        """
        DELETE FROM academic_source_records
        WHERE id NOT IN (SELECT DISTINCT sourceRecordId FROM academic_item_sources)
          AND id NOT IN (
              SELECT DISTINCT primarySourceRecordId
              FROM academic_items
              WHERE primarySourceRecordId IS NOT NULL
          )
        """
    )
    suspend fun deleteOrphanedSources(): Int

    @Transaction
    suspend fun deleteItemAndCleanupOrphans(itemId: Long): Int {
        deleteSourceLinksForItem(itemId)
        val deletedItems = deleteById(itemId)
        if (deletedItems > 0) {
            deleteOrphanedSources()
        }
        return deletedItems
    }

    @Query("DELETE FROM academic_items")
    suspend fun deleteAll()
}
