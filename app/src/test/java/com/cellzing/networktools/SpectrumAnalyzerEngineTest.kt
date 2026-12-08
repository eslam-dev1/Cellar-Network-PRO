package com.cellzing.networktools

import com.cellzing.networktools.data.network.FieldTestCellDetail
import com.cellzing.networktools.data.network.FieldTestTelemetry
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.ui.components.InterferenceSeverity
import com.cellzing.networktools.ui.components.RecommendationPriority
import com.cellzing.networktools.ui.components.SpectrumAnalyzerEngine
import com.cellzing.networktools.ui.components.SpectrumScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumAnalyzerEngineTest {

    private fun telemetryWithBand(
        bandLabel: String,
        sinrDb: Int,
        rsrpDbm: Int = -88,
        neighbors: Int = 1
    ): NetworkTelemetrySnapshot {
        val serving = FieldTestCellDetail(
            technology = "4G LTE",
            isRegistered = true,
            plmn = "42001",
            cellId = "1001",
            enbOrGnbId = "100",
            sectorId = "1",
            pciOrPsc = "12",
            tacOrLac = "200",
            arfcnLabel = "EARFCN",
            arfcnNumber = 1650,
            bandLabel = bandLabel,
            bandwidthLabel = "20 MHz",
            dbm = rsrpDbm,
            rsrpDbm = rsrpDbm,
            rsrqDb = -9,
            sinrDb = sinrDb,
            rssiDbm = -75,
            cqi = 11,
            timingAdvance = 2,
            estimatedDistanceMeters = 300
        )
        val neighborList = List(neighbors) { idx -> serving.copy(isRegistered = false, pciOrPsc = "${idx + 20}") }
        return NetworkTelemetrySnapshot(
            isConnected = true,
            activeTransport = TransportType.CELLULAR,
            rsrpDbm = rsrpDbm,
            snrDb = sinrDb,
            fieldTest = FieldTestTelemetry(
                channelBandwidthsMhz = listOf(20),
                servingCell = serving,
                neighborCells = neighborList
            )
        )
    }

    @Test
    fun `resolves frequency center and produces clean spectrum on high sinr`() {
        val snapshot = telemetryWithBand(bandLabel = "B3 (1800 MHz)", sinrDb = 22, neighbors = 0)
        val sweep = SpectrumAnalyzerEngine.generateSweep(snapshot, SpectrumScenario.LIVE_ADAPTIVE, tick = 1)

        assertEquals(65, sweep.binPowersDbm.size)
        assertEquals(1842.5, sweep.centerFreqMhz, 0.1)
        assertEquals(InterferenceSeverity.LOW, sweep.severity)
        assertTrue(sweep.recommendations.any { it.priority == RecommendationPriority.HEALTHY })
    }

    @Test
    fun `detects high interference spurs and critical recommendations for co-channel scenario`() {
        val snapshot = telemetryWithBand(bandLabel = "n78 (3500 MHz)", sinrDb = 4, neighbors = 4)
        val sweep = SpectrumAnalyzerEngine.generateSweep(snapshot, SpectrumScenario.CO_CHANNEL, tick = 3)

        assertEquals(3500.0, sweep.centerFreqMhz, 0.1)
        assertEquals(InterferenceSeverity.HIGH, sweep.severity)
        assertTrue(sweep.spurs.isNotEmpty())
        assertTrue(sweep.recommendations.any { it.priority == RecommendationPriority.CRITICAL })
    }
}
