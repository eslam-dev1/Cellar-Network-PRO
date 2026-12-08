package com.cellzing.networktools.widget

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrength
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.cellzing.networktools.data.local.NetworkDatabase
import com.cellzing.networktools.data.local.UserPreferences
import com.cellzing.networktools.data.local.UserPreferencesRepository
import com.cellzing.networktools.data.network.BatteryPowerSnapshot
import com.cellzing.networktools.data.network.BatterySaverPolicy
import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.service.NetworkMonitorServiceController
import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.util.DateTimeFormatters
import kotlinx.coroutines.flow.first

data class NetworkWidgetSnapshot(
    val languageCode: String = "ar",
    val isConnected: Boolean = false,
    val activeTransport: TransportType = TransportType.NONE,
    val techLabel: String = "--",
    val carrierName: String = "--",
    val signalDbm: Int? = null,
    val cellularSignalDbm: Int? = null,
    val signalLevel: Int = 0,
    val signalQuality: SignalQuality = SignalQuality.NONE,
    val lastDownloadMbps: Double? = null,
    val lastUploadMbps: Double? = null,
    val lastPingMs: Double? = null,
    val lastSpeedServer: String? = null,
    val lastSpeedTimestampMillis: Long? = null,
    val isBackgroundMonitoringActive: Boolean = false,
    val isBatterySavingActive: Boolean = false,
    val effectiveSyncIntervalSec: Int = 10,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

object WidgetDataReader {

    private const val PREFS_CACHE_NAME = "netcontrol_widget_cache"
    private const val KEY_CACHED_DBM = "cached_signal_dbm"
    private const val KEY_CACHED_TECH = "cached_tech_label"
    private const val KEY_CACHED_CARRIER = "cached_carrier_name"
    private const val KEY_CACHED_TRANSPORT = "cached_transport"
    private const val KEY_CACHED_BG_ACTIVE = "cached_bg_active"
    private const val KEY_CACHED_BATTERY_SAVER = "cached_battery_saver"
    private const val KEY_CACHED_INTERVAL_SEC = "cached_interval_sec"
    private const val KEY_CACHED_AT_MS = "cached_at_ms"

    fun saveLiveTelemetry(
        context: Context,
        signalDbm: Int?,
        cellularTechLabel: String,
        carrierName: String,
        activeTransport: TransportType,
        isBackgroundMonitoringActive: Boolean,
        isBatterySavingActive: Boolean,
        effectiveSyncIntervalSec: Int
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_CACHE_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (signalDbm != null) {
                putInt(KEY_CACHED_DBM, signalDbm)
            } else {
                remove(KEY_CACHED_DBM)
            }
            putString(KEY_CACHED_TECH, cellularTechLabel)
            putString(KEY_CACHED_CARRIER, carrierName)
            putString(KEY_CACHED_TRANSPORT, activeTransport.name)
            putBoolean(KEY_CACHED_BG_ACTIVE, isBackgroundMonitoringActive)
            putBoolean(KEY_CACHED_BATTERY_SAVER, isBatterySavingActive)
            putInt(KEY_CACHED_INTERVAL_SEC, effectiveSyncIntervalSec)
            putLong(KEY_CACHED_AT_MS, System.currentTimeMillis())
        }.apply()
    }

    fun markBackgroundServiceStopped(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_CACHE_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_CACHED_BG_ACTIVE, false)
            .apply()
    }

    @SuppressLint("MissingPermission")
    suspend fun readSnapshot(context: Context): NetworkWidgetSnapshot {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val tm = appContext.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

        val cachePrefs = appContext.getSharedPreferences(PREFS_CACHE_NAME, Context.MODE_PRIVATE)
        val cachedAtMs = cachePrefs.getLong(KEY_CACHED_AT_MS, 0L)
        val isCacheFresh = (System.currentTimeMillis() - cachedAtMs) <= 120_000L
        val cachedTech = if (isCacheFresh) cachePrefs.getString(KEY_CACHED_TECH, null) else null
        val cachedDbm = if (isCacheFresh && cachePrefs.contains(KEY_CACHED_DBM)) {
            cachePrefs.getInt(KEY_CACHED_DBM, Int.MIN_VALUE).takeIf { it in -150..-20 }
        } else null
        val cachedCarrier = if (isCacheFresh) cachePrefs.getString(KEY_CACHED_CARRIER, null) else null

        val userPrefs = try {
            UserPreferencesRepository(appContext).preferencesFlow.first()
        } catch (_: Exception) {
            UserPreferences()
        }
        val lang = AppStrings.resolveLanguage(userPrefs.appLanguage)
        val strings = AppStrings.forLanguage(lang)
        val batterySaverActive = computeIsBatterySaverActive(appContext, userPrefs)
        val isServiceRunning = NetworkMonitorServiceController.isRunning.value
        val bgMonitoringActive = isServiceRunning ||
            (userPrefs.backgroundMonitoringEnabled &&
                isCacheFresh &&
                cachePrefs.getBoolean(KEY_CACHED_BG_ACTIVE, false))

        val effectiveSyncSec = BatterySaverPolicy.effectiveBackgroundSyncIntervalSec(
            baseRefreshSec = userPrefs.refreshIntervalSec,
            isBatterySavingActive = batterySaverActive
        )

        val hasPhonePerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val hasLocationPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isConnected = activeNetwork != null &&
            caps != null &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        val activeTransport = when {
            caps == null -> TransportType.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> TransportType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> TransportType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> TransportType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> TransportType.VPN
            else -> TransportType.NONE
        }

        val fallbackCarrier = when (lang) {
            "en" -> "Network"
            "zh" -> "网络"
            "ru" -> "Сеть"
            "hi" -> "नेटवर्क"
            "es" -> "Red"
            "tr" -> "Ağ"
            "fr" -> "Réseau"
            else -> "الشبكة"
        }
        val carrierName = tm.networkOperatorName?.takeIf { it.isNotBlank() }
            ?: cachedCarrier?.takeIf { it.isNotBlank() }
            ?: fallbackCarrier

        val networkTypeInt = if (hasPhonePerm) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    tm.dataNetworkType
                } else {
                    @Suppress("DEPRECATION")
                    tm.networkType
                }
            } catch (_: Exception) {
                TelephonyManager.NETWORK_TYPE_UNKNOWN
            }
        } else TelephonyManager.NETWORK_TYPE_UNKNOWN

        val rawCellTech = resolveCellularTechLabel(networkTypeInt, strings.unspecified)
        // Prefer richer DisplayInfo label (e.g., 5G+, 5G NSA, 4G+ LTE-A) from active monitor/FGS cache
        val cellTechLabel = when {
            !cachedTech.isNullOrBlank() && cachedTech != "غير محدد" && cachedTech != strings.unspecified && cachedTech != "--" -> cachedTech
            else -> rawCellTech
        }

        var cellDbm: Int? = null
        var cellLevel = 0

        val sig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                tm.signalStrength
            } catch (_: Exception) {
                null
            }
        } else null

        if (sig != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val strengths: List<CellSignalStrength> = sig.cellSignalStrengths
            val primary = strengths.firstOrNull {
                it is CellSignalStrengthNr && it.dbm != CellInfo.UNAVAILABLE && it.dbm in -150..-20
            } ?: strengths.firstOrNull {
                it is CellSignalStrengthLte && it.dbm != CellInfo.UNAVAILABLE && it.dbm in -150..-20
            } ?: strengths.firstOrNull {
                it.dbm != CellInfo.UNAVAILABLE && it.dbm in -150..-20
            } ?: strengths.firstOrNull()

            if (primary != null) {
                cellDbm = primary.dbm.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-20 }
                cellLevel = primary.level.coerceIn(0, 4)
            }
        } else if (sig != null) {
            @Suppress("DEPRECATION")
            val gsmAsu = sig.gsmSignalStrength
            if (gsmAsu in 0..31) {
                cellDbm = -113 + 2 * gsmAsu
                cellLevel = sig.level.coerceIn(0, 4)
            }
        }

        if (cellDbm == null && hasLocationPerm) {
            cellDbm = try {
                tm.allCellInfo.orEmpty()
                    .firstOrNull { it.isRegistered }
                    ?.let(::extractCellDbm)
            } catch (_: Exception) {
                null
            }
        }

        if (cellDbm == null && activeTransport != TransportType.WIFI) {
            cellDbm = cachedDbm
        }

        var wifiDbm: Int? = null
        if (activeTransport == TransportType.WIFI) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps != null) {
                val capSig = caps.signalStrength
                if (capSig in -120..-15) {
                    wifiDbm = capSig
                }
            }
            if (wifiDbm == null && wm != null) {
                try {
                    @Suppress("DEPRECATION")
                    val rssi = wm.connectionInfo?.rssi
                    if (rssi != null && rssi in -120..-15) {
                        wifiDbm = rssi
                    }
                } catch (_: Exception) {
                }
            }
        }

        val primaryDbm = when (activeTransport) {
            TransportType.WIFI -> wifiDbm ?: cellDbm
            else -> cellDbm
        }

        val primaryLevel = when {
            activeTransport == TransportType.WIFI && wifiDbm != null -> dbmToLevel(wifiDbm)
            cellLevel > 0 -> cellLevel
            primaryDbm != null -> dbmToLevel(primaryDbm)
            else -> 0
        }

        val quality = when {
            primaryDbm == null -> when (primaryLevel) {
                4 -> SignalQuality.EXCELLENT
                3 -> SignalQuality.GOOD
                2 -> SignalQuality.FAIR
                1 -> SignalQuality.POOR
                else -> SignalQuality.NONE
            }
            primaryDbm >= -85 -> SignalQuality.EXCELLENT
            primaryDbm >= -98 -> SignalQuality.GOOD
            primaryDbm >= -110 -> SignalQuality.FAIR
            else -> SignalQuality.POOR
        }

        val isCellTechKnown = cellTechLabel != "غير محدد" && cellTechLabel != strings.unspecified && cellTechLabel != "--"
        val techLabel = when (activeTransport) {
            TransportType.WIFI -> "Wi-Fi"
            TransportType.CELLULAR -> if (isCellTechKnown) cellTechLabel else strings.transportCellular
            TransportType.VPN -> if (isCellTechKnown) "VPN • $cellTechLabel" else "VPN"
            TransportType.ETHERNET -> strings.transportEthernet
            TransportType.NONE -> if (cellDbm != null && isCellTechKnown) cellTechLabel else strings.disconnected
        }

        val latestSpeedLog = try {
            NetworkDatabase.getInstance(appContext).diagnosticLogDao().getLatestSpeedTestLog()
        } catch (_: Exception) {
            null
        }

        return NetworkWidgetSnapshot(
            languageCode = lang,
            isConnected = isConnected,
            activeTransport = activeTransport,
            techLabel = techLabel,
            carrierName = carrierName,
            signalDbm = primaryDbm,
            cellularSignalDbm = cellDbm,
            signalLevel = primaryLevel,
            signalQuality = quality,
            lastDownloadMbps = latestSpeedLog?.downloadMbps,
            lastUploadMbps = latestSpeedLog?.uploadMbps,
            lastPingMs = latestSpeedLog?.tcpLatencyMs ?: latestSpeedLog?.httpLatencyMs,
            lastSpeedServer = latestSpeedLog?.targetHost,
            lastSpeedTimestampMillis = latestSpeedLog?.timestampMillis,
            isBackgroundMonitoringActive = bgMonitoringActive,
            isBatterySavingActive = batterySaverActive,
            effectiveSyncIntervalSec = effectiveSyncSec,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun computeIsBatterySaverActive(context: Context, prefs: UserPreferences): Boolean {
        if (prefs.forceBatterySaverMode) return true
        if (!prefs.autoBatterySaverEnabled) return false

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val systemPowerSave = powerManager?.isPowerSaveMode == true

        val batteryIntent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 } ?: 100
        }
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged > 0

        return BatterySaverPolicy.isBatterySaverActive(
            battery = BatteryPowerSnapshot(
                batteryPercent = pct,
                isCharging = isCharging,
                isSystemPowerSaveMode = systemPowerSave
            ),
            autoEnabled = prefs.autoBatterySaverEnabled,
            lowBatteryThresholdPercent = prefs.lowBatteryThresholdPercent,
            forceMode = prefs.forceBatterySaverMode
        )
    }

    private fun dbmToLevel(dbm: Int): Int = when {
        dbm >= -80 -> 4
        dbm >= -92 -> 3
        dbm >= -104 -> 2
        dbm >= -115 -> 1
        else -> 0
    }

    private fun extractCellDbm(info: CellInfo): Int? {
        val dbm = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr ->
                (info.cellSignalStrength as? CellSignalStrengthNr)?.dbm
            info is CellInfoLte -> info.cellSignalStrength.dbm
            info is CellInfoWcdma -> info.cellSignalStrength.dbm
            info is CellInfoGsm -> info.cellSignalStrength.dbm
            else -> null
        }
        return dbm?.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-20 }
    }

    private fun resolveCellularTechLabel(networkType: Int, fallback: String = "--"): String {
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP -> "3G H+"
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA -> "3G HSPA"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
            TelephonyManager.NETWORK_TYPE_EDGE -> "2G EDGE"
            TelephonyManager.NETWORK_TYPE_GPRS -> "2G GPRS"
            else -> fallback
        }
    }

    fun formatClockTime(timestampMillis: Long): String =
        DateTimeFormatters.formatClockTime(timestampMillis)

    fun formatRelativeSpeedAge(timestampMillis: Long, languageCode: String = "ar"): String {
        val lang = AppStrings.resolveLanguage(languageCode)
        val diffMin = ((System.currentTimeMillis() - timestampMillis) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> AppStrings.forLanguage(lang).now
            diffMin < 60L -> when (lang) {
                "en" -> "${diffMin}m ago"
                "zh" -> "${diffMin}分钟前"
                "ru" -> "${diffMin}м назад"
                "hi" -> "${diffMin}मि पहले"
                "es" -> "hace ${diffMin}m"
                "tr" -> "${diffMin}dk önce"
                "fr" -> "il y a ${diffMin}min"
                else -> "منذ ${diffMin}د"
            }
            diffMin < 24 * 60L -> when (lang) {
                "en" -> "${diffMin / 60}h ago"
                "zh" -> "${diffMin / 60}小时前"
                "ru" -> "${diffMin / 60}ч назад"
                "hi" -> "${diffMin / 60}घं पहले"
                "es" -> "hace ${diffMin / 60}h"
                "tr" -> "${diffMin / 60}sa önce"
                "fr" -> "il y a ${diffMin / 60}h"
                else -> "منذ ${diffMin / 60}س"
            }
            else -> DateTimeFormatters.formatShortDate(timestampMillis)
        }
    }
}
