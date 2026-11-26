package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "signal_spots")
data class SignalSpotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val signalDbm: Int?,
    val signalQualityLabel: String,
    val zoneCategory: String, // "DEAD_ZONE" or "GOOD_COVERAGE"
    val networkType: String,
    val carrierName: String,
    val note: String
)
