package com.cellzing.networktools

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.data.local.NetworkDatabase
import com.cellzing.networktools.data.local.SignalSpotDao
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.network.NetworkDiagnosticsRunner
import com.cellzing.networktools.data.network.NetworkExportManager
import com.cellzing.networktools.data.network.OsmTileLoader
import com.cellzing.networktools.data.repository.SignalCoverageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndOptimizationTest {

    @Test
    fun `sanitizeCsvCell neutralizes spreadsheet formula triggers and normalizes line breaks`() {
        assertEquals("'=CMD|'/C calc'!A0", NetworkExportManager.sanitizeCsvCell("=CMD|'/C calc'!A0"))
        assertEquals("'+1+1", NetworkExportManager.sanitizeCsvCell("+1+1"))
        assertEquals("'-2+3", NetworkExportManager.sanitizeCsvCell("-2+3"))
        assertEquals("'@SUM(A1:A2)", NetworkExportManager.sanitizeCsvCell("@SUM(A1:A2)"))
        assertEquals("'\t=HYPERLINK(\"http://x\")", NetworkExportManager.sanitizeCsvCell("\t=HYPERLINK(\"http://x\")").replace("\"\"", "\""))
        assertEquals("'  =1+1", NetworkExportManager.sanitizeCsvCell("  =1+1"))
        assertEquals("normal text line 2", NetworkExportManager.sanitizeCsvCell("normal text\nline 2"))
        assertEquals("quoted \"\"value\"\"", NetworkExportManager.sanitizeCsvCell("quoted \"value\""))
    }

    @Test
    fun `export manager scopes files inside cache exports directory and sanitizes CSV cells`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exporter = NetworkExportManager(context)
        val logs = listOf(
            DiagnosticLogEntity(
                id = 7L,
                timestampMillis = 1_700_000_000_000L,
                targetHost = "=1+1",
                pathType = "Standard",
                networkType = "5G",
                carrierName = "@EvilCarrier",
                signalDbm = -85,
                tcpLatencyMs = 18.5,
                jitterMs = 2.1,
                packetLossPercent = 0,
                dnsLookupMs = 9.0,
                httpLatencyMs = 22.0,
                downloadMbps = 120.5,
                uploadMbps = 34.2,
                isSuccess = true,
                summaryMessage = "Line1\nLine2"
            )
        )

        val csvFile = exporter.exportDiagnosticLogsToCsv(logs)
        assertNotNull(csvFile)
        assertEquals("exports", csvFile!!.parentFile?.name)
        val csvContent = csvFile.readText(Charsets.UTF_8)
        assertTrue(csvContent.contains("\"'=1+1\""))
        assertTrue(csvContent.contains("\"'@EvilCarrier\""))
        assertTrue(csvContent.contains("\"Line1 Line2\""))

        val jsonFile = exporter.exportTextReport("prof_tools_report", "json", "{\"ok\":true}")
        assertNotNull(jsonFile)
        assertEquals("exports", jsonFile!!.parentFile?.name)
        assertTrue(jsonFile.name.endsWith(".json"))

        // Clean up test files
        csvFile.delete()
        jsonFile.delete()
    }

    @Test
    fun `sanitizeHost strips URL schemes paths ports and invalid characters`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val runner = NetworkDiagnosticsRunner(context)

        assertEquals("cloudflare.com", runner.sanitizeHost("https://cloudflare.com/cdn-cgi/trace?foo=bar#top"))
        assertEquals("8.8.8.8", runner.sanitizeHost("http://8.8.8.8:53/dns"))
        assertEquals("1.1.1.1", runner.sanitizeHost("   "))
        assertEquals("1.1.1.1", runner.sanitizeHost("bad..host.example"))
        assertEquals("example.org", runner.sanitizeHost("user@example.org"))
        assertEquals("1.1.1.1", runner.sanitizeHost("a".repeat(300)))
    }

    @Test
    fun `OsmTileLoader cooldown expires cleanly after failure TTL`() {
        var fakeNow = 10_000L
        val loader = OsmTileLoader(context = null, timeProviderMs = { fakeNow })
        val key = "14/100/200"

        assertFalse(loader.isInFailureCooldown(key))
        loader.recordFailure(key)
        assertTrue(loader.isInFailureCooldown(key))

        fakeNow += OsmTileLoader.FAILURE_COOLDOWN_MS - 1
        assertTrue(loader.isInFailureCooldown(key))

        fakeNow += 2
        assertFalse(loader.isInFailureCooldown(key))
    }

    @Test
    fun `Room MIGRATION_4_5 creates expected indexes and preserves existing v4 rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.delete()

        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `diagnostic_logs` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `timestampMillis` INTEGER NOT NULL,
                            `targetHost` TEXT NOT NULL,
                            `pathType` TEXT NOT NULL,
                            `networkType` TEXT NOT NULL,
                            `carrierName` TEXT NOT NULL,
                            `signalDbm` INTEGER,
                            `tcpLatencyMs` REAL,
                            `jitterMs` REAL,
                            `packetLossPercent` INTEGER NOT NULL,
                            `dnsLookupMs` REAL,
                            `httpLatencyMs` REAL,
                            `downloadMbps` REAL,
                            `uploadMbps` REAL,
                            `isSuccess` INTEGER NOT NULL,
                            `summaryMessage` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `signal_spots` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `timestampMillis` INTEGER NOT NULL,
                            `latitude` REAL NOT NULL,
                            `longitude` REAL NOT NULL,
                            `signalDbm` INTEGER,
                            `signalQualityLabel` TEXT NOT NULL,
                            `zoneCategory` TEXT NOT NULL,
                            `networkType` TEXT NOT NULL,
                            `carrierName` TEXT NOT NULL,
                            `note` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `signal_fluctuations` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `timestampMillis` INTEGER NOT NULL,
                            `source` TEXT NOT NULL,
                            `signalDbm` INTEGER,
                            `asuLevel` INTEGER,
                            `technology` TEXT NOT NULL,
                            `bandLabel` TEXT NOT NULL,
                            `cellIdentity` TEXT NOT NULL,
                            `carrierName` TEXT NOT NULL,
                            `isScreenOn` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `diagnostic_logs` (
                            `timestampMillis`, `targetHost`, `pathType`, `networkType`, `carrierName`,
                            `signalDbm`, `tcpLatencyMs`, `jitterMs`, `packetLossPercent`, `dnsLookupMs`,
                            `httpLatencyMs`, `downloadMbps`, `uploadMbps`, `isSuccess`, `summaryMessage`
                        ) VALUES (1700000000000, '1.1.1.1', 'Standard', '5G', 'CellZingCarrier', -82, 15.0, 1.2, 0, 8.0, 18.0, 95.0, 22.0, 1, 'Preserved row')
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        try {
            val db = helper.writableDatabase
            NetworkDatabase.MIGRATION_4_5.migrate(db)

            val indexNames = mutableSetOf<String>()
            db.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { cursor ->
                while (cursor.moveToNext()) {
                    indexNames.add(cursor.getString(0))
                }
            }

            assertTrue(indexNames.contains("index_diagnostic_logs_timestampMillis"))
            assertTrue(indexNames.contains("index_signal_spots_timestampMillis"))
            assertTrue(indexNames.contains("index_signal_spots_zoneCategory"))
            assertTrue(indexNames.contains("index_signal_fluctuations_timestampMillis"))
            assertTrue(indexNames.contains("index_signal_fluctuations_source_timestampMillis"))

            db.query("SELECT targetHost, summaryMessage FROM diagnostic_logs").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("1.1.1.1", cursor.getString(0))
                assertEquals("Preserved row", cursor.getString(1))
            }
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun `SignalCoverageRepository route sampling adapts threshold for battery saver mode`() {
        val dummyDao = object : SignalSpotDao {
            override fun observeAllSpots(): Flow<List<SignalSpotEntity>> = flowOf(emptyList())
            override suspend fun insertSpot(spot: SignalSpotEntity) {}
            override suspend fun insertSpots(spots: List<SignalSpotEntity>) {}
            override suspend fun deleteSpot(spotId: Long) {}
            override suspend fun clearRouteSamples() {}
            override suspend fun clearAll() {}
        }
        val repo = SignalCoverageRepository(dummyDao)

        // ~35 meters north (~0.000315 deg latitude)
        val baseLat = 24.7136
        val baseLon = 46.6753
        val moved35mLat = 24.713915

        assertTrue(
            repo.shouldRecordRouteSample(
                prevLat = baseLat,
                prevLon = baseLon,
                prevTimeMs = 1_000L,
                prevDbm = -90,
                newLat = moved35mLat,
                newLon = baseLon,
                newTimeMs = 5_000L,
                newDbm = -90,
                isBatterySavingActive = false
            )
        )
        assertFalse(
            repo.shouldRecordRouteSample(
                prevLat = baseLat,
                prevLon = baseLon,
                prevTimeMs = 1_000L,
                prevDbm = -90,
                newLat = moved35mLat,
                newLon = baseLon,
                newTimeMs = 5_000L,
                newDbm = -90,
                isBatterySavingActive = true
            )
        )
        // Battery saver allows recording after 30s if signal changed by >= 6 dBm
        assertTrue(
            repo.shouldRecordRouteSample(
                prevLat = baseLat,
                prevLon = baseLon,
                prevTimeMs = 1_000L,
                prevDbm = -90,
                newLat = moved35mLat,
                newLon = baseLon,
                newTimeMs = 35_000L,
                newDbm = -98,
                isBatterySavingActive = true
            )
        )
    }
}
