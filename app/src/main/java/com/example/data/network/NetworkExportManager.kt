package com.example.data.network

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.SignalSpotEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NetworkExportManager(private val context: Context) {

    fun exportDiagnosticLogsToCsv(logs: List<DiagnosticLogEntity>): File? {
        try {
            val fileName = "signal_diagnostic_report_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
            val file = File(context.cacheDir, fileName)
            
            file.printWriter().use { out ->
                // CSV Header
                out.println("ID,Timestamp,TargetHost,PathType,NetworkType,Carrier,SignalDbm,TcpLatencyMs,JitterMs,PacketLossPercent,DnsLookupMs,DownloadMbps,UploadMbps,IsSuccess,Summary")
                
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                for (log in logs) {
                    val dateStr = dateFormat.format(Date(log.timestampMillis))
                    out.println("${log.id},\"$dateStr\",\"${log.targetHost}\",\"${log.pathType}\",\"${log.networkType}\",\"${log.carrierName}\",${log.signalDbm ?: 0},${log.tcpLatencyMs ?: 0.0},${log.jitterMs ?: 0.0},${log.packetLossPercent},${log.dnsLookupMs ?: 0.0},${log.downloadMbps ?: 0.0},${log.uploadMbps ?: 0.0},${log.isSuccess},\"${log.summaryMessage.replace("\"", "\"\"")}\"")
                }
            }
            return file
        } catch (e: Exception) {
            e.printStackTrace()
            return fileFromText("Error exporting logs: ${e.message}")
        }
    }

    fun exportSignalSpotsToCsv(spots: List<SignalSpotEntity>): File? {
        try {
            val fileName = "signal_coverage_spots_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
            val file = File(context.cacheDir, fileName)
            
            file.printWriter().use { out ->
                out.println("ID,Timestamp,Latitude,Longitude,SignalDbm,QualityLabel,ZoneCategory,NetworkType,Carrier,Note")
                
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                for (spot in spots) {
                    val dateStr = dateFormat.format(Date(spot.timestampMillis))
                    out.println("${spot.id},\"$dateStr\",${spot.latitude},${spot.longitude},${spot.signalDbm ?: 0},\"${spot.signalQualityLabel}\",\"${spot.zoneCategory}\",\"${spot.networkType}\",\"${spot.carrierName}\",\"${spot.note.replace("\"", "\"\"")}\"")
                }
            }
            return file
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    private fun fileFromText(text: String): File? {
        return try {
            val file = File(context.cacheDir, "export_error.txt")
            file.writeText(text)
            file
        } catch (e: Exception) {
            null
        }
    }

    fun shareFile(file: File, title: String) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
