package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.R
import com.example.data.network.ControlLaunchOutcome
import com.example.data.network.NetworkControlActions
import com.example.ui.NetworkUiState
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: NetworkUiState,
    onSetRefreshInterval: (Int) -> Unit,
    onSetDefaultHost: (String) -> Unit,
    onSetUseMbps: (Boolean) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onSetDynamicColorEnabled: (Boolean) -> Unit = {},
    onSetAmoledBlackEnabled: (Boolean) -> Unit = {},
    onSetDynamicSunlightContrastMode: (String) -> Unit = {},
    onSetSunlightLuxThreshold: (Float) -> Unit = {},
    onSimulateAmbientLux: (Float?) -> Unit = {},
    onSetAutoBatterySaver: (Boolean) -> Unit,
    onSetLowBatteryThreshold: (Int) -> Unit,
    onSetForceBatterySaver: (Boolean) -> Unit,
    onSetAutoSwitchMonitorEnabled: (Boolean) -> Unit,
    onSetCriticalSignalThresholdDbm: (Int) -> Unit,
    onSetCriticalSignalDurationSec: (Int) -> Unit,
    onSetAutoSwitchNotificationEnabled: (Boolean) -> Unit,
    onSetCriticalSignalSoundEnabled: (Boolean) -> Unit,
    onSetCriticalSignalVibrationEnabled: (Boolean) -> Unit,
    onTestCriticalSignalPocketAlert: () -> Unit,
    onSetBackgroundMonitoringEnabled: (Boolean) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onPermissionsUpdated: () -> Unit,
    onRefreshHomeWidgets: () -> Unit,
    onExportDiagnosticLogs: () -> Unit,
    onExportSignalSpots: () -> Unit,
    onOpenBandLocking: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = state.preferences
    val snapshot = state.telemetry
    val batterySaver = state.batterySaver
    val autoSwitch = state.autoSwitch
    val telemetryColors = LocalTelemetryColors.current

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onPermissionsUpdated()
        if (!granted) {
            onShowMessage("تم رفض إذن الإشعارات؛ ستستمر الاقتراحات بالظهور داخل التطبيق")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )
        }

        // 1. Refresh Interval
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "معدل تحديث القياسات الحية",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 5).forEach { sec ->
                            FilterChip(
                                selected = prefs.refreshIntervalSec == sec,
                                onClick = { onSetRefreshInterval(sec) },
                                label = { Text("$sec ثانية") },
                                modifier = Modifier.testTag("refresh_chip_$sec")
                            )
                        }
                    }
                }
            }
        }

        // 1.5 Battery-Saving Mode
        item {
            val activeAccent = if (batterySaver.isBatterySavingActive) {
                telemetryColors.fair
            } else {
                telemetryColors.excellent
            }
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (batterySaver.isBatterySavingActive) activeAccent.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = activeAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "وضع توفير البطارية الذكي",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = if (batterySaver.isBatterySavingActive) "نشط الآن" else "قياسي",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = activeAccent
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TelemetryKeyValueRow(
                        label = "حالة البطارية والطاقة",
                        value = batterySaver.triggerReason,
                        valueColor = activeAccent,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = "فحص الإشارة الفعلي",
                        value = "كل ${batterySaver.effectiveScanIntervalSec} ثانية"
                    )
                    TelemetryKeyValueRow(
                        label = "تحديث البيانات بالخلفية",
                        value = "كل ${batterySaver.effectiveBackgroundSyncIntervalSec} ثانية"
                    )
                    TelemetryKeyValueRow(
                        label = "تحديث الموقع بالخلفية",
                        value = if (batterySaver.isBatterySavingActive) "كل 30ث (50م) • منخفض الطاقة" else "كل 4ث (5م) • قياسي",
                        isMonoValue = false
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تفعيل تلقائي عند انخفاض الشحن",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "يقلل وتيرة المسح والموقع تلقائياً عند انخفاض البطارية أو تفعيل موفر الطاقة بالنظام",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.autoBatterySaverEnabled,
                            onCheckedChange = onSetAutoBatterySaver,
                            modifier = Modifier.testTag("auto_battery_saver_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "عتبة انخفاض البطارية للتفعيل التلقائي",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 20, 30).forEach { pct ->
                            FilterChip(
                                selected = prefs.lowBatteryThresholdPercent == pct,
                                enabled = prefs.autoBatterySaverEnabled,
                                onClick = { onSetLowBatteryThreshold(pct) },
                                label = { Text("$pct%") },
                                modifier = Modifier.testTag("battery_threshold_chip_$pct")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "فرض وضع التوفير يدوياً",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "تشغيل التوفير المستمر بغض النظر عن نسبة الشحن",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.forceBatterySaverMode,
                            onCheckedChange = onSetForceBatterySaver,
                            modifier = Modifier.testTag("force_battery_saver_switch")
                        )
                    }
                }
            }
        }

        // 1.75 Auto-Switch Critical Signal Watchdog
        item {
            val watchdogAccent = when {
                autoSwitch.isAlertVisible -> telemetryColors.poor
                autoSwitch.isBelowThreshold -> telemetryColors.fair
                else -> telemetryColors.excellent
            }
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (autoSwitch.isBelowThreshold) watchdogAccent.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = watchdogAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "مراقب التبديل التلقائي للإشارة",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Switch(
                            checked = prefs.autoSwitchMonitorEnabled,
                            onCheckedChange = onSetAutoSwitchMonitorEnabled,
                            modifier = Modifier.testTag("auto_switch_enabled_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "يرسل إشعاراً واقتراحاً ذكياً للتبديل إلى نمط شبكة بديل عند هبوط الإشارة دون العتبة الحرجة لأكثر من المدة المحددة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    TelemetryKeyValueRow(
                        label = "حالة المراقب الحالية",
                        value = when {
                            !prefs.autoSwitchMonitorEnabled -> "متوقف"
                            autoSwitch.isAlertVisible -> "تنبيه نشط (${autoSwitch.currentDbm ?: "--"} dBm)"
                            autoSwitch.isBelowThreshold -> "ضعف مستمر ${autoSwitch.lowSignalElapsedSec}/${autoSwitch.thresholdDurationSec}ث"
                            else -> "إشارة مستقرة (${autoSwitch.currentDbm ?: "--"} dBm)"
                        },
                        valueColor = watchdogAccent,
                        isMonoValue = false
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "عتبة الإشارة الحرجة (dBm)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-105, -110, -115).forEach { dbm ->
                            FilterChip(
                                selected = prefs.criticalSignalThresholdDbm == dbm,
                                enabled = prefs.autoSwitchMonitorEnabled,
                                onClick = { onSetCriticalSignalThresholdDbm(dbm) },
                                label = { Text("$dbm dBm") },
                                modifier = Modifier.testTag("critical_dbm_chip_$dbm")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "مدة الاستمرار قبل إطلاق الاقتراح",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { sec ->
                            FilterChip(
                                selected = prefs.criticalSignalDurationSec == sec,
                                enabled = prefs.autoSwitchMonitorEnabled,
                                onClick = { onSetCriticalSignalDurationSec(sec) },
                                label = { Text("$sec ثانية") },
                                modifier = Modifier.testTag("critical_duration_chip_$sec")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "إشعارات النظام عند ضعف الإشارة",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (autoSwitch.hasNotificationPermission) {
                                        "إرسال إشعار فوري مع زر التبديل السريع"
                                    } else {
                                        "يتطلب منح إذن الإشعارات على أندرويد 13+"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.autoSwitchNotificationEnabled,
                            enabled = prefs.autoSwitchMonitorEnabled,
                            onCheckedChange = { enabled ->
                                onSetAutoSwitchNotificationEnabled(enabled)
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !autoSwitch.hasNotificationPermission
                                ) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.testTag("auto_switch_notification_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "صوت التنبيه الحرج (تنبيه الجيب)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "تشغيل نغمة تنبيه مسموعة فور هبوط الإشارة دون العتبة الحرجة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.criticalSignalSoundEnabled,
                            enabled = prefs.autoSwitchMonitorEnabled && prefs.autoSwitchNotificationEnabled,
                            onCheckedChange = onSetCriticalSignalSoundEnabled,
                            modifier = Modifier.testTag("critical_signal_sound_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "اهتزاز متعدد النبضات (Vibration)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "نمط اهتزاز واضح ومتكرر لتنبيهك أثناء وجود الهاتف في الجيب",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.criticalSignalVibrationEnabled,
                            enabled = prefs.autoSwitchMonitorEnabled && prefs.autoSwitchNotificationEnabled,
                            onCheckedChange = onSetCriticalSignalVibrationEnabled,
                            modifier = Modifier.testTag("critical_signal_vibration_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onTestCriticalSignalPocketAlert()
                            onShowMessage(
                                when {
                                    prefs.criticalSignalSoundEnabled && prefs.criticalSignalVibrationEnabled ->
                                        "تم تشغيل تجربة الصوت والاهتزاز"
                                    prefs.criticalSignalSoundEnabled ->
                                        "تم تشغيل تجربة الصوت للتنبيه"
                                    prefs.criticalSignalVibrationEnabled ->
                                        "تم تشغيل تجربة الاهتزاز للتنبيه"
                                    else ->
                                        "فعّل الصوت أو الاهتزاز أولاً لتجربة التنبيه"
                                }
                            )
                        },
                        enabled = prefs.criticalSignalSoundEnabled || prefs.criticalSignalVibrationEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("test_pocket_alert_button")
                    ) {
                        Text("تجربة الصوت والاهتزاز للتنبيه الحرج")
                    }

                    if (!autoSwitch.hasNotificationPermission &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("grant_notifications_permission_button")
                        ) {
                            Text("منح إذن إشعارات التنبيه")
                        }
                    }
                }
            }
        }

        // 1.9 Advanced Radio Band Locking
        item {
            val lockedBands = prefs.lockedFrequencyBandIds
            val isBandLockActive = lockedBands.isNotEmpty()
            val bandAccent = if (isBandLockActive) MaterialTheme.colorScheme.primary else telemetryColors.excellent
            val activeBandLabel = snapshot.fieldTest.servingCell?.bandLabel ?: "--"

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (isBandLockActive) bandAccent.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = bandAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.band_locking_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = if (isBandLockActive) "مقفل (${lockedBands.size})" else "تلقائي",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = bandAccent
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "إعدادات راديو متقدمة لتثبيت نطاقات تردد محددة (مثل B28 و B20 و B3 و n78) لتحسين الثبات، مع دليل تفصيلي لمميزات وعيوب كل نطاق.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    TelemetryKeyValueRow(
                        label = "النطاقات المحددة",
                        value = if (isBandLockActive) lockedBands.sorted().joinToString(" + ") else "تلقائي (غير مقفل)",
                        valueColor = bandAccent,
                        isMonoValue = isBandLockActive
                    )
                    TelemetryKeyValueRow(
                        label = "النطاق العامل حالياً",
                        value = activeBandLabel
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenBandLocking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_band_locking_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("فتح إعدادات تثبيت النطاقات")
                    }
                }
            }
        }

        // 2. Speed Units & Default Ping Target
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "عرض السرعة بوحدة Mbps",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "إلغاء التحديد لعرض السرعة بوحدة KB/s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.useMbps,
                            onCheckedChange = onSetUseMbps,
                            modifier = Modifier.testTag("speed_unit_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "خادم الفحص الافتراضي",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("1.1.1.1", "8.8.8.8", "9.9.9.9").forEach { host ->
                            FilterChip(
                                selected = prefs.defaultPingHost == host,
                                onClick = { onSetDefaultHost(host) },
                                label = { Text(host) },
                                modifier = Modifier.testTag("default_host_chip_$host")
                            )
                        }
                    }
                }
            }
        }

        // 3. Theme Mode
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "مظهر لوحة العمليات (Theme)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("dark" to "داكن NOC", "light" to "فاتح", "system" to "تلقائي").forEach { (mode, label) ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                enabled = !prefs.amoledBlackEnabled,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_chip_$mode")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "فرض النمط الداكن الكامل (AMOLED Black)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "خلفية سوداء نقية (#000000) لتقليل استهلاك شاشات OLED مع حواف وتباين عالٍ للعناصر",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = prefs.amoledBlackEnabled,
                            onCheckedChange = onSetAmoledBlackEnabled,
                            modifier = Modifier.testTag("amoled_black_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الألوان الديناميكية (Material You)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (supportsDynamicColor) {
                                    "تكييف ألوان الأزرار والعناصر مع خلفية الجهاز مع الحفاظ على الهوية الداكنة لـ NOC"
                                } else {
                                    "يتطلب نظام Android 12 أو أحدث لتطبيق ألوان الخلفية تلقائياً"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = prefs.dynamicColorEnabled && supportsDynamicColor,
                            onCheckedChange = onSetDynamicColorEnabled,
                            enabled = supportsDynamicColor,
                            modifier = Modifier.testTag("dynamic_color_switch")
                        )
                    }
                }
            }
        }

        // 3.2 Dynamic Sunlight Contrast System (Accessibility under direct sunlight)
        item {
            val sunlight = state.sunlightStatus
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (sunlight.isHighContrastActive) 1.5.dp else 1.dp,
                    color = if (sunlight.isHighContrastActive) telemetryColors.fair else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.testTag("dynamic_sunlight_contrast_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Rounded.WbSunny,
                                contentDescription = stringResource(R.string.dynamic_contrast_title),
                                tint = if (sunlight.isHighContrastActive) telemetryColors.fair else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.dynamic_contrast_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (sunlight.isHighContrastActive) {
                                telemetryColors.fair.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (sunlight.isHighContrastActive) "تباين عالٍ نشط" else "الوضع القياسي",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (sunlight.isHighContrastActive) telemetryColors.fair else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.dynamic_contrast_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "auto" to stringResource(R.string.dynamic_contrast_auto),
                            "forced" to stringResource(R.string.dynamic_contrast_forced),
                            "off" to stringResource(R.string.dynamic_contrast_off)
                        ).forEach { (modeKey, modeLabel) ->
                            FilterChip(
                                selected = prefs.dynamicSunlightContrastMode == modeKey,
                                onClick = { onSetDynamicSunlightContrastMode(modeKey) },
                                label = { Text(modeLabel) },
                                modifier = Modifier.testTag("sunlight_mode_chip_$modeKey")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.dynamic_contrast_lux_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val luxStr = sunlight.currentLux?.let { "${it.toInt()} Lux" }
                            ?: if (sunlight.isSensorAvailable) "بانتظار القراءة..." else "الحساس غير متوفر (محاكاة متاحة)"
                        Text(
                            text = luxStr,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = if (sunlight.isSunlightDetected) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("sunlight_live_lux_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.dynamic_contrast_threshold_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${prefs.sunlightLuxThreshold.toInt()} Lux",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = prefs.sunlightLuxThreshold,
                        onValueChange = onSetSunlightLuxThreshold,
                        valueRange = 3000f..30000f,
                        steps = 8,
                        enabled = prefs.dynamicSunlightContrastMode == "auto",
                        modifier = Modifier.testTag("sunlight_lux_threshold_slider")
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSimulateAmbientLux(18500f) },
                            modifier = Modifier.weight(1f).testTag("btn_simulate_sunlight")
                        ) {
                            Text("اختبار ضوء شمس (18,500 Lux)")
                        }
                        OutlinedButton(
                            onClick = { onSimulateAmbientLux(320f) },
                            modifier = Modifier.weight(1f).testTag("btn_simulate_indoor")
                        ) {
                            Text("اختبار إضاءة داخلية")
                        }
                    }
                }
            }
        }

        // 3.5 App Language Selection (Arabic, English, Chinese, Russian)
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "لغة التطبيق (Language)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "system" to "تلقائي",
                            "ar" to "العربية",
                            "en" to "English",
                            "zh" to "中文",
                            "ru" to "Русский"
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = prefs.appLanguage == code,
                                onClick = { onSetAppLanguage(code) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("lang_chip_$code")
                            )
                        }
                    }
                }
            }
        }

        // 4. Permissions Audit
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "حالة أذونات الشبكة",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TelemetryKeyValueRow(
                        label = "حالة الهاتف والشريحة (READ_PHONE_STATE)",
                        value = if (snapshot.hasPhonePermission) "ممنوح" else "غير ممنوح",
                        valueColor = if (snapshot.hasPhonePermission) telemetryColors.excellent else telemetryColors.fair,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = "الموقع التقريبي للأبراج (COARSE_LOCATION)",
                        value = if (snapshot.hasCoarseLocationPermission) "ممنوح" else "غير ممنوح",
                        valueColor = if (snapshot.hasCoarseLocationPermission) telemetryColors.excellent else telemetryColors.fair,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = "إحصائيات استهلاك التطبيقات (USAGE_STATS)",
                        value = if (state.dataUsage.hasUsageAccess) "ممنوح" else "غير ممنوح",
                        valueColor = if (state.dataUsage.hasUsageAccess) telemetryColors.excellent else telemetryColors.fair,
                        isMonoValue = false
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (!state.dataUsage.hasUsageAccess) {
                        OutlinedButton(
                            onClick = {
                                val outcome = NetworkControlActions.openUsageAccessSettings(context)
                                when (outcome) {
                                    is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
                                    is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
                                    is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("settings_open_usage_access_button")
                        ) {
                            Text("منح صلاحية الوصول لإحصائيات الاستخدام")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            val outcome = NetworkControlActions.openAppPermissionsSettings(context)
                            when (outcome) {
                                is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
                                is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
                                is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_app_settings_button")
                    ) {
                        Text("إدارة الأذونات من إعدادات النظام")
                    }
                }
            }
        }

        // 4.5 Home Screen Widget & Background Monitoring Service
        item {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val widgetComponent = ComponentName(context, com.example.widget.NetworkStatusWidgetReceiver::class.java)
            val placedCount = try {
                appWidgetManager.getAppWidgetIds(widgetComponent).size
            } catch (_: Exception) {
                0
            }
            val canPinWidget = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                try {
                    appWidgetManager.isRequestPinAppWidgetSupported
                } catch (_: Exception) {
                    false
                }
            val bgSyncIntervalSec = batterySaver.effectiveBackgroundSyncIntervalSec

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (state.isBackgroundServiceRunning) telemetryColors.excellent.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "الودجت والمراقبة بالخلفية",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = if (state.isBackgroundServiceRunning) "خدمة نشطة" else "متوقفة",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (state.isBackgroundServiceRunning) telemetryColors.excellent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "تشغّل خدمة أمامية (Foreground Service) لتحديث قوة الإشارة (dBm ونوع الشبكة والمشغل) وآخر فحص سرعة تلقائياً على الودجت حتى بعد إغلاق التطبيق، مع احترام فترات توفير البطارية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تحديث الودجت تلقائياً في الخلفية",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (batterySaver.isBatterySavingActive) {
                                    "توفير الطاقة نشط: مزامنة كل $bgSyncIntervalSec ثانية"
                                } else {
                                    "الوضع القياسي: مزامنة كل $bgSyncIntervalSec ثانية وعند تغيّر الإشارة أو السرعة"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (batterySaver.isBatterySavingActive) telemetryColors.fair else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.backgroundMonitoringEnabled,
                            onCheckedChange = { enabled ->
                                onSetBackgroundMonitoringEnabled(enabled)
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !autoSwitch.hasNotificationPermission
                                ) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.testTag("background_monitoring_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TelemetryKeyValueRow(
                        label = "عدد الودجت المثبتة حالياً",
                        value = if (placedCount > 0) "$placedCount نشط" else "غير مضاف بعد",
                        valueColor = if (placedCount > 0) telemetryColors.excellent else MaterialTheme.colorScheme.onSurfaceVariant,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = "فاصل المزامنة الخلفية الفعلي",
                        value = if (prefs.backgroundMonitoringEnabled) "كل $bgSyncIntervalSec ثانية" else "تحديث يدوي من الودجت",
                        valueColor = if (batterySaver.isBatterySavingActive && prefs.backgroundMonitoringEnabled) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
                        isMonoValue = false
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canPinWidget) {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        val requested = appWidgetManager.requestPinAppWidget(widgetComponent, null, null)
                                        onShowMessage(
                                            if (requested) "تم إرسال طلب إضافة الودجت للشاشة الرئيسية"
                                            else "أضف الودجت بالضغط مطولاً على الشاشة الرئيسية"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pin_home_widget_button")
                            ) {
                                Text("إضافة للشاشة")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onRefreshHomeWidgets()
                                onShowMessage("تم تحديث بيانات الودجت")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_home_widget_button")
                        ) {
                            Text("تحديث الودجت")
                        }
                    }
                }
            }
        }

        // 4.7 Export Reports & Telemetry (CSV)
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Assessment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "تصدير التقارير وسجلات التشخيص (CSV)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "شارك سجلات اختبارات السرعة والتشخيص ومواقع خريطة التغطية لتقديم تقارير احترافية لشركة الاتصالات أو الاحتفاظ بسجلك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onExportDiagnosticLogs()
                                onShowMessage("جارٍ تجهيز ملف CSV لسجلات التشخيص...")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_diagnostic_logs_button")
                        ) {
                            Text("تصدير سجل التشخيص")
                        }
                        OutlinedButton(
                            onClick = {
                                onExportSignalSpots()
                                onShowMessage("جارٍ تجهيز ملف CSV لخريطة التغطية...")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_coverage_spots_button")
                        ) {
                            Text("تصدير خريطة التغطية")
                        }
                    }
                }
            }
        }

        // 5. Transparent Android System Constraints Note
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "حول صلاحيات أندرويد للشبكة",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "يقيد نظام أندرويد التبديل الصامت لبيانات الجوال أو وضع الطيران أو قفل 4G/5G بدون صلاحيات النظام أو المشغل، لذلك توفر الأداة وصولاً فورياً ومباشراً إلى لوحات التحكم الرسمية وقائمة الراديو الخاصة بالنظام، إلى جانب مراقبة فورية وفحص حقيقي للاتصال.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
