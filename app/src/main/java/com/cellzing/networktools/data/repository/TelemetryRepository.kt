package com.cellzing.networktools.data.repository

import android.content.Context
import android.net.wifi.WifiManager
import com.cellzing.networktools.data.local.UserPreferences
import com.cellzing.networktools.data.network.AmbientLightSensorMonitor
import com.cellzing.networktools.data.network.AppDataUsageRepository
import com.cellzing.networktools.data.network.BatteryPowerMonitor
import com.cellzing.networktools.data.network.BatteryPowerSnapshot
import com.cellzing.networktools.data.network.BatterySaverPolicy
import com.cellzing.networktools.data.network.DataUsageNetworkFilter
import com.cellzing.networktools.data.network.DataUsagePeriod
import com.cellzing.networktools.data.network.DataUsageSnapshot
import com.cellzing.networktools.data.network.DeviceLocationProvider
import com.cellzing.networktools.data.network.GeoCoordinate
import com.cellzing.networktools.data.network.InAppLockOutcome
import com.cellzing.networktools.data.network.InAppNetworkLockManager
import com.cellzing.networktools.data.network.ModemNetworkLockStatus
import com.cellzing.networktools.data.network.NetworkResetManager
import com.cellzing.networktools.data.network.NetworkTelemetryMonitor
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import com.cellzing.networktools.data.network.SignalAlertNotifier
import com.cellzing.networktools.data.network.SunlightContrastStatus
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.service.NetworkMonitorServiceController
import com.cellzing.networktools.ui.BatterySaverStatus
import com.cellzing.networktools.ui.i18n.AppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

data class SwitchRecommendation(
    val target: PreferredNetworkTarget,
    val title: String,
    val reason: String,
    val secondaryLabel: String
)

class TelemetryRepository(
    context: Context,
    scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val telemetryMonitor = NetworkTelemetryMonitor(appContext, scope)
    private val locationProvider = DeviceLocationProvider(appContext)
    private val batteryMonitor = BatteryPowerMonitor(appContext)
    private val dataUsageRepo = AppDataUsageRepository(appContext)
    private val signalNotifier = SignalAlertNotifier(appContext)
    private val networkResetManager = NetworkResetManager(appContext)
    private val inAppNetworkLockManager = InAppNetworkLockManager(appContext)
    private val ambientLightMonitor = AmbientLightSensorMonitor(appContext, scope)
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    val telemetrySnapshot: StateFlow<NetworkTelemetrySnapshot> = telemetryMonitor.snapshot
    val location: StateFlow<GeoCoordinate?> = locationProvider.location
    val batteryState: StateFlow<BatteryPowerSnapshot> = batteryMonitor.batteryState
    val ambientLightStatus: StateFlow<SunlightContrastStatus> = ambientLightMonitor.status
    val isAirplaneModeOn: StateFlow<Boolean> = networkResetManager.isAirplaneModeOn

    fun startAll() {
        telemetryMonitor.start(intervalSec = 1)
        locationProvider.startOrRefresh()
        batteryMonitor.start()
        networkResetManager.start()
        ambientLightMonitor.start()
    }

    fun stopAll() {
        telemetryMonitor.stop()
        locationProvider.stop()
        batteryMonitor.stop()
        networkResetManager.stop()
        ambientLightMonitor.stop()
    }

    fun refreshAll() {
        telemetryMonitor.refreshNow()
        locationProvider.startOrRefresh()
    }

    fun refreshTelemetryNow() {
        telemetryMonitor.refreshNow()
    }

    fun refreshLocationNow() {
        locationProvider.startOrRefresh()
    }

    fun updateTelemetryInterval(intervalSec: Int) {
        telemetryMonitor.updateInterval(intervalSec)
    }

    fun setLowPowerMode(isBatterySavingActive: Boolean) {
        telemetryMonitor.setBatterySaverMode(isBatterySavingActive)
        locationProvider.setLowPowerMode(isBatterySavingActive)
    }

    fun updateSunlightConfig(mode: String, thresholdLux: Float) {
        ambientLightMonitor.updateConfig(mode = mode, thresholdLux = thresholdLux)
    }

    fun simulateAmbientLux(lux: Float?) {
        ambientLightMonitor.simulateLux(lux)
    }

    fun hasNotificationPermission(): Boolean = signalNotifier.hasNotificationPermission()

    fun dismissSignalNotification() {
        signalNotifier.dismissNotification()
    }

    fun postCriticalSignalNotification(
        signalDbm: Int,
        elapsedSeconds: Int,
        recommendedTarget: PreferredNetworkTarget,
        recommendationReason: String,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        languageCode: String
    ) {
        signalNotifier.postCriticalSignalNotification(
            signalDbm = signalDbm,
            elapsedSeconds = elapsedSeconds,
            recommendedTarget = recommendedTarget,
            recommendationReason = recommendationReason,
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
            languageCode = languageCode
        )
    }

    fun playPocketAlertTest(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        signalNotifier.playPocketAlertTest(
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled
        )
    }

    fun postAirplaneModeTurnOffReminder(languageCode: String) {
        signalNotifier.postAirplaneModeTurnOffReminder(languageCode = languageCode)
    }

    fun dismissAirplaneReminder() {
        signalNotifier.dismissAirplaneReminder()
    }

    fun refreshAirplaneResetState(): Boolean = networkResetManager.refreshState()

    fun triggerConnectivityRevalidation(): Boolean = networkResetManager.triggerConnectivityRevalidation()

    fun readCurrentLockStatus(languageCode: String = "en"): ModemNetworkLockStatus =
        inAppNetworkLockManager.readCurrentLockStatus(languageCode)

    fun applyNetworkModeInApp(
        target: PreferredNetworkTarget,
        languageCode: String
    ): InAppLockOutcome = inAppNetworkLockManager.applyNetworkModeInApp(target, languageCode = languageCode)

    suspend fun loadUsageSnapshot(
        period: DataUsagePeriod,
        networkFilter: DataUsageNetworkFilter,
        billingCycleStartDay: Int,
        languageCode: String
    ): DataUsageSnapshot = dataUsageRepo.loadUsageSnapshot(
        period = period,
        networkFilter = networkFilter,
        billingCycleStartDay = billingCycleStartDay,
        languageCode = languageCode
    )

    fun syncBackgroundMonitoringService(enabled: Boolean) {
        if (enabled && !NetworkMonitorServiceController.isRunning.value) {
            NetworkMonitorServiceController.start(appContext)
        } else if (!enabled && NetworkMonitorServiceController.isRunning.value) {
            NetworkMonitorServiceController.stop(appContext)
        }
    }

    fun computeBatterySaverStatus(
        battery: BatteryPowerSnapshot,
        prefs: UserPreferences
    ): BatterySaverStatus {
        val lang = AppStrings.resolveLanguage(prefs.appLanguage)
        val isLowLevel = !battery.isCharging && battery.batteryPercent <= prefs.lowBatteryThresholdPercent
        val autoTriggered = prefs.autoBatterySaverEnabled && (isLowLevel || battery.isSystemPowerSaveMode)
        val isActive = BatterySaverPolicy.isBatterySaverActive(
            battery = battery,
            autoEnabled = prefs.autoBatterySaverEnabled,
            lowBatteryThresholdPercent = prefs.lowBatteryThresholdPercent,
            forceMode = prefs.forceBatterySaverMode
        )

        val reason = when {
            prefs.forceBatterySaverMode -> when (lang) {
                "ar" -> "تفعيل يدوي دائم"
                "zh" -> "手动常开"
                "ru" -> "Принудительно вручную"
                else -> "Forced manually"
            }
            autoTriggered && battery.isSystemPowerSaveMode -> when (lang) {
                "ar" -> "مفعّل عبر موفر طاقة النظام"
                "zh" -> "由系统省电模式触发"
                "ru" -> "Включено системным режимом экономии"
                else -> "System Power Saver active"
            }
            autoTriggered && isLowLevel -> when (lang) {
                "ar" -> "بطارية منخفضة (${battery.batteryPercent}%)"
                "zh" -> "电量低于阈值 (${battery.batteryPercent}%)"
                "ru" -> "Низкий заряд (${battery.batteryPercent}%)"
                else -> "Low battery (${battery.batteryPercent}%)"
            }
            battery.isCharging -> when (lang) {
                "ar" -> "متصل بالشاحن (${battery.batteryPercent}%)"
                "zh" -> "正在充电 (${battery.batteryPercent}%)"
                "ru" -> "Зарядка (${battery.batteryPercent}%)"
                else -> "Charging (${battery.batteryPercent}%)"
            }
            else -> when (lang) {
                "ar" -> "الوضع القياسي (${battery.batteryPercent}%)"
                "zh" -> "标准模式 (${battery.batteryPercent}%)"
                "ru" -> "Стандартный режим (${battery.batteryPercent}%)"
                else -> "Standard mode (${battery.batteryPercent}%)"
            }
        }

        return BatterySaverStatus(
            batteryPercent = battery.batteryPercent,
            isCharging = battery.isCharging,
            isSystemPowerSaveMode = battery.isSystemPowerSaveMode,
            isBatterySavingActive = isActive,
            triggerReason = reason,
            effectiveScanIntervalSec = BatterySaverPolicy.effectiveForegroundScanIntervalSec(prefs.refreshIntervalSec, isActive),
            effectiveLocationIntervalSec = BatterySaverPolicy.effectiveLocationIntervalSec(isActive),
            effectiveBackgroundSyncIntervalSec = BatterySaverPolicy.effectiveBackgroundSyncIntervalSec(prefs.refreshIntervalSec, isActive)
        )
    }

    fun buildNetworkSwitchRecommendation(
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
                "ar" -> " كما يتوفر اتصال Wi-Fi قريب."
                "zh" -> " 附近有可用的 Wi-Fi 网络。"
                "ru" -> " Рядом также доступен Wi-Fi."
                else -> " A nearby Wi-Fi network is also available."
            }
        } else if (snap.activeTransport != TransportType.WIFI) {
            when (lang) {
                "ar" -> " أو فعّل Wi-Fi إذا كان متاحاً."
                "zh" -> " 或在可用时启用 Wi-Fi。"
                "ru" -> " Или включите Wi-Fi, если он доступен."
                else -> " Or enable Wi-Fi if available."
            }
        } else {
            ""
        }
        val simHint = if (hasDualSim) {
            when (lang) {
                "ar" -> " أو جرّب التبديل للشريحة الأخرى."
                "zh" -> " 或尝试切换至另一张 SIM 卡。"
                "ru" -> " Или попробуйте переключиться на другую SIM."
                else -> " Or try switching to your other SIM."
            }
        } else ""

        val secondary = if (isWifiOn) {
            when (lang) {
                "ar" -> "التبديل لـ Wi-Fi"
                "zh" -> "切换至 Wi-Fi"
                "ru" -> "Перейти на Wi-Fi"
                else -> "Switch to Wi-Fi"
            }
        } else {
            when (lang) {
                "ar" -> "لوحة الاتصال"
                "zh" -> "网络面板"
                "ru" -> "Панель сети"
                else -> "Internet Panel"
            }
        }

        return when {
            tech.contains("5G", ignoreCase = true) -> SwitchRecommendation(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                title = when (lang) {
                    "ar" -> "ضعف حرج في إشارة 5G — يُنصح بـ 4G فقط"
                    "zh" -> "5G 信号严重偏弱 — 建议锁定仅 4G"
                    "ru" -> "Критический спад 5G — рекомендуется только 4G"
                    else -> "Critical 5G signal drop — 4G Only recommended"
                },
                reason = when (lang) {
                    "ar" -> "استمرت إشارة $tech في الهبوط؛ التبديل إلى 4G LTE فقط يوفر تغطية أوسع وثباتاً أفضل للاتصال.$wifiHint"
                    "zh" -> "$tech 信号持续下降；切换至仅 4G LTE 可获得更广覆盖和更稳连接。$wifiHint"
                    "ru" -> "Сигнал $tech падает; переход на 4G LTE обеспечит более широкое и стабильное покрытие.$wifiHint"
                    else -> "$tech signal keeps dropping; switching to 4G LTE Only provides wider coverage and better stability.$wifiHint"
                },
                secondaryLabel = secondary
            )
            tech.contains("4G", ignoreCase = true) || tech.contains("LTE", ignoreCase = true) -> SwitchRecommendation(
                target = PreferredNetworkTarget.WCDMA_3G,
                title = when (lang) {
                    "ar" -> "إشارة 4G LTE ضعيفة — جرب 3G أو Wi-Fi"
                    "zh" -> "4G LTE 信号较弱 — 请尝试 3G 或 Wi-Fi"
                    "ru" -> "Слабый сигнал 4G LTE — попробуйте 3G или Wi-Fi"
                    else -> "Weak 4G LTE signal — try 3G or Wi-Fi"
                },
                reason = when (lang) {
                    "ar" -> "تغطية 4G الحالية غير مستقرة؛ التحويل إلى 3G/HSPA$simHint قد يحسّن استقرار الصوت والبيانات.$wifiHint"
                    "zh" -> "当前 4G 覆盖不稳定；切换至 3G/HSPA$simHint 可提升语音和数据稳定性。$wifiHint"
                    "ru" -> "Покрытие 4G нестабильно; переход на 3G/HSPA$simHint может улучшить стабильность связи и данных.$wifiHint"
                    else -> "Current 4G coverage is unstable; switching to 3G/HSPA$simHint may improve voice and data stability.$wifiHint"
                },
                secondaryLabel = secondary
            )
            else -> SwitchRecommendation(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                title = when (lang) {
                    "ar" -> "انخفاض حرج في قوة الإشارة الخلوية"
                    "zh" -> "蜂窝信号强度严重下降"
                    "ru" -> "Критическое снижение сотового сигнала"
                    else -> "Critical cellular signal strength drop"
                },
                reason = when (lang) {
                    "ar" -> "الإشارة الحالية ($tech) ضعيفة جداً؛ يُنصح بقفل وضع 4G LTE أو تنشيط الاتصال.$wifiHint"
                    "zh" -> "当前信号 ($tech) 极弱；建议锁定 4G LTE 或刷新网络连接。$wifiHint"
                    "ru" -> "Текущий сигнал ($tech) очень слаб; рекомендуется режим 4G LTE или сброс сети.$wifiHint"
                    else -> "Current signal ($tech) is very weak; locking 4G LTE or refreshing the connection is recommended.$wifiHint"
                },
                secondaryLabel = secondary
            )
        }
    }

    companion object {
        fun resolveNetworkTypeLabel(
            snap: NetworkTelemetrySnapshot,
            strings: AppStrings
        ): String = when (snap.activeTransport) {
            TransportType.CELLULAR -> snap.cellularTechLabel
            TransportType.WIFI -> "Wi-Fi"
            else -> snap.activeTransport.localizedLabel(strings)
        }
    }
}
