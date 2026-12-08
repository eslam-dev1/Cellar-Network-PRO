package com.cellzing.networktools.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entity representing an individual signal strength reading recorded in the local Room database,
 * capturing fluctuations over time with network technology and carrier context.
 */
@Entity(
    tableName = "signal_fluctuations",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["source", "timestampMillis"])
    ]
)
data class SignalFluctuationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampMillis: Long,
    val signalDbm: Int,
    val networkType: String,
    val carrierName: String,
    val transportType: String = "CELLULAR",
    val source: String = "AUTO_MONITOR", // "AUTO_MONITOR", "DIAGNOSTIC", "FIELD_SURVEY"
    val note: String = ""
)
