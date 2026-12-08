package com.cellzing.networktools.data.network

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.cellzing.networktools.BuildConfig
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.util.DateTimeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "NetworkExportManager"
private const val EXPORTS_DIR_NAME = "exports"
private const val EXPORT_RETENTION_MS = 60 * 60_000L

class NetworkExportManager(private val context: Context) {

    internal fun exportsDirectory(): File {
        return File(context.cacheDir, EXPORTS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    internal fun pruneExpiredExports(nowMs: Long = System.currentTimeMillis()) {
        val dir = File(context.cacheDir, EXPORTS_DIR_NAME)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && nowMs - file.lastModified() > EXPORT_RETENTION_MS) {
                file.delete()
            }
        }
    }

    suspend fun exportDiagnosticLogsToCsvAsync(logs: List<DiagnosticLogEntity>): File? =
        withContext(Dispatchers.IO) { exportDiagnosticLogsToCsv(logs) }

    suspend fun exportSignalSpotsToCsvAsync(spots: List<SignalSpotEntity>): File? =
        withContext(Dispatchers.IO) { exportSignalSpotsToCsv(spots) }

    suspend fun exportTextReportAsync(prefix: String, extension: String, content: String): File? =
        withContext(Dispatchers.IO) { exportTextReport(prefix, extension, content) }

    fun exportDiagnosticLogsToCsv(logs: List<DiagnosticLogEntity>): File? {
        return try {
            pruneExpiredExports()
            val fileName = "signal_diagnostic_report_${DateTimeFormatters.formatFileTimestamp()}.csv"
            val file = File(exportsDirectory(), fileName)

            file.printWriter(Charsets.UTF_8).use { out ->
                out.println("ID,Timestamp,TargetHost,PathType,NetworkType,Carrier,SignalDbm,TcpLatencyMs,JitterMs,PacketLossPercent,DnsLookupMs,DownloadMbps,UploadMbps,IsSuccess,Summary")

                for (log in logs) {
                    val dateStr = DateTimeFormatters.formatIsoDateTime(log.timestampMillis)
                    out.println(
                        listOf(
                            log.id.toString(),
                            quoteCsvCell(dateStr),
                            quoteCsvCell(log.targetHost),
                            quoteCsvCell(log.pathType),
                            quoteCsvCell(log.networkType),
                            quoteCsvCell(log.carrierName),
                            (log.signalDbm ?: 0).toString(),
                            (log.tcpLatencyMs ?: 0.0).toString(),
                            (log.jitterMs ?: 0.0).toString(),
                            log.packetLossPercent.toString(),
                            (log.dnsLookupMs ?: 0.0).toString(),
                            (log.downloadMbps ?: 0.0).toString(),
                            (log.uploadMbps ?: 0.0).toString(),
                            log.isSuccess.toString(),
                            quoteCsvCell(log.summaryMessage)
                        ).joinToString(",")
                    )
                }
            }
            file
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Failed to export diagnostic logs CSV", e)
            }
            null
        }
    }

    fun exportSignalSpotsToCsv(spots: List<SignalSpotEntity>): File? {
        return try {
            pruneExpiredExports()
            val fileName = "signal_coverage_spots_${DateTimeFormatters.formatFileTimestamp()}.csv"
            val file = File(exportsDirectory(), fileName)

            file.printWriter(Charsets.UTF_8).use { out ->
                out.println("ID,Timestamp,Latitude,Longitude,SignalDbm,QualityLabel,ZoneCategory,NetworkType,Carrier,Note")

                for (spot in spots) {
                    val dateStr = DateTimeFormatters.formatIsoDateTime(spot.timestampMillis)
                    out.println(
                        listOf(
                            spot.id.toString(),
                            quoteCsvCell(dateStr),
                            spot.latitude.toString(),
                            spot.longitude.toString(),
                            (spot.signalDbm ?: 0).toString(),
                            quoteCsvCell(spot.signalQualityLabel),
                            quoteCsvCell(spot.zoneCategory),
                            quoteCsvCell(spot.networkType),
                            quoteCsvCell(spot.carrierName),
                            quoteCsvCell(spot.note)
                        ).joinToString(",")
                    )
                }
            }
            file
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Failed to export signal spots CSV", e)
            }
            null
        }
    }

    fun exportTextReport(prefix: String, extension: String, content: String): File? {
        return try {
            pruneExpiredExports()
            val safePrefix = prefix.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifBlank { "report" }
            val safeExt = extension.filter { it.isLetterOrDigit() }.ifBlank { "txt" }
            val file = File(exportsDirectory(), "${safePrefix}_${System.currentTimeMillis()}.$safeExt")
            file.writeText(content, Charsets.UTF_8)
            file
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Failed to export report file", e)
            }
            null
        }
    }

    fun shareFile(file: File, title: String, mimeType: String = "text/csv") {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Failed to share exported file", e)
            }
        }
    }

    companion object {
        private val FORMULA_TRIGGERS = charArrayOf('=', '+', '-', '@', '\t', '\r')

        /**
         * Neutralizes spreadsheet formula injection (leading =, +, -, @, tab, CR)
         * and normalizes embedded line breaks & quotes for safe CSV cell serialization.
         */
        fun sanitizeCsvCell(raw: String): String {
            val singleLine = raw
                .replace('\r', ' ')
                .replace('\n', ' ')
            val trimmedStart = singleLine.trimStart()
            val neutralized = if (trimmedStart.isNotEmpty() && trimmedStart[0] in FORMULA_TRIGGERS) {
                "'$singleLine"
            } else {
                singleLine
            }
            return neutralized.replace("\"", "\"\"")
        }

        internal fun quoteCsvCell(raw: String): String = "\"${sanitizeCsvCell(raw)}\""
    }
}
