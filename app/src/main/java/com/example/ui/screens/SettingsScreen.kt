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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.network.ControlLaunchOutcome
import com.example.data.network.NetworkControlActions
import com.example.ui.NetworkUiState
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors

@Composable
fun SettingsScreen(
    state: NetworkUiState,
    onSetRefreshInterval: (Int) -> Unit,
    onSetDefaultHost: (String) -> Unit,
    onSetUseMbps: (Boolean) -> Unit,
    onSetThemeMode: (String) -> Unit,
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
    onShowMessage: (String) -> Unit,
    onSetAiProvider: (String) -> Unit = {},
    onSetOpenRouterApiKey: (String) -> Unit = {},
    onSetOpenRouterModel: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = appStrings()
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
            onShowMessage(s.settingsNotificationDeniedMsg)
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
                            text = s.settingsRefreshTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 5).forEach { sec ->
                            FilterChip(
                                selected = prefs.refreshIntervalSec == sec,
                                onClick = { onSetRefreshInterval(sec) },
                                label = { Text("$sec ${s.secondsUnit}") },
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
                                text = s.settingsBatteryTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = if (batterySaver.isBatterySavingActive) s.activeNow else s.standard,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = activeAccent
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TelemetryKeyValueRow(
                        label = s.settingsBatteryStatusLabel,
                        value = batterySaver.triggerReason,
                        valueColor = activeAccent,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = s.settingsEffectiveScanLabel,
                        value = "${s.everyPrefix} ${batterySaver.effectiveScanIntervalSec} ${s.secondsUnit}"
                    )
                    TelemetryKeyValueRow(
                        label = s.settingsLocationIntervalLabel,
                        value = if (batterySaver.isBatterySavingActive) s.settingsLocLowPower else s.settingsLocStandard,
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
                                text = s.settingsAutoBatteryTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = s.settingsAutoBatteryDesc,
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
                        text = s.settingsBatteryThresholdLabel,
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
                                text = s.settingsForceBatteryTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = s.settingsForceBatteryDesc,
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
                                text = s.settingsAutoSwitchTitle,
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
                        text = s.settingsAutoSwitchDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    TelemetryKeyValueRow(
                        label = s.settingsMonitorStatusLabel,
                        value = when {
                            !prefs.autoSwitchMonitorEnabled -> s.stopped
                            autoSwitch.isAlertVisible -> "${s.settingsAlertActive} (${autoSwitch.currentDbm ?: "--"} dBm)"
                            autoSwitch.isBelowThreshold -> "${s.settingsSustainedDrop} ${autoSwitch.lowSignalElapsedSec}/${autoSwitch.thresholdDurationSec}${s.resetSecondsShort}"
                            else -> "${s.settingsSignalStable} (${autoSwitch.currentDbm ?: "--"} dBm)"
                        },
                        valueColor = watchdogAccent,
                        isMonoValue = false
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = s.settingsCriticalDbmLabel,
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
                        text = s.settingsCriticalDurationLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { sec ->
                            FilterChip(
                                selected = prefs.criticalSignalDurationSec == sec,
                                enabled = prefs.autoSwitchMonitorEnabled,
                                onClick = { onSetCriticalSignalDurationSec(sec) },
                                label = { Text("$sec ${s.secondsUnit}") },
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
                                    text = s.settingsSysNotificationsTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (autoSwitch.hasNotificationPermission) {
                                        s.settingsSysNotificationsDescGranted
                                    } else {
                                        s.settingsSysNotificationsDescDenied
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
                                    text = s.settingsCriticalSoundTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = s.settingsCriticalSoundDesc,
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
                                    text = s.settingsCriticalVibTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = s.settingsCriticalVibDesc,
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
                                        s.settingsPocketTestSoundVibMsg
                                    prefs.criticalSignalSoundEnabled ->
                                        s.settingsPocketTestSoundMsg
                                    prefs.criticalSignalVibrationEnabled ->
                                        s.settingsPocketTestVibMsg
                                    else ->
                                        s.settingsPocketTestNoneMsg
                                }
                            )
                        },
                        enabled = prefs.criticalSignalSoundEnabled || prefs.criticalSignalVibrationEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("test_pocket_alert_button")
                    ) {
                        Text(s.settingsTestPocketAlertBtn)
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
                            Text(s.settingsGrantNotificationsBtn)
                        }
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
                                    text = s.settingsSpeedMbpsTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = s.settingsSpeedMbpsDesc,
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
                        text = s.settingsDefaultServerLabel,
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

        // 2.5 AI & OpenRouter Engine Settings
        item {
            var customApiKey by remember(prefs.openRouterApiKey) { mutableStateOf(prefs.openRouterApiKey) }
            val hasBuildConfigKey = BuildConfig.OPENROUTER_API_KEY.isNotBlank()
            val hasEffectiveKey = prefs.openRouterApiKey.isNotBlank() || hasBuildConfigKey

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = s.settingsAiProviderTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = s.settingsAiProviderDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = prefs.aiProvider == "gemini",
                            onClick = { onSetAiProvider("gemini") },
                            leadingIcon = {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            },
                            label = { Text("Google Gemini") },
                            modifier = Modifier.testTag("provider_chip_gemini")
                        )
                        FilterChip(
                            selected = prefs.aiProvider == "openrouter",
                            onClick = { onSetAiProvider("openrouter") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Hub, contentDescription = null)
                            },
                            label = { Text("OpenRouter API") },
                            modifier = Modifier.testTag("provider_chip_openrouter")
                        )
                    }

                    if (prefs.aiProvider == "openrouter") {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = s.settingsOpenRouterKeyTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                prefs.openRouterApiKey.isNotBlank() -> s.settingsOpenRouterKeyLocal
                                hasBuildConfigKey -> s.settingsOpenRouterKeySecrets
                                else -> s.settingsOpenRouterKeyPrompt
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasEffectiveKey) telemetryColors.excellent else telemetryColors.fair
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = customApiKey,
                            onValueChange = { customApiKey = it },
                            label = { Text(s.settingsOpenRouterKeyLabel) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Key, contentDescription = null)
                            },
                            trailingIcon = {
                                if (customApiKey.isNotBlank()) {
                                    IconButton(onClick = { customApiKey = "" }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = s.clear)
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("openrouter_api_key_input")
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSetOpenRouterApiKey(customApiKey.trim())
                                    onShowMessage(s.settingsKeySavedMsg)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_openrouter_key_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.settingsSaveKeyBtn)
                            }

                            if (prefs.openRouterApiKey.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        customApiKey = ""
                                        onSetOpenRouterApiKey("")
                                        onShowMessage(s.settingsKeyClearedMsg)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_openrouter_key_button")
                                ) {
                                    Text(s.settingsClearCustomKeyBtn)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = s.settingsOpenRouterModelTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${s.settingsActiveModelPrefix} ${prefs.openRouterModel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val models = listOf(
                            "meta-llama/llama-3.3-70b-instruct" to "Llama 3.3 70B",
                            "anthropic/claude-3.5-sonnet" to "Claude 3.5 Sonnet",
                            "openai/gpt-4o-mini" to "GPT-4o Mini",
                            "deepseek/deepseek-chat" to "DeepSeek V3",
                            "meta-llama/llama-3.2-3b-instruct:free" to "Llama 3.2 Free"
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            models.forEach { (modelId, label) ->
                                FilterChip(
                                    selected = prefs.openRouterModel == modelId,
                                    onClick = { onSetOpenRouterModel(modelId) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("model_chip_${modelId.replace('/', '_').replace(':', '_')}")
                                )
                            }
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
                            text = s.settingsThemeTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("dark" to s.settingsThemeDark, "light" to s.settingsThemeLight, "system" to s.settingsThemeSystem).forEach { (mode, label) ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_chip_$mode")
                            )
                        }
                    }
                }
            }
        }

        // 3.5 App Language Selection (Arabic, English, Chinese, Russian, Hindi, Spanish, Turkish, French)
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
                            text = s.settingsLanguageTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "system" to s.settingsLanguageAuto,
                            "ar" to "العربية",
                            "en" to "English",
                            "zh" to "中文",
                            "ru" to "Русский",
                            "hi" to "हिन्दी",
                            "es" to "Español",
                            "tr" to "Türkçe",
                            "fr" to "Français"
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
                            text = s.settingsPermissionsTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TelemetryKeyValueRow(
                        label = s.settingsPermPhoneLabel,
                        value = if (snapshot.hasPhonePermission) s.granted else s.notGranted,
                        valueColor = if (snapshot.hasPhonePermission) telemetryColors.excellent else telemetryColors.fair,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = s.settingsPermLocationLabel,
                        value = if (snapshot.hasCoarseLocationPermission) s.granted else s.notGranted,
                        valueColor = if (snapshot.hasCoarseLocationPermission) telemetryColors.excellent else telemetryColors.fair,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = s.settingsPermUsageLabel,
                        value = if (state.dataUsage.hasUsageAccess) s.granted else s.notGranted,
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
                            Text(s.settingsGrantUsageAccessBtn)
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
                        Text(s.settingsManagePermissionsBtn)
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
            val bgSyncIntervalSec = if (batterySaver.isBatterySavingActive) {
                45
            } else {
                maxOf(prefs.refreshIntervalSec * 5, 10)
            }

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
                                text = s.settingsWidgetTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = if (state.isBackgroundServiceRunning) s.runningService else s.stopped,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (state.isBackgroundServiceRunning) telemetryColors.excellent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = s.settingsWidgetDesc,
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
                                text = s.settingsWidgetBgToggleTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (batterySaver.isBatterySavingActive) {
                                    "${s.settingsWidgetBgSyncSavingPrefix} $bgSyncIntervalSec ${s.secondsUnit}"
                                } else {
                                    "${s.settingsWidgetBgStandard}: $bgSyncIntervalSec ${s.secondsUnit} • ${s.settingsWidgetBgSyncStandardNote}"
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
                        label = s.settingsWidgetCountLabel,
                        value = if (placedCount > 0) "$placedCount ${s.settingsWidgetCountActive}" else s.settingsWidgetCountNone,
                        valueColor = if (placedCount > 0) telemetryColors.excellent else MaterialTheme.colorScheme.onSurfaceVariant,
                        isMonoValue = false
                    )
                    TelemetryKeyValueRow(
                        label = s.settingsWidgetIntervalLabel,
                        value = if (prefs.backgroundMonitoringEnabled) "${s.everyPrefix} $bgSyncIntervalSec ${s.secondsUnit}" else s.settingsWidgetManual,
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
                                            if (requested) s.settingsPinWidgetSentMsg
                                            else s.settingsPinWidgetManualMsg
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pin_home_widget_button")
                            ) {
                                Text(s.settingsPinWidgetBtn)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onRefreshHomeWidgets()
                                onShowMessage(s.settingsWidgetUpdatedMsg)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_home_widget_button")
                        ) {
                            Text(s.settingsRefreshWidgetBtn)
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
                            text = s.settingsExportTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = s.settingsExportDesc,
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
                                onShowMessage(s.settingsExportLogsToast)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_diagnostic_logs_button")
                        ) {
                            Text(s.settingsExportLogsBtn)
                        }
                        OutlinedButton(
                            onClick = {
                                onExportSignalSpots()
                                onShowMessage(s.settingsExportSpotsToast)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_coverage_spots_button")
                        ) {
                            Text(s.settingsExportSpotsBtn)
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
                            text = s.settingsAndroidNoteTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = s.settingsAndroidNoteDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
