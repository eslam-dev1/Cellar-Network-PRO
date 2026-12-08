package com.cellzing.networktools.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "diagnostic_logs",
    indices = [Index(value = ["timestampMillis"])]
)
data class DiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampMillis: Long,
    val targetHost: String,
    val pathType: String,
    val networkType: String,
    val carrierName: String,
    val signalDbm: Int?,
    val tcpLatencyMs: Double?,
    val jitterMs: Double?,
    val packetLossPercent: Int,
    val dnsLookupMs: Double?,
    val httpLatencyMs: Double?,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val isSuccess: Boolean,
    val summaryMessage: String
)
