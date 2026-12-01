package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CaptureStatsDao {

    @Query("SELECT * FROM capture_stats WHERE id = 1")
    fun observeStats(): Flow<CaptureStatsEntity?>

    @Query("SELECT * FROM capture_stats WHERE id = 1")
    suspend fun getStats(): CaptureStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: CaptureStatsEntity)

    @Query("DELETE FROM capture_stats")
    suspend fun reset()
}
