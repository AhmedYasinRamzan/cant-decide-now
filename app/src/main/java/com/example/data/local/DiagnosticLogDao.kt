package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticLogDao {

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestamp DESC, id DESC LIMIT 200")
    fun observeRecent(): Flow<List<DiagnosticLogEntity>>

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestamp DESC, id DESC LIMIT 300")
    suspend fun getRecentSnapshot(): List<DiagnosticLogEntity>

    @Query("SELECT COUNT(*) FROM diagnostic_logs")
    suspend fun getCount(): Int

    @Insert
    suspend fun insert(entry: DiagnosticLogEntity)

    @Query("DELETE FROM diagnostic_logs WHERE id NOT IN (SELECT id FROM diagnostic_logs ORDER BY timestamp DESC, id DESC LIMIT 300)")
    suspend fun trimOld()

    @Query("DELETE FROM diagnostic_logs")
    suspend fun deleteAll()
}
