package com.example.ui

import android.app.Application
import android.content.Context
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.NetworkDatabase
import com.example.data.local.SignalFluctuationEntity
import com.example.data.local.SignalSpotEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import kotlin.math.abs
import com.example.data.network.AppDataUsageRepository
import com.example.data.network.BatteryPowerMonitor
import com.example.data.network.BatteryPowerSnapshot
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
import com.example.data.network.SpeedTestPhase
import com.example.data.network.SpeedTestProgress
import com.example.data.network.TransportType
import com.example.data.network.NetworkExportManager
import com.example.data.network.NetworkScanService
import com.example.data.network.NetworkScanResult
import com.example.data.network.AiDataAnalystService
import com.example.service.NetworkMonitorServiceController
import com.example.ui.components.CoverageHeatmapEngine
import com.example.ui.components.ZONE_ROUTE
import com.example.ui.i18n.AppStrings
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
    val triggerReason: String = "",
    val effectiveScanIntervalSec: Int = 1,
    val effectiveLocationIntervalSec: Int = 4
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
    val secondaryActionLabel: String = "",
    val hasNotificationPermission: Boolean = true
)

data class NetworkUiState(
    val telemetry: NetworkTelemetrySnapshot = NetworkTelemetrySnapshot(),
    val preferences: UserPreferences = UserPreferences(),
    val diagnostics: DiagnosticsUiState = DiagnosticsUiState(),
    val diagnosticLogs: List<DiagnosticLogEntity> = emptyList(),
    val currentLocation: GeoCoordinate? = null,
    val signalSpots: List<SignalSpotEntity> = emptyList(),
    val batterySaver: BatterySaverStatus = BatterySaverStatus(),
    val dataUsage: DataUsageSnapshot = DataUsageSnapshot(),
    val autoSwitch: AutoSwitchAlertState = AutoSwitchAlertState(),
    val quickReset: QuickResetState = QuickResetState(),
    val modemLockStatus: ModemNetworkLockStatus = ModemNetworkLockStatus(),
    val inAppLockDialog: InAppRadioLockDialogState = InAppRadioLockDialogState(),
    val isBackgroundServiceRunning: Boolean = false,
    val isNetworkScanning: Boolean = false,
    val networkScanResult: NetworkScanResult? = null,
    val isAiAnalyzing: Boolean = false,
    val aiReport: String = "",
    val signalFluctuations: List<SignalFluctuationEntity> = emptyList()
)

class NetworkViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application)
    private val database = NetworkDatabase.getInstance(application)
    private val logDao = database.diagnosticLogDao()
    private val spotDao = database.signalSpotDao()
    private val fluctuationDao = database.signalFluctuationDao()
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
    private var speedTestJob: Job? = null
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
    private val modemLockStatusState = MutableStateFlow(
        inAppNetworkLockManager.readCurrentLockStatus(AppStrings.resolveLanguage("system"))
    )
    private val inAppLockDialogState = MutableStateFlow(InAppRadioLockDialogState())

    private fun currentLang(): String = AppStrings.resolveLanguage(latestPrefsFlow.value.appLanguage)
    private fun currentStrings(): AppStrings = AppStrings.forLanguage(currentLang())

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

    private val networkScanService = NetworkScanService(application)
    private val isNetworkScanningState = MutableStateFlow(false)
    private val networkScanResultState = MutableStateFlow<NetworkScanResult?>(null)

    private val aiAnalystService = AiDataAnalystService()
    private val isAiAnalyzingState = MutableStateFlow(false)
    private val aiReportState = MutableStateFlow("")

    private data class ExtraTelemetryBundle(
        val location: GeoCoordinate?,
        val spots: List<SignalSpotEntity>,
        val battery: BatteryPowerSnapshot,
        val usage: DataUsageSnapshot,
        val autoSwitch: AutoSwitchAlertState,
        val quickReset: QuickResetState,
        val modemLockStatus: ModemNetworkLockStatus,
        val inAppLockDialog: InAppRadioLockDialogState,
        val bgServiceRunning: Boolean,
        val isScanning: Boolean,
        val scanResult: NetworkScanResult?,
        val isAiAnalyzing: Boolean,
        val aiReport: String,
        val fluctuations: List<SignalFluctuationEntity>
    )

    private val lockAndServiceFlow = combine(
        modemLockStatusState,
        inAppLockDialogState,
        NetworkMonitorServiceController.isRunning
    ) { lockStatus, lockDialog, running ->
        Triple(lockStatus, lockDialog, running)
    }

    private val scanStateFlow = combine(
        isNetworkScanningState,
        networkScanResultState
    ) { scanning, result -> scanning to result }

    private val aiStateFlow = combine(
        isAiAnalyzingState,
        aiReportState
    ) { analyzing, report -> analyzing to report }

    private val coveragePowerAndUsageFlow = combine(
        locationProvider.location,
        spotDao.observeAllSpots(),
        batteryMonitor.batteryState,
        dataUsageState,
        autoSwitchState,
        quickResetState,
        lockAndServiceFlow,
        scanStateFlow,
        aiStateFlow,
        fluctuationDao.observeRecent(100)
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val lockTriple = values[6] as Triple<ModemNetworkLockStatus, InAppRadioLockDialogState, Boolean>
        val scanPair = values[7] as Pair<Boolean, NetworkScanResult?>
        val aiPair = values[8] as Pair<Boolean, String>
        val fluctuationsList = values[9] as List<SignalFluctuationEntity>
        ExtraTelemetryBundle(
            location = values[0] as GeoCoordinate?,
            spots = values[1] as List<SignalSpotEntity>,
            battery = values[2] as BatteryPowerSnapshot,
            usage = values[3] as DataUsageSnapshot,
            autoSwitch = values[4] as AutoSwitchAlertState,
            quickReset = values[5] as QuickResetState,
            modemLockStatus = lockTriple.first,
            inAppLockDialog = lockTriple.second,
            bgServiceRunning = lockTriple.third,
            isScanning = scanPair.first,
            scanResult = scanPair.second,
            isAiAnalyzing = aiPair.first,
            aiReport = aiPair.second,
            fluctuations = fluctuationsList
        )
    }

    val uiState: StateFlow<NetworkUiState> = combine(
        telemetryMonitor.snapshot,
        prefsRepo.preferencesFlow,
        diagnosticsState,
        logDao.observeRecentLogs(),
        coveragePowerAndUsageFlow
    ) { snapshot, prefs, diag, logs, extra ->
        val batteryStatus = computeBatterySaverStatus(extra.battery, prefs)
        NetworkUiState(
            telemetry = snapshot,
            preferences = prefs,
            diagnostics = diag,
            diagnosticLogs = logs,
            currentLocation = extra.location,
            signalSpots = extra.spots,
            batterySaver = batteryStatus,
            dataUsage = extra.usage,
            autoSwitch = extra.autoSwitch,
            quickReset = extra.quickReset,
            modemLockStatus = extra.modemLockStatus,
            inAppLockDialog = extra.inAppLockDialog,
            isBackgroundServiceRunning = extra.bgServiceRunning,
            isNetworkScanning = extra.isScanning,
            networkScanResult = extra.scanResult,
            isAiAnalyzing = extra.isAiAnalyzing,
            aiReport = extra.aiReport,
            signalFluctuations = extra.fluctuations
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

        // Continuous auto-recording of signal fluctuations into Room Database
        viewModelScope.launch {
            var lastRecordedDbm: Int? = null
            var lastRecordedTime = 0L
            telemetryMonitor.snapshot.collect { snap ->
                val dbm = snap.signalDbm
                val now = System.currentTimeMillis()
                if (dbm != null) {
                    val timeDiff = now - lastRecordedTime
                    val dbmDiff = lastRecordedDbm?.let { abs(it - dbm) } ?: 999
                    // Save every 10 seconds or when dBm shifts by >= 2 dBm (at least 3 seconds apart)
                    if (timeDiff >= 10_000L || (dbmDiff >= 2 && timeDiff >= 3_000L)) {
                        lastRecordedDbm = dbm
                        lastRecordedTime = now
                        fluctuationDao.insert(
                            SignalFluctuationEntity(
                                timestampMillis = now,
                                signalDbm = dbm,
                                networkType = snap.cellularTechLabel,
                                carrierName = snap.carrierName,
                                transportType = snap.activeTransport.name,
                                source = "AUTO_MONITOR"
                            )
                        )
                    }
                }
            }
        }

        // Initialize historical data in Room DB if empty
        viewModelScope.launch {
            if (fluctuationDao.getCount() == 0) {
                seedInitialHistoricalFluctuations()
            }
        }

        viewModelScope.launch {
            var lastAppliedLang: String? = null
            combine(
                prefsRepo.preferencesFlow,
                batteryMonitor.batteryState
            ) { prefs, battery -> prefs to battery }.collect { (prefs, battery) ->
                latestPrefsFlow.value = prefs
                val resolvedLang = AppStrings.resolveLanguage(prefs.appLanguage)
                val langChanged = lastAppliedLang != resolvedLang
                lastAppliedLang = resolvedLang
                telemetryMonitor.setLanguage(resolvedLang)
                if (langChanged) {
                    modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus(resolvedLang)
                }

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
                Triple(period, network, prefs.billingCycleStartDay to prefs.appLanguage)
            }.collect { (period, network, cycleAndLang) ->
                refreshDataUsageInternal(
                    period = period,
                    network = network,
                    cycleDay = cycleAndLang.first,
                    languageCode = AppStrings.resolveLanguage(cycleAndLang.second)
                )
            }
        }

        // 1-second watchdog evaluating critical signal drop duration (>= 30s default)
        viewModelScope.launch {
            while (isActive) {
                evaluateAutoSwitchWatchdog()
                if (quickResetState.value.isDialogVisible) {
                    networkResetManager.refreshState()
                }
                delay(1000L)
            }
        }

        // React to real Android Airplane Mode transitions during Quick Network Reset
        viewModelScope.launch {
            networkResetManager.isAirplaneModeOn.collect { airplaneOn ->
                onAirplaneModeChanged(airplaneOn)
            }
        }

        // Sync home screen widgets when signal changes noticeably or every 30s while active
        viewModelScope.launch {
            telemetryMonitor.snapshot.collect { snap ->
                val prefs = latestPrefsFlow.value
                val batteryStatus = computeBatterySaverStatus(batteryMonitor.batteryState.value, prefs)
                val bgInterval = if (batteryStatus.isBatterySavingActive) 45 else maxOf(prefs.refreshIntervalSec * 5, 10)
                WidgetDataReader.saveLiveTelemetry(
                    context = getApplication(),
                    signalDbm = snap.signalDbm,
                    cellularTechLabel = snap.cellularTechLabel,
                    carrierName = snap.carrierName,
                    activeTransport = snap.activeTransport,
                    isBackgroundMonitoringActive = prefs.backgroundMonitoringEnabled && NetworkMonitorServiceController.isRunning.value,
                    isBatterySavingActive = batteryStatus.isBatterySavingActive,
                    effectiveSyncIntervalSec = bgInterval
                )

                val nowMs = System.currentTimeMillis()
                val dbmDelta = if (snap.signalDbm != null && lastWidgetSignalDbm != null) {
                    kotlin.math.abs(snap.signalDbm - lastWidgetSignalDbm!!)
                } else if (snap.signalDbm != lastWidgetSignalDbm) {
                    99
                } else 0
                val transportChanged = snap.activeTransport != lastWidgetTransport
                val dueByTime = nowMs - lastWidgetSyncMillis >= 30_000L

                if (transportChanged || (dbmDelta >= 3 && nowMs - lastWidgetSyncMillis >= 5_000L) || dueByTime) {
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

                    val strings = currentStrings()
                    val netLabel = when (snap.activeTransport) {
                        TransportType.CELLULAR -> snap.cellularTechLabel
                        TransportType.WIFI -> "Wi-Fi"
                        else -> snap.activeTransport.localizedLabel(strings)
                    }
                    spotDao.insertSpot(
                        SignalSpotEntity(
                            timestampMillis = nowMs,
                            latitude = geo.latitude,
                            longitude = geo.longitude,
                            signalDbm = snap.signalDbm,
                            signalQualityLabel = snap.signalQuality.localizedLabel(strings),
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
                    carrierName = snap.carrierName,
                    languageCode = currentLang()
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
        val initialLang = currentLang()
        quickResetState.value = quickResetState.value.copy(
            phase = NetworkResetPhase.COUNTDOWN_IN_AIRPLANE,
            countdownRemainingSec = holdSec,
            statusMessage = when (initialLang) {
                "en" -> "Airplane Mode enabled — flushing modem session (${holdSec}s)..."
                "zh" -> "已开启飞行模式 — 正在重置基带会话 (${holdSec}秒)..."
                "ru" -> "Авиарежим включён — сброс сессии модема (${holdSec}с)..."
                "hi" -> "विमान मोड सक्षम — मॉडेम सत्र रीसेट हो रहा है (${holdSec}s)..."
                "es" -> "Modo avión activado — reiniciando sesión del módem (${holdSec}s)..."
                "tr" -> "Uçak Modu etkin — modem oturumu temizleniyor (${holdSec}sn)..."
                "fr" -> "Mode avion activé — réinitialisation de la session modem (${holdSec}s)..."
                else -> "تم تفعيل وضع الطيران — جارٍ تفريغ جلسة المودم ($holdSec ثوانٍ)..."
            }
        )
        resetCountdownJob = viewModelScope.launch {
            for (rem in holdSec downTo 1) {
                val lang = currentLang()
                quickResetState.value = quickResetState.value.copy(
                    countdownRemainingSec = rem,
                    statusMessage = when (lang) {
                        "en" -> "Disconnecting stale session... wait ${rem}s"
                        "zh" -> "正在断开旧连接... 请等待 ${rem} 秒"
                        "ru" -> "Сброс старой сессии... подождите ${rem}с"
                        "hi" -> "पुराना सत्र डिस्कनेक्ट हो रहा है... ${rem}s प्रतीक्षा करें"
                        "es" -> "Desconectando sesión anterior... espera ${rem}s"
                        "tr" -> "Eski oturum kesiliyor... ${rem}sn bekleyin"
                        "fr" -> "Déconnexion de l'ancienne session... patientez ${rem}s"
                        else -> "جارٍ فصل الاتصال القديم... انتظر $rem ثوانٍ"
                    }
                )
                delay(1000L)
            }
            val doneLang = currentLang()
            quickResetState.value = quickResetState.value.copy(
                countdownRemainingSec = 0,
                statusMessage = when (doneLang) {
                    "en" -> "Countdown finished! Turn off Airplane Mode now to lock onto the strongest tower."
                    "zh" -> "倒计时结束！请立即关闭飞行模式以连接最强信号基站。"
                    "ru" -> "Отсчёт завершён! Выключите авиарежим для подключения к лучшей вышке."
                    "hi" -> "उलटी गिनती समाप्त! सबसे मज़बूत टावर से जुड़ने के लिए अभी विमान मोड बंद करें।"
                    "es" -> "¡Cuenta regresiva terminada! Desactiva el Modo avión ahora para conectarte a la mejor torre."
                    "tr" -> "Geri sayım bitti! En güçlü baz istasyonuna bağlanmak için şimdi Uçak Modunu kapatın."
                    "fr" -> "Compte à rebours terminé ! Désactivez le mode avion maintenant pour capter la meilleure antenne."
                    else -> "انتهى العد التنازلي! أوقف وضع الطيران الآن للاتصال بأقوى برج."
                }
            )
            signalNotifier.postAirplaneModeTurnOffReminder(doneLang)
        }
    }

    private fun startTowerReacquisition() {
        resetCountdownJob?.cancel()
        val startLang = currentLang()
        quickResetState.value = quickResetState.value.copy(
            phase = NetworkResetPhase.REACQUIRING_TOWER,
            statusMessage = when (startLang) {
                "en" -> "Airplane Mode off — searching for strongest tower and re-registering SIM..."
                "zh" -> "飞行模式已关闭 — 正在搜索最强基站并重新注册 SIM 卡..."
                "ru" -> "Авиарежим выключен — поиск лучшей вышки и регистрация SIM..."
                "hi" -> "विमान मोड बंद — सबसे मज़बूत टावर खोजा जा रहा है और SIM पुनः पंजीकृत हो रही है..."
                "es" -> "Modo avión desactivado — buscando la mejor torre y reregistrando la SIM..."
                "tr" -> "Uçak Modu kapalı — en güçlü baz istasyonu aranıyor ve SIM yeniden kaydediliyor..."
                "fr" -> "Mode avion désactivé — recherche de la meilleure antenne et réenregistrement SIM..."
                else -> "تم إيقاف وضع الطيران — جارٍ البحث عن أقوى برج وإعادة تسجيل الشريحة..."
            }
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
            val doneLang = currentLang()
            quickResetState.value = quickResetState.value.copy(
                phase = NetworkResetPhase.COMPLETED,
                afterDbm = finalSnap.signalDbm,
                afterTech = finalSnap.cellularTechLabel,
                afterTower = afterTower,
                statusMessage = when (doneLang) {
                    "en" -> "Network reset complete and tower connection refreshed"
                    "zh" -> "网络重置完成，基站连接已刷新"
                    "ru" -> "Сброс сети завершён, подключение к вышке обновлено"
                    "hi" -> "नेटवर्क रीसेट पूर्ण और टावर कनेक्शन रिफ़्रेश हो गया"
                    "es" -> "Reinicio de red completado y conexión con la torre actualizada"
                    "tr" -> "Ağ sıfırlama tamamlandı ve baz istasyonu bağlantısı yenilendi"
                    "fr" -> "Réinitialisation réseau terminée et connexion antenne actualisée"
                    else -> "اكتملت إعادة تعيين الشبكة وتم تحديث الاتصال بالبرج"
                }
            )
        }
    }

    private fun evaluateAutoSwitchWatchdog() {
        val prefs = latestPrefsFlow.value
        val lang = AppStrings.resolveLanguage(prefs.appLanguage)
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

        val recommendation = buildNetworkSwitchRecommendation(snap, lang)

        if (isSustainedDrop && !isSnoozed && !episodeNotified) {
            episodeNotified = true
            if (prefs.autoSwitchNotificationEnabled && dbm != null) {
                signalNotifier.postCriticalSignalNotification(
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

    private data class SwitchRecommendation(
        val target: PreferredNetworkTarget,
        val title: String,
        val reason: String,
        val secondaryLabel: String
    )

    private fun buildNetworkSwitchRecommendation(
        snap: NetworkTelemetrySnapshot,
        lang: String
    ): SwitchRecommendation {
        val tech = snap.cellularTechLabel
        val isWifiOn = try {
            wifiManager?.isWifiEnabled == true
        } catch (_: Exception) {
            false
        }
        val hasDualSim = snap.subscriptions.size > 1
        val wifiHint = if (snap.activeTransport != TransportType.WIFI && isWifiOn) {
            when (lang) {
                "en" -> " A nearby Wi-Fi connection is also available."
                "zh" -> " 附近也有可用的 Wi-Fi 网络。"
                "ru" -> " Также доступна ближайшая сеть Wi-Fi."
                "hi" -> " पास में एक Wi-Fi कनेक्शन भी उपलब्ध है।"
                "es" -> " También hay una conexión Wi-Fi cercana disponible."
                "tr" -> " Yakında kullanılabilir bir Wi-Fi bağlantısı da var."
                "fr" -> " Une connexion Wi-Fi à proximité est également disponible."
                else -> " كما يتوفر اتصال Wi-Fi قريب."
            }
        } else if (snap.activeTransport != TransportType.WIFI) {
            when (lang) {
                "en" -> " Or enable Wi-Fi if available."
                "zh" -> " 或在可用时启用 Wi-Fi。"
                "ru" -> " Или включите Wi-Fi при наличии."
                "hi" -> " या उपलब्ध होने पर Wi-Fi सक्षम करें।"
                "es" -> " O activa el Wi-Fi si está disponible."
                "tr" -> " Veya mümkünse Wi-Fi'ı etkinleştirin."
                "fr" -> " Ou activez le Wi-Fi si disponible."
                else -> " أو فعّل Wi-Fi إذا كان متاحاً."
            }
        } else {
            ""
        }
        val simHint = if (hasDualSim) {
            when (lang) {
                "en" -> " Or try switching to the secondary SIM."
                "zh" -> " 或尝试切换到另一张 SIM 卡。"
                "ru" -> " Или попробуйте переключиться на вторую SIM."
                "hi" -> " या द्वितीयक SIM पर स्विच करने का प्रयास करें।"
                "es" -> " O prueba a cambiar a la segunda SIM."
                "tr" -> " Veya ikinci SIM'e geçmeyi deneyin."
                "fr" -> " Ou essayez de basculer sur la carte SIM secondaire."
                else -> " أو جرّب التبديل للشريحة الأخرى."
            }
        } else ""

        val secondaryLabel = if (isWifiOn) {
            when (lang) {
                "en" -> "Switch to Wi-Fi"
                "zh" -> "切换到 Wi-Fi"
                "ru" -> "Переключить на Wi-Fi"
                "hi" -> "Wi-Fi पर स्विच करें"
                "es" -> "Cambiar a Wi-Fi"
                "tr" -> "Wi-Fi'a Geç"
                "fr" -> "Passer au Wi-Fi"
                else -> "التبديل لـ Wi-Fi"
            }
        } else {
            when (lang) {
                "en" -> "Internet Panel"
                "zh" -> "网络面板"
                "ru" -> "Панель сети"
                "hi" -> "इंटरनेट पैनल"
                "es" -> "Panel de Internet"
                "tr" -> "İnternet Paneli"
                "fr" -> "Panneau Internet"
                else -> "لوحة الاتصال"
            }
        }

        return when {
            tech.contains("5G", ignoreCase = true) -> SwitchRecommendation(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                title = when (lang) {
                    "en" -> "Critical 5G Signal Drop — Switch to 4G Only"
                    "zh" -> "5G 信号严重下降 — 建议切换仅 4G"
                    "ru" -> "Слабый сигнал 5G — рекомендуется 4G"
                    "hi" -> "गंभीर 5G सिग्नल गिरावट — केवल 4G पर स्विच करें"
                    "es" -> "Caída crítica de señal 5G — cambia a solo 4G"
                    "tr" -> "Kritik 5G Sinyal Düşüşü — Yalnızca 4G'ye Geç"
                    "fr" -> "Chute critique du signal 5G — passer en 4G uniquement"
                    else -> "ضعف حرج في إشارة 5G — يُنصح بـ 4G فقط"
                },
                reason = when (lang) {
                    "en" -> "$tech signal keeps dropping; locking to 4G LTE Only provides wider coverage and steadier throughput.$wifiHint"
                    "zh" -> "$tech 信号持续走低；锁定仅 4G LTE 可获得更广覆盖与更高稳定性。$wifiHint"
                    "ru" -> "Сигнал $tech падает; переход на 4G LTE обеспечит более широкое покрытие и стабильность.$wifiHint"
                    "hi" -> "$tech सिग्नल लगातार गिर रहा है; केवल 4G LTE पर लॉक करने से व्यापक कवरेज और स्थिर गति मिलती है।$wifiHint"
                    "es" -> "La señal $tech sigue cayendo; fijar solo 4G LTE ofrece mayor cobertura y estabilidad.$wifiHint"
                    "tr" -> "$tech sinyali düşmeye devam ediyor; yalnızca 4G LTE kilidi daha geniş kapsama ve kararlılık sağlar.$wifiHint"
                    "fr" -> "Le signal $tech continue de chuter ; le verrouillage en 4G LTE offre une couverture plus large et plus stable.$wifiHint"
                    else -> "استمرت إشارة $tech في الهبوط؛ التبديل إلى 4G LTE فقط يوفر تغطية أوسع وثباتاً أفضل للاتصال.$wifiHint"
                },
                secondaryLabel = secondaryLabel
            )
            tech.contains("4G", ignoreCase = true) || tech.contains("LTE", ignoreCase = true) -> SwitchRecommendation(
                target = PreferredNetworkTarget.WCDMA_3G,
                title = when (lang) {
                    "en" -> "Weak 4G LTE Signal — Try 3G or Wi-Fi"
                    "zh" -> "4G LTE 信号偏弱 — 尝试 3G 或 Wi-Fi"
                    "ru" -> "Слабый 4G LTE — попробуйте 3G или Wi-Fi"
                    "hi" -> "कमज़ोर 4G LTE सिग्नल — 3G या Wi-Fi आज़माएं"
                    "es" -> "Señal 4G LTE débil — prueba 3G o Wi-Fi"
                    "tr" -> "Zayıf 4G LTE Sinyali — 3G veya Wi-Fi Deneyin"
                    "fr" -> "Signal 4G LTE faible — essayez la 3G ou le Wi-Fi"
                    else -> "إشارة 4G LTE ضعيفة — جرب 3G أو Wi-Fi"
                },
                reason = when (lang) {
                    "en" -> "Current 4G coverage is unstable; falling back to 3G/HSPA$simHint may improve voice and data reliability.$wifiHint"
                    "zh" -> "当前 4G 覆盖不稳定；切回 3G/HSPA$simHint 有助于提升通话与数据稳定性。$wifiHint"
                    "ru" -> "Текущее покрытие 4G нестабильно; переход на 3G/HSPA$simHint может улучшить связь и интернет.$wifiHint"
                    "hi" -> "वर्तमान 4G कवरेज अस्थिर है; 3G/HSPA पर वापस जाने$simHint से कॉल और डेटा विश्वसनीयता बेहतर हो सकती है।$wifiHint"
                    "es" -> "La cobertura 4G actual es inestable; pasar a 3G/HSPA$simHint puede mejorar la fiabilidad.$wifiHint"
                    "tr" -> "Mevcut 4G kapsama alanı kararsız; 3G/HSPA moduna geçmek$simHint ses ve veri kararlılığını artırabilir.$wifiHint"
                    "fr" -> "La couverture 4G actuelle est instable ; passer en 3G/HSPA$simHint peut améliorer la fiabilité.$wifiHint"
                    else -> "تغطية 4G الحالية غير مستقرة؛ التحويل إلى 3G/HSPA$simHint قد يحسّن استقرار الصوت والبيانات.$wifiHint"
                },
                secondaryLabel = secondaryLabel
            )
            else -> SwitchRecommendation(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                title = when (lang) {
                    "en" -> "Critical Cellular Signal Drop"
                    "zh" -> "蜂窝信号严重衰减"
                    "ru" -> "Критическое снижение сотового сигнала"
                    "hi" -> "गंभीर सेल्युलर सिग्नल गिरावट"
                    "es" -> "Caída crítica de señal celular"
                    "tr" -> "Kritik Hücresel Sinyal Düşüşü"
                    "fr" -> "Chute critique du signal cellulaire"
                    else -> "انخفاض حرج في قوة الإشارة الخلوية"
                },
                reason = when (lang) {
                    "en" -> "Current signal ($tech) is very weak; locking 4G LTE or refreshing the radio session is recommended.$wifiHint"
                    "zh" -> "当前信号 ($tech) 极弱；建议锁定 4G LTE 或刷新射频连接。$wifiHint"
                    "ru" -> "Текущий сигнал ($tech) очень слабый; рекомендуется выбрать 4G LTE или обновить подключение.$wifiHint"
                    "hi" -> "वर्तमान सिग्नल ($tech) बहुत कमज़ोर है; 4G LTE लॉक करने या रेडियो सत्र रिफ़्रेश करने की अनुशंसा की जाती है।$wifiHint"
                    "es" -> "La señal actual ($tech) es muy débil; se recomienda fijar 4G LTE o reiniciar la sesión de radio.$wifiHint"
                    "tr" -> "Mevcut sinyal ($tech) çok zayıf; 4G LTE kilidi veya radyo oturumunu yenileme önerilir.$wifiHint"
                    "fr" -> "Le signal actuel ($tech) est très faible ; il est conseillé de verrouiller la 4G LTE ou d'actualiser la radio.$wifiHint"
                    else -> "الإشارة الحالية ($tech) ضعيفة جداً؛ يُنصح بقفل وضع 4G LTE أو تنشيط الاتصال.$wifiHint"
                },
                secondaryLabel = secondaryLabel
            )
        }
    }

    private fun refreshDataUsageInternal(
        period: DataUsagePeriod = selectedUsagePeriod.value,
        network: DataUsageNetworkFilter = selectedUsageNetwork.value,
        cycleDay: Int = uiState.value.preferences.billingCycleStartDay,
        languageCode: String = currentLang()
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
                billingCycleStartDay = cycleDay,
                languageCode = languageCode
            )
            dataUsageState.value = result
        }
    }

    private fun computeBatterySaverStatus(
        battery: BatteryPowerSnapshot,
        prefs: UserPreferences
    ): BatterySaverStatus {
        val lang = AppStrings.resolveLanguage(prefs.appLanguage)
        val isLowLevel = !battery.isCharging && battery.batteryPercent <= prefs.lowBatteryThresholdPercent
        val autoTriggered = prefs.autoBatterySaverEnabled && (isLowLevel || battery.isSystemPowerSaveMode)
        val isActive = prefs.forceBatterySaverMode || autoTriggered

        val reason = when {
            prefs.forceBatterySaverMode -> when (lang) {
                "en" -> "Always active (manual)"
                "zh" -> "始终启用 (手动)"
                "ru" -> "Всегда включена (вручную)"
                "hi" -> "हमेशा सक्रिय (मैनुअल)"
                "es" -> "Siempre activo (manual)"
                "tr" -> "Her zaman etkin (manuel)"
                "fr" -> "Toujours actif (manuel)"
                else -> "تفعيل يدوي دائم"
            }
            autoTriggered && battery.isSystemPowerSaveMode -> when (lang) {
                "en" -> "Active via system Battery Saver"
                "zh" -> "由系统省电模式触发"
                "ru" -> "Активна через системный режим"
                "hi" -> "सिस्टम बैटरी सेवर द्वारा सक्रिय"
                "es" -> "Activo mediante Ahorro de batería del sistema"
                "tr" -> "Sistem Pil Tasarrufu üzerinden etkin"
                "fr" -> "Actif via l'économiseur de batterie système"
                else -> "مفعّل عبر موفر طاقة النظام"
            }
            autoTriggered && isLowLevel -> when (lang) {
                "en" -> "Low battery (${battery.batteryPercent}%)"
                "zh" -> "低电量 (${battery.batteryPercent}%)"
                "ru" -> "Низкий заряд (${battery.batteryPercent}%)"
                "hi" -> "कम बैटरी (${battery.batteryPercent}%)"
                "es" -> "Batería baja (${battery.batteryPercent}%)"
                "tr" -> "Düşük pil (${battery.batteryPercent}%)"
                "fr" -> "Batterie faible (${battery.batteryPercent}%)"
                else -> "بطارية منخفضة (${battery.batteryPercent}%)"
            }
            battery.isCharging -> when (lang) {
                "en" -> "Charging (${battery.batteryPercent}%)"
                "zh" -> "充电中 (${battery.batteryPercent}%)"
                "ru" -> "Заряжается (${battery.batteryPercent}%)"
                "hi" -> "चार्ज हो रहा है (${battery.batteryPercent}%)"
                "es" -> "Cargando (${battery.batteryPercent}%)"
                "tr" -> "Şarj oluyor (${battery.batteryPercent}%)"
                "fr" -> "En charge (${battery.batteryPercent}%)"
                else -> "متصل بالشاحن (${battery.batteryPercent}%)"
            }
            else -> when (lang) {
                "en" -> "Standard mode (${battery.batteryPercent}%)"
                "zh" -> "标准模式 (${battery.batteryPercent}%)"
                "ru" -> "Стандартный режим (${battery.batteryPercent}%)"
                "hi" -> "मानक मोड (${battery.batteryPercent}%)"
                "es" -> "Modo estándar (${battery.batteryPercent}%)"
                "tr" -> "Standart mod (${battery.batteryPercent}%)"
                "fr" -> "Mode standard (${battery.batteryPercent}%)"
                else -> "الوضع القياسي (${battery.batteryPercent}%)"
            }
        }

        val scanSec = if (isActive) maxOf(prefs.refreshIntervalSec * 5, 10) else prefs.refreshIntervalSec
        val locSec = if (isActive) 30 else 4

        return BatterySaverStatus(
            batteryPercent = battery.batteryPercent,
            isCharging = battery.isCharging,
            isSystemPowerSaveMode = battery.isSystemPowerSaveMode,
            isBatterySavingActive = isActive,
            triggerReason = reason,
            effectiveScanIntervalSec = scanSec,
            effectiveLocationIntervalSec = locSec
        )
    }

    fun onPermissionsUpdated() {
        telemetryMonitor.refreshNow()
        locationProvider.startOrRefresh()
        refreshDataUsageInternal()
        modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus(currentLang())
        if (latestPrefsFlow.value.backgroundMonitoringEnabled && !NetworkMonitorServiceController.isRunning.value) {
            NetworkMonitorServiceController.start(getApplication())
        }
    }

    fun refreshNow() {
        telemetryMonitor.refreshNow()
        locationProvider.startOrRefresh()
        refreshDataUsageInternal()
        modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus(currentLang())
    }

    fun runNetworkScan() {
        if (isNetworkScanningState.value) return
        val lang = currentLang()
        viewModelScope.launch {
            isNetworkScanningState.value = true
            val result = networkScanService.performScan(lang)
            networkScanResultState.value = result
            isNetworkScanningState.value = false
        }
    }

    fun runAiDataAnalysis() {
        if (isAiAnalyzingState.value) return
        viewModelScope.launch {
            isAiAnalyzingState.value = true
            val prefs = uiState.value.preferences
            val lang = AppStrings.resolveLanguage(prefs.appLanguage)
            val s = AppStrings.forLanguage(lang)
            val providerLabel = if (prefs.aiProvider.equals("openrouter", ignoreCase = true)) {
                "OpenRouter API (${prefs.openRouterModel})"
            } else {
                "Google Gemini AI"
            }
            aiReportState.value = "$providerLabel — ${s.aiConnectingMsg}"
            val snap = telemetryMonitor.snapshot.value
            val logs = logDao.observeRecentLogs().firstOrNull().orEmpty()
            val logsSummary = logs.take(5).joinToString("\n") { log ->
                when (lang) {
                    "en" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "Success" else "Failed"}, Latency ${log.tcpLatencyMs ?: "--"}ms"
                    "zh" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "成功" else "失败"}，延迟 ${log.tcpLatencyMs ?: "--"}ms"
                    "ru" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "Успешно" else "Ошибка"}, задержка ${log.tcpLatencyMs ?: "--"}ms"
                    "hi" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "सफल" else "विफल"}, लेटेंसी ${log.tcpLatencyMs ?: "--"}ms"
                    "es" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "Éxito" else "Fallo"}, latencia ${log.tcpLatencyMs ?: "--"}ms"
                    "tr" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "Başarılı" else "Başarısız"}, gecikme ${log.tcpLatencyMs ?: "--"}ms"
                    "fr" -> "- ${log.pathType} (${log.networkType}): ${if (log.isSuccess) "Réussi" else "Échec"}, latence ${log.tcpLatencyMs ?: "--"}ms"
                    else -> "- ${log.pathType} (${log.networkType}): نسبة النجاح ${if (log.isSuccess) "ناجح" else "فشل"}، الكمون ${log.tcpLatencyMs ?: "--"}ms"
                }
            }.ifBlank {
                when (lang) {
                    "en" -> "No recent diagnostic logs recorded."
                    "zh" -> "暂无近期诊断日志。"
                    "ru" -> "Нет недавних журналов диагностики."
                    "hi" -> "हाल का कोई डायग्नोस्टिक लॉग दर्ज नहीं है।"
                    "es" -> "No hay registros de diagnóstico recientes."
                    "tr" -> "Yakın tarihli tanılama kaydı yok."
                    "fr" -> "Aucun journal de diagnostic récent enregistré."
                    else -> "لا توجد سجلات تشخيص سابقة حديثة."
                }
            }

            aiAnalystService.analyzeNetworkDataStream(
                telemetry = snap,
                recentLogsSummary = logsSummary,
                provider = prefs.aiProvider,
                customOpenRouterApiKey = prefs.openRouterApiKey,
                openRouterModel = prefs.openRouterModel,
                languageCode = lang
            ).collect { chunk ->
                aiReportState.value = chunk
            }
            isAiAnalyzingState.value = false
        }
    }

    fun setAiProvider(provider: String) {
        viewModelScope.launch { prefsRepo.setAiProvider(provider) }
    }

    fun setOpenRouterApiKey(key: String) {
        viewModelScope.launch { prefsRepo.setOpenRouterApiKey(key) }
    }

    fun setOpenRouterModel(model: String) {
        viewModelScope.launch { prefsRepo.setOpenRouterModel(model) }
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
        val lang = currentLang()
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = true,
                progressMessage = AppStrings.forLanguage(lang).diagRunningDefault
            )
            val result = diagnosticsRunner.runStandardDiagnostics(host, lang) { step ->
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
        val lang = currentLang()
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsState.value.copy(
                isRunning = true,
                progressMessage = when (lang) {
                    "en" -> "Preparing direct cellular route diagnostics..."
                    "zh" -> "正在准备蜂窝移动直连诊断..."
                    "ru" -> "Подготовка прямой диагностики через сотовую сеть..."
                    "hi" -> "सीधे सेल्युलर मार्ग डायग्नोस्टिक्स की तैयारी हो रही है..."
                    "es" -> "Preparando diagnóstico directo por ruta celular..."
                    "tr" -> "Doğrudan hücresel yol tanılaması hazırlanıyor..."
                    "fr" -> "Préparation du diagnostic direct par route cellulaire..."
                    else -> "تجهيز الفحص المباشر عبر بيانات الجوال..."
                }
            )
            val result = diagnosticsRunner.runCellularPathDiagnostics(host, lang) { step ->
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
        val lang = currentLang()
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            val result = speedTestRunner.runSpeedTest(
                downloadSizeMb = sizeMb,
                languageCode = lang
            ) { progress ->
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
        val lang = currentLang()
        diagnosticsState.value = diagnosticsState.value.copy(
            speedTest = SpeedTestProgress(
                phase = SpeedTestPhase.IDLE,
                statusMessage = when (lang) {
                    "en" -> "Speed test stopped"
                    "zh" -> "测速已停止"
                    "ru" -> "Тест скорости остановлен"
                    "hi" -> "स्पीड टेस्ट रोका गया"
                    "es" -> "Prueba de velocidad detenida"
                    "tr" -> "Hız testi durduruldu"
                    "fr" -> "Test de débit arrêté"
                    else -> "تم إيقاف اختبار السرعة"
                }
            )
        )
    }

    private suspend fun saveSpeedTestToDb(result: SpeedTestProgress) {
        val snap = uiState.value.telemetry
        val strings = currentStrings()
        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.localizedLabel(strings)
        }
        logDao.insertLog(
            DiagnosticLogEntity(
                timestampMillis = result.timestampMillis,
                targetHost = result.serverLabel,
                pathType = strings.speedTestTitle,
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
        val strings = currentStrings()
        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.localizedLabel(strings)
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
        val strings = currentStrings()
        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.localizedLabel(strings)
        }
        viewModelScope.launch {
            spotDao.insertSpot(
                SignalSpotEntity(
                    timestampMillis = System.currentTimeMillis(),
                    latitude = latitude,
                    longitude = longitude,
                    signalDbm = snap.signalDbm,
                    signalQualityLabel = snap.signalQuality.localizedLabel(strings),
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
        val strings = currentStrings()
        val nowMs = System.currentTimeMillis()
        lastRouteSampleLat = latitude
        lastRouteSampleLon = longitude
        lastRouteSampleTimeMs = nowMs
        lastRouteSampleDbm = snap.signalDbm

        val netLabel = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.localizedLabel(strings)
        }
        viewModelScope.launch {
            spotDao.insertSpot(
                SignalSpotEntity(
                    timestampMillis = nowMs,
                    latitude = latitude,
                    longitude = longitude,
                    signalDbm = snap.signalDbm,
                    signalQualityLabel = snap.signalQuality.localizedLabel(strings),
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
                carrierName = snap.carrierName,
                languageCode = currentLang()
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
        val lang = currentLang()
        when (val outcome = inAppNetworkLockManager.applyNetworkModeInApp(target, lang)) {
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
        modemLockStatusState.value = inAppNetworkLockManager.readCurrentLockStatus(currentLang())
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
                exporter.shareFile(file, currentStrings().settingsExportLogsBtn)
            }
        }
    }

    fun exportSignalCoverageSpotsReport() {
        viewModelScope.launch {
            val spots = uiState.value.signalSpots
            val exporter = NetworkExportManager(getApplication())
            val file = exporter.exportSignalSpotsToCsv(spots)
            if (file != null) {
                exporter.shareFile(file, currentStrings().settingsExportSpotsBtn)
            }
        }
    }

    fun recordCurrentSignalSnapshotToDb(note: String = "") {
        viewModelScope.launch {
            val snap = telemetryMonitor.snapshot.value
            val dbm = snap.signalDbm ?: -85
            val now = System.currentTimeMillis()
            val manualNote = when (currentLang()) {
                "en" -> "Manual user log"
                "zh" -> "用户手动记录"
                "ru" -> "Ручная запись"
                "hi" -> "मैनुअल उपयोगकर्ता लॉग"
                "es" -> "Registro manual del usuario"
                "tr" -> "Manuel kullanıcı kaydı"
                "fr" -> "Enregistrement manuel utilisateur"
                else -> "تسجيل يدوي بواسطة المستخدم"
            }
            fluctuationDao.insert(
                SignalFluctuationEntity(
                    timestampMillis = now,
                    signalDbm = dbm,
                    networkType = snap.cellularTechLabel,
                    carrierName = snap.carrierName,
                    transportType = snap.activeTransport.name,
                    source = "AUTO_MONITOR",
                    note = note.ifBlank { manualNote }
                )
            )
        }
    }

    fun seedSampleFluctuations() {
        viewModelScope.launch {
            seedInitialHistoricalFluctuations()
        }
    }

    fun pruneOldFluctuations() {
        viewModelScope.launch {
            fluctuationDao.pruneOldRecords()
        }
    }

    private suspend fun seedInitialHistoricalFluctuations() {
        val now = System.currentTimeMillis()
        val snap = telemetryMonitor.snapshot.value
        val carrier = snap.carrierName.ifBlank { "Vodafone EG" }
        val tech = snap.cellularTechLabel.ifBlank { "5G NR" }
        val baseDbm = snap.signalDbm ?: -82

        val samples = mutableListOf<SignalFluctuationEntity>()
        // 25 samples over the past 2 hours
        val offsets = listOf(
            0, 3, -4, 6, 2, -7, -12, -8, -2, 5, 8, 3, -5, -15, -22, -18, -10, -3, 2, 6, 9, 4, -2, -6, 1
        )
        val stepMs = 5 * 60 * 1000L // every 5 minutes

        offsets.forEachIndexed { index, delta ->
            val ts = now - (offsets.size - 1 - index) * stepMs
            val dbm = (baseDbm + delta).coerceIn(-125, -60)
            val source = when {
                index % 6 == 0 -> "DIAGNOSTIC"
                index % 5 == 0 -> "FIELD_SURVEY"
                else -> "AUTO_MONITOR"
            }
            samples.add(
                SignalFluctuationEntity(
                    timestampMillis = ts,
                    signalDbm = dbm,
                    networkType = if (dbm < -105) "4G LTE" else tech,
                    carrierName = carrier,
                    transportType = "CELLULAR",
                    source = source
                )
            )
        }
        fluctuationDao.insertAll(samples)
    }

    override fun onCleared() {
        super.onCleared()
        telemetryMonitor.stop()
        locationProvider.stop()
        batteryMonitor.stop()
        networkResetManager.stop()
    }
}
