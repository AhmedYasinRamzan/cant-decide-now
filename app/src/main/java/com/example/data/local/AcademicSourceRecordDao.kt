package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AcademicSourceRecordDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: AcademicSourceRecordEntity): Long

    @Query("SELECT * FROM academic_source_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AcademicSourceRecordEntity?

    @Query("SELECT * FROM academic_source_records WHERE notificationFingerprint = :fingerprint LIMIT 1")
    suspend fun getByNotificationFingerprint(fingerprint: String): AcademicSourceRecordEntity?

    @Query("SELECT * FROM academic_source_records WHERE notificationId = :notificationId LIMIT 1")
    suspend fun getByNotificationId(notificationId: Long): AcademicSourceRecordEntity?

    @Query("SELECT COUNT(*) FROM academic_source_records")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM academic_source_records")
    fun observeCount(): Flow<Int>

    @Query("UPDATE academic_source_records SET notificationId = NULL WHERE notificationId IS NOT NULL")
    suspend fun detachFromCapturedNotifications(): Int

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

    @Query("DELETE FROM academic_source_records")
    suspend fun deleteAll()
}
