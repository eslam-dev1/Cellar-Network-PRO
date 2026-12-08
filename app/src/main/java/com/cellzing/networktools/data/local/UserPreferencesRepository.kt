package com.cellzing.networktools.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "netcontrol_prefs")

val DEFAULT_QUICK_SETTINGS_ORDER = listOf(
    "qs_quick_reset",
    "qs_inapp_data_usage",
    "qs_mobile_network",
    "qs_internet_panel",
    "qs_operator",
    "qs_apn",
    "qs_radio_info",
    "qs_dialer_code",
    "qs_data_usage_sys",
    "qs_data_saver",
    "qs_roaming",
    "qs_airplane",
    "qs_wireless",
    "qs_wifi",
    "qs_vpn"
)

fun reconcileQuickSettingsOrder(rawOrder: String?): List<String> {
    if (rawOrder.isNullOrBlank()) return DEFAULT_QUICK_SETTINGS_ORDER
    val parsed = rawOrder.split(",")
        .map { it.trim() }
        .filter { it in DEFAULT_QUICK_SETTINGS_ORDER }
        .distinct()
    val missing = DEFAULT_QUICK_SETTINGS_ORDER.filterNot { it in parsed }
    return parsed + missing
}

data class UserPreferences(
    val refreshIntervalSec: Int = 1,
    val defaultPingHost: String = "1.1.1.1",
    val useMbps: Boolean = true,
    val themeMode: String = "dark",
    val autoBatterySaverEnabled: Boolean = true,
    val lowBatteryThresholdPercent: Int = 20,
    val forceBatterySaverMode: Boolean = false,
    val monthlyDataLimitGb: Float = 20f,
    val dataWarningThresholdPercent: Int = 80,
    val billingCycleStartDay: Int = 1,
    val dataUsageAlertEnabled: Boolean = true,
    val preferredNetworkMode: String = "AUTO_5G",
    val quickSettingsOrder: List<String> = DEFAULT_QUICK_SETTINGS_ORDER,
    val favoriteQuickSettingIds: Set<String> = emptySet(),
    val hiddenQuickSettingIds: Set<String> = emptySet(),
    val autoSwitchMonitorEnabled: Boolean = true,
    val criticalSignalThresholdDbm: Int = -110,
    val criticalSignalDurationSec: Int = 30,
    val autoSwitchNotificationEnabled: Boolean = true,
    val criticalSignalSoundEnabled: Boolean = true,
    val criticalSignalVibrationEnabled: Boolean = true,
    val backgroundMonitoringEnabled: Boolean = true,
    val routeTrackingEnabled: Boolean = true,
    val appLanguage: String = "system",
    val dynamicColorEnabled: Boolean = true,
    val amoledBlackEnabled: Boolean = false,
    val lockedFrequencyBandIds: Set<String> = emptySet(),
    val dynamicSunlightContrastMode: String = "auto",
    val sunlightLuxThreshold: Float = 10000f
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val REFRESH_INTERVAL = intPreferencesKey("refresh_interval_sec")
        val DEFAULT_HOST = stringPreferencesKey("default_ping_host")
        val USE_MBPS = booleanPreferencesKey("use_mbps")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_BATTERY_SAVER = booleanPreferencesKey("auto_battery_saver_enabled")
        val LOW_BATTERY_THRESHOLD = intPreferencesKey("low_battery_threshold_percent")
        val FORCE_BATTERY_SAVER = booleanPreferencesKey("force_battery_saver_mode")
        val MONTHLY_DATA_LIMIT_GB = floatPreferencesKey("monthly_data_limit_gb")
        val DATA_WARNING_THRESHOLD_PCT = intPreferencesKey("data_warning_threshold_percent")
        val BILLING_CYCLE_START_DAY = intPreferencesKey("billing_cycle_start_day")
        val DATA_USAGE_ALERT_ENABLED = booleanPreferencesKey("data_usage_alert_enabled")
        val PREFERRED_NETWORK_MODE = stringPreferencesKey("preferred_network_mode")
        val QUICK_SETTINGS_ORDER = stringPreferencesKey("quick_settings_order")
        val QUICK_SETTINGS_FAVORITES = stringSetPreferencesKey("quick_settings_favorites")
        val QUICK_SETTINGS_HIDDEN = stringSetPreferencesKey("quick_settings_hidden")
        val AUTO_SWITCH_MONITOR_ENABLED = booleanPreferencesKey("auto_switch_monitor_enabled")
        val CRITICAL_SIGNAL_DBM = intPreferencesKey("critical_signal_threshold_dbm")
        val CRITICAL_SIGNAL_DURATION_SEC = intPreferencesKey("critical_signal_duration_sec")
        val AUTO_SWITCH_NOTIFICATION_ENABLED = booleanPreferencesKey("auto_switch_notification_enabled")
        val CRITICAL_SIGNAL_SOUND_ENABLED = booleanPreferencesKey("critical_signal_sound_enabled")
        val CRITICAL_SIGNAL_VIBRATION_ENABLED = booleanPreferencesKey("critical_signal_vibration_enabled")
        val BACKGROUND_MONITORING_ENABLED = booleanPreferencesKey("background_monitoring_enabled")
        val ROUTE_TRACKING_ENABLED = booleanPreferencesKey("route_tracking_enabled")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val AMOLED_BLACK_ENABLED = booleanPreferencesKey("amoled_black_enabled")
        val LOCKED_FREQUENCY_BANDS = stringSetPreferencesKey("locked_frequency_bands")
        val DYNAMIC_SUNLIGHT_CONTRAST_MODE = stringPreferencesKey("dynamic_sunlight_contrast_mode")
        val SUNLIGHT_LUX_THRESHOLD = floatPreferencesKey("sunlight_lux_threshold")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            refreshIntervalSec = (prefs[Keys.REFRESH_INTERVAL] ?: 1).coerceIn(1, 5),
            defaultPingHost = prefs[Keys.DEFAULT_HOST] ?: "1.1.1.1",
            useMbps = prefs[Keys.USE_MBPS] ?: true,
            themeMode = prefs[Keys.THEME_MODE] ?: "dark",
            autoBatterySaverEnabled = prefs[Keys.AUTO_BATTERY_SAVER] ?: true,
            lowBatteryThresholdPercent = (prefs[Keys.LOW_BATTERY_THRESHOLD] ?: 20).coerceIn(10, 50),
            forceBatterySaverMode = prefs[Keys.FORCE_BATTERY_SAVER] ?: false,
            monthlyDataLimitGb = (prefs[Keys.MONTHLY_DATA_LIMIT_GB] ?: 20f).coerceIn(1f, 500f),
            dataWarningThresholdPercent = (prefs[Keys.DATA_WARNING_THRESHOLD_PCT] ?: 80).coerceIn(50, 95),
            billingCycleStartDay = (prefs[Keys.BILLING_CYCLE_START_DAY] ?: 1).coerceIn(1, 28),
            dataUsageAlertEnabled = prefs[Keys.DATA_USAGE_ALERT_ENABLED] ?: true,
            preferredNetworkMode = prefs[Keys.PREFERRED_NETWORK_MODE] ?: "AUTO_5G",
            quickSettingsOrder = reconcileQuickSettingsOrder(prefs[Keys.QUICK_SETTINGS_ORDER]),
            favoriteQuickSettingIds = prefs[Keys.QUICK_SETTINGS_FAVORITES] ?: emptySet(),
            hiddenQuickSettingIds = prefs[Keys.QUICK_SETTINGS_HIDDEN] ?: emptySet(),
            autoSwitchMonitorEnabled = prefs[Keys.AUTO_SWITCH_MONITOR_ENABLED] ?: true,
            criticalSignalThresholdDbm = (prefs[Keys.CRITICAL_SIGNAL_DBM] ?: -110).coerceIn(-125, -90),
            criticalSignalDurationSec = (prefs[Keys.CRITICAL_SIGNAL_DURATION_SEC] ?: 30).coerceIn(10, 120),
            autoSwitchNotificationEnabled = prefs[Keys.AUTO_SWITCH_NOTIFICATION_ENABLED] ?: true,
            criticalSignalSoundEnabled = prefs[Keys.CRITICAL_SIGNAL_SOUND_ENABLED] ?: true,
            criticalSignalVibrationEnabled = prefs[Keys.CRITICAL_SIGNAL_VIBRATION_ENABLED] ?: true,
            backgroundMonitoringEnabled = prefs[Keys.BACKGROUND_MONITORING_ENABLED] ?: true,
            routeTrackingEnabled = prefs[Keys.ROUTE_TRACKING_ENABLED] ?: true,
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "system",
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
            amoledBlackEnabled = prefs[Keys.AMOLED_BLACK_ENABLED] ?: false,
            lockedFrequencyBandIds = prefs[Keys.LOCKED_FREQUENCY_BANDS] ?: emptySet(),
            dynamicSunlightContrastMode = prefs[Keys.DYNAMIC_SUNLIGHT_CONTRAST_MODE] ?: "auto",
            sunlightLuxThreshold = (prefs[Keys.SUNLIGHT_LUX_THRESHOLD] ?: 10000f).coerceIn(3000f, 50000f)
        )
    }

    suspend fun setRefreshInterval(seconds: Int) {
        context.dataStore.edit { it[Keys.REFRESH_INTERVAL] = seconds.coerceIn(1, 5) }
    }

    suspend fun setDefaultPingHost(host: String) {
        context.dataStore.edit { it[Keys.DEFAULT_HOST] = host.trim().ifEmpty { "1.1.1.1" } }
    }

    suspend fun setUseMbps(useMbps: Boolean) {
        context.dataStore.edit { it[Keys.USE_MBPS] = useMbps }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setAutoBatterySaverEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BATTERY_SAVER] = enabled }
    }

    suspend fun setLowBatteryThresholdPercent(percent: Int) {
        context.dataStore.edit { it[Keys.LOW_BATTERY_THRESHOLD] = percent.coerceIn(10, 50) }
    }

    suspend fun setForceBatterySaverMode(force: Boolean) {
        context.dataStore.edit { it[Keys.FORCE_BATTERY_SAVER] = force }
    }

    suspend fun setMonthlyDataLimitGb(limitGb: Float) {
        context.dataStore.edit { it[Keys.MONTHLY_DATA_LIMIT_GB] = limitGb.coerceIn(1f, 500f) }
    }

    suspend fun setDataWarningThresholdPercent(percent: Int) {
        context.dataStore.edit { it[Keys.DATA_WARNING_THRESHOLD_PCT] = percent.coerceIn(50, 95) }
    }

    suspend fun setBillingCycleStartDay(day: Int) {
        context.dataStore.edit { it[Keys.BILLING_CYCLE_START_DAY] = day.coerceIn(1, 28) }
    }

    suspend fun setDataUsageAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DATA_USAGE_ALERT_ENABLED] = enabled }
    }

    suspend fun setPreferredNetworkMode(mode: String) {
        context.dataStore.edit { it[Keys.PREFERRED_NETWORK_MODE] = mode }
    }

    suspend fun setQuickSettingsOrder(order: List<String>) {
        val valid = order.filter { it in DEFAULT_QUICK_SETTINGS_ORDER }.distinct()
        val missing = DEFAULT_QUICK_SETTINGS_ORDER.filterNot { it in valid }
        val normalized = valid + missing
        context.dataStore.edit { it[Keys.QUICK_SETTINGS_ORDER] = normalized.joinToString(",") }
    }

    suspend fun toggleFavoriteQuickSetting(id: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.QUICK_SETTINGS_FAVORITES] ?: emptySet()
            prefs[Keys.QUICK_SETTINGS_FAVORITES] = if (id in current) current - id else current + id
        }
    }

    suspend fun toggleHiddenQuickSetting(id: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.QUICK_SETTINGS_HIDDEN] ?: emptySet()
            prefs[Keys.QUICK_SETTINGS_HIDDEN] = if (id in current) current - id else current + id
        }
    }

    suspend fun resetQuickSettingsCustomization() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.QUICK_SETTINGS_ORDER)
            prefs.remove(Keys.QUICK_SETTINGS_FAVORITES)
            prefs.remove(Keys.QUICK_SETTINGS_HIDDEN)
        }
    }

    suspend fun setAutoSwitchMonitorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SWITCH_MONITOR_ENABLED] = enabled }
    }

    suspend fun setCriticalSignalThresholdDbm(dbm: Int) {
        context.dataStore.edit { it[Keys.CRITICAL_SIGNAL_DBM] = dbm.coerceIn(-125, -90) }
    }

    suspend fun setCriticalSignalDurationSec(seconds: Int) {
        context.dataStore.edit { it[Keys.CRITICAL_SIGNAL_DURATION_SEC] = seconds.coerceIn(10, 120) }
    }

    suspend fun setAutoSwitchNotificationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SWITCH_NOTIFICATION_ENABLED] = enabled }
    }

    suspend fun setCriticalSignalSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRITICAL_SIGNAL_SOUND_ENABLED] = enabled }
    }

    suspend fun setCriticalSignalVibrationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRITICAL_SIGNAL_VIBRATION_ENABLED] = enabled }
    }

    suspend fun setBackgroundMonitoringEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_MONITORING_ENABLED] = enabled }
    }

    suspend fun setRouteTrackingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ROUTE_TRACKING_ENABLED] = enabled }
    }

    suspend fun setAppLanguage(lang: String) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = lang }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setAmoledBlackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_BLACK_ENABLED] = enabled }
    }

    suspend fun setLockedFrequencyBandIds(bandIds: Set<String>) {
        context.dataStore.edit { it[Keys.LOCKED_FREQUENCY_BANDS] = bandIds }
    }

    suspend fun setDynamicSunlightContrastMode(mode: String) {
        context.dataStore.edit { it[Keys.DYNAMIC_SUNLIGHT_CONTRAST_MODE] = mode }
    }

    suspend fun setSunlightLuxThreshold(threshold: Float) {
        context.dataStore.edit { it[Keys.SUNLIGHT_LUX_THRESHOLD] = threshold.coerceIn(3000f, 50000f) }
    }
}
