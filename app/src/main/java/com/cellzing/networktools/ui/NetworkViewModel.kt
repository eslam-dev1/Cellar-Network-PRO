package com.cellzing.networktools.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellzing.networktools.di.AppContainer
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.local.UserPreferences
import com.cellzing.networktools.data.network.BatteryPowerSnapshot
import com.cellzing.networktools.data.network.BatterySaverPolicy
import com.cellzing.networktools.data.network.DataUsageNetworkFilter
import com.cellzing.networktools.data.network.DataUsagePeriod
import com.cellzing.networktools.data.network.DataUsageSnapshot
import com.cellzing.networktools.data.network.DiagnosticProbeResult
import com.cellzing.networktools.data.network.ControlLaunchOutcome
import com.cellzing.networktools.data.network.GeoCoordinate
import com.cellzing.networktools.data.network.InAppLockOutcome
import com.cellzing.networktools.data.network.ModemNetworkLockStatus
import com.cellzing.networktools.data.network.NetworkResetPhase
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import com.cellzing.networktools.data.network.QuickResetState
import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.data.network.SimComparisonEvaluator
import com.cellzing.networktools.data.network.SimComparisonUiState
import com.cellzing.networktools.data.network.SimSlotMeasurement
import com.cellzing.networktools.data.network.SimSubscriptionSummary
import com.cellzing.networktools.data.network.SpeedTestPhase
import com.cellzing.networktools.data.network.SpeedTestProgress
import com.cellzing.networktools.data.network.SunlightContrastStatus
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.data.repository.DiagnosticsRepository
import com.cellzing.networktools.data.repository.SignalCoverageRepository
import com.cellzing.networktools.data.repository.TelemetryRepository
import com.cellzing.networktools.service.NetworkMonitorServiceController
import com.cellzing.networktools.ui.components.ZONE_ROUTE
import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.widget.NetworkWidgetUpdater
import com.cellzing.networktools.widget.WidgetDataReader
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

@Immutable
data class DiagnosticsUiState(
    val isRunning: Boolean = false,
    val progressMessage: String = "",
    val targetHostInput: String = "1.1.1.1",
    val latestResult: DiagnosticProbeResult? = null,
    val selectedSpeedTestSizeMb: Int = 2,
    val speedTest: SpeedTestProgress = SpeedTestProgress()
)

@Immutable
data class BatterySaverStatus(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isSystemPowerSaveMode: Boolean = false,
    val isBatterySavingActive: Boolean = false,
    val triggerReason: String = "",
    val effectiveScanIntervalSec: Int = 1,
    val effectiveLocationIntervalSec: Int = 4,
    val effectiveBackgroundSyncIntervalSec: Int = 10
)

@Immutable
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
    val secondaryActionLabel: String = "",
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
    val simComparison: SimComparisonUiState = SimComparisonUiState(),
    val sunlightStatus: SunlightContrastStatus = SunlightContrastStatus(),
    val isBackgroundServiceRunning: Boolean = false
)

class NetworkViewModel(
    application: Application,
    container: AppContainer
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        container = AppContainer.getInstance(application)
    )

    private val prefsRepo = container.userPreferencesRepository
    private val diagnosticsRepo = container.diagnosticsRepository
    private val coverageRepo = container.signalCoverageRepository
    private val telemetryRepo = container.createTelemetryRepository(viewModelScope)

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
        AutoSwitchAlertState(hasNotificationPermission = telemetryRepo.hasNotificationPermission())
    )
    private val quickResetState = MutableStateFlow(QuickResetState())
    private val modemLockStatusState = MutableStateFlow(telemetryRepo.readCurrentLockStatus())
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

    private fun activeLanguageCode(): String =
        AppStrings.resolveLanguage(latestPrefsFlow.value.appLanguage)

    private data class ExtraTelemetryBundle(
        val location: GeoCoordinate?,
        val spots: List<SignalSpotEntity>,
        val battery: BatteryPowerSnapshot,
        val usage: DataUsageSnapshot,
        val autoSwitch: AutoSwitchAlertState,
        val quickReset: QuickResetState,
        val modemLockStatus: ModemNetworkLockStatus,
        val sunlightStatus: SunlightContrastStatus,
        val bgServiceRunning: Boolean
    )

    private val lockAndServiceFlow = combine(
        modemLockStatusState,
        NetworkMonitorServiceController.isRunning
    ) { lockStatus, running ->
        lockStatus to running
    }

    private val locationAndSpotsFlow = combine(
        telemetryRepo.location,
        coverageRepo.observeAllSpots()
    ) { location, spots ->
        location to spots
    }

    private val powerAndUsageFlow = combine(
        telemetryRepo.batteryState,
        dataUsageState,
        autoSwitchState,
        quickResetState,
        telemetryRepo.ambientLightStatus
    ) { battery, usage, autoSwitch, quickReset, ambient ->
        PowerAndUsageSlice(battery, usage, autoSwitch, quickReset, ambient)
    }

    private data class PowerAndUsageSlice(
        val battery: BatteryPowerSnapshot,
        val usage: DataUsageSnapshot,
        val autoSwitch: AutoSwitchAlertState,
        val quickReset: QuickResetState,
        val sunlightStatus: SunlightContrastStatus
    )

    private val coveragePowerAndUsageFlow = combine(
        locationAndSpotsFlow,
        lockAndServiceFlow,
        powerAndUsageFlow
    ) { locSpots, lockPair, powerUsage ->
        ExtraTelemetryBundle(
            location = locSpots.first,
            spots = locSpots.second,
            battery = powerUsage.battery,
            usage = powerUsage.usage,
            autoSwitch = powerUsage.autoSwitch,
            quickReset = powerUsage.quickReset,
            modemLockStatus = lockPair.first,
            sunlightStatus = powerUsage.sunlightStatus,
            bgServiceRunning = lockPair.second
        )
    }

    private val logsAndComparisonFlow = combine(
        diagnosticsRepo.observeRecentLogs(),
        diagnosticsRepo.observeSpeedTestLogs(),
        simComparisonState
    ) { recentLogs, speedLogs, simComp ->
        Triple(recentLogs, speedLogs, simComp)
    }

    val uiState: StateFlow<NetworkUiState> = combine(
        telemetryRepo.telemetrySnapshot,
        prefsRepo.preferencesFlow,
        diagnosticsState,
        logsAndComparisonFlow,
        coveragePowerAndUsageFlow
    ) { snapshot, prefs, diag, logsBundle, extra ->
        val batteryStatus = telemetryRepo.computeBatterySaverStatus(extra.battery, prefs)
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
        telemetryRepo.startAll()
        observePreferencesAndPower()
        observeDataUsageFilters()
        observeLanguageUpdates()
        startAutoSwitchWatchdog()
        observeAirplaneModeResets()
        observeWidgetSync()
        observeRouteSampleTracking()
        seedInitialCoverageIfEmpty()
    }

    private fun observePreferencesAndPower() {
        viewModelScope.launch {
            combine(
                prefsRepo.preferencesFlow,
                telemetryRepo.batteryState
            ) { prefs, battery -> prefs to battery }.collect { (prefs, battery) ->
                latestPrefsFlow.value = prefs
                telemetryRepo.updateSunlightConfig(
                    mode = prefs.dynamicSunlightContrastMode,
                    thresholdLux = prefs.sunlightLuxThreshold
                )
                telemetryRepo.updateTelemetryInterval(prefs.refreshIntervalSec)
                val status = telemetryRepo.computeBatterySaverStatus(battery, prefs)
                telemetryRepo.setLowPowerMode(status.isBatterySavingActive)
                telemetryRepo.syncBackgroundMonitoringService(prefs.backgroundMonitoringEnabled)

                if (!diagnosticsState.value.isRunning &&
                    diagnosticsState.value.latestResult == null
                ) {
                    diagnosticsState.value = diagnosticsState.value.copy(
                        targetHostInput = prefs.defaultPingHost
                    )
                }
            }
        }
    }

    private fun observeDataUsageFilters() {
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
    }

    private fun observeLanguageUpdates() {
        viewModelScope.launch {
            var lastLang: String? = null
            prefsRepo.preferencesFlow.collect { prefs ->
                val resolved = AppStrings.resolveLanguage(prefs.appLanguage)
                if (resolved != lastLang) {
                    lastLang = resolved
                    modemLockStatusState.value = telemetryRepo.readCurrentLockStatus(resolved)
                    val curSim = simComparisonState.value
                    if (curSim.sim1Result != null && curSim.sim2Result != null) {
                        simComparisonState.value = curSim.copy(
                            verdict = SimComparisonEvaluator.evaluate(curSim.sim1Result, curSim.sim2Result, resolved)
                        )
                    }
                    refreshDataUsageInternal(
                        selectedUsagePeriod.value,
                        selectedUsageNetwork.value,
                        prefs.billingCycleStartDay
                    )
                }
            }
        }
    }

    private fun startAutoSwitchWatchdog() {
        viewModelScope.launch {
            while (isActive) {
                evaluateAutoSwitchWatchdog()
                if (quickResetState.value.isDialogVisible) {
                    telemetryRepo.refreshAirplaneResetState()
                }
                val batterySaving = BatterySaverPolicy.isBatterySaverActive(
                    battery = telemetryRepo.batteryState.value,
                    autoEnabled = latestPrefsFlow.value.autoBatterySaverEnabled,
                    lowBatteryThresholdPercent = latestPrefsFlow.value.lowBatteryThresholdPercent,
                    forceMode = latestPrefsFlow.value.forceBatterySaverMode
                )
                val stepMs = if (batterySaving && !quickResetState.value.isDialogVisible) 3000L else 1000L
                delay(stepMs)
            }
        }
    }

    private fun observeAirplaneModeResets() {
        viewModelScope.launch {
            telemetryRepo.isAirplaneModeOn.collect { airplaneOn ->
                onAirplaneModeChanged(airplaneOn)
            }
        }
    }

    private fun observeWidgetSync() {
        viewModelScope.launch {
            telemetryRepo.telemetrySnapshot.collect { snap ->
                val prefs = latestPrefsFlow.value
                val batteryStatus = telemetryRepo.computeBatterySaverStatus(
                    telemetryRepo.batteryState.value,
                    prefs
                )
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
                val curDbm = snap.signalDbm
                val lastDbm = lastWidgetSignalDbm
                val dbmDelta = if (curDbm != null && lastDbm != null) {
                    abs(curDbm - lastDbm)
                } else if (curDbm != lastDbm) {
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
    }

    private fun observeRouteSampleTracking() {
        viewModelScope.launch {
            val latestSavedRoute = coverageRepo.getLatestRouteSample()
            if (latestSavedRoute != null && lastRouteSampleLat == null) {
                lastRouteSampleLat = latestSavedRoute.latitude
                lastRouteSampleLon = latestSavedRoute.longitude
                lastRouteSampleTimeMs = latestSavedRoute.timestampMillis
                lastRouteSampleDbm = latestSavedRoute.signalDbm
            }

            telemetryRepo.location.collect { geo ->
                if (geo == null) return@collect
                val prefs = latestPrefsFlow.value
                if (!prefs.routeTrackingEnabled) return@collect

                val snap = telemetryRepo.telemetrySnapshot.value
                val nowMs = System.currentTimeMillis()
                val batteryStatus = telemetryRepo.computeBatterySaverStatus(
                    telemetryRepo.batteryState.value,
                    prefs
                )
                val shouldRecord = coverageRepo.shouldRecordRouteSample(
                    prevLat = lastRouteSampleLat,
                    prevLon = lastRouteSampleLon,
                    prevTimeMs = lastRouteSampleTimeMs,
                    prevDbm = lastRouteSampleDbm,
                    newLat = geo.latitude,
                    newLon = geo.longitude,
                    newTimeMs = nowMs,
                    newDbm = snap.signalDbm,
                    isBatterySavingActive = batteryStatus.isBatterySavingActive
                )

                if (shouldRecord) {
                    lastRouteSampleLat = geo.latitude
                    lastRouteSampleLon = geo.longitude
                    lastRouteSampleTimeMs = nowMs
                    lastRouteSampleDbm = snap.signalDbm
                    coverageRepo.recordSpot(
                        zoneCategory = ZONE_ROUTE,
                        latitude = geo.latitude,
                        longitude = geo.longitude,
                        note = "",
                        telemetry = snap,
                        languageCode = activeLanguageCode(),
                        timestampMillis = nowMs
                    )
                }
            }
        }
    }

    private fun seedInitialCoverageIfEmpty() {
        viewModelScope.launch {
            if (!coverageRepo.hasAnySpots()) {
                val loc = telemetryRepo.location.value
                val snap = telemetryRepo.telemetrySnapshot.value
                coverageRepo.seedVicinityHistoricalSpots(
                    latitude = loc?.latitude,
                    longitude = loc?.longitude,
                    carrierName = snap.carrierName
                )
            }
        }
    }

    private fun onAirplaneModeChanged(airplaneOn: Boolean) {
        val current = quickResetState.value
        quickResetState.value = current.copy(isAirplaneModeOn = airplaneOn)
        if (!current.isDialogVisible) return

        when (current.phase) {
            NetworkResetPhase.AWAITING_AIRPLANE_ON -> {
                if (airplaneOn) startAirplaneHoldCountdown()
            }
            NetworkResetPhase.COUNTDOWN_IN_AIRPLANE -> {
                if (!airplaneOn) {
                    telemetryRepo.dismissAirplaneReminder()
                    startTowerReacquisition()
                }
            }
            else -> Unit
        }
    }

    private fun startAirplaneHoldCountdown() {
        resetCountdownJob?.cancel()
        val lang = activeLanguageCode()
        val holdSec = quickResetState.value.holdDurationSec.coerceIn(3, 10)
        quickResetState.value = quickResetState.value.copy(
            phase = NetworkResetPhase.COUNTDOWN_IN_AIRPLANE,
            countdownRemainingSec = holdSec,
            statusMessage = when (lang) {
                "ar" -> "تم تفعيل وضع الطيران — جارٍ تفريغ جلسة المودم ($holdSec ثوانٍ)..."
                "zh" -> "已开启飞行模式 — 正在释放调制解调器会话 ($holdSec 秒)..."
                "ru" -> "Авиарежим включён — сброс сессии модема ($holdSec с)..."
                else -> "Airplane Mode enabled — flushing modem session ($holdSec s)..."
            }
        )
        resetCountdownJob = viewModelScope.launch {
            for (rem in holdSec downTo 1) {
                val curLang = activeLanguageCode()
                quickResetState.value = quickResetState.value.copy(
                    countdownRemainingSec = rem,
                    statusMessage = when (curLang) {
                        "ar" -> "جارٍ فصل الاتصال القديم... انتظر $rem ثوانٍ"
                        "zh" -> "正在断开旧连接... 请等待 $rem 秒"
                        "ru" -> "Отключение старой сессии... подождите $rem с"
                        else -> "Disconnecting old session... wait $rem s"
                    }
                )
                delay(1000L)
            }
            val doneLang = activeLanguageCode()
            quickResetState.value = quickResetState.value.copy(
                countdownRemainingSec = 0,
                statusMessage = when (doneLang) {
                    "ar" -> "انتهى العد التنازلي! أوقف وضع الطيران الآن للاتصال بأقوى برج."
                    "zh" -> "倒计时结束！请立即关闭飞行模式以连接最强基站。"
                    "ru" -> "Отсчёт завершён! Выключите авиарежим для подключения к лучшей вышке."
                    else -> "Countdown complete! Turn off Airplane Mode now to connect to the strongest tower."
                }
            )
            telemetryRepo.postAirplaneModeTurnOffReminder(languageCode = doneLang)
        }
    }

    private fun startTowerReacquisition() {
        resetCountdownJob?.cancel()
        val lang = activeLanguageCode()
        quickResetState.value = quickResetState.value.copy(
            phase = NetworkResetPhase.REACQUIRING_TOWER,
            statusMessage = when (lang) {
                "ar" -> "تم إيقاف وضع الطيران — جارٍ البحث عن أقوى برج وإعادة تسجيل الشريحة..."
                "zh" -> "已关闭飞行模式 — 正在搜索最强基站并重新注册 SIM 卡..."
                "ru" -> "Авиарежим выключен — поиск лучшей вышки и регистрация SIM..."
                else -> "Airplane Mode disabled — scanning for strongest tower and re-registering SIM..."
            }
        )
        resetCountdownJob = viewModelScope.launch {
            telemetryRepo.refreshTelemetryNow()
            var waited = 0
            while (waited < 7) {
                delay(1000L)
                telemetryRepo.refreshTelemetryNow()
                waited++
                val snap = telemetryRepo.telemetrySnapshot.value
                if (snap.signalDbm != null && waited >= 2) break
            }
            val finalSnap = telemetryRepo.telemetrySnapshot.value
            val afterTower = finalSnap.cellTowers.firstOrNull { it.isRegistered }?.cellIdentity ?: "--"
            val doneLang = activeLanguageCode()
            quickResetState.value = quickResetState.value.copy(
                phase = NetworkResetPhase.COMPLETED,
                afterDbm = finalSnap.signalDbm,
                afterTech = finalSnap.cellularTechLabel,
                afterTower = afterTower,
                statusMessage = when (doneLang) {
                    "ar" -> "اكتملت إعادة تعيين الشبكة وتم تحديث الاتصال بالبرج"
                    "zh" -> "网络重置完成，基站连接已刷新"
                    "ru" -> "Сброс сети завершён, подключение к вышке обновлено"
                    else -> "Network reset complete and tower connection refreshed"
                }
            )
        }
    }

    private fun evaluateAutoSwitchWatchdog() {
        val prefs = latestPrefsFlow.value
        val snap = telemetryRepo.telemetrySnapshot.value
        val hasNotifPerm = telemetryRepo.hasNotificationPermission()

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

        val recovered = dbm == null || (lowSignalStartMillis == null && dbm > criticalDbm) ||
            (lowSignalStartMillis != null && dbm > criticalDbm + 3)

        if (recovered) {
            lowSignalStartMillis = null
            episodeNotified = false
            telemetryRepo.dismissSignalNotification()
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

        val startMs = lowSignalStartMillis ?: nowMs.also { lowSignalStartMillis = it }
        val elapsedSec = ((nowMs - startMs) / 1000L).toInt().coerceAtLeast(0)
        val isSustainedDrop = elapsedSec >= thresholdDurationSec
        val isSnoozed = nowMs < snoozedUntilMillis

        val lang = activeLanguageCode()
        val recommendation = telemetryRepo.buildNetworkSwitchRecommendation(snap, lang)

        if (isSustainedDrop && !isSnoozed && !episodeNotified) {
            episodeNotified = true
            if (prefs.autoSwitchNotificationEnabled) {
                telemetryRepo.postCriticalSignalNotification(
                    signalDbm = dbm,
                    elapsedSeconds = elapsedSec,
                    recommendedTarget = recommendation.target,
                    recommendationReason = recommendation.reason,
                    soundEnabled = prefs.criticalSignalSoundEnabled,
                    vibrationEnabled = prefs.criticalSignalVibrationEnabled,
                    languageCode = lang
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
            dataUsageState.value = telemetryRepo.loadUsageSnapshot(
                period = period,
                networkFilter = network,
                billingCycleStartDay = cycleDay,
                languageCode = activeLanguageCode()
            )
        }
    }

    fun onPermissionsUpdated() {
        telemetryRepo.refreshAll()
        refreshDataUsageInternal()
        modemLockStatusState.value = telemetryRepo.readCurrentLockStatus(activeLanguageCode())
        telemetryRepo.syncBackgroundMonitoringService(latestPrefsFlow.value.backgroundMonitoringEnabled)
    }

    fun refreshNow() {
        telemetryRepo.refreshAll()
        refreshDataUsageInternal()
        modemLockStatusState.value = telemetryRepo.readCurrentLockStatus(activeLanguageCode())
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
        val lang = activeLanguageCode()
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = true,
                progressMessage = when (lang) {
                    "ar" -> "بدء الفحص الشامل للاتصال..."
                    "zh" -> "正在启动全面连接诊断..."
                    "ru" -> "Запуск полной диагностики подключения..."
                    else -> "Starting full connection diagnostics..."
                }
            )
            val result = diagnosticsRepo.runStandardDiagnostics(host, languageCode = lang) { step ->
                diagnosticsState.value = diagnosticsState.value.copy(progressMessage = step)
            }
            diagnosticsRepo.saveDiagnosticResult(result, uiState.value.telemetry, lang)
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
        val lang = activeLanguageCode()
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = true,
                progressMessage = when (lang) {
                    "ar" -> "تجهيز الفحص المباشر عبر بيانات الجوال..."
                    "zh" -> "正在准备通过移动数据直接检测..."
                    "ru" -> "Подготовка прямой проверки через сотовую сеть..."
                    else -> "Preparing direct cellular data probe..."
                }
            )
            val result = diagnosticsRepo.runCellularPathDiagnostics(host, languageCode = lang) { step ->
                diagnosticsState.value = diagnosticsState.value.copy(progressMessage = step)
            }
            diagnosticsRepo.saveDiagnosticResult(result, uiState.value.telemetry, lang)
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
        val lang = activeLanguageCode()
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            val result = diagnosticsRepo.runSpeedTest(
                downloadSizeMb = sizeMb,
                languageCode = lang
            ) { progress ->
                diagnosticsState.value = diagnosticsState.value.copy(speedTest = progress)
            }
            if (result.phase == SpeedTestPhase.COMPLETED || result.phase == SpeedTestPhase.FAILED) {
                diagnosticsRepo.saveSpeedTestResult(result, uiState.value.telemetry, lang)
            }
        }
    }

    fun cancelSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        val lang = activeLanguageCode()
        diagnosticsState.value = diagnosticsState.value.copy(
            speedTest = SpeedTestProgress(
                phase = SpeedTestPhase.IDLE,
                statusMessage = when (lang) {
                    "ar" -> "تم إيقاف اختبار السرعة"
                    "zh" -> "已停止测速"
                    "ru" -> "Тест скорости остановлен"
                    else -> "Speed test stopped"
                }
            )
        )
    }

    fun clearLogs() {
        viewModelScope.launch { diagnosticsRepo.clearAllLogs() }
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
        val lang = activeLanguageCode()
        viewModelScope.launch {
            coverageRepo.recordSpot(
                zoneCategory = zoneCategory,
                latitude = latitude,
                longitude = longitude,
                note = note,
                telemetry = snap,
                languageCode = lang
            )
        }
    }

    fun deleteSignalSpot(spotId: Long) {
        viewModelScope.launch { coverageRepo.deleteSpot(spotId) }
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
        val lang = activeLanguageCode()

        viewModelScope.launch {
            coverageRepo.recordSpot(
                zoneCategory = ZONE_ROUTE,
                latitude = latitude,
                longitude = longitude,
                note = "",
                telemetry = snap,
                languageCode = lang,
                timestampMillis = nowMs
            )
        }
    }

    fun clearRouteSamples() {
        lastRouteSampleLat = null
        lastRouteSampleLon = null
        lastRouteSampleTimeMs = 0L
        lastRouteSampleDbm = null
        viewModelScope.launch { coverageRepo.clearRouteSamples() }
    }

    fun seedVicinityHistoricalSpots() {
        viewModelScope.launch {
            val loc = telemetryRepo.location.value
            val snap = telemetryRepo.telemetrySnapshot.value
            coverageRepo.seedVicinityHistoricalSpots(
                latitude = loc?.latitude,
                longitude = loc?.longitude,
                carrierName = snap.carrierName
            )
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
        val lang = activeLanguageCode()
        viewModelScope.launch { prefsRepo.setLockedFrequencyBandIds(bandIds) }
        val target = when {
            bandIds.isEmpty() -> PreferredNetworkTarget.AUTO_5G
            bandIds.all { it.startsWith("n", ignoreCase = true) } -> PreferredNetworkTarget.NR_ONLY_5G
            bandIds.none { it.startsWith("n", ignoreCase = true) } -> PreferredNetworkTarget.LTE_ONLY_4G
            else -> PreferredNetworkTarget.AUTO_5G
        }
        applyPreferredNetworkModeInApp(target) { baseMsg ->
            val summary = if (bandIds.isEmpty()) {
                when (lang) {
                    "ar" -> "تمت إعادة ضبط النطاقات إلى الوضع التلقائي"
                    "zh" -> "已将频段重置为自动模式"
                    "ru" -> "Диапазоны сброшены в автоматический режим"
                    else -> "Bands reset to automatic mode"
                }
            } else {
                val bands = bandIds.sorted().joinToString(", ")
                when (lang) {
                    "ar" -> "تم حفظ تثبيت النطاقات ($bands) • $baseMsg"
                    "zh" -> "已保存频段锁定 ($bands) • $baseMsg"
                    "ru" -> "Фиксация диапазонов сохранена ($bands) • $baseMsg"
                    else -> "Band lock saved ($bands) • $baseMsg"
                }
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
        val lang = activeLanguageCode()
        when (val outcome = telemetryRepo.applyNetworkModeInApp(target, languageCode = lang)) {
            is InAppLockOutcome.AppliedDirectly -> {
                viewModelScope.launch { prefsRepo.setPreferredNetworkMode(target.id) }
                modemLockStatusState.value = outcome.status
                telemetryRepo.refreshTelemetryNow()
                onResultMessage(outcome.message)
            }
            is InAppLockOutcome.LaunchedSystemSwitcher -> {
                modemLockStatusState.value = outcome.status
                val msg = when (val launch = outcome.launchOutcome) {
                    is ControlLaunchOutcome.Opened -> launch.message
                    is ControlLaunchOutcome.FallbackOpened -> launch.message
                    is ControlLaunchOutcome.Failed -> launch.message
                }
                onResultMessage(msg)
            }
        }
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
        telemetryRepo.playPocketAlertTest(
            soundEnabled = prefs.criticalSignalSoundEnabled,
            vibrationEnabled = prefs.criticalSignalVibrationEnabled
        )
    }

    fun dismissAutoSwitchSuggestion() {
        snoozedUntilMillis = System.currentTimeMillis() + 5 * 60_000L
        telemetryRepo.dismissSignalNotification()
        autoSwitchState.value = autoSwitchState.value.copy(isAlertVisible = false)
    }

    fun acceptAutoSwitchSuggestion(target: PreferredNetworkTarget) {
        setPreferredNetworkMode(target.id)
        snoozedUntilMillis = System.currentTimeMillis() + 5 * 60_000L
        telemetryRepo.dismissSignalNotification()
        autoSwitchState.value = autoSwitchState.value.copy(isAlertVisible = false)
    }

    fun startQuickNetworkReset() {
        resetCountdownJob?.cancel()
        val snap = telemetryRepo.telemetrySnapshot.value
        val beforeTower = snap.cellTowers.firstOrNull { it.isRegistered }?.cellIdentity ?: "--"
        val airplaneOn = telemetryRepo.refreshAirplaneResetState()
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
        val rechecked = telemetryRepo.triggerConnectivityRevalidation()
        telemetryRepo.refreshTelemetryNow()
        return rechecked
    }

    fun dismissQuickResetDialog() {
        resetCountdownJob?.cancel()
        telemetryRepo.dismissAirplaneReminder()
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
        val strings = AppStrings.forLanguage(activeLanguageCode())
        viewModelScope.launch {
            diagnosticsRepo.exportDiagnosticLogsToCsv(
                logs = uiState.value.diagnosticLogs,
                shareTitle = strings.settingsExportLogsBtn
            )
        }
    }

    fun exportSignalCoverageSpotsReport() {
        val strings = AppStrings.forLanguage(activeLanguageCode())
        viewModelScope.launch {
            diagnosticsRepo.exportSignalSpotsToCsv(
                spots = uiState.value.signalSpots,
                shareTitle = strings.settingsExportSpotsBtn
            )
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
                val subs = telemetryRepo.telemetrySnapshot.value.subscriptions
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
                        simComparisonState.value.sim2Result,
                        languageCode = activeLanguageCode()
                    )
                )
            }
        }
    }

    private suspend fun executeSingleSimMeasurement(targetSlotIndex: Int) {
        telemetryRepo.refreshTelemetryNow()
        telemetryRepo.refreshLocationNow()
        delay(250L)

        val lang = activeLanguageCode()
        val snap = telemetryRepo.telemetrySnapshot.value
        val targetSub = resolveSubscriptionForSlot(snap.subscriptions, targetSlotIndex)
        if (targetSub == null) {
            val missing = SimSlotMeasurement(
                slotIndex = targetSlotIndex,
                statusMessage = if (snap.hasPhonePermission) {
                    when (lang) {
                        "ar" -> "لا توجد شريحة نشطة في المنفذ $targetSlotIndex"
                        "zh" -> "卡槽 $targetSlotIndex 中没有活动的 SIM 卡"
                        "ru" -> "В слоте $targetSlotIndex нет активной SIM-карты"
                        else -> "No active SIM in slot $targetSlotIndex"
                    }
                } else {
                    when (lang) {
                        "ar" -> "يتطلب قياس الشريحة منح إذن الهاتف والموقع أولاً"
                        "zh" -> "测试 SIM 卡前请先授予电话与位置权限"
                        "ru" -> "Для проверки SIM сначала выдайте разрешения телефона и геолокации"
                        else -> "SIM measurement requires Phone and Location permissions first"
                    }
                }
            )
            updateSimSlotRecord(targetSlotIndex, missing)
            return
        }

        val currentLoc = telemetryRepo.location.value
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
            statusMessage = when (lang) {
                "ar" -> "جارٍ حجز مسار بيانات ${targetSub.carrierName} (SIM $targetSlotIndex)..."
                "zh" -> "正在为 ${targetSub.carrierName} (SIM $targetSlotIndex) 请求数据通道..."
                "ru" -> "Резервирование канала данных ${targetSub.carrierName} (SIM $targetSlotIndex)..."
                else -> "Requesting data route for ${targetSub.carrierName} (SIM $targetSlotIndex)..."
            }
        )
        simComparisonState.value = simComparisonState.value.copy(
            anchorLocation = anchor,
            activeTestingSlot = targetSlotIndex
        )
        updateSimSlotRecord(targetSlotIndex, initialRecord)

        val bindResult = diagnosticsRepo.bindCellularNetworkForSubscription(
            subscriptionId = targetSub.subscriptionId,
            isDefaultData = targetSub.isDefaultData,
            languageCode = lang
        )

        try {
            if (bindResult.network == null) {
                val blockedRecord = initialRecord.copy(
                    timestampMillis = System.currentTimeMillis(),
                    isMeasuring = false,
                    isCompleted = true,
                    progressFraction = 0f,
                    requiresDataSwitchHint = true,
                    statusMessage = bindResult.failureReason ?: when (lang) {
                        "ar" -> "تعذر تفعيل مسار البيانات لهذه الشريحة حالياً"
                        "zh" -> "当前无法激活该 SIM 卡的数据通道"
                        "ru" -> "Не удалось активировать канал данных для этой SIM"
                        else -> "Could not activate the data route for this SIM right now"
                    }
                )
                updateSimSlotRecord(targetSlotIndex, blockedRecord)
                return
            }

            val sizeMb = simComparisonState.value.testSizeMb
            val finalProgress = diagnosticsRepo.runSpeedTest(
                downloadSizeMb = sizeMb,
                targetNetwork = bindResult.network,
                languageCode = lang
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

            telemetryRepo.refreshTelemetryNow()
            val refreshedSub = resolveSubscriptionForSlot(
                telemetryRepo.telemetrySnapshot.value.subscriptions,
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
                signalQuality = if (refreshedSub.signalQuality != SignalQuality.NONE) {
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
                diagnosticsRepo.saveSimComparisonResult(targetSlotIndex, finished, lang)
            }
        } finally {
            diagnosticsRepo.releaseBoundNetwork(bindResult.callback)
            simComparisonState.value = simComparisonState.value.copy(
                activeTestingSlot = null,
                verdict = SimComparisonEvaluator.evaluate(
                    simComparisonState.value.sim1Result,
                    simComparisonState.value.sim2Result,
                    languageCode = activeLanguageCode()
                )
            )
        }
    }

    private fun resolveSubscriptionForSlot(
        subscriptions: List<SimSubscriptionSummary>,
        slotIndex: Int
    ): SimSubscriptionSummary? =
        subscriptions.firstOrNull { it.slotIndex == slotIndex }
            ?: subscriptions.getOrNull(slotIndex - 1)

    private fun currentSimSlotRecord(slotIndex: Int): SimSlotMeasurement? =
        if (slotIndex == 1) simComparisonState.value.sim1Result else simComparisonState.value.sim2Result

    private fun updateSimSlotRecord(slotIndex: Int, record: SimSlotMeasurement) {
        val current = simComparisonState.value
        val next = if (slotIndex == 1) {
            current.copy(sim1Result = record)
        } else {
            current.copy(sim2Result = record)
        }
        simComparisonState.value = next.copy(
            verdict = SimComparisonEvaluator.evaluate(
                next.sim1Result,
                next.sim2Result,
                languageCode = activeLanguageCode()
            )
        )
    }

    fun setDynamicSunlightContrastMode(mode: String) {
        viewModelScope.launch { prefsRepo.setDynamicSunlightContrastMode(mode) }
    }

    fun setSunlightLuxThreshold(threshold: Float) {
        viewModelScope.launch { prefsRepo.setSunlightLuxThreshold(threshold) }
    }

    fun simulateAmbientLux(lux: Float?) {
        telemetryRepo.simulateAmbientLux(lux)
    }

    override fun onCleared() {
        super.onCleared()
        telemetryRepo.stopAll()
    }
}
