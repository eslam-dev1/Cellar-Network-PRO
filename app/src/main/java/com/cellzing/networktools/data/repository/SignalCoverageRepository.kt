package com.cellzing.networktools.data.repository

import com.cellzing.networktools.data.local.SignalSpotDao
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.ui.components.CoverageHeatmapEngine
import com.cellzing.networktools.ui.components.ZONE_ROUTE
import com.cellzing.networktools.ui.i18n.AppStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlin.math.abs

class SignalCoverageRepository(
    private val spotDao: SignalSpotDao
) {
    fun observeAllSpots(): Flow<List<SignalSpotEntity>> = spotDao.observeAllSpots()

    suspend fun getLatestRouteSample(): SignalSpotEntity? =
        spotDao.observeAllSpots().firstOrNull()?.firstOrNull { it.zoneCategory == ZONE_ROUTE }

    suspend fun hasAnySpots(): Boolean =
        !spotDao.observeAllSpots().firstOrNull().isNullOrEmpty()

    suspend fun recordSpot(
        zoneCategory: String,
        latitude: Double,
        longitude: Double,
        note: String,
        telemetry: NetworkTelemetrySnapshot,
        languageCode: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        val strings = AppStrings.forLanguage(languageCode)
        spotDao.insertSpot(
            SignalSpotEntity(
                timestampMillis = timestampMillis,
                latitude = latitude,
                longitude = longitude,
                signalDbm = telemetry.signalDbm,
                signalQualityLabel = telemetry.signalQuality.localizedLabel(strings),
                zoneCategory = zoneCategory,
                networkType = TelemetryRepository.resolveNetworkTypeLabel(telemetry, strings),
                carrierName = telemetry.carrierName,
                note = note
            )
        )
    }

    suspend fun deleteSpot(spotId: Long) {
        spotDao.deleteSpot(spotId)
    }

    suspend fun clearRouteSamples() {
        spotDao.clearRouteSamples()
    }

    suspend fun seedVicinityHistoricalSpots(
        latitude: Double?,
        longitude: Double?,
        carrierName: String
    ) {
        val baseLat = latitude ?: 24.7136
        val baseLon = longitude ?: 46.6753
        val samples = CoverageHeatmapEngine.generateVicinitySurveySamples(
            baseLat = baseLat,
            baseLon = baseLon,
            carrierName = carrierName
        )
        spotDao.insertSpots(samples)
    }

    fun shouldRecordRouteSample(
        prevLat: Double?,
        prevLon: Double?,
        prevTimeMs: Long,
        prevDbm: Int?,
        newLat: Double,
        newLon: Double,
        newTimeMs: Long,
        newDbm: Int?,
        isBatterySavingActive: Boolean
    ): Boolean {
        if (prevLat == null || prevLon == null) return true
        val minDistMeters = if (isBatterySavingActive) 60.0 else 25.0
        val distMeters = CoverageHeatmapEngine.haversineMeters(prevLat, prevLon, newLat, newLon)
        val elapsedMs = newTimeMs - prevTimeMs
        val dbmDelta = when {
            newDbm != null && prevDbm != null -> abs(newDbm - prevDbm)
            newDbm != prevDbm -> 10
            else -> 0
        }
        return distMeters >= minDistMeters ||
            (distMeters >= 5.0 && elapsedMs >= 30_000L && dbmDelta >= 6)
    }
}
