package com.cellzing.networktools

import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.ui.components.SPEED_TREND_WINDOW_MS
import com.cellzing.networktools.ui.components.SpeedTrendAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedTrendAnalyzerTest {

    private fun sampleLog(
        id: Long,
        ts: Long,
        down: Double?,
        up: Double?
    ) = DiagnosticLogEntity(
        id = id,
        timestampMillis = ts,
        targetHost = "speed.cloudflare.com",
        pathType = "اختبار السرعة",
        networkType = "5G",
        carrierName = "Carrier",
        signalDbm = -85,
        tcpLatencyMs = 24.0,
        jitterMs = null,
        packetLossPercent = 0,
        dnsLookupMs = null,
        httpLatencyMs = 24.0,
        downloadMbps = down,
        uploadMbps = up,
        isSuccess = true,
        summaryMessage = "OK"
    )

    @Test
    fun `filters out logs older than 24h and sorts chronologically`() {
        val now = 1_700_000_000_000L
        val tooOld = sampleLog(1L, now - SPEED_TREND_WINDOW_MS - 1_000L, 90.0, 40.0)
        val pingOnly = sampleLog(2L, now - 3_600_000L, null, null)
        val newer = sampleLog(3L, now - 1_800_000L, 80.0, 20.0)
        val older = sampleLog(4L, now - 7_200_000L, 40.0, 10.0)

        val summary = SpeedTrendAnalyzer.build24HourSummary(
            logs = listOf(tooOld, pingOnly, newer, older),
            referenceNowMillis = now
        )

        assertEquals(listOf(4L, 3L), summary.points.map { it.id })
        assertEquals(60.0, summary.avgDownloadMbps!!, 0.01)
        assertEquals(80.0, summary.peakDownloadMbps!!, 0.01)
        assertEquals(40.0, summary.minDownloadMbps!!, 0.01)
        assertEquals(15.0, summary.avgUploadMbps!!, 0.01)
        assertEquals(50, summary.fluctuationPercent)
        assertEquals(100.0, summary.yAxisCeilingMbps, 0.01)
    }

    @Test
    fun `returns null fluctuation for single sample and locates nearest point`() {
        val now = 1_700_000_000_000L
        val twelveHoursAgo = sampleLog(10L, now - 12L * 3600_000L, 45.0, 15.0)

        val singleSummary = SpeedTrendAnalyzer.build24HourSummary(listOf(twelveHoursAgo), now)
        assertEquals(1, singleSummary.points.size)
        assertNull(singleSummary.fluctuationPercent)

        val nearNow = sampleLog(11L, now - 600_000L, 55.0, 18.0)
        val twoPointSummary = SpeedTrendAnalyzer.build24HourSummary(listOf(twelveHoursAgo, nearNow), now)

        val hitLeft = SpeedTrendAnalyzer.findNearestPoint(touchX = 480f, canvasWidth = 1000f, summary = twoPointSummary)
        val hitRight = SpeedTrendAnalyzer.findNearestPoint(touchX = 950f, canvasWidth = 1000f, summary = twoPointSummary)
        assertEquals(10L, hitLeft?.id)
        assertEquals(11L, hitRight?.id)
    }
}
