package com.cellzing.networktools.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticLogDao {
    @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMillis DESC LIMIT 50")
    fun observeRecentLogs(): Flow<List<DiagnosticLogEntity>>

    @Query("SELECT * FROM diagnostic_logs WHERE downloadMbps IS NOT NULL OR uploadMbps IS NOT NULL ORDER BY timestampMillis DESC LIMIT 1")
    suspend fun getLatestSpeedTestLog(): DiagnosticLogEntity?

    @Query("SELECT * FROM diagnostic_logs WHERE downloadMbps IS NOT NULL OR uploadMbps IS NOT NULL ORDER BY timestampMillis DESC LIMIT 1")
    fun observeLatestSpeedTestLog(): Flow<DiagnosticLogEntity?>

    @Query("SELECT * FROM diagnostic_logs WHERE downloadMbps IS NOT NULL OR uploadMbps IS NOT NULL ORDER BY timestampMillis DESC LIMIT 200")
    fun observeSpeedTestLogs(): Flow<List<DiagnosticLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: DiagnosticLogEntity)

    @Query("DELETE FROM diagnostic_logs WHERE id NOT IN (SELECT id FROM diagnostic_logs ORDER BY timestampMillis DESC LIMIT 300)")
    suspend fun pruneOldLogs()

    @Query("DELETE FROM diagnostic_logs")
    suspend fun clearAll()
}
