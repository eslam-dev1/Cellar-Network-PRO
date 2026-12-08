package com.cellzing.networktools.service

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
import com.cellzing.networktools.MainActivity
import com.cellzing.networktools.R
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.data.local.NetworkDatabase
import com.cellzing.networktools.data.local.UserPreferences
import com.cellzing.networktools.data.local.UserPreferencesRepository
import com.cellzing.networktools.data.network.BatteryPowerMonitor
import com.cellzing.networktools.data.network.BatteryPowerSnapshot
import com.cellzing.networktools.data.network.BatterySaverPolicy
import com.cellzing.networktools.data.network.NetworkTelemetryMonitor
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import com.cellzing.networktools.data.network.SignalAlertNotifier
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.widget.NetworkWidgetUpdater
import com.cellzing.networktools.widget.WidgetDataReader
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
    const val ACTION_START = "com.cellzing.networktools.service.action.START"
    const val ACTION_FORCE_REFRESH = "com.cellzing.networktools.service.action.FORCE_REFRESH"
    const val ACTION_STOP = "com.cellzing.networktools.service.action.STOP"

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
    private var latestLang: String = AppStrings.resolveLanguage("system")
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

                    val newLang = AppStrings.resolveLanguage(prefs.appLanguage)
                    val batterySaving = computeIsBatterySaverActive(battery, prefs)
                    val syncIntervalSec = BatterySaverPolicy.effectiveBackgroundSyncIntervalSec(
                        baseRefreshSec = prefs.refreshIntervalSec,
                        isBatterySavingActive = batterySaving
                    )
                    val modeChanged = batterySaving != latestBatterySavingActive ||
                        syncIntervalSec != latestSyncIntervalSec ||
                        newLang != latestLang

                    latestBatterySavingActive = batterySaving
                    latestSyncIntervalSec = syncIntervalSec
                    latestLang = newLang

                    telemetryMonitor.setLanguage(newLang)
                    telemetryMonitor.setBatterySaverMode(batterySaving)
                    telemetryMonitor.setCustomPollingIntervalSec(syncIntervalSec)

                    if (modeChanged) {
                        ensureNotificationChannel()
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
        val pushPolicy = BatterySaverPolicy.effectiveWidgetPushPolicy(latestBatterySavingActive)
        val minCooldownMs = pushPolicy.minCooldownMs
        val maxHeartbeatMs = pushPolicy.maxHeartbeatMs
        val minDbmThreshold = pushPolicy.minDbmDelta

        val curDbm = snap.signalDbm
        val lastDbm = lastWidgetDbm
        val dbmDelta = if (curDbm != null && lastDbm != null) {
            kotlin.math.abs(curDbm - lastDbm)
        } else if (curDbm != lastDbm) {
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
        val startMs = bgLowSignalStartMillis ?: nowMs.also { bgLowSignalStartMillis = it }
        val elapsedSec = ((nowMs - startMs) / 1000L).toInt().coerceAtLeast(0)
        if (elapsedSec >= prefs.criticalSignalDurationSec && !bgEpisodeNotified) {
            bgEpisodeNotified = true
            if (prefs.autoSwitchNotificationEnabled) {
                val recommended = if (snap.cellularTechLabel.contains("5G", ignoreCase = true)) {
                    PreferredNetworkTarget.LTE_ONLY_4G
                } else if (snap.cellularTechLabel.contains("4G", ignoreCase = true)) {
                    PreferredNetworkTarget.WCDMA_3G
                } else {
                    PreferredNetworkTarget.LTE_ONLY_4G
                }
                val reason = when (latestLang) {
                    "en" -> "Sustained weak signal detected in background (${snap.cellularTechLabel})."
                    "zh" -> "后台检测到持续弱信号 (${snap.cellularTechLabel})。"
                    "ru" -> "В фоне обнаружен устойчивый слабый сигнал (${snap.cellularTechLabel})."
                    "hi" -> "पृष्ठभूमि में लगातार कमज़ोर सिग्नल पाया गया (${snap.cellularTechLabel})।"
                    "es" -> "Señal débil sostenida detectada en segundo plano (${snap.cellularTechLabel})."
                    "tr" -> "Arka planda sürekli zayıf sinyal algılandı (${snap.cellularTechLabel})."
                    "fr" -> "Signal faible prolongé détecté en arrière-plan (${snap.cellularTechLabel})."
                    else -> "رُصد ضعف مستمر للإشارة في الخلفية (${snap.cellularTechLabel})."
                }
                signalNotifier.postCriticalSignalNotification(
                    signalDbm = dbm,
                    elapsedSeconds = elapsedSec,
                    recommendedTarget = recommended,
                    recommendationReason = reason,
                    soundEnabled = prefs.criticalSignalSoundEnabled,
                    vibrationEnabled = prefs.criticalSignalVibrationEnabled,
                    languageCode = latestLang
                )
            }
        }
    }

    private fun computeIsBatterySaverActive(
        battery: BatteryPowerSnapshot,
        prefs: UserPreferences
    ): Boolean = BatterySaverPolicy.isBatterySaverActive(
        battery = battery,
        autoEnabled = prefs.autoBatterySaverEnabled,
        lowBatteryThresholdPercent = prefs.lowBatteryThresholdPercent,
        forceMode = prefs.forceBatterySaverMode
    )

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
        val s = AppStrings.forLanguage(latestLang)
        val netLabel = when (snap.activeTransport) {
            TransportType.WIFI -> "Wi-Fi"
            TransportType.CELLULAR -> snap.cellularTechLabel
            else -> snap.activeTransport.localizedLabel(s)
        }
        val dbmText = snap.signalDbm?.let { "$it dBm" } ?: "-- dBm"
        val speedText = latestSpeedLog?.downloadMbps?.let {
            String.format(Locale.US, "↓%.1f Mbps", it)
        } ?: "--"
        val summaryKey = "$latestLang|$netLabel|$dbmText|$speedText|$latestBatterySavingActive"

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

        val lang = latestLang
        val s = AppStrings.forLanguage(lang)
        val netLabel = when (snap.activeTransport) {
            TransportType.WIFI -> "Wi-Fi"
            TransportType.CELLULAR -> "${snap.cellularTechLabel} • ${snap.carrierName}"
            else -> snap.activeTransport.localizedLabel(s)
        }
        val dbmText = snap.signalDbm?.let { "$it dBm" } ?: "-- dBm"
        val speedSummary = latestSpeedLog?.let { log ->
            val dl = log.downloadMbps?.let { String.format(Locale.US, "↓%.1f", it) } ?: "--"
            val ul = log.uploadMbps?.let { String.format(Locale.US, "↑%.1f", it) } ?: "--"
            when (lang) {
                "en" -> " • Last speed $dl $ul Mbps"
                "zh" -> " • 上次测速 $dl $ul Mbps"
                "ru" -> " • Посл. тест $dl $ul Mbps"
                "hi" -> " • पिछली गति $dl $ul Mbps"
                "es" -> " • Últ. velocidad $dl $ul Mbps"
                "tr" -> " • Son hız $dl $ul Mbps"
                "fr" -> " • Dernier débit $dl $ul Mbps"
                else -> " • آخر سرعة $dl $ul Mbps"
            }
        } ?: ""

        val secUnit = s.secondsUnit
        val modeSuffix = if (latestBatterySavingActive) {
            when (lang) {
                "en" -> "Battery saver ($latestSyncIntervalSec$secUnit)"
                "zh" -> "省电模式 ($latestSyncIntervalSec$secUnit)"
                "ru" -> "Экономия ($latestSyncIntervalSec$secUnit)"
                "hi" -> "बैटरी सेवर ($latestSyncIntervalSec$secUnit)"
                "es" -> "Ahorro batería ($latestSyncIntervalSec$secUnit)"
                "tr" -> "Pil tasarrufu ($latestSyncIntervalSec$secUnit)"
                "fr" -> "Éco batterie ($latestSyncIntervalSec$secUnit)"
                else -> "توفير طاقة ($latestSyncIntervalSec$secUnit)"
            }
        } else {
            when (lang) {
                "en" -> "Live monitor ($latestSyncIntervalSec$secUnit)"
                "zh" -> "实时监测 ($latestSyncIntervalSec$secUnit)"
                "ru" -> "Мониторинг ($latestSyncIntervalSec$secUnit)"
                "hi" -> "लाइव मॉनिटर ($latestSyncIntervalSec$secUnit)"
                "es" -> "Monitor en vivo ($latestSyncIntervalSec$secUnit)"
                "tr" -> "Canlı izleme ($latestSyncIntervalSec$secUnit)"
                "fr" -> "Moniteur direct ($latestSyncIntervalSec$secUnit)"
                else -> "مراقبة حية ($latestSyncIntervalSec$secUnit)"
            }
        }

        val appTitle = getString(R.string.app_name)
        val refreshAction = when (lang) {
            "en" -> "Refresh Widget"
            "zh" -> "刷新小组件"
            "ru" -> "Обновить виджет"
            "hi" -> "विजेट रिफ्रेश"
            "es" -> "Actualizar widget"
            "tr" -> "Widget'ı Yenile"
            "fr" -> "Actualiser widget"
            else -> "تحديث الودجت"
        }
        val stopAction = when (lang) {
            "en" -> "Stop Monitoring"
            "zh" -> "停止监测"
            "ru" -> "Остановить"
            "hi" -> "मॉनिटर रोकें"
            "es" -> "Detener monitor"
            "tr" -> "İzlemeyi Durdur"
            "fr" -> "Arrêter le suivi"
            else -> "إيقاف المراقبة"
        }

        return NotificationCompat.Builder(this, FG_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$appTitle • $dbmText ($netLabel)")
            .setContentText("$modeSuffix$speedSummary")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, refreshAction, refreshPendingIntent)
            .addAction(0, stopAction, stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channelName = when (latestLang) {
                "en" -> "Continuous Network & Widget Monitor"
                "zh" -> "网络与小组件持续监测"
                "ru" -> "Фоновый мониторинг сети и виджета"
                "hi" -> "निरंतर नेटवर्क और विजेट मॉनिटर"
                "es" -> "Monitor continuo de red y widget"
                "tr" -> "Sürekli Ağ ve Widget İzleyici"
                "fr" -> "Suivi réseau continu et widget"
                else -> "المراقبة المستمرة للشبكة والودجت"
            }
            val channelDesc = when (latestLang) {
                "en" -> "Automatically updates signal strength and speed test results on the home screen widget"
                "zh" -> "在桌面小组件上自动更新信号强度与测速结果"
                "ru" -> "Автообновление уровня сигнала и скорости на виджете рабочего стола"
                "hi" -> "होम स्क्रीन विजेट पर सिग्नल शक्ति और स्पीड टेस्ट स्वतः अपडेट करता है"
                "es" -> "Actualiza automáticamente señal y velocidad en el widget de inicio"
                "tr" -> "Ana ekran widget'ında sinyal gücü ve hız testi sonuçlarını otomatik günceller"
                "fr" -> "Met à jour automatiquement le signal et le débit sur le widget d'accueil"
                else -> "تحديث قوة الإشارة ونتائج السرعة تلقائياً على ودجت الشاشة الرئيسية"
            }
            val existing = manager.getNotificationChannel(FG_CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    FG_CHANNEL_ID,
                    channelName,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = channelDesc
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            } else {
                existing.name = channelName
                existing.description = channelDesc
                manager.createNotificationChannel(existing)
            }
        }
    }
}
