package com.cellzing.networktools

import com.cellzing.networktools.data.network.FieldTestCellDetail
import com.cellzing.networktools.data.network.FieldTestTelemetry
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.ui.components.CellTowerSpatialEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CellTowerSpatialEstimatorTest {

    @Test
    fun `estimates deterministic serving and neighbor tower locations and coverage cones`() {
        val serving = FieldTestCellDetail(
            technology = "4G LTE",
            isRegistered = true,
            plmn = "42001",
            cellId = "1001",
            enbOrGnbId = "410",
            sectorId = "1",
            pciOrPsc = "101",
            tacOrLac = "30",
            arfcnLabel = "EARFCN",
            arfcnNumber = 1650,
            bandLabel = "B3 (1800 MHz)",
            bandwidthLabel = "20 MHz",
            dbm = -82,
            rsrpDbm = -82,
            rsrqDb = -8,
            sinrDb = 16,
            rssiDbm = -70,
            cqi = 12,
            timingAdvance = 2,
            estimatedDistanceMeters = 320
        )
        val neighbor = serving.copy(
            isRegistered = false,
            enbOrGnbId = "412",
            pciOrPsc = "205",
            dbm = -99,
            rsrpDbm = -99,
            estimatedDistanceMeters = 780
        )
        val snapshot = NetworkTelemetrySnapshot(
            fieldTest = FieldTestTelemetry(
                servingCell = serving,
                neighborCells = listOf(neighbor)
            )
        )

        val towers = CellTowerSpatialEstimator.estimateNearbyTowers(24.7136, 46.6753, snapshot)
        assertEquals(2, towers.size)
        assertTrue(towers.first().isServing)
        assertEquals(320, towers.first().estimatedDistanceMeters)
        assertEquals(12, towers.first().sectorConePoints.size)

        // Serving tower azimuth points back toward user (bearing + 180 deg)
        val expectedAzimuth = (towers.first().bearingFromUserDeg + 180.0) % 360.0
        assertEquals(expectedAzimuth, towers.first().sectorAzimuthDeg, 0.01)
    }

    @Test
    fun `formats compass directions cleanly`() {
        assertEquals("0° (شمال)", CellTowerSpatialEstimator.formatCompassDirection(0.0))
        assertEquals("90° (شرق)", CellTowerSpatialEstimator.formatCompassDirection(90.0))
        assertEquals("180° (جنوب)", CellTowerSpatialEstimator.formatCompassDirection(180.0))
        assertEquals("270° (غرب)", CellTowerSpatialEstimator.formatCompassDirection(270.0))
    }

    @Test
    fun `isValidMapsApiKey rejects placeholders and accepts real API keys`() {
        assertFalse(CellTowerSpatialEstimator.isValidMapsApiKey(null))
        assertFalse(CellTowerSpatialEstimator.isValidMapsApiKey(""))
        assertFalse(CellTowerSpatialEstimator.isValidMapsApiKey("placeholder"))
        assertFalse(CellTowerSpatialEstimator.isValidMapsApiKey("MAPS_API_KEY_DEFAULT_VALUE"))
        assertFalse(CellTowerSpatialEstimator.isValidMapsApiKey("YOUR_MAPS_API_KEY"))
        assertFalse(CellTowerSpatialEstimator.isValidMapsApiKey("short_key"))
        assertTrue(CellTowerSpatialEstimator.isValidMapsApiKey("AIzaSyDummyExampleKeyForUnitTest12345"))
    }
}
