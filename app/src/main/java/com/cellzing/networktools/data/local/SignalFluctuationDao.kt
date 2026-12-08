package com.cellzing.networktools.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SignalFluctuationDao {
    @Query("SELECT * FROM signal_fluctuations ORDER BY timestampMillis ASC")
    fun observeAllAsc(): Flow<List<SignalFluctuationEntity>>

    @Query("SELECT * FROM signal_fluctuations ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<SignalFluctuationEntity>>

    @Query("SELECT * FROM signal_fluctuations WHERE source = :source ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeBySource(source: String, limit: Int = 100): Flow<List<SignalFluctuationEntity>>

    @Query("SELECT * FROM signal_fluctuations ORDER BY timestampMillis DESC")
    suspend fun getAll(): List<SignalFluctuationEntity>

    @Query("SELECT COUNT(*) FROM signal_fluctuations")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM signal_fluctuations")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SignalFluctuationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<SignalFluctuationEntity>)

    @Query("DELETE FROM signal_fluctuations WHERE id NOT IN (SELECT id FROM signal_fluctuations ORDER BY timestampMillis DESC LIMIT 300)")
    suspend fun pruneOldRecords()

    @Query("DELETE FROM signal_fluctuations")
    suspend fun clearAll()
}
