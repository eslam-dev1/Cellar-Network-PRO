package com.cellzing.networktools

import androidx.compose.ui.geometry.Offset
import com.cellzing.networktools.data.network.SignalSample
import com.cellzing.networktools.ui.components.D3TelemetryScale
import com.cellzing.networktools.ui.components.NocThresholdZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class D3TelemetryScaleTest {

    @Test
    fun `scaleTimeX and invertTimeX round trip accurately over 60s window`() {
        val now = 1_700_000_060_000L
        val start = now - D3TelemetryScale.WINDOW_MS
        val mid = now - 30_000L

        val x = D3TelemetryScale.scaleTimeX(mid, start, now, 0f, 600f)
        assertEquals(300f, x, 0.5f)

        val inverted = D3TelemetryScale.invertTimeX(300f, start, now, 0f, 600f)
        assertEquals(mid, inverted)
    }

    @Test
    fun `classifies RSRP and SINR into NOC green amber red threshold zones`() {
        assertEquals(NocThresholdZone.GREEN, D3TelemetryScale.classifyRsrpZone(-80))
        assertEquals(NocThresholdZone.AMBER, D3TelemetryScale.classifyRsrpZone(-95))
        assertEquals(NocThresholdZone.RED, D3TelemetryScale.classifyRsrpZone(-112))

        assertEquals(NocThresholdZone.GREEN, D3TelemetryScale.classifySinrZone(18))
        assertEquals(NocThresholdZone.AMBER, D3TelemetryScale.classifySinrZone(6))
        assertEquals(NocThresholdZone.RED, D3TelemetryScale.classifySinrZone(-2))
    }

    @Test
    fun `bisectNearestSample locates closest timestamp and monotone slopes flatten extrema`() {
        val base = 1_700_000_000_000L
        val samples = listOf(
            SignalSample(base + 10_000L, -90, rsrpDbm = -90, sinrDb = 12),
            SignalSample(base + 25_000L, -82, rsrpDbm = -82, sinrDb = 18),
            SignalSample(base + 50_000L, -108, rsrpDbm = -108, sinrDb = -1)
        )

        val nearest = D3TelemetryScale.bisectNearestSample(samples, base + 22_000L)
        assertEquals(base + 25_000L, nearest?.timestampMillis)

        val slopes = D3TelemetryScale.computeMonotoneSlopes(
            listOf(Offset(0f, 100f), Offset(50f, 20f), Offset(100f, 120f))
        )
        assertEquals(0f, slopes[1], 0.001f)
        assertTrue(D3TelemetryScale.scaleLinear(-90f, -130f, -50f, 200f, 0f) == 100f)
    }

    @Test
    fun `computeFluctuationStats aggregates 60s min max avg swing and delta accurately`() {
        assertTrue(D3TelemetryScale.computeFluctuationStats(emptyList()) == null)

        val base = 1_700_000_000_000L
        val samples = listOf(
            SignalSample(base + 5_000L, -96, rsrpDbm = -96, sinrDb = 8),
            SignalSample(base + 20_000L, -84, rsrpDbm = -84, sinrDb = 16),
            SignalSample(base + 40_000L, -90, rsrpDbm = -90, sinrDb = 12),
            SignalSample(base + 58_000L, -86, rsrpDbm = -86, sinrDb = 14)
        )

        val stats = D3TelemetryScale.computeFluctuationStats(samples)!!
        assertEquals(-86, stats.latestDbm)
        assertEquals(-96, stats.minDbm)
        assertEquals(-84, stats.maxDbm)
        assertEquals(-89, stats.avgDbm)
        assertEquals(12, stats.swingDbm)
        assertEquals(10, stats.deltaFromWindowStartDbm)
        assertEquals(4, stats.sampleCount)
        assertTrue(stats.stabilityPercent in 0..100)
    }
}
