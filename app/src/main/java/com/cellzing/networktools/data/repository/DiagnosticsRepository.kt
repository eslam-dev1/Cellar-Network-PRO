package com.cellzing.networktools.data.repository

import android.content.Context
import android.net.Network
import com.cellzing.networktools.data.local.DiagnosticLogDao
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.network.DiagnosticProbeResult
import com.cellzing.networktools.data.network.NetworkDiagnosticsRunner
import com.cellzing.networktools.data.network.NetworkExportManager
import com.cellzing.networktools.data.network.NetworkSpeedTestRunner
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.SimNetworkBindResult
import com.cellzing.networktools.data.network.SimSlotMeasurement
import com.cellzing.networktools.data.network.SpeedTestPhase
import com.cellzing.networktools.data.network.SpeedTestProgress
import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.widget.NetworkWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DiagnosticsRepository(
    context: Context,
    private val logDao: DiagnosticLogDao,
    private val diagnosticsRunner: NetworkDiagnosticsRunner = NetworkDiagnosticsRunner(context),
    private val speedTestRunner: NetworkSpeedTestRunner = NetworkSpeedTestRunner(),
    private val exportManager: NetworkExportManager = NetworkExportManager(context)
) {
    private val appContext = context.applicationContext

    fun observeRecentLogs(): Flow<List<DiagnosticLogEntity>> = logDao.observeRecentLogs()

    fun observeSpeedTestLogs(): Flow<List<DiagnosticLogEntity>> = logDao.observeSpeedTestLogs()

    suspend fun runStandardDiagnostics(
        host: String,
        languageCode: String,
        onProgress: (String) -> Unit
    ): DiagnosticProbeResult =
        diagnosticsRunner.runStandardDiagnostics(host, languageCode = languageCode, onStepProgress = onProgress)

    suspend fun runCellularPathDiagnostics(
        host: String,
        languageCode: String,
        onProgress: (String) -> Unit
    ): DiagnosticProbeResult =
        diagnosticsRunner.runCellularPathDiagnostics(host, languageCode = languageCode, onStepProgress = onProgress)

    suspend fun runSpeedTest(
        downloadSizeMb: Int,
        targetNetwork: Network? = null,
        languageCode: String,
        onProgress: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress =
        speedTestRunner.runSpeedTest(
            downloadSizeMb = downloadSizeMb,
            targetNetwork = targetNetwork,
            languageCode = languageCode,
            onProgress = onProgress
        )

    suspend fun bindCellularNetworkForSubscription(
        subscriptionId: Int,
        isDefaultData: Boolean,
        languageCode: String
    ): SimNetworkBindResult =
        speedTestRunner.bindCellularNetworkForSubscription(
            context = appContext,
            subscriptionId = subscriptionId,
            isDefaultData = isDefaultData,
            languageCode = languageCode
        )

    fun releaseBoundNetwork(callback: android.net.ConnectivityManager.NetworkCallback?) {
        speedTestRunner.releaseBoundNetwork(appContext, callback)
    }

    suspend fun saveDiagnosticResult(
        result: DiagnosticProbeResult,
        telemetry: NetworkTelemetrySnapshot,
        languageCode: String
    ) {
        val strings = AppStrings.forLanguage(languageCode)
        logDao.insertLog(
            DiagnosticLogEntity(
                timestampMillis = result.timestampMillis,
                targetHost = result.targetHost,
                pathType = result.pathType,
                networkType = TelemetryRepository.resolveNetworkTypeLabel(telemetry, strings),
                carrierName = telemetry.carrierName,
                signalDbm = telemetry.signalDbm,
                tcpLatencyMs = result.tcpLatencyAvgMs,
                jitterMs = result.jitterMs,
                packetLossPercent = result.packetLossPercent,
                dnsLookupMs = result.dnsLookupMs,
                httpLatencyMs = result.httpLatencyMs,
                isSuccess = result.isSuccess,
                summaryMessage = result.statusMessage
            )
        )
        logDao.pruneOldLogs()
    }

    suspend fun saveSpeedTestResult(
        result: SpeedTestProgress,
        telemetry: NetworkTelemetrySnapshot,
        languageCode: String
    ) {
        val strings = AppStrings.forLanguage(languageCode)
        logDao.insertLog(
            DiagnosticLogEntity(
                timestampMillis = result.timestampMillis,
                targetHost = result.serverLabel,
                pathType = strings.speedTestTitle,
                networkType = TelemetryRepository.resolveNetworkTypeLabel(telemetry, strings),
                carrierName = telemetry.carrierName,
                signalDbm = telemetry.signalDbm,
                tcpLatencyMs = result.pingMs,
                jitterMs = null,
                packetLossPercent = if (result.phase == SpeedTestPhase.COMPLETED) 0 else 100,
                dnsLookupMs = null,
                httpLatencyMs = result.pingMs,
                downloadMbps = result.downloadMbps,
                uploadMbps = result.uploadMbps,
                isSuccess = result.phase == SpeedTestPhase.COMPLETED,
                summaryMessage = result.statusMessage
            )
        )
        logDao.pruneOldLogs()
        try {
            NetworkWidgetUpdater.updateAll(appContext)
        } catch (_: Exception) {
        }
    }

    suspend fun saveSimComparisonResult(
        slotIndex: Int,
        measurement: SimSlotMeasurement,
        languageCode: String
    ) {
        logDao.insertLog(
            DiagnosticLogEntity(
                timestampMillis = measurement.timestampMillis,
                targetHost = measurement.serverLabel ?: "Cloudflare Edge",
                pathType = when (languageCode) {
                    "ar" -> "مقارنة الشريحتين (SIM $slotIndex)"
                    "zh" -> "双卡对比 (SIM $slotIndex)"
                    "ru" -> "Сравнение SIM (SIM $slotIndex)"
                    else -> "Dual-SIM Check (SIM $slotIndex)"
                },
                networkType = measurement.networkTypeLabel,
                carrierName = measurement.carrierName,
                signalDbm = measurement.signalDbm,
                tcpLatencyMs = measurement.pingMs,
                jitterMs = null,
                packetLossPercent = if (measurement.isCompleted) 0 else 100,
                dnsLookupMs = null,
                httpLatencyMs = measurement.pingMs,
                downloadMbps = measurement.downloadMbps,
                uploadMbps = measurement.uploadMbps,
                isSuccess = measurement.isCompleted,
                summaryMessage = measurement.statusMessage
            )
        )
        logDao.pruneOldLogs()
    }

    suspend fun clearAllLogs() {
        logDao.clearAll()
    }

    suspend fun exportDiagnosticLogsToCsv(logs: List<DiagnosticLogEntity>, shareTitle: String) {
        val file = exportManager.exportDiagnosticLogsToCsvAsync(logs) ?: return
        withContext(Dispatchers.Main) {
            exportManager.shareFile(file, shareTitle)
        }
    }

    suspend fun exportSignalSpotsToCsv(spots: List<SignalSpotEntity>, shareTitle: String) {
        val file = exportManager.exportSignalSpotsToCsvAsync(spots) ?: return
        withContext(Dispatchers.Main) {
            exportManager.shareFile(file, shareTitle)
        }
    }
}
