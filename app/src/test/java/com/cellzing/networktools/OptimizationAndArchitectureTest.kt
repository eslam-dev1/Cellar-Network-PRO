package com.cellzing.networktools

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.data.network.NetworkExportManager
import com.cellzing.networktools.di.AppContainer
import com.cellzing.networktools.di.NetworkViewModelFactory
import com.cellzing.networktools.ui.NetworkViewModel
import com.cellzing.networktools.ui.i18n.English
import com.cellzing.networktools.ui.screens.ProfToolsReportBuilder
import com.cellzing.networktools.ui.screens.ProfToolsReportPayload
import com.cellzing.networktools.ui.screens.RfEventLogEntry
import com.cellzing.networktools.ui.screens.SimNeighborCell
import com.cellzing.networktools.util.DateTimeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptimizationAndArchitectureTest {

    @Test
    fun `DateTimeFormatters produces deterministic and thread-safe output`() = runTest {
        val sampleTs = 1_700_000_123_000L
        val expectedClock = SimpleDateFormat("HH:mm", Locale.US).format(Date(sampleTs))
        val expectedWithSeconds = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(sampleTs))
        val expectedIso = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(sampleTs))
        val expectedCompact = SimpleDateFormat("HH:mm:ss • dd/MM", Locale.US).format(Date(sampleTs))

        val results = (1..24).map { idx ->
            async(Dispatchers.Default) {
                val offsetTs = sampleTs + idx * 1_000L
                val c = DateTimeFormatters.formatClockTime(sampleTs)
                val s = DateTimeFormatters.formatTimeWithSeconds(sampleTs)
                val iso = DateTimeFormatters.formatIsoDateTime(sampleTs)
                val compact = DateTimeFormatters.formatCompactTimestamp(sampleTs)
                val distinctOffset = DateTimeFormatters.formatTimeWithSeconds(offsetTs)
                listOf(c, s, iso, compact, distinctOffset)
            }
        }.awaitAll()

        results.forEach { tuple ->
            assertEquals(expectedClock, tuple[0])
            assertEquals(expectedWithSeconds, tuple[1])
            assertEquals(expectedIso, tuple[2])
            assertEquals(expectedCompact, tuple[3])
            assertTrue(tuple[4].length == 8)
        }
    }

    @Test
    fun `ProfToolsReportBuilder produces valid JSON and structured text reports`() {
        val sampleCell = SimNeighborCell(
            pci = 284,
            cellId = 41920042L,
            tech = "5G NR",
            band = "n78",
            arfcn = 636000,
            baseRsrp = -84,
            baseSinr = 18.5f,
            approxDistanceMeters = 320
        )
        val payload = ProfToolsReportPayload(
            profileLabel = "Balanced 5G",
            lockedPci = 284,
            rsrpDbm = -84,
            rsrqDb = -8.5f,
            sinrDb = 18.5f,
            rssiDbm = -69,
            carrierName = "STC",
            activeCell = sampleCell,
            handoverCount = 2,
            nrFallbacks = 1,
            bufferbloatGrade = "A",
            bufferbloatIdlePingMs = 14.2f,
            bufferbloatLoadedPingMs = 24.8f,
            recentEvents = listOf(
                RfEventLogEntry(
                    timestampMillis = 1_700_000_000_000L,
                    title = "Carrier Aggregation",
                    detail = "n78 + B3 active",
                    isAlert = false
                )
            )
        )

        val textReport = ProfToolsReportBuilder.buildTextReport(payload, English, nowMillis = 1_700_000_000_000L)
        assertTrue(textReport.contains("PCI #284"))
        assertTrue(textReport.contains("RSRP: -84 dBm"))
        assertTrue(textReport.contains("41920042"))
        assertTrue(textReport.contains("Carrier Aggregation"))

        val jsonText = ProfToolsReportBuilder.buildJsonReport(payload, nowMillis = 1_700_000_000_000L)
        val root = JSONObject(jsonText)
        assertEquals("Balanced 5G", root.getString("profile"))
        assertEquals(284, root.getInt("neighborLockPci"))
        assertEquals(-84, root.getJSONObject("liveRf").getInt("rsrpDbm"))
        assertEquals("n78", root.getJSONObject("servingCell").getString("band"))
        assertEquals("A", root.getJSONObject("bufferbloat").getString("grade"))
        assertEquals(1, root.getJSONArray("recentEvents").length())
    }

    @Test
    fun `NetworkExportManager async exports run safely on IO dispatcher and produce valid files`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exporter = NetworkExportManager(context)
        val logs = listOf(
            DiagnosticLogEntity(
                id = 1L,
                timestampMillis = 1_700_000_000_000L,
                targetHost = "1.1.1.1",
                pathType = "Standard",
                networkType = "5G",
                carrierName = "CellZing",
                signalDbm = -80,
                tcpLatencyMs = 14.0,
                jitterMs = 1.5,
                packetLossPercent = 0,
                dnsLookupMs = 7.0,
                httpLatencyMs = 18.0,
                downloadMbps = 150.0,
                uploadMbps = 45.0,
                isSuccess = true,
                summaryMessage = "Healthy"
            )
        )

        val csvFile = exporter.exportDiagnosticLogsToCsvAsync(logs)
        assertNotNull(csvFile)
        assertTrue(csvFile!!.exists())
        assertTrue(csvFile.readText(Charsets.UTF_8).contains("1.1.1.1"))

        val jsonFile = exporter.exportTextReportAsync("prof_tools_async", "json", "{\"status\":\"ok\"}")
        assertNotNull(jsonFile)
        assertTrue(jsonFile!!.exists())
        assertEquals("{\"status\":\"ok\"}", jsonFile.readText(Charsets.UTF_8))

        csvFile.delete()
        jsonFile.delete()
    }

    @Test
    fun `AppContainer singleton and NetworkViewModelFactory create NetworkViewModel cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val firstContainer = AppContainer.getInstance(app)
        val secondContainer = AppContainer.getInstance(app)
        assertSame(firstContainer, secondContainer)

        val factory = NetworkViewModelFactory(app, firstContainer)
        val vm = factory.create(NetworkViewModel::class.java)
        assertNotNull(vm)
        assertNotNull(vm.uiState.value)
    }
}
