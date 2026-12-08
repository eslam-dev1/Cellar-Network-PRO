package com.cellzing.networktools.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SignalSpotDao {
    @Query("SELECT * FROM signal_spots ORDER BY timestampMillis DESC")
    fun observeAllSpots(): Flow<List<SignalSpotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpot(spot: SignalSpotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpots(spots: List<SignalSpotEntity>)

    @Query("DELETE FROM signal_spots WHERE id = :spotId")
    suspend fun deleteSpot(spotId: Long)

    @Query("DELETE FROM signal_spots WHERE zoneCategory = 'ROUTE_SAMPLE'")
    suspend fun clearRouteSamples()

    @Query("DELETE FROM signal_spots")
    suspend fun clearAll()
}
