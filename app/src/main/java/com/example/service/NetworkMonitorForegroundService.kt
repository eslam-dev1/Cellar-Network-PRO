package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.NetworkDatabase
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.network.BatteryPowerMonitor
import com.example.data.network.BatteryPowerSnapshot
import com.example.data.network.NetworkTelemetryMonitor
import com.example.data.network.NetworkTelemetrySnapshot
import com.example.data.network.PreferredNetworkTarget
import com.example.data.network.SignalAlertNotifier
import com.example.data.network.TransportType
import com.example.widget.NetworkWidgetUpdater
import com.example.widget.WidgetDataReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale

object NetworkMonitorServiceController {
    const val ACTION_START = "com.example.service.action.START"
    const val ACTION_FORCE_REFRESH = "com.example.service.action.FORCE_REFRESH"
    const val ACTION_STOP = "com.example.service.action.STOP"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    fun start(context: Context): Boolean {
        val intent = Intent(context.applicationContext, NetworkMonitorForegroundService::class.java).apply {
            action = ACTION_START
        }
        return try {
            ContextCompat.startForegroundService(context.applicationContext, intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stop(context: Context) {
        try {
            val intent = Intent(context.applicationContext, NetworkMonitorForegroundService::class.java)
            context.applicationContext.stopService(intent)
        } catch (_: Exception) {
        }
    }

    fun forceRefresh(context: Context) {
        if (!_isRunning.value) return
        try {
            val intent = Intent(context.applicationContext, NetworkMonitorForegroundService::class.java).apply {
                action = ACTION_FORCE_REFRESH
            }
            context.applicationContext.startService(intent)
        } catch (_: Exception) {
        }
    }
}

class NetworkMonitorForegroundService : Service() {

    companion object {
        private const val FG_CHANNEL_ID = "network_background_monitor"
        private const val FG_NOTIFICATION_ID = 4105
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var batteryMonitor: BatteryPowerMonitor
    private lateinit var telemetryMonitor: NetworkTelemetryMonitor
    private lateinit var signalNotifier: SignalAlertNotifier

    private var monitorsStarted = false
    private var latestPrefs = UserPreferences()
    private var latestBatterySavingActive = false
    private var latestSyncIntervalSec = 10
    private var latestSpeedLog: DiagnosticLogEntity? = null

    private var lastWidgetPushMillis = 0L
    private var lastWidgetDbm: Int? = null
    private var lastWidgetLevel: Int = -1
    private var lastWidgetTech: String? = null
    private var lastWidgetCarrier: String? = null
    private var lastWidgetTransport: TransportType? = null
    private var lastWidgetBatterySaver: Boolean? = null

    private var lastNotifUpdateMillis = 0L
    private var lastNotifSummary: String = ""

    private var bgLowSignalStartMillis: Long? = null
    private var bgEpisodeNotified = false
    private var speedObserverJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = UserPreferencesRepository(applicationContext)
        batteryMonitor = BatteryPowerMonitor(applicationContext)
        telemetryMonitor = NetworkTelemetryMonitor(applicationContext, serviceScope)
        signalNotifier = SignalAlertNotifier(applicationContext)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Immediately enter foreground state to prevent ForegroundServiceDidNotStartInTimeException
        promoteToForeground(buildNotification(telemetryMonitor.snapshot.value))

        when (intent?.action) {
            NetworkMonitorServiceController.ACTION_STOP -> {
                serviceScope.launch {
                    prefsRepo.setBackgroundMonitoringEnabled(false)
                    WidgetDataReader.markBackgroundServiceStopped(applicationContext)
                    try {
                        NetworkWidgetUpdater.updateAll(applicationContext)
                    } catch (_: Exception) {
                    }
                    stopServiceCleanly()
                }
                return START_NOT_STICKY
            }

            NetworkMonitorServiceController.ACTION_FORCE_REFRESH -> {
                ensureMonitorsStarted()
                serviceScope.launch {
                    telemetryMonitor.refreshNow()
                    val snap = telemetryMonitor.snapshot.value
                    pushLiveCacheAndWidget(snap, forcePush = true)
                    updateOngoingNotification(snap, force = true)
                }
                return START_STICKY
            }

            else -> {
                ensureMonitorsStarted()
                return START_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopServiceCleanly()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        NetworkMonitorServiceController.setRunning(false)
        WidgetDataReader.markBackgroundServiceStopped(applicationContext)
        speedObserverJob?.cancel()
        if (monitorsStarted) {
            telemetryMonitor.stop()
            batteryMonitor.stop()
            monitorsStarted = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopServiceCleanly() {
        NetworkMonitorServiceController.setRunning(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun ensureMonitorsStarted() {
        if (monitorsStarted) return
        monitorsStarted = true
        NetworkMonitorServiceController.setRunning(true)

        batteryMonitor.start()
        telemetryMonitor.start(intervalSec = 10)
        telemetryMonitor.setCustomPollingIntervalSec(10)

        // 1. Observe preferences + battery state to enforce Battery-Saving Intervals
        serviceScope.launch {
            combine(
                prefsRepo.preferencesFlow,
                batteryMonitor.batteryState
            ) { prefs, battery -> prefs to battery }
                .collect { (prefs, battery) ->
                    latestPrefs = prefs
                    if (!prefs.backgroundMonitoringEnabled) {
                        WidgetDataReader.markBackgroundServiceStopped(applicationContext)
                        try {
                            NetworkWidgetUpdater.updateAll(applicationContext)
                        } catch (_: Exception) {
                        }
                        stopServiceCleanly()
                        return@collect
                    }

                    val batterySaving = computeIsBatterySaverActive(battery, prefs)
                    val syncIntervalSec = if (batterySaving) {
                        45
                    } else {
                        maxOf(prefs.refreshIntervalSec * 5, 10)
                    }
                    val modeChanged = batterySaving != latestBatterySavingActive ||
                        syncIntervalSec != latestSyncIntervalSec

                    latestBatterySavingActive = batterySaving
                    latestSyncIntervalSec = syncIntervalSec

                    telemetryMonitor.setBatterySaverMode(batterySaving)
                    telemetryMonitor.setCustomPollingIntervalSec(syncIntervalSec)

                    if (modeChanged) {
                        val snap = telemetryMonitor.snapshot.value
                        pushLiveCacheAndWidget(snap, forcePush = true)
                        updateOngoingNotification(snap, force = true)
                    }
                }
        }

        // 2. Observe live network & telephony telemetry and push updates to Home Screen Widget
        serviceScope.launch {
            telemetryMonitor.snapshot.collect { snap ->
                evaluateBackgroundWatchdog(snap, latestPrefs)
                pushLiveCacheAndWidget(snap, forcePush = false)
                updateOngoingNotification(snap, force = false)
            }
        }

        // 3. Observe Room database for newly saved speed test results (from app or background)
        speedObserverJob?.cancel()
        speedObserverJob = serviceScope.launch {
            NetworkDatabase.getInstance(applicationContext)
                .diagnosticLogDao()
                .observeLatestSpeedTestLog()
                .distinctUntilChanged { old, new ->
                    old?.id == new?.id &&
                        old?.timestampMillis == new?.timestampMillis &&
                        old?.downloadMbps == new?.downloadMbps &&
                        old?.uploadMbps == new?.uploadMbps
                }
                .collect { latestLog ->
                    val isNewArrival = latestLog != null &&
                        (latestSpeedLog == null ||
                            latestLog.id != latestSpeedLog?.id ||
                            latestLog.timestampMillis != latestSpeedLog?.timestampMillis)
                    latestSpeedLog = latestLog
                    if (isNewArrival) {
                        val snap = telemetryMonitor.snapshot.value
                        pushLiveCacheAndWidget(snap, forcePush = true)
                        updateOngoingNotification(snap, force = true)
                    }
                }
        }
    }

    private suspend fun pushLiveCacheAndWidget(
        snap: NetworkTelemetrySnapshot,
        forcePush: Boolean
    ) {
        WidgetDataReader.saveLiveTelemetry(
            context = applicationContext,
            signalDbm = snap.signalDbm,
            cellularTechLabel = snap.cellularTechLabel,
            carrierName = snap.carrierName,
            activeTransport = snap.activeTransport,
            isBackgroundMonitoringActive = true,
            isBatterySavingActive = latestBatterySavingActive,
            effectiveSyncIntervalSec = latestSyncIntervalSec
        )

        val nowMs = System.currentTimeMillis()
        val minCooldownMs = if (latestBatterySavingActive) 25_000L else 5_000L
        val maxHeartbeatMs = if (latestBatterySavingActive) 60_000L else 30_000L
        val minDbmThreshold = if (latestBatterySavingActive) 4 else 2

        val dbmDelta = if (snap.signalDbm != null && lastWidgetDbm != null) {
            kotlin.math.abs(snap.signalDbm - lastWidgetDbm!!)
        } else if (snap.signalDbm != lastWidgetDbm) {
            99
        } else {
            0
        }

        val criticalChange = snap.activeTransport != lastWidgetTransport ||
            snap.cellularTechLabel != lastWidgetTech ||
            snap.carrierName != lastWidgetCarrier ||
            latestBatterySavingActive != lastWidgetBatterySaver
        val signalChange = snap.signalLevel != lastWidgetLevel || dbmDelta >= minDbmThreshold
        val elapsedSincePush = nowMs - lastWidgetPushMillis

        val shouldPush = forcePush ||
            lastWidgetPushMillis == 0L ||
            criticalChange ||
            (signalChange && elapsedSincePush >= minCooldownMs) ||
            elapsedSincePush >= maxHeartbeatMs

        if (shouldPush) {
            lastWidgetPushMillis = nowMs
            lastWidgetDbm = snap.signalDbm
            lastWidgetLevel = snap.signalLevel
            lastWidgetTech = snap.cellularTechLabel
            lastWidgetCarrier = snap.carrierName
            lastWidgetTransport = snap.activeTransport
            lastWidgetBatterySaver = latestBatterySavingActive
            try {
                NetworkWidgetUpdater.updateAll(applicationContext)
            } catch (_: Exception) {
            }
        }
    }

    private fun evaluateBackgroundWatchdog(
        snap: NetworkTelemetrySnapshot,
        prefs: UserPreferences
    ) {
        if (!prefs.autoSwitchMonitorEnabled) {
            bgLowSignalStartMillis = null
            bgEpisodeNotified = false
            return
        }
        val dbm = snap.signalDbm
        val critical = prefs.criticalSignalThresholdDbm
        val recovered = dbm == null ||
            (bgLowSignalStartMillis == null && dbm > critical) ||
            (bgLowSignalStartMillis != null && dbm > critical + 3)

        if (recovered) {
            bgLowSignalStartMillis = null
            bgEpisodeNotified = false
            return
        }

        val nowMs = System.currentTimeMillis()
        if (bgLowSignalStartMillis == null) {
            bgLowSignalStartMillis = nowMs
        }
        val elapsedSec = ((nowMs - bgLowSignalStartMillis!!) / 1000L).toInt().coerceAtLeast(0)
        if (elapsedSec >= prefs.criticalSignalDurationSec && !bgEpisodeNotified) {
            bgEpisodeNotified = true
            if (prefs.autoSwitchNotificationEnabled && dbm != null) {
                val recommended = if (snap.cellularTechLabel.contains("5G", ignoreCase = true)) {
                    PreferredNetworkTarget.LTE_ONLY_4G
                } else if (snap.cellularTechLabel.contains("4G", ignoreCase = true)) {
                    PreferredNetworkTarget.WCDMA_3G
                } else {
                    PreferredNetworkTarget.LTE_ONLY_4G
                }
                signalNotifier.postCriticalSignalNotification(
                    signalDbm = dbm,
                    elapsedSeconds = elapsedSec,
                    recommendedTarget = recommended,
                    recommendationReason = "رُصد ضعف مستمر للإشارة في الخلفية (${snap.cellularTechLabel}).",
                    soundEnabled = prefs.criticalSignalSoundEnabled,
                    vibrationEnabled = prefs.criticalSignalVibrationEnabled
                )
            }
        }
    }

    private fun computeIsBatterySaverActive(
        battery: BatteryPowerSnapshot,
        prefs: UserPreferences
    ): Boolean {
        if (prefs.forceBatterySaverMode) return true
        val isLowLevel = !battery.isCharging && battery.batteryPercent <= prefs.lowBatteryThresholdPercent
        return prefs.autoBatterySaverEnabled && (isLowLevel || battery.isSystemPowerSaveMode)
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                FG_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(FG_NOTIFICATION_ID, notification)
        }
    }

    private fun updateOngoingNotification(
        snap: NetworkTelemetrySnapshot,
        force: Boolean
    ) {
        val nowMs = System.currentTimeMillis()
        val cooldownMs = if (latestBatterySavingActive) 25_000L else 8_000L
        val netLabel = when (snap.activeTransport) {
            TransportType.WIFI -> "Wi-Fi"
            TransportType.CELLULAR -> snap.cellularTechLabel
            else -> snap.activeTransport.arabicLabel
        }
        val dbmText = snap.signalDbm?.let { "$it dBm" } ?: "-- dBm"
        val speedText = latestSpeedLog?.downloadMbps?.let {
            String.format(Locale.US, "↓%.1f Mbps", it)
        } ?: "--"
        val summaryKey = "$netLabel|$dbmText|$speedText|$latestBatterySavingActive"

        if (!force && (summaryKey == lastNotifSummary || (nowMs - lastNotifUpdateMillis) < cooldownMs)) {
            return
        }
        lastNotifSummary = summaryKey
        lastNotifUpdateMillis = nowMs

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            manager.notify(FG_NOTIFICATION_ID, buildNotification(snap))
        } catch (_: SecurityException) {
        }
    }

    private fun buildNotification(snap: NetworkTelemetrySnapshot): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            301,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val refreshIntent = Intent(this, NetworkMonitorForegroundService::class.java).apply {
            action = NetworkMonitorServiceController.ACTION_FORCE_REFRESH
        }
        val refreshPendingIntent = PendingIntent.getService(
            this,
            302,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, NetworkMonitorForegroundService::class.java).apply {
            action = NetworkMonitorServiceController.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            303,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val netLabel = when (snap.activeTransport) {
            TransportType.WIFI -> "Wi-Fi"
            TransportType.CELLULAR -> "${snap.cellularTechLabel} • ${snap.carrierName}"
            else -> snap.activeTransport.arabicLabel
        }
        val dbmText = snap.signalDbm?.let { "$it dBm" } ?: "-- dBm"
        val speedSummary = latestSpeedLog?.let { log ->
            val dl = log.downloadMbps?.let { String.format(Locale.US, "↓%.1f", it) } ?: "--"
            val ul = log.uploadMbps?.let { String.format(Locale.US, "↑%.1f", it) } ?: "--"
            " • آخر سرعة $dl $ul Mbps"
        } ?: ""

        val modeSuffix = if (latestBatterySavingActive) {
            "توفير طاقة (${latestSyncIntervalSec}ث)"
        } else {
            "مراقبة حية (${latestSyncIntervalSec}ث)"
        }

        return NotificationCompat.Builder(this, FG_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تحكم الشبكة • $dbmText ($netLabel)")
            .setContentText("$modeSuffix$speedSummary")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "تحديث الودجت", refreshPendingIntent)
            .addAction(0, "إيقاف المراقبة", stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(FG_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    FG_CHANNEL_ID,
                    "المراقبة المستمرة للشبكة والودجت",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "تحديث قوة الإشارة ونتائج السرعة تلقائياً على ودجت الشاشة الرئيسية"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
