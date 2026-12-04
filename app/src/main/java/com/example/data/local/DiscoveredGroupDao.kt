package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiscoveredGroupDao {

    @Query("SELECT * FROM discovered_groups ORDER BY isSelected DESC, lastSeenAt DESC, id DESC")
    fun observeAll(): Flow<List<DiscoveredGroupEntity>>

    @Query("SELECT * FROM discovered_groups WHERE isSelected = 1 ORDER BY displayName ASC")
    fun observeSelected(): Flow<List<DiscoveredGroupEntity>>

    @Query("SELECT * FROM discovered_groups WHERE isSelected = 1 ORDER BY displayName ASC")
    suspend fun getSelected(): List<DiscoveredGroupEntity>

    @Query("SELECT COUNT(*) FROM discovered_groups")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM discovered_groups WHERE isSelected = 1")
    fun observeSelectedCount(): Flow<Int>

    @Query("SELECT * FROM discovered_groups WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun getByNormalizedName(normalizedName: String): DiscoveredGroupEntity?

    @Query("SELECT COUNT(*) FROM discovered_groups")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM discovered_groups WHERE isSelected = 1")
    suspend fun getSelectedCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: DiscoveredGroupEntity): Long

    @Query(
        """
        UPDATE discovered_groups
        SET displayName = :displayName,
            lastSeenAt = :lastSeenAt,
            seenNotificationCount = seenNotificationCount + 1,
            shortcutIdHash = COALESCE(:shortcutIdHash, shortcutIdHash),
            tagHash = COALESCE(:tagHash, tagHash),
            lastDiscoverySource = :source
        WHERE normalizedName = :normalizedName
        """
    )
    suspend fun touchDiscoveredGroup(
        normalizedName: String,
        displayName: String,
        lastSeenAt: Long,
        shortcutIdHash: String?,
        tagHash: String?,
        source: String
    )

    @Query("UPDATE discovered_groups SET isSelected = :isSelected WHERE id = :id")
    suspend fun setSelectedById(id: Long, isSelected: Boolean): Int

    @Query("UPDATE discovered_groups SET isSelected = :isSelected WHERE normalizedName = :normalizedName")
    suspend fun setSelectedByNormalizedName(normalizedName: String, isSelected: Boolean): Int

    @Query("DELETE FROM discovered_groups WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM discovered_groups")
    suspend fun deleteAll()
}
