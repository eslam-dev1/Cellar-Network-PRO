package com.cellzing.networktools

import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.data.network.SimComparisonEvaluator
import com.cellzing.networktools.data.network.SimSlotMeasurement
import com.cellzing.networktools.data.network.SimWinnerSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimComparisonEvaluatorTest {

    @Test
    fun `evaluate picks SIM 1 when speed latency and coverage are clearly superior`() {
        val baseTime = 1_750_000_000_000L
        val sim1 = SimSlotMeasurement(
            slotIndex = 1,
            carrierName = "STC",
            isDefaultData = true,
            timestampMillis = baseTime,
            latitude = 24.71360,
            longitude = 46.67530,
            signalDbm = -78,
            rsrpDbm = -81,
            sinrDb = 21,
            signalQuality = SignalQuality.EXCELLENT,
            pingMs = 18.0,
            downloadMbps = 185.0,
            uploadMbps = 42.0,
            isCompleted = true
        )
        val sim2 = SimSlotMeasurement(
            slotIndex = 2,
            carrierName = "Mobily",
            isDefaultData = false,
            timestampMillis = baseTime + 12_000L,
            latitude = 24.71362,
            longitude = 46.67532,
            signalDbm = -104,
            rsrpDbm = -106,
            sinrDb = 3,
            signalQuality = SignalQuality.FAIR,
            pingMs = 46.0,
            downloadMbps = 28.0,
            uploadMbps = 8.5,
            isCompleted = true
        )

        val verdict = SimComparisonEvaluator.evaluate(sim1, sim2)
        assertNotNull(verdict)
        verdict!!
        assertEquals(SimWinnerSlot.SIM_1, verdict.overallWinner)
        assertEquals(SimWinnerSlot.SIM_1, verdict.downloadWinner)
        assertEquals(SimWinnerSlot.SIM_1, verdict.uploadWinner)
        assertEquals(SimWinnerSlot.SIM_1, verdict.latencyWinner)
        assertEquals(SimWinnerSlot.SIM_1, verdict.coverageWinner)
        assertEquals(4, verdict.comparedMetricCount)
        assertTrue(verdict.sim1Score > verdict.sim2Score)
        assertEquals(true, verdict.sameLocationConfirmed)
        assertEquals(12L, verdict.timeDeltaSeconds)
        assertTrue(verdict.headline.contains("SIM 1"))
    }

    @Test
    fun `evaluate flags location mismatch when measurements are more than 35 meters apart`() {
        val baseTime = 1_750_000_000_000L
        val sim1 = SimSlotMeasurement(
            slotIndex = 1,
            carrierName = "Carrier A",
            timestampMillis = baseTime,
            latitude = 24.71360,
            longitude = 46.67530,
            signalDbm = -90,
            pingMs = 28.0,
            downloadMbps = 55.0,
            uploadMbps = 18.0,
            isCompleted = true
        )
        val sim2 = SimSlotMeasurement(
            slotIndex = 2,
            carrierName = "Carrier B",
            timestampMillis = baseTime + 90_000L,
            latitude = 24.71500, // ~155 meters north
            longitude = 46.67530,
            signalDbm = -80,
            pingMs = 20.0,
            downloadMbps = 110.0,
            uploadMbps = 32.0,
            isCompleted = true
        )

        val verdict = SimComparisonEvaluator.evaluate(sim1, sim2)
        assertNotNull(verdict)
        verdict!!
        assertEquals(SimWinnerSlot.SIM_2, verdict.overallWinner)
        assertEquals(false, verdict.sameLocationConfirmed)
        assertTrue((verdict.locationDeltaMeters ?: 0f) > 100f)
        assertEquals(90L, verdict.timeDeltaSeconds)
    }

    @Test
    fun `evaluate returns TIE when both SIMs perform within close tolerance`() {
        val sim1 = SimSlotMeasurement(
            slotIndex = 1,
            carrierName = "Net 1",
            signalDbm = -88,
            rsrpDbm = -89,
            sinrDb = 15,
            pingMs = 25.0,
            downloadMbps = 90.0,
            uploadMbps = 25.0,
            isCompleted = true
        )
        val sim2 = SimSlotMeasurement(
            slotIndex = 2,
            carrierName = "Net 2",
            signalDbm = -89,
            rsrpDbm = -90,
            sinrDb = 14,
            pingMs = 26.0,
            downloadMbps = 89.0,
            uploadMbps = 24.5,
            isCompleted = true
        )

        val verdict = SimComparisonEvaluator.evaluate(sim1, sim2)
        assertNotNull(verdict)
        verdict!!
        assertEquals(SimWinnerSlot.TIE, verdict.overallWinner)
    }

    @Test
    fun `evaluate handles DSDS partial result where SIM 2 only has coverage metrics`() {
        val sim1 = SimSlotMeasurement(
            slotIndex = 1,
            carrierName = "SIM A",
            signalDbm = -98,
            rsrpDbm = -100,
            sinrDb = 6,
            pingMs = 30.0,
            downloadMbps = 45.0,
            uploadMbps = 12.0,
            isCompleted = true
        )
        val sim2 = SimSlotMeasurement(
            slotIndex = 2,
            carrierName = "SIM B",
            signalDbm = -76,
            rsrpDbm = -78,
            sinrDb = 24,
            requiresDataSwitchHint = true,
            isCompleted = true
        )

        val verdict = SimComparisonEvaluator.evaluate(sim1, sim2)
        assertNotNull(verdict)
        verdict!!
        assertEquals(1, verdict.comparedMetricCount)
        assertEquals(SimWinnerSlot.SIM_2, verdict.coverageWinner)
        assertEquals(SimWinnerSlot.SIM_2, verdict.overallWinner)
        assertFalse(verdict.recommendation.isBlank())
    }

    @Test
    fun `evaluate returns null when a measurement is still running or missing`() {
        val sim1 = SimSlotMeasurement(slotIndex = 1, isMeasuring = true)
        val sim2 = SimSlotMeasurement(slotIndex = 2, isCompleted = true)
        assertNull(SimComparisonEvaluator.evaluate(sim1, sim2))
        assertNull(SimComparisonEvaluator.evaluate(null, sim2))
    }
}
