package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class AcademicLinkedSourceRow(
    val linkId: Long,
    val academicItemId: Long,
    val sourceRecordId: Long,
    val relationType: String,
    val extractedSnippet: String?,
    val linkedAt: Long,
    val notificationId: Long?,
    val notificationFingerprint: String?,
    val groupName: String,
    val groupNormalizedName: String,
    val senderName: String,
    val messageText: String,
    val messageTimestamp: Long,
    val isTruncatedSource: Boolean
)

@Dao
interface AcademicItemSourceDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: AcademicItemSourceEntity): Long

    @Query("SELECT * FROM academic_item_sources WHERE academicItemId = :academicItemId ORDER BY linkedAt ASC, id ASC")
    suspend fun getLinksForItem(academicItemId: Long): List<AcademicItemSourceEntity>

    @Query("SELECT * FROM academic_item_sources WHERE sourceRecordId = :sourceRecordId ORDER BY linkedAt ASC, id ASC")
    suspend fun getLinksForSource(sourceRecordId: Long): List<AcademicItemSourceEntity>

    @Query(
        """
        SELECT
            l.id AS linkId,
            l.academicItemId AS academicItemId,
            l.sourceRecordId AS sourceRecordId,
            l.relationType AS relationType,
            l.extractedSnippet AS extractedSnippet,
            l.linkedAt AS linkedAt,
            s.notificationId AS notificationId,
            s.notificationFingerprint AS notificationFingerprint,
            s.groupName AS groupName,
            s.groupNormalizedName AS groupNormalizedName,
            s.senderName AS senderName,
            s.messageText AS messageText,
            s.messageTimestamp AS messageTimestamp,
            s.isTruncatedSource AS isTruncatedSource
        FROM academic_item_sources l
        INNER JOIN academic_source_records s ON s.id = l.sourceRecordId
        WHERE l.academicItemId = :academicItemId
        ORDER BY s.messageTimestamp ASC, l.id ASC
        """
    )
    fun observeSourcesForItem(academicItemId: Long): Flow<List<AcademicLinkedSourceRow>>

    @Query(
        """
        SELECT
            l.id AS linkId,
            l.academicItemId AS academicItemId,
            l.sourceRecordId AS sourceRecordId,
            l.relationType AS relationType,
            l.extractedSnippet AS extractedSnippet,
            l.linkedAt AS linkedAt,
            s.notificationId AS notificationId,
            s.notificationFingerprint AS notificationFingerprint,
            s.groupName AS groupName,
            s.groupNormalizedName AS groupNormalizedName,
            s.senderName AS senderName,
            s.messageText AS messageText,
            s.messageTimestamp AS messageTimestamp,
            s.isTruncatedSource AS isTruncatedSource
        FROM academic_item_sources l
        INNER JOIN academic_source_records s ON s.id = l.sourceRecordId
        WHERE l.academicItemId = :academicItemId
        ORDER BY s.messageTimestamp ASC, l.id ASC
        """
    )
    suspend fun getSourcesForItem(academicItemId: Long): List<AcademicLinkedSourceRow>

    @Query("SELECT COUNT(*) FROM academic_item_sources")
    suspend fun getCount(): Int

    @Query("DELETE FROM academic_item_sources WHERE academicItemId = :academicItemId")
    suspend fun deleteLinksForItem(academicItemId: Long): Int

    @Query("DELETE FROM academic_item_sources")
    suspend fun deleteAll()
}
