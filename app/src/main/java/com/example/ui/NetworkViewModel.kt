package com.example.ui

import android.app.Application
import android.content.Context
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.NetworkDatabase
import com.example.data.local.SignalSpotEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.network.AppDataUsageRepository
import com.example.data.network.BatteryPowerMonitor
import com.example.data.network.BatteryPowerSnapshot
import com.example.data.network.BatterySaverPolicy
import com.example.data.network.DataUsageNetworkFilter
import com.example.data.network.DataUsagePeriod
import com.example.data.network.DataUsageSnapshot
import com.example.data.network.DeviceLocationProvider
import com.example.data.network.DiagnosticProbeResult
import com.example.data.network.GeoCoordinate
import com.example.data.network.InAppLockOutcome
import com.example.data.network.InAppNetworkLockManager
import com.example.data.network.InAppRadioLockDialogState
import com.example.data.network.ModemNetworkLockStatus
import com.example.data.network.NetworkDiagnosticsRunner
import com.example.data.network.NetworkResetManager
import com.example.data.network.NetworkResetPhase
import com.example.data.network.NetworkSpeedTestRunner
import com.example.data.network.NetworkTelemetryMonitor
import com.example.data.network.NetworkTelemetrySnapshot
import com.example.data.network.PreferredNetworkTarget
import com.example.data.network.QuickResetState
import com.example.data.network.SignalAlertNotifier
import com.example.data.network.SimComparisonEvaluator
import com.example.data.network.SimComparisonUiState
import com.example.data.network.SimSlotMeasurement
import com.example.data.network.SimSubscriptionSummary
import com.example.data.network.SpeedTestPhase
import com.example.data.network.SpeedTestProgress
import com.example.data.network.TransportType
import com.example.data.network.NetworkExportManager
import com.example.data.network.AmbientLightSensorMonitor
import com.example.data.network.SunlightContrastStatus
import com.example.service.NetworkMonitorServiceController
import com.example.ui.components.CoverageHeatmapEngine
import com.example.ui.components.ZONE_ROUTE
import com.example.widget.NetworkWidgetUpdater
import com.example.widget.WidgetDataReader
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val isRunning: Boolean = false,
    val progressMessage: String = "",
    val targetHostInput: String = "1.1.1.1",
    val latestResult: DiagnosticProbeResult? = null,
    val selectedSpeedTestSizeMb: Int = 2,
    val speedTest: SpeedTestProgress = SpeedTestProgress()
)

data class BatterySaverStatus(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isSystemPowerSaveMode: Boolean = false,
    val isBatterySavingActive: Boolean = false,
    val triggerReason: String = "الوضع القياسي",
    val effectiveScanIntervalSec: Int = 1,
    val effectiveLocationIntervalSec: Int = 4,
    val effectiveBackgroundSyncIntervalSec: Int = 10
)

data class AutoSwitchAlertState(
    val isMonitoringEnabled: Boolean = true,
    val isBelowThreshold: Boolean = false,
    val lowSignalElapsedSec: Int = 0,
    val thresholdDurationSec: Int = 30,
    val criticalThresholdDbm: Int = -110,
    val isAlertVisible: Boolean = false,
    val currentDbm: Int? = null,
    val recommendedTarget: PreferredNetworkTarget = PreferredNetworkTarget.LTE_ONLY_4G,
    val recommendationTitle: String = "",
    val recommendationReason: String = "",
    val secondaryActionLabel: String = "Wi-Fi والاتصال",
    val hasNotificationPermission: Boolean = true
)

data class NetworkUiState(
    val telemetry: NetworkTelemetrySnapshot = NetworkTelemetrySnapshot(),
    val preferences: UserPreferences = UserPreferences(),
    val diagnostics: DiagnosticsUiState = DiagnosticsUiState(),
    val diagnosticLogs: List<DiagnosticLogEntity> = emptyList(),
    val speedTestLogs: List<DiagnosticLogEntity> = emptyList(),
    val currentLocation: GeoCoordinate? = null,
    val signalSpots: List<SignalSpotEntity> = emptyList(),
    val batterySaver: BatterySaverStatus = BatterySaverStatus(),
    val dataUsage: DataUsageSnapshot = DataUsageSnapshot(),
    val autoSwitch: AutoSwitchAlertState = AutoSwitchAlertState(),
    val quickReset: QuickResetState = QuickResetState(),
    val modemLockStatus: ModemNetworkLockStatus = ModemNetworkLockStatus(),
    val inAppLockDialog: InAppRadioLockDialogState = InAppRadioLockDialogState(),
    val simComparison: SimComparisonUiState = SimComparisonUiState(),
    val sunlightStatus: SunlightContrastStatus = SunlightContrastStatus(),
    val isBackgroundServiceRunning: Boolean = false
)

class NetworkViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application)
    private val database = NetworkDatabase.getInstance(application)
    private val logDao = database.diagnosticLogDao()
    private val spotDao = database.signalSpotDao()
    private val telemetryMonitor = NetworkTelemetryMonitor(application, viewModelScope)
    private val locationProvider = DeviceLocationProvider(application)
    private val batteryMonitor = BatteryPowerMonitor(application)
    private val dataUsageRepo = AppDataUsageRepository(application)
    private val signalNotifier = SignalAlertNotifier(application)
    private val networkResetManager = NetworkResetManager(application)
    private val inAppNetworkLockManager = InAppNetworkLockManager(application)
    private val wifiManager = application.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val diagnosticsRunner = NetworkDiagnosticsRunner(application)
    private val speedTestRunner = NetworkSpeedTestRunner()
    private val ambientLightMonitor = AmbientLightSensorMonitor(application, viewModelScope)
    private var speedTestJob: Job? = null
    private var simComparisonJob: Job? = null
    private var dataUsageJob: Job? = null
    private var resetCountdownJob: Job? = null

    private val diagnosticsState = MutableStateFlow(DiagnosticsUiState())
    private val dataUsageState = MutableStateFlow(DataUsageSnapshot())
    private val selectedUsagePeriod = MutableStateFlow(DataUsagePeriod.BILLING_CYCLE)
    private val selectedUsageNetwork = MutableStateFlow(DataUsageNetworkFilter.MOBILE)
    private val latestPrefsFlow = MutableStateFlow(UserPreferences())
    private val autoSwitchState = MutableStateFlow(
        AutoSwitchAlertState(hasNotificationPermission = signalNotifier.hasNotificationPermission())
    )
    private val quickResetState = MutableStateFlow(QuickResetState())
    private val modemLockStatusState = MutableStateFlow(inAppNetworkLockManager.readCurrentLockStatus())
    private val inAppLockDialogState = MutableStateFlow(InAppRadioLockDialogState())
    private val simComparisonState = MutableStateFlow(SimComparisonUiState())

    private var lowSignalStartMillis: Long? = null
    private var episodeNotified: Boolean = false
    private var snoozedUntilMillis: Long = 0L
    private var lastWidgetSyncMillis: Long = 0L
    private var lastWidgetSignalDbm: Int? = null
    private var lastWidgetTransport: TransportType? = null
    private var lastRouteSampleLat: Double? = null
    private var lastRouteSampleLon: Double? = null
    private var lastRouteSampleTimeMs: Long = 0L
    private var lastRouteSampleDbm: Int? = null

    private data class ExtraTelemetryBundle(
        val location: GeoCoordinate?,
        val spots: List<SignalSpotEntity>,
        val battery: BatteryPowerSnapshot,
        val usage: DataUsageSnapshot,
        val autoSwitch: AutoSwitchAlertState,
        val quickReset: QuickResetState,
        val modemLockStatus: ModemNetworkLockStatus,
        val inAppLockDialog: InAppRadioLockDialogState,
        val sunlightStatus: SunlightContrastStatus,
        val bgServiceRunning: Boolean
    )

    private val lockAndServiceFlow = combine(
        modemLockStatusState,
        inAppLockDialogState,
        NetworkMonitorServiceController.isRunning
    ) { lockStatus, lockDialog, running ->
        Triple(lockStatus, lockDialog, running)
    }

    private val coveragePowerAndUsageFlow = combine(
        locationProvider.location,
        spotDao.observeAllSpots(),
        batteryMonitor.batteryState,
        dataUsageState,
        autoSwitchState,
        quickResetState,
        lockAndServiceFlow,
        ambientLightMonitor.status
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val lockTriple = values[6] as Triple<ModemNetworkLockStatus, InAppRadioLockDialogState, Boolean>
        ExtraTelemetryBundle(
            location = values[0] as GeoCoordinate?,
            spots = values[1] as List<SignalSpotEntity>,
            battery = values[2] as BatteryPowerSnapshot,
            usage = values[3] as DataUsageSnapshot,
            autoSwitch = values[4] as AutoSwitchAlertState,
            quickReset = values[5] as QuickResetState,
            modemLockStatus = lockTriple.first,
            inAppLockDialog = lockTriple.second,
            sunlightStatus = values[7] as SunlightContrastStatus,
            bgServiceRunning = lockTriple.third
        )
    }

    private val logsAndComparisonFlow = combine(
        logDao.observeRecentLogs(),
        logDao.observeSpeedTestLogs(),
        simComparisonState
    ) { recentLogs, speedLogs, simComp ->
        Triple(recentLogs, speedLogs, simComp)
    }

    val uiState: StateFlow<NetworkUiState> = combine(
        telemetryMonitor.snapshot,
        prefsRepo.preferencesFlow,
        diagnosticsState,
        logsAndComparisonFlow,
        coveragePowerAndUsageFlow
    ) { snapshot, prefs, diag, logsBundle, extra ->
        val batteryStatus = computeBatterySaverStatus(extra.battery, prefs)
        NetworkUiState(
            telemetry = snapshot,
            preferences = prefs,
            diagnostics = diag,
            diagnosticLogs = logsBundle.first,
            speedTestLogs = logsBundle.second,
            currentLocation = extra.location,
            signalSpots = extra.spots,
            batterySaver = batteryStatus,
            dataUsage = extra.usage,
            autoSwitch = extra.autoSwitch,
            quickReset = extra.quickReset,
            modemLockStatus = extra.modemLockStatus,
            inAppLockDialog = extra.inAppLockDialog,
            simComparison = logsBundle.third,
            sunlightStatus = extra.sunlightStatus,
            isBackgroundServiceRunning = extra.bgServiceRunning
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NetworkUiState()
    )

    init {
        telemetryMonitor.start(intervalSec = 1)
        locationProvider.startOrRefresh()
        batteryMonitor.start()
        networkResetManager.start()
        ambientLightMonitor.start()

        viewModelScope.launch {
            combine(
                prefsRepo.preferencesFlow,
                batteryMonitor.batteryState
            ) { prefs, battery -> prefs to battery }.collect { (prefs, battery) ->
                latestPrefsFlow.value = prefs
                ambientLightMonitor.updateConfig(
                    mode = prefs.dynamicSunlightContrastMode,
                    thresholdLux = prefs.sunlightLuxThreshold
                )
                telemetryMonitor.updateInterval(prefs.refreshIntervalSec)
                val status = computeBatterySaverStatus(battery, prefs)
                telemetryMonitor.setBatterySaverMode(status.isBatterySavingActive)
                locationProvider.setLowPowerMode(status.isBatterySavingActive)

                if (prefs.backgroundMonitoringEnabled && !NetworkMonitorServiceController.isRunning.value) {
                    NetworkMonitorServiceController.start(getApplication())
                } else if (!prefs.backgroundMonitoringEnabled && NetworkMonitorServiceController.isRunning.value) {
                    NetworkMonitorServiceController.stop(getApplication())
                }

                if (!diagnosticsState.value.isRunning &&
                    diagnosticsState.value.latestResult == null
                ) {
                    diagnosticsState.value = diagnosticsState.value.copy(
                        targetHostInput = prefs.defaultPingHost
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                selectedUsagePeriod,
                selectedUsageNetwork,
                prefsRepo.preferencesFlow
            ) { period, network, prefs ->
                Triple(period, network, prefs.billingCycleStartDay)
            }.collect { (period, network, cycleDay) ->
                refreshDataUsageInternal(period, network, cycleDay)
            }
        }

        // Watchdog evaluating critical signal drop duration (throttled in Battery Saver Mode)
        viewModelScope.launch {
            while (isActive) {
                evaluateAutoSwitchWatchdog()
                if (quickResetState.value.isDialogVisible) {
                    networkResetManager.refreshState()
                }
                val batterySaving = BatterySaverPolicy.isBatterySaverActive(
                    battery = batteryMonitor.batteryState.value,
                    autoEnabled = latestPrefsFlow.value.autoBatterySaverEnabled,
                    lowBatteryThresholdPercent = latestPrefsFlow.value.lowBatteryThresholdPercent,
                    forceMode = latestPrefsFlow.value.forceBatterySaverMode
                )
                val stepMs = if (batterySaving && !quickResetState.value.isDialogVisible) 3000L else 1000L
                delay(stepMs)
            }
        }

        // React to real Android Airplane Mode transitions during Quick Network Reset
        viewModelScope.launch {
            networkResetManager.isAirplaneModeOn.collect { airplaneOn ->
                onAirplaneModeChanged(airplaneOn)
            }
        }

        // Sync home screen widgets respecting Battery Saver cooldowns
        viewModelScope.launch {
            telemetryMonitor.snapshot.collect { snap ->
                val prefs = latestPrefsFlow.value
                val batteryStatus = computeBatterySaverStatus(batteryMonitor.batteryState.value, prefs)
                val pushPolicy = BatterySaverPolicy.effectiveWidgetPushPolicy(batteryStatus.isBatterySavingActive)
                WidgetDataReader.saveLiveTelemetry(
                    context = getApplication(),
                    signalDbm = snap.signalDbm,
                    cellularTechLabel = snap.cellularTechLabel,
                    carrierName = snap.carrierName,
                    activeTransport = snap.activeTransport,
                    isBackgroundMonitoringActive = prefs.backgroundMonitoringEnabled && NetworkMonitorServiceController.isRunning.value,
                    isBatterySavingActive = batteryStatus.isBatterySavingActive,
                    effectiveSyncIntervalSec = batteryStatus.effectiveBackgroundSyncIntervalSec
                )

                val nowMs = System.currentTimeMillis()
                val dbmDelta = if (snap.signalDbm != null && lastWidgetSignalDbm != null) {
                    kotlin.math.abs(snap.signalDbm - lastWidgetSignalDbm!!)
                } else if (snap.signalDbm != lastWidgetSignalDbm) {
                    99
                } else 0
                val transportChanged = snap.activeTransport != lastWidgetTransport
                val dueByTime = nowMs - lastWidgetSyncMillis >= pushPolicy.maxHeartbeatMs

                if (transportChanged || (dbmDelta >= pushPolicy.minDbmDelta && nowMs - lastWidgetSyncMillis >= pushPolicy.minCooldownMs) || dueByTime) {
                    lastWidgetSyncMillis = nowMs
                    lastWidgetSignalDbm = snap.signalDbm
                    lastWidgetTransport = snap.activeTransport
                    try {
                        NetworkWidgetUpdater.updateAll(getApplication())
                    } catch (_: Exception) {
                    }
                }
            }
        }

        // Auto-record route signal samples when location updates along traveled routes
        viewModelScope.launch {
            val latestSavedRoute = spotDao.observeAllSpots().firstOrNull()
                ?.firstOrNull { it.zoneCategory == ZONE_ROUTE }
            if (latestSavedRoute != null && lastRouteSampleLat == null) {
                lastRouteSampleLat = latestSavedRoute.latitude
                lastRouteSampleLon = latestSavedRoute.longitude
                lastRouteSampleTimeMs = latestSavedRoute.timestampMillis
                lastRouteSampleDbm = latestSavedRoute.signalDbm
            }

            locationProvider.location.collect { geo ->
                if (geo == null) return@collect
                val prefs = latestPrefsFlow.value
                if (!prefs.routeTrackingEnabled) return@collect

                val snap = telemetryMonitor.snapshot.value
                val nowMs = System.currentTimeMillis()
                val batteryStatus = computeBatterySaverStatus(batteryMonitor.batteryState.value, prefs)
                val minDistMeters = if (batteryStatus.isBatterySavingActive) 60.0 else 25.0

                val prevLat = lastRouteSampleLat
                val prevLon = lastRouteSampleLon
                val shouldRecord = if (prevLat == null || prevLon == null) {
                    true
                } else {
                    val distMeters = CoverageHeatmapEngine.haversineMeters(
                        prevLat, prevLon, geo.latitude, geo.longitude
                    )
                    val elapsedMs = nowMs - lastRouteSampleTimeMs
                    val dbmDelta = if (snap.signalDbm != null && lastRouteSampleDbm != null) {
                        kotlin.math.abs(snap.signalDbm - lastRouteSampleDbm!!)
                    } else if (snap.signalDbm != lastRouteSampleDbm) {
                        10
                    } else 0

                    distMeters >= minDistMeters ||
                        (distMeters >= 5.0 && elapsedMs >= 30_000L && dbmDelta >= 6)
                }

                if (shouldRecord) {
                    lastRouteSampleLat = geo.latitude
                    lastRouteSampleLon = geo.longitude
                    lastRouteSampleTimeMs = nowMs
                    lastRouteSampleDbm = snap.signalDbm

                    val netLabel = when (snap.activeTransport) {
                        TransportType.CELLULAR -> snap.cellularTechLabel
                        TransportType.WIFI -> "Wi-Fi"
                        else -> snap.activeTransport.arabicLabel
                    }
                    spotDao.insertSpot(
                        SignalSpotEntity(
                            timestampMillis = nowMs,
                            latitude = geo.latitude,
                            longitude = geo.longitude,
                            signalDbm = snap.signalDbm,
                            signalQualityLabel = snap.signalQuality.arabicLabel,
                            zoneCategory = ZONE_ROUTE,
                            networkType = netLabel,
                            carrierName = snap.carrierName,
                            note = ""
                        )
                    )
                }
            }
        }

        // Initialize historical vicinity survey if local database has no spots yet
        viewModelScope.launch {
            val existing = spotDao.observeAllSpots().firstOrNull()
            if (existing.isNullOrEmpty()) {
                val loc = locationProvider.location.value
                val baseLat = loc?.latitude ?: 24.7136
                val baseLon = loc?.longitude ?: 46.6753
                val snap = telemetryMonitor.snapshot.value
                val samples = CoverageHeatmapEngine.generateVicinitySurveySamples(
                    baseLat = baseLat,
                    baseLon = baseLon,
                    carrierName = snap.carrierName
                )
                spotDao.insertSpots(samples)
            }
        }
    }

    private fun onAirplaneModeChanged(airplaneOn: Boolean) {
        val current = quickResetState.value
        quickResetState.value = current.copy(isAirplaneModeOn = airplaneOn)

        if (!current.isDialogVisible) return

        when (current.phase) {
            NetworkResetPhase.AWAITING_AIRPLANE_ON -> {
                if (airplaneOn) {
                    startAirplaneHoldCountdown()
                }
            }
            NetworkResetPhase.COUNTDOWN_IN_AIRPLANE -> {
                if (!airplaneOn) {
                    signalNotifier.dismissAirplaneReminder()
                    startTowerReacquisition()
                }
            }
            else -> Unit
        }
    }

    private fun startAirplaneHoldCountdown() {
        resetCountdownJob?.cancel()
        val holdSec = quickResetState.value.holdDurationSec.coerceIn(3, 10)
        quickResetState.value = quickResetState.value.copy(
            phase = NetworkResetPhase.COUNTDOWN_IN_AIRPLANE,
            countdownRemainingSec = holdSec,
            statusMessage = "تم تفعيل وضع الطيران — جارٍ تفريغ جلسة المودم ($holdSec ثوانٍ)..."
        )
        resetCountdownJob = viewModelScope.launch {
            for (rem in holdSec downTo 1) {
                quickResetState.value = quickResetState.value.copy(
                    countdownRemainingSec = rem,
                    statusMessage = "جارٍ فصل الاتصال القديم... انتظر $rem ثوانٍ"
                )
                delay(1000L)
            }
            quickResetState.value = quickResetState.value.copy(
                countdownRemainingSec = 0,
                statusMessage = "انتهى العد التنازلي! أوقف وضع الطيران الآن للاتصال بأقوى برج."
            )
            signalNotifier.postAirplaneModeTurnOffReminder()
        }
    }

    private fun startTowerReacquisition() {
        resetCountdownJob?.cancel()
        quickResetState.value = quickResetState.value.copy(
            phase = NetworkResetPhase.REACQUIRING_TOWER,
            statusMessage = "تم إيقاف وضع الطيران — جارٍ البحث عن أقوى برج وإعادة تسجيل الشريحة..."
        )
        resetCountdownJob = viewModelScope.launch {
            telemetryMonitor.refreshNow()
            var waited = 0
            while (waited < 7) {
                delay(1000L)
                telemetryMonitor.refreshNow()
                waited++
                val snap = telemetryMonitor.snapshot.value
                if (snap.signalDbm != null && waited >= 2) {
                    break
                }
            }
            val finalSnap = telemetryMonitor.snapshot.value
            val afterTower = finalSnap.cellTowers.firstOrNull { it.isRegistered }?.cellIdentity ?: "--"
            quickResetState.value = quickResetState.value.copy(
                phase = NetworkResetPhase.COMPLETED,
                afterDbm = finalSnap.signalDbm,
                afterTech = finalSnap.cellularTechLabel,
                afterTower = afterTower,
                statusMessage = "اكتملت إعادة تعيين الشبكة وتم تحديث الاتصال بالبرج"
            )
        }
    }

    private fun evaluateAutoSwitchWatchdog() {
        val prefs = latestPrefsFlow.value
        val snap = telemetryMonitor.snapshot.value
        val hasNotifPerm = signalNotifier.hasNotificationPermission()

        if (!prefs.autoSwitchMonitorEnabled) {
            lowSignalStartMillis = null
            episodeNotified = false
            autoSwitchState.value = AutoSwitchAlertState(
                isMonitoringEnabled = false,
                isBelowThreshold = false,
                lowSignalElapsedSec = 0,
                thresholdDurationSec = prefs.criticalSignalDurationSec,
                criticalThresholdDbm = prefs.criticalSignalThresholdDbm,
                isAlertVisible = false,
                currentDbm = snap.signalDbm,
                hasNotificationPermission = hasNotifPerm
            )
            return
        }

        val nowMs = System.currentTimeMillis()
        val dbm = snap.signalDbm
        val criticalDbm = prefs.criticalSignalThresholdDbm
        val thresholdDurationSec = prefs.criticalSignalDurationSec

        // Hysteresis of +3 dBm prevents alert flapping right on the boundary
        val recovered = dbm == null || (lowSignalStartMillis == null && dbm > criticalDbm) ||
            (lowSignalStartMillis != null && dbm > criticalDbm + 3)

        if (recovered) {
            lowSignalStartMillis = null
            episodeNotified = false
            signalNotifier.dismissNotification()
            autoSwitchState.value = AutoSwitchAlertState(
                isMonitoringEnabled = true,
                isBelowThreshold = false,
                lowSignalElapsedSec = 0,
                thresholdDurationSec = thresholdDurationSec,
                criticalThresholdDbm = criticalDbm,
                isAlertVisible = false,
                currentDbm = dbm,
                hasNotificationPermission = hasNotifPerm
            )
            return
        }

        if (lowSignalStartMillis == null) {
            lowSignalStartMillis = nowMs
        }
        val elapsedSec = ((nowMs - lowSignalStartMillis!!) / 1000L).toInt().coerceAtLeast(0)
        val isSustainedDrop = elapsedSec >= thresholdDurationSec
        val isSnoozed = nowMs < snoozedUntilMillis

        val recommendation = buildNetworkSwitchRecommendation(snap)

        if (isSustainedDrop && !isSnoozed && !episodeNotified) {
            episodeNotified = true
            if (prefs.autoSwitchNotificationEnabled && dbm != null) {
                signalNotifier.postCriticalSignalNotification(
                    signalDbm = dbm,
                    elapsedSeconds = elapsedSec,
                    recommendedTarget = recommendation.target,
                    recommendationReason = recommendation.reason,
                    soundEnabled = prefs.criticalSignalSoundEnabled,
                    vibrationEnabled = prefs.criticalSignalVibrationEnabled
                )
            }
        }

        autoSwitchState.value = AutoSwitchAlertState(
            isMonitoringEnabled = true,
            isBelowThreshold = true,
            lowSignalElapsedSec = elapsedSec,
            thresholdDurationSec = thresholdDurationSec,
            criticalThresholdDbm = criticalDbm,
            isAlertVisible = isSustainedDrop && !isSnoozed,
            currentDbm = dbm,
            recommendedTarget = recommendation.target,
            recommendationTitle = recommendation.title,
            recommendationReason = recommendation.reason,
            secondaryActionLabel = recommendation.secondaryLabel,
            hasNotificationPermission = hasNotifPerm
        )
    }

    private data class SwitchRecommendation(
        val target: PreferredNetworkTarget,
        val title: String,
        val reason: String,
        val secondaryLabel: String
    )

    private fun buildNetworkSwitchRecommendation(snap: NetworkTelemetrySnapshot): SwitchRecommendation {
        val tech = snap.cellularTechLabel
        val isWifiOn = try {
            wifiManager?.isWifiEnabled == true
        } catch (_: Exception) {
            false
        }
        val hasDualSim = snap.subscriptions.size > 1
        val wifiHint = if (snap.activeTransport != TransportType.WIFI && isWifiOn) {
            " كما يتوفر اتصال Wi-Fi قريب."
        } else if (snap.activeTransport != TransportType.WIFI) {
            " أو فعّل Wi-Fi إذا كان متاحاً."
        } else {
            ""
        }
        val simHint = if (hasDualSim) " أو جرّب التبديل للشريحة الأخرى." else ""

        return when {
            tech.contains("5G", ignoreCase = true) -> SwitchRecommendation(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                title = "ضعف حرج في إشارة 5G — يُنصح بـ 4G فقط",
                reason = "استمرت إشارة $tech في الهبوط؛ التبديل إلى 4G LTE فقط يوفر تغطية أوسع وثباتاً أفضل للاتصال.$wifiHint",
                secondaryLabel = if (isWifiOn) "التبديل لـ Wi-Fi" else "لوحة الاتصال"
            )
            tech.contains("4G", ignoreCase = true) || tech.contains("LTE", ignoreCase = true) -> SwitchRecommendation(
                target = PreferredNetworkTarget.WCDMA_3G,
                title = "إشارة 4G LTE ضعيفة — جرب 3G أو Wi-Fi",
                reason = "تغطية 4G الحالية غير مستقرة؛ التحويل إلى 3G/HSPA$simHint قد يحسّن استقرار الصوت والبيانات.$wifiHint",
                secondaryLabel = if (isWifiOn) "التبديل لـ Wi-Fi" else "لوحة الاتصال"
            )
            else -> SwitchRecommendation(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                title = "انخفاض حرج في قوة الإشارة الخلوية",
                reason = "الإشارة الحالية ($tech) ضعيفة جداً؛ يُنصح بقفل وضع 4G LTE أو تنشيط الاتصال.$wifiHint",
                secondaryLabel = if (isWifiOn) "التبديل لـ Wi-Fi" else "لوحة الاتصال"
            )
        }
    }

    private fun refreshDataUsageInternal(
        period: DataUsagePeriod = selectedUsagePeriod.value,
        network: DataUsageNetworkFilter = selectedUsageNetwork.value,
        cycleDay: Int = uiState.value.preferences.billingCycleStartDay
    ) {
        dataUsageJob?.cancel()
        dataUsageJob = viewModelScope.launch {
            dataUsageState.value = dataUsageState.value.copy(
                isLoading = true,
                period = period,
                networkFilter = network
            )
            val result = dataUsageRepo.loadUsageSnapshot(
                period = period,
                networkFilter = network,
                billingCycleStartDay = cycleDay
            )
            dataUsageState.value = result
        }
    }

    private fun computeBatterySaverStatus(
        battery: BatteryPowerSnapshot,
        prefs: UserPreferences
    ): BatterySaverStatus {
        val isLowLevel = !battery.isCharging && battery.batteryPercent <= prefs.lowBatteryThresholdPercent
        val autoTriggered = prefs.autoBatterySaverEnabled && (isLowLevel || battery.isSystemPowerSaveMode)
        val isActive = BatterySaverPolicy.isBatterySaverActive(
            battery = battery,
            autoEnabled = prefs.autoBatterySaverEnabled,
            lowBatteryThresholdPercent = prefs.lowBatteryThresholdPercent,
            forceMode = prefs.forceBatterySaverMode
        )

        val reason = when {
            prefs.forceBatterySaverMode -> "تفعيل يدوي دائم"
            autoTriggered && battery.isSystemPowerSaveMode -> "مفعّل عبر موفر طاقة النظام"
            autoTriggered && isLowLevel -> "بطارية منخفضة (${battery.batteryPercent}%)"
            battery.isCharging -> "متصل بالشاحن (${battery.batteryPercent}%)"
            else -> "الوضع القياسي (${battery.batteryPercent}%)"
        }

        val scanSec = BatterySaverPolicy.effectiveForegroundScanIntervalSec(prefs.refreshIntervalSec, isActive)
        val locSec = BatterySaverPolicy.effectiveLocationIntervalSec(isActive)
        val bgSyncSec = BatterySaverPolicy.effectiveBackgroundSyncIntervalSec(prefs.refreshIntervalSec, isActive)

        return BatterySaverStatus(
            batteryPercent = battery.batteryPercent,
            isCharging = battery.isCharging,
            isSystemPowerSaveMode = battery.isSystemPowerSaveMode,
            isBatterySavingActive = isActive,
            triggerReason = reason,
            effectiveScanIntervalSec = scanSec,
            effectiveLocationIntervalSec = locSec,
            effectiveBackgroundSyncIntervalSec = bgSyncSec
        )
    }

    fun onPermissionsUpdated() {
        telemetryMonitor.refreshNow()
        locationProvider.startOrRefresh()
        refreshDataUsageInternal()
        modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus()
        if (latestPrefsFlow.value.backgroundMonitoringEnabled && !NetworkMonitorServiceController.isRunning.value) {
            NetworkMonitorServiceController.start(getApplication())
        }
    }

    fun refreshNow() {
        telemetryMonitor.refreshNow()
        locationProvider.startOrRefresh()
        refreshDataUsageInternal()
        modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus()
    }

    fun setDataUsagePeriod(period: DataUsagePeriod) {
        selectedUsagePeriod.value = period
    }

    fun setDataUsageNetworkFilter(filter: DataUsageNetworkFilter) {
        selectedUsageNetwork.value = filter
    }

    fun refreshDataUsage() {
        refreshDataUsageInternal()
    }

    fun saveDataLimitConfig(
        limitGb: Float,
        warningThresholdPercent: Int,
        billingCycleStartDay: Int,
        alertsEnabled: Boolean
    ) {
        viewModelScope.launch {
            prefsRepo.setMonthlyDataLimitGb(limitGb)
            prefsRepo.setDataWarningThresholdPercent(warningThresholdPercent)
            prefsRepo.setBillingCycleStartDay(billingCycleStartDay)
            prefsRepo.setDataUsageAlertEnabled(alertsEnabled)
        }
    }

    fun updateTargetHostInput(host: String) {
        diagnosticsState.value = diagnosticsState.value.copy(targetHostInput = host)
    }

    fun runStandardDiagnostics() {
        if (diagnosticsState.value.isRunning) return
        val host = diagnosticsState.value.targetHostInput.ifBlank { uiState.value.preferences.defaultPingHost }
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = true,
                progressMessage = "بدء الفحص الشامل للاتصال..."
            )
            val result = diagnosticsRunner.runStandardDiagnostics(host) { step ->
                diagnosticsState.value = diagnosticsState.value.copy(progressMessage = step)
            }
            saveResultToDb(result)
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = false,
                progressMessage = "",
                latestResult = result
            )
        }
    }

    fun runCellularBoundDiagnostics() {
        if (diagnosticsState.value.isRunning) return
        val host = diagnosticsState.value.targetHostInput.ifBlank { uiState.value.preferences.defaultPingHost }
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = true,
                progressMessage = "تجهيز الفحص المباشر عبر بيانات الجوال..."
            )
            val result = diagnosticsRunner.runCellularPathDiagnostics(host) { step ->
                diagnosticsState.value = diagnosticsState.value.copy(progressMessage = step)
            }
            saveResultToDb(result)
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = false,
                progressMessage = "",
                latestResult = result
            )
        }
    }

    fun setSpeedTestSizeMb(sizeMb: Int) {
        diagnosticsState.value = diagnosticsState.value.copy(
            selectedSpeedTestSizeMb = sizeMb.coerceIn(1, 5)
        )
    }

    fun startSpeedTest() {
        val phase = diagnosticsState.value.speedTest.phase
        if (phase == SpeedTestPhase.PING || phase == SpeedTestPhase.DOWNLOAD || phase == SpeedTestPhase.UPLOAD) {
            return
        }
        val sizeMb = diagnosticsState.value.selectedSpeedTestSizeMb
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            val result = speedTestRunner.runSpeedTest(downloadSizeMb = sizeMb) { progress ->
                diagnosticsState.value = diagnosticsState.value.copy(speedTest = progress)
            }
            if (result.phase == SpeedTestPhase.COMPLETED || result.phase == SpeedTestPhase.FAILED) {
                saveSpeedTestToDb(result)
            }
        }
    }

    fun cancelSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        diagnosticsState.value = diagnosticsState.value.copy(
            speedTest = SpeedTestProgress(
                phase = SpeedTestPhase.IDLE,
                statusMessage = "تم إيقاف اختبار السرعة"
            )
        )
    }

    private suspend fun saveSpeedTestToDb(result: SpeedTestProgress) {
        val snap = uiState.value.telemetry
        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.arabicLabel
        }
        logDao.insertLog(
            DiagnosticLogEntity(
                timestampMillis = result.timestampMillis,
                targetHost = result.serverLabel,
                pathType = "اختبار السرعة",
                networkType = netLabel,
                carrierName = snap.carrierName,
                signalDbm = snap.signalDbm,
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
        try {
            NetworkWidgetUpdater.updateAll(getApplication())
        } catch (_: Exception) {
        }
    }

    private suspend fun saveResultToDb(result: DiagnosticProbeResult) {
        val snap = uiState.value.telemetry
        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.arabicLabel
        }
        logDao.insertLog(
            DiagnosticLogEntity(
                timestampMillis = result.timestampMillis,
                targetHost = result.targetHost,
                pathType = result.pathType,
                networkType = netLabel,
                carrierName = snap.carrierName,
                signalDbm = snap.signalDbm,
                tcpLatencyMs = result.tcpLatencyAvgMs,
                jitterMs = result.jitterMs,
                packetLossPercent = result.packetLossPercent,
                dnsLookupMs = result.dnsLookupMs,
                httpLatencyMs = result.httpLatencyMs,
                isSuccess = result.isSuccess,
                summaryMessage = result.statusMessage
            )
        )
    }

    fun clearLogs() {
        viewModelScope.launch {
            logDao.clearAll()
        }
    }

    fun setRefreshInterval(seconds: Int) {
        viewModelScope.launch { prefsRepo.setRefreshInterval(seconds) }
    }

    fun setDefaultPingHost(host: String) {
        viewModelScope.launch {
            prefsRepo.setDefaultPingHost(host)
            diagnosticsState.value = diagnosticsState.value.copy(targetHostInput = host)
        }
    }

    fun setUseMbps(useMbps: Boolean) {
        viewModelScope.launch { prefsRepo.setUseMbps(useMbps) }
    }

    fun saveSignalSpot(
        zoneCategory: String,
        latitude: Double,
        longitude: Double,
        note: String
    ) {
        val snap = uiState.value.telemetry
        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.arabicLabel
        }
        viewModelScope.launch {
            spotDao.insertSpot(
                SignalSpotEntity(
                    timestampMillis = System.currentTimeMillis(),
                    latitude = latitude,
                    longitude = longitude,
                    signalDbm = snap.signalDbm,
                    signalQualityLabel = snap.signalQuality.arabicLabel,
                    zoneCategory = zoneCategory,
                    networkType = netLabel,
                    carrierName = snap.carrierName,
                    note = note
                )
            )
        }
    }

    fun deleteSignalSpot(spotId: Long) {
        viewModelScope.launch {
            spotDao.deleteSpot(spotId)
        }
    }

    fun setRouteTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setRouteTrackingEnabled(enabled) }
    }

    fun captureRoutePointNow(latitude: Double, longitude: Double) {
        val snap = uiState.value.telemetry
        val nowMs = System.currentTimeMillis()
        lastRouteSampleLat = latitude
        lastRouteSampleLon = longitude
        lastRouteSampleTimeMs = nowMs
        lastRouteSampleDbm = snap.signalDbm

        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.arabicLabel
        }
        viewModelScope.launch {
            spotDao.insertSpot(
                SignalSpotEntity(
                    timestampMillis = nowMs,
                    latitude = latitude,
                    longitude = longitude,
                    signalDbm = snap.signalDbm,
                    signalQualityLabel = snap.signalQuality.arabicLabel,
                    zoneCategory = ZONE_ROUTE,
                    networkType = netLabel,
                    carrierName = snap.carrierName,
                    note = ""
                )
            )
        }
    }

    fun clearRouteSamples() {
        lastRouteSampleLat = null
        lastRouteSampleLon = null
        lastRouteSampleTimeMs = 0L
        lastRouteSampleDbm = null
        viewModelScope.launch {
            spotDao.clearRouteSamples()
        }
    }

    fun seedVicinityHistoricalSpots() {
        viewModelScope.launch {
            val loc = locationProvider.location.value
            val baseLat = loc?.latitude ?: 24.7136
            val baseLon = loc?.longitude ?: 46.6753
            val snap = telemetryMonitor.snapshot.value
            val samples = CoverageHeatmapEngine.generateVicinitySurveySamples(
                baseLat = baseLat,
                baseLon = baseLon,
                carrierName = snap.carrierName
            )
            spotDao.insertSpots(samples)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAppLanguage(lang: String) {
        viewModelScope.launch { prefsRepo.setAppLanguage(lang) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColorEnabled(enabled) }
    }

    fun setAmoledBlackEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAmoledBlackEnabled(enabled) }
    }

    fun setLockedFrequencyBandIds(bandIds: Set<String>) {
        viewModelScope.launch { prefsRepo.setLockedFrequencyBandIds(bandIds) }
    }

    fun applyBandLockConfiguration(
        bandIds: Set<String>,
        onResultMessage: (String) -> Unit
    ) {
        viewModelScope.launch { prefsRepo.setLockedFrequencyBandIds(bandIds) }
        val target = when {
            bandIds.isEmpty() -> PreferredNetworkTarget.AUTO_5G
            bandIds.all { it.startsWith("n", ignoreCase = true) } -> PreferredNetworkTarget.NR_ONLY_5G
            bandIds.none { it.startsWith("n", ignoreCase = true) } -> PreferredNetworkTarget.LTE_ONLY_4G
            else -> PreferredNetworkTarget.AUTO_5G
        }
        applyPreferredNetworkModeInApp(target) { baseMsg ->
            val summary = if (bandIds.isEmpty()) {
                "تمت إعادة ضبط النطاقات إلى الوضع التلقائي"
            } else {
                "تم حفظ تثبيت النطاقات (${bandIds.sorted().joinToString(", ")}) • $baseMsg"
            }
            onResultMessage(summary)
        }
    }

    fun setAutoBatterySaverEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoBatterySaverEnabled(enabled) }
    }

    fun setLowBatteryThresholdPercent(percent: Int) {
        viewModelScope.launch { prefsRepo.setLowBatteryThresholdPercent(percent) }
    }

    fun setForceBatterySaverMode(force: Boolean) {
        viewModelScope.launch { prefsRepo.setForceBatterySaverMode(force) }
    }

    fun setPreferredNetworkMode(modeId: String) {
        viewModelScope.launch { prefsRepo.setPreferredNetworkMode(modeId) }
    }

    fun applyPreferredNetworkModeInApp(
        target: PreferredNetworkTarget,
        onResultMessage: (String) -> Unit
    ) {
        viewModelScope.launch { prefsRepo.setPreferredNetworkMode(target.id) }
        when (val outcome = inAppNetworkLockManager.applyNetworkModeInApp(target)) {
            is InAppLockOutcome.AppliedDirectly -> {
                modemLockStatusState.value = outcome.status
                inAppLockDialogState.value = InAppRadioLockDialogState(isVisible = false)
                telemetryMonitor.refreshNow()
                onResultMessage(outcome.message)
            }
            is InAppLockOutcome.RequiresPrivilegedBridge -> {
                modemLockStatusState.value = outcome.status
                inAppLockDialogState.value = InAppRadioLockDialogState(
                    isVisible = true,
                    target = target,
                    modemStatus = outcome.status,
                    adbCommand = outcome.adbCommand,
                    statusMessage = outcome.reasonMessage
                )
            }
        }
    }

    fun retryInAppNetworkLock(onResultMessage: (String) -> Unit) {
        val currentTarget = inAppLockDialogState.value.target
        applyPreferredNetworkModeInApp(currentTarget, onResultMessage)
    }

    fun dismissInAppRadioLockDialog() {
        modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus()
        inAppLockDialogState.value = inAppLockDialogState.value.copy(isVisible = false)
    }

    fun setQuickSettingsOrder(order: List<String>) {
        viewModelScope.launch { prefsRepo.setQuickSettingsOrder(order) }
    }

    fun toggleFavoriteQuickSetting(id: String) {
        viewModelScope.launch { prefsRepo.toggleFavoriteQuickSetting(id) }
    }

    fun toggleHiddenQuickSetting(id: String) {
        viewModelScope.launch { prefsRepo.toggleHiddenQuickSetting(id) }
    }

    fun resetQuickSettingsCustomization() {
        viewModelScope.launch { prefsRepo.resetQuickSettingsCustomization() }
    }

    fun setAutoSwitchMonitorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSwitchMonitorEnabled(enabled) }
    }

    fun setCriticalSignalThresholdDbm(dbm: Int) {
        viewModelScope.launch { prefsRepo.setCriticalSignalThresholdDbm(dbm) }
    }

    fun setCriticalSignalDurationSec(seconds: Int) {
        viewModelScope.launch { prefsRepo.setCriticalSignalDurationSec(seconds) }
    }

    fun setAutoSwitchNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSwitchNotificationEnabled(enabled) }
    }

    fun setCriticalSignalSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCriticalSignalSoundEnabled(enabled) }
    }

    fun setCriticalSignalVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCriticalSignalVibrationEnabled(enabled) }
    }

    fun testCriticalSignalPocketAlert() {
        val prefs = latestPrefsFlow.value
        signalNotifier.playPocketAlertTest(
            soundEnabled = prefs.criticalSignalSoundEnabled,
            vibrationEnabled = prefs.criticalSignalVibrationEnabled
        )
    }

    fun dismissAutoSwitchSuggestion() {
        snoozedUntilMillis = System.currentTimeMillis() + 5 * 60_000L
        signalNotifier.dismissNotification()
        autoSwitchState.value = autoSwitchState.value.copy(isAlertVisible = false)
    }

    fun acceptAutoSwitchSuggestion(target: PreferredNetworkTarget) {
        setPreferredNetworkMode(target.id)
        snoozedUntilMillis = System.currentTimeMillis() + 5 * 60_000L
        signalNotifier.dismissNotification()
        autoSwitchState.value = autoSwitchState.value.copy(isAlertVisible = false)
    }

    fun startQuickNetworkReset() {
        resetCountdownJob?.cancel()
        val snap = telemetryMonitor.snapshot.value
        val beforeTower = snap.cellTowers.firstOrNull { it.isRegistered }?.cellIdentity ?: "--"
        val airplaneOn = networkResetManager.refreshState()
        val holdSec = quickResetState.value.holdDurationSec.coerceIn(3, 10)

        quickResetState.value = QuickResetState(
            isDialogVisible = true,
            phase = if (airplaneOn) NetworkResetPhase.COUNTDOWN_IN_AIRPLANE else NetworkResetPhase.AWAITING_AIRPLANE_ON,
            holdDurationSec = holdSec,
            countdownRemainingSec = holdSec,
            isAirplaneModeOn = airplaneOn,
            beforeDbm = snap.signalDbm,
            beforeTech = snap.cellularTechLabel,
            beforeTower = beforeTower,
            statusMessage = ""
        )
        if (airplaneOn) {
            startAirplaneHoldCountdown()
        }
    }

    fun setQuickResetHoldDuration(seconds: Int) {
        val clamped = seconds.coerceIn(3, 10)
        quickResetState.value = quickResetState.value.copy(
            holdDurationSec = clamped,
            countdownRemainingSec = clamped
        )
    }

    fun runSilentConnectivityRevalidation(): Boolean {
        val rechecked = networkResetManager.triggerConnectivityRevalidation()
        telemetryMonitor.refreshNow()
        return rechecked
    }

    fun dismissQuickResetDialog() {
        resetCountdownJob?.cancel()
        signalNotifier.dismissAirplaneReminder()
        quickResetState.value = quickResetState.value.copy(
            isDialogVisible = false,
            phase = NetworkResetPhase.IDLE
        )
    }

    fun setBackgroundMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBackgroundMonitoringEnabled(enabled)
            if (enabled) {
                NetworkMonitorServiceController.start(getApplication())
            } else {
                NetworkMonitorServiceController.stop(getApplication())
                WidgetDataReader.markBackgroundServiceStopped(getApplication())
            }
            try {
                NetworkWidgetUpdater.updateAll(getApplication())
            } catch (_: Exception) {
            }
        }
    }

    fun refreshHomeWidgets() {
        viewModelScope.launch {
            if (NetworkMonitorServiceController.isRunning.value) {
                NetworkMonitorServiceController.forceRefresh(getApplication())
            }
            try {
                NetworkWidgetUpdater.updateAll(getApplication())
            } catch (_: Exception) {
            }
        }
    }

    fun exportDiagnosticLogsReport() {
        viewModelScope.launch {
            val logs = uiState.value.diagnosticLogs
            val exporter = NetworkExportManager(getApplication())
            val file = exporter.exportDiagnosticLogsToCsv(logs)
            if (file != null) {
                exporter.shareFile(file, "تصدير سجل التشخيص والسرعة (CSV)")
            }
        }
    }

    fun exportSignalCoverageSpotsReport() {
        viewModelScope.launch {
            val spots = uiState.value.signalSpots
            val exporter = NetworkExportManager(getApplication())
            val file = exporter.exportSignalSpotsToCsv(spots)
            if (file != null) {
                exporter.shareFile(file, "تصدير نقاط وخريطة التغطية (CSV)")
            }
        }
    }

    fun setSimComparisonSizeMb(sizeMb: Int) {
        simComparisonState.value = simComparisonState.value.copy(
            testSizeMb = sizeMb.coerceIn(1, 5)
        )
    }

    fun clearSimComparison() {
        simComparisonJob?.cancel()
        simComparisonJob = null
        simComparisonState.value = SimComparisonUiState(
            testSizeMb = simComparisonState.value.testSizeMb
        )
    }

    fun measureSimForComparison(slotIndex: Int) {
        if (simComparisonState.value.activeTestingSlot != null) return
        simComparisonJob?.cancel()
        simComparisonJob = viewModelScope.launch {
            executeSingleSimMeasurement(slotIndex)
        }
    }

    fun runSequentialDualSimComparison() {
        if (simComparisonState.value.activeTestingSlot != null) return
        simComparisonJob?.cancel()
        simComparisonJob = viewModelScope.launch {
            simComparisonState.value = simComparisonState.value.copy(isSequentialRunning = true)
            try {
                val subs = telemetryMonitor.snapshot.value.subscriptions
                val firstSlot = subs.getOrNull(0)?.slotIndex ?: 1
                val secondSlot = subs.getOrNull(1)?.slotIndex ?: 2
                executeSingleSimMeasurement(firstSlot)
                if (subs.size >= 2) {
                    executeSingleSimMeasurement(secondSlot)
                }
            } finally {
                simComparisonState.value = simComparisonState.value.copy(
                    activeTestingSlot = null,
                    isSequentialRunning = false,
                    verdict = SimComparisonEvaluator.evaluate(
                        simComparisonState.value.sim1Result,
                        simComparisonState.value.sim2Result
                    )
                )
            }
        }
    }

    private suspend fun executeSingleSimMeasurement(targetSlotIndex: Int) {
        telemetryMonitor.refreshNow()
        locationProvider.startOrRefresh()
        delay(250L)

        val snap = telemetryMonitor.snapshot.value
        val targetSub = resolveSubscriptionForSlot(snap.subscriptions, targetSlotIndex)
        if (targetSub == null) {
            val missing = SimSlotMeasurement(
                slotIndex = targetSlotIndex,
                statusMessage = if (snap.hasPhonePermission) {
                    "لا توجد شريحة نشطة في المنفذ $targetSlotIndex"
                } else {
                    "يتطلب قياس الشريحة منح إذن الهاتف والموقع أولاً"
                }
            )
            updateSimSlotRecord(targetSlotIndex, missing)
            return
        }

        val currentLoc = locationProvider.location.value
        val anchor = simComparisonState.value.anchorLocation ?: currentLoc
        val distanceMeters = if (anchor != null && currentLoc != null) {
            SimComparisonEvaluator.haversineDistanceMeters(
                anchor.latitude, anchor.longitude,
                currentLoc.latitude, currentLoc.longitude
            )
        } else null

        val initialRecord = SimSlotMeasurement(
            slotIndex = targetSlotIndex,
            subscriptionId = targetSub.subscriptionId,
            displayName = targetSub.displayName,
            carrierName = targetSub.carrierName,
            isDefaultData = targetSub.isDefaultData,
            timestampMillis = System.currentTimeMillis(),
            latitude = currentLoc?.latitude,
            longitude = currentLoc?.longitude,
            distanceFromAnchorMeters = distanceMeters,
            signalDbm = targetSub.signalDbm,
            rsrpDbm = targetSub.rsrpDbm,
            rsrqDb = targetSub.rsrqDb,
            sinrDb = targetSub.sinrDb,
            networkTypeLabel = targetSub.networkTypeLabel,
            bandLabel = targetSub.bandLabel,
            signalQuality = targetSub.signalQuality,
            progressFraction = 0.08f,
            isMeasuring = true,
            statusMessage = "جارٍ حجز مسار بيانات ${targetSub.carrierName} (SIM $targetSlotIndex)..."
        )
        simComparisonState.value = simComparisonState.value.copy(
            anchorLocation = anchor,
            activeTestingSlot = targetSlotIndex
        )
        updateSimSlotRecord(targetSlotIndex, initialRecord)

        val bindResult = speedTestRunner.bindCellularNetworkForSubscription(
            context = getApplication(),
            subscriptionId = targetSub.subscriptionId,
            isDefaultData = targetSub.isDefaultData
        )

        try {
            if (bindResult.network == null) {
                val blockedRecord = initialRecord.copy(
                    timestampMillis = System.currentTimeMillis(),
                    isMeasuring = false,
                    isCompleted = true,
                    progressFraction = 0f,
                    requiresDataSwitchHint = true,
                    statusMessage = bindResult.failureReason
                        ?: "تعذر تفعيل مسار البيانات لهذه الشريحة حالياً"
                )
                updateSimSlotRecord(targetSlotIndex, blockedRecord)
                return
            }

            val sizeMb = simComparisonState.value.testSizeMb
            val finalProgress = speedTestRunner.runSpeedTest(
                downloadSizeMb = sizeMb,
                targetNetwork = bindResult.network
            ) { progress ->
                val activeRecord = currentSimSlotRecord(targetSlotIndex) ?: initialRecord
                updateSimSlotRecord(
                    targetSlotIndex,
                    activeRecord.copy(
                        pingMs = progress.pingMs ?: activeRecord.pingMs,
                        downloadMbps = progress.downloadMbps ?: activeRecord.downloadMbps,
                        uploadMbps = progress.uploadMbps ?: activeRecord.uploadMbps,
                        liveSpeedMbps = progress.currentLiveMbps,
                        progressFraction = when (progress.phase) {
                            SpeedTestPhase.PING -> 0.12f
                            SpeedTestPhase.DOWNLOAD -> 0.15f + progress.progressFraction * 0.45f
                            SpeedTestPhase.UPLOAD -> 0.60f + progress.progressFraction * 0.38f
                            SpeedTestPhase.COMPLETED -> 1f
                            else -> 0f
                        },
                        serverLabel = progress.serverLabel,
                        statusMessage = progress.statusMessage
                    )
                )
            }

            // Capture latest RF coverage right after throughput load completes
            telemetryMonitor.refreshNow()
            val refreshedSub = resolveSubscriptionForSlot(
                telemetryMonitor.snapshot.value.subscriptions,
                targetSlotIndex
            ) ?: targetSub

            val finished = initialRecord.copy(
                timestampMillis = System.currentTimeMillis(),
                signalDbm = refreshedSub.signalDbm ?: initialRecord.signalDbm,
                rsrpDbm = refreshedSub.rsrpDbm ?: initialRecord.rsrpDbm,
                rsrqDb = refreshedSub.rsrqDb ?: initialRecord.rsrqDb,
                sinrDb = refreshedSub.sinrDb ?: initialRecord.sinrDb,
                networkTypeLabel = refreshedSub.networkTypeLabel.takeIf { it != "--" } ?: initialRecord.networkTypeLabel,
                bandLabel = refreshedSub.bandLabel.takeIf { it != "--" } ?: initialRecord.bandLabel,
                signalQuality = if (refreshedSub.signalQuality != com.example.data.network.SignalQuality.NONE) {
                    refreshedSub.signalQuality
                } else initialRecord.signalQuality,
                pingMs = finalProgress.pingMs,
                downloadMbps = finalProgress.downloadMbps,
                uploadMbps = finalProgress.uploadMbps,
                serverLabel = finalProgress.serverLabel,
                progressFraction = if (finalProgress.phase == SpeedTestPhase.COMPLETED) 1f else 0f,
                liveSpeedMbps = 0.0,
                isMeasuring = false,
                isCompleted = finalProgress.phase == SpeedTestPhase.COMPLETED,
                requiresDataSwitchHint = finalProgress.phase != SpeedTestPhase.COMPLETED && !targetSub.isDefaultData,
                statusMessage = finalProgress.statusMessage
            )
            updateSimSlotRecord(targetSlotIndex, finished)

            if (finalProgress.phase == SpeedTestPhase.COMPLETED || finalProgress.phase == SpeedTestPhase.FAILED) {
                logDao.insertLog(
                    DiagnosticLogEntity(
                        timestampMillis = finished.timestampMillis,
                        targetHost = finished.serverLabel ?: "Cloudflare Edge",
                        pathType = "مقارنة الشريحتين (SIM $targetSlotIndex)",
                        networkType = finished.networkTypeLabel,
                        carrierName = finished.carrierName,
                        signalDbm = finished.signalDbm,
                        tcpLatencyMs = finished.pingMs,
                        jitterMs = null,
                        packetLossPercent = if (finished.isCompleted) 0 else 100,
                        dnsLookupMs = null,
                        httpLatencyMs = finished.pingMs,
                        downloadMbps = finished.downloadMbps,
                        uploadMbps = finished.uploadMbps,
                        isSuccess = finished.isCompleted,
                        summaryMessage = finished.statusMessage
                    )
                )
            }
        } finally {
            speedTestRunner.releaseBoundNetwork(getApplication(), bindResult.callback)
            simComparisonState.value = simComparisonState.value.copy(
                activeTestingSlot = null,
                verdict = SimComparisonEvaluator.evaluate(
                    simComparisonState.value.sim1Result,
                    simComparisonState.value.sim2Result
                )
            )
        }
    }

    private fun resolveSubscriptionForSlot(
        subscriptions: List<SimSubscriptionSummary>,
        slotIndex: Int
    ): SimSubscriptionSummary? {
        return subscriptions.firstOrNull { it.slotIndex == slotIndex }
            ?: subscriptions.getOrNull(slotIndex - 1)
    }

    private fun currentSimSlotRecord(slotIndex: Int): SimSlotMeasurement? {
        return if (slotIndex == 1) simComparisonState.value.sim1Result else simComparisonState.value.sim2Result
    }

    private fun updateSimSlotRecord(slotIndex: Int, record: SimSlotMeasurement) {
        val current = simComparisonState.value
        val next = if (slotIndex == 1) {
            current.copy(sim1Result = record)
        } else {
            current.copy(sim2Result = record)
        }
        simComparisonState.value = next.copy(
            verdict = SimComparisonEvaluator.evaluate(next.sim1Result, next.sim2Result)
        )
    }

    fun setDynamicSunlightContrastMode(mode: String) {
        viewModelScope.launch {
            prefsRepo.setDynamicSunlightContrastMode(mode)
        }
    }

    fun setSunlightLuxThreshold(threshold: Float) {
        viewModelScope.launch {
            prefsRepo.setSunlightLuxThreshold(threshold)
        }
    }

    fun simulateAmbientLux(lux: Float?) {
        ambientLightMonitor.simulateLux(lux)
    }

    override fun onCleared() {
        super.onCleared()
        telemetryMonitor.stop()
        locationProvider.stop()
        batteryMonitor.stop()
        networkResetManager.stop()
        ambientLightMonitor.stop()
    }
}
