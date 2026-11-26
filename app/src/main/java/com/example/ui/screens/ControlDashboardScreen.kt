package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.network.ControlLaunchOutcome
import com.example.data.network.NetworkControlActions
import com.example.data.network.PreferredNetworkTarget
import com.example.data.network.TransportType
import com.example.ui.NetworkUiState
import com.example.ui.components.AiDataAnalystCard
import com.example.ui.components.ControlActionTile
import com.example.ui.components.DownloadSpeedGaugeCard
import com.example.ui.components.NetworkScanCard
import com.example.ui.components.NocHairlineDivider
import com.example.ui.components.NocHudCard
import com.example.ui.components.NocStatusPill
import com.example.ui.components.PreferredNetworkToggleCard
import com.example.ui.components.RechartsSignalFluctuationCard
import com.example.ui.components.SignalArcGauge
import com.example.ui.components.formatDataSize
import com.example.ui.components.formatThroughput
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlDashboardScreen(
    state: NetworkUiState,
    onPermissionsUpdated: () -> Unit,
    onRefreshNow: () -> Unit,
    onQuickDiagnosticsClick: () -> Unit,
    onOpenDataUsageClick: () -> Unit,
    onSelectPreferredNetworkMode: (PreferredNetworkTarget) -> Unit,
    onStartQuickNetworkReset: () -> Unit,
    onRunNetworkScan: () -> Unit,
    onRunAiAnalysis: () -> Unit,
    onSetAiProvider: (String) -> Unit,
    onRecordCurrentSignal: () -> Unit = {},
    onSeedSampleFluctuations: () -> Unit = {},
    onPruneFluctuations: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snapshot = state.telemetry
    val telemetryColors = LocalTelemetryColors.current
    val useMbps = state.preferences.useMbps
    val s = appStrings()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsUpdated()
    }

    fun dispatchControl(outcome: ControlLaunchOutcome) {
        when (outcome) {
            is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. NOC Cellular Hero & Live RF Signal Gauge Card
        item {
            val statusColor = when {
                snapshot.isConnected && snapshot.isValidated -> telemetryColors.excellent
                snapshot.isConnected -> telemetryColors.fair
                else -> telemetryColors.poor
            }

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_network_hero),
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        alpha = 0.20f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(276.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(276.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.30f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )
                    // 2.dp top semantic status bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(statusColor.copy(alpha = 0.85f))
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        snapshot.isConnected && snapshot.isValidated ->
                                            "${stringResource(R.string.status_connected)} • ${snapshot.activeTransport.localizedLabel(s)}"
                                        snapshot.isConnected ->
                                            "${stringResource(R.string.status_limited)} • ${snapshot.activeTransport.localizedLabel(s)}"
                                        else -> stringResource(R.string.status_disconnected)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = onRefreshNow,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_telemetry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = s.refreshTelemetryCd,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Critical Monitoring Status Pills (Watchdog / Background Monitor / Battery Saver)
                        val hasMonitoringBadges =
                            (state.autoSwitch.isBelowThreshold && !state.autoSwitch.isAlertVisible) ||
                                state.isBackgroundServiceRunning ||
                                state.batterySaver.isBatterySavingActive

                        if (hasMonitoringBadges) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (state.autoSwitch.isBelowThreshold && !state.autoSwitch.isAlertVisible) {
                                    NocStatusPill(
                                        text = "${s.weakWatchdogPrefix} ${state.autoSwitch.lowSignalElapsedSec}/${state.autoSwitch.thresholdDurationSec}${s.secondsUnit}",
                                        color = telemetryColors.poor,
                                        showDot = true,
                                        isMono = true,
                                        modifier = Modifier.testTag("signal_watchdog_countdown_badge")
                                    )
                                }

                                if (state.isBackgroundServiceRunning) {
                                    NocStatusPill(
                                        text = s.backgroundActiveBadge,
                                        color = telemetryColors.excellent,
                                        showDot = true,
                                        isMono = false,
                                        modifier = Modifier.testTag("background_monitoring_active_badge")
                                    )
                                }

                                if (state.batterySaver.isBatterySavingActive) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = telemetryColors.fair.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, telemetryColors.fair.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("battery_saver_active_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BatterySaver,
                                                contentDescription = s.settingsBatteryTitle,
                                                tint = telemetryColors.fair,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${s.batterySavingBadgePrefix} ${state.batterySaver.effectiveScanIntervalSec}${s.secondsUnit}",
                                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                                                color = telemetryColors.fair
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = snapshot.carrierName,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = if (snapshot.activeTransport == TransportType.CELLULAR) {
                                        "${s.cellularNetworkPrefix} ${snapshot.cellularTechLabel}"
                                    } else {
                                        "${s.operatorPrefix} ${snapshot.simOperatorName} (${snapshot.cellularTechLabel})"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                // Live Rx / Tx throughput chips
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ThroughputMiniPill(
                                        icon = Icons.Rounded.ArrowDownward,
                                        label = formatThroughput(snapshot.downloadSpeedBps, useMbps),
                                        color = telemetryColors.download
                                    )
                                    ThroughputMiniPill(
                                        icon = Icons.Rounded.ArrowUpward,
                                        label = formatThroughput(snapshot.uploadSpeedBps, useMbps),
                                        color = telemetryColors.upload
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            SignalArcGauge(
                                signalDbm = snapshot.signalDbm,
                                signalLevel = snapshot.signalLevel,
                                quality = snapshot.signalQuality,
                                techLabel = if (snapshot.cellularTechLabel != "غير محدد" &&
                                    snapshot.cellularTechLabel != s.unspecified &&
                                    snapshot.cellularTechLabel != "--"
                                ) {
                                    snapshot.cellularTechLabel
                                } else {
                                    snapshot.activeTransport.localizedLabel(s)
                                }
                            )
                        }

                        NocHairlineDivider(verticalPadding = 10.dp)

                        Text(
                            text = "${s.sessionMobileUsagePrefix} ↓ ${formatDataSize(snapshot.sessionMobileRxBytes)}  •  ↑ ${formatDataSize(snapshot.sessionMobileTxBytes)}",
                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Runtime Permission Banner (if READ_PHONE_STATE or COARSE_LOCATION not granted)
        item {
            AnimatedVisibility(visible = !snapshot.hasPhonePermission || !snapshot.hasCoarseLocationPermission) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = telemetryColors.fair.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, telemetryColors.fair.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = telemetryColors.fair
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.permission_banner_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.permission_banner_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_PHONE_STATE,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = telemetryColors.fair,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("grant_permissions_button")
                        ) {
                            Text(stringResource(R.string.permission_grant_btn))
                        }
                    }
                }
            }
        }

        // 2.5 Animated Live Download Speedometer Gauge
        item {
            DownloadSpeedGaugeCard(
                downloadSpeedBps = snapshot.downloadSpeedBps,
                uploadSpeedBps = snapshot.uploadSpeedBps,
                downloadHistoryKbps = snapshot.downloadHistoryKbps,
                linkDownKbps = snapshot.linkDownKbps,
                isConnected = snapshot.isConnected,
                transportLabel = snapshot.activeTransport.localizedLabel(s),
                useMbps = useMbps
            )
        }

        // 3. Primary Quick Actions & Quick Network Reset Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { dispatchControl(NetworkControlActions.openInternetPanel(context)) },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("internet_panel_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.quickInternetPanelBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    FilledTonalButton(
                        onClick = onQuickDiagnosticsClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quick_diagnostics_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.checkNetworkNowBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = onStartQuickNetworkReset,
                    border = BorderStroke(1.dp, telemetryColors.poor.copy(alpha = 0.50f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = telemetryColors.poor.copy(alpha = 0.06f),
                        contentColor = telemetryColors.poor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("quick_network_reset_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = s.quickNetworkResetBtn,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // 3.2 In-App Preferred Network Mode Lock (5G Only / 4G Only / Auto / 3G / 2G)
        item {
            PreferredNetworkToggleCard(
                selectedModeId = state.preferences.preferredNetworkMode,
                activeCellularTechLabel = snapshot.cellularTechLabel,
                modemLockStatus = state.modemLockStatus,
                onSelectMode = { target ->
                    onSelectPreferredNetworkMode(target)
                },
                onOpenRadioInfo = {
                    dispatchControl(NetworkControlActions.openRadioInfoMenu(context))
                }
            )
        }

        // 3.5 Data Usage & Limit Visual Summary Card
        item {
            val usage = state.dataUsage
            val prefs = state.preferences
            val limitBytes = (prefs.monthlyDataLimitGb.toDouble() * 1_073_741_824.0).toLong().coerceAtLeast(1L)
            val ratio = (usage.cycleMobileBytes.toDouble() / limitBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            val pct = ((usage.cycleMobileBytes.toDouble() / limitBytes.toDouble()) * 100.0).roundToInt()
            val quotaColor = when {
                pct >= 100 -> telemetryColors.poor
                pct >= prefs.dataWarningThresholdPercent -> telemetryColors.fair
                else -> telemetryColors.excellent
            }

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, quotaColor.copy(alpha = 0.4f)),
                onClick = onOpenDataUsageClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_data_usage_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = quotaColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, quotaColor.copy(alpha = 0.30f)),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.DataUsage,
                                        contentDescription = null,
                                        tint = quotaColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = s.dataUsageMonitorCardTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (usage.hasUsageAccess) {
                                        "${usage.apps.size} ${s.dataUsageAppsCountPrefix} • ${formatDataSize(usage.cycleMobileBytes)} / ${prefs.monthlyDataLimitGb.roundToInt()} GB"
                                    } else {
                                        s.dataUsageTapSubtitle
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        NocStatusPill(
                            text = "$pct%",
                            color = quotaColor,
                            showDot = false,
                            isMono = true
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { ratio.coerceAtLeast(0.02f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = quotaColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onOpenDataUsageClick,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_data_usage_monitor_button")
                    ) {
                        Icon(Icons.Rounded.DataUsage, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.dataUsageViewChartsBtn)
                    }
                }
            }
        }

        // 3.7 Recharts Signal Fluctuation Chart (Local Room Database)
        item {
            RechartsSignalFluctuationCard(
                recordedFluctuations = state.signalFluctuations,
                onRecordCurrentSnapshot = onRecordCurrentSignal,
                onSeedSampleFluctuations = onSeedSampleFluctuations,
                onPruneOldRecords = onPruneFluctuations
            )
        }

        // 3.8 Network Scan Service Card
        item {
            NetworkScanCard(
                isScanning = state.isNetworkScanning,
                scanResult = state.networkScanResult,
                onRunScan = onRunNetworkScan
            )
        }

        // 3.9 AI Data Analyst Card
        item {
            AiDataAnalystCard(
                isAnalyzing = state.isAiAnalyzing,
                aiReport = state.aiReport,
                aiProvider = state.preferences.aiProvider,
                openRouterModel = state.preferences.openRouterModel,
                onSetAiProvider = onSetAiProvider,
                onRunAiAnalysis = onRunAiAnalysis
            )
        }

        // 4. Network Control Deck Title
        item {
            Column {
                NocHairlineDivider(verticalPadding = 4.dp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.control_deck_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedButton(
                        onClick = { dispatchControl(NetworkControlActions.openTestingDialerCode(context)) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dialer_code_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dialpad,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "*#*#4636#*#*",
                            style = MaterialTheme.typography.labelMedium.tabularMono()
                        )
                    }
                }
            }
        }

        // 5. Responsive Grid of Real Android System Network Controls
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoColumns = maxWidth >= 560.dp
                val tiles = listOf(
                    ControlTileSpec(
                        title = s.tileRadioTitle,
                        subtitle = s.tileRadioSub,
                        icon = Icons.Rounded.SettingsInputAntenna,
                        accent = telemetryColors.excellent,
                        tag = "control_radio_info",
                        action = { dispatchControl(NetworkControlActions.openRadioInfoMenu(context)) }
                    ),
                    ControlTileSpec(
                        title = s.tileMobileTitle,
                        subtitle = s.tileMobileSub,
                        icon = Icons.Rounded.SimCard,
                        accent = telemetryColors.good,
                        tag = "control_mobile_settings",
                        action = { dispatchControl(NetworkControlActions.openMobileNetworkSettings(context)) }
                    ),
                    ControlTileSpec(
                        title = s.tileOperatorTitle,
                        subtitle = s.tileOperatorSub,
                        icon = Icons.Rounded.CellTower,
                        accent = telemetryColors.excellent,
                        tag = "control_operator",
                        action = { dispatchControl(NetworkControlActions.openOperatorSelection(context)) }
                    ),
                    ControlTileSpec(
                        title = s.tileApnTitle,
                        subtitle = s.tileApnSub,
                        icon = Icons.Rounded.Router,
                        accent = telemetryColors.fair,
                        tag = "control_apn",
                        action = { dispatchControl(NetworkControlActions.openApnSettings(context)) }
                    ),
                    ControlTileSpec(
                        title = s.tileResetTitle,
                        subtitle = s.tileResetSub,
                        icon = Icons.Rounded.AirplanemodeActive,
                        accent = telemetryColors.poor,
                        tag = "control_airplane",
                        action = onStartQuickNetworkReset
                    ),
                    ControlTileSpec(
                        title = s.tileDataSaverTitle,
                        subtitle = s.tileDataSaverSub,
                        icon = Icons.Rounded.DataSaverOn,
                        accent = telemetryColors.excellent,
                        tag = "control_data_saver",
                        action = { dispatchControl(NetworkControlActions.openDataSaverSettings(context)) }
                    ),
                    ControlTileSpec(
                        title = s.tileWifiTitle,
                        subtitle = s.tileWifiSub,
                        icon = Icons.Rounded.Wifi,
                        accent = telemetryColors.good,
                        tag = "control_wifi",
                        action = { dispatchControl(NetworkControlActions.openWifiSettings(context)) }
                    ),
                    ControlTileSpec(
                        title = s.tileVpnTitle,
                        subtitle = s.tileVpnSub,
                        icon = Icons.Rounded.VpnLock,
                        accent = telemetryColors.good,
                        tag = "control_vpn",
                        action = { dispatchControl(NetworkControlActions.openVpnSettings(context)) }
                    )
                )

                if (twoColumns) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tiles.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { spec ->
                                    ControlActionTile(
                                        title = spec.title,
                                        subtitle = spec.subtitle,
                                        icon = spec.icon,
                                        accentColor = spec.accent,
                                        testTag = spec.tag,
                                        onClick = spec.action,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tiles.forEach { spec ->
                            ControlActionTile(
                                title = spec.title,
                                subtitle = spec.subtitle,
                                icon = spec.icon,
                                accentColor = spec.accent,
                                testTag = spec.tag,
                                onClick = spec.action
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class ControlTileSpec(
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accent: Color,
    val tag: String,
    val action: () -> Unit
)

@Composable
private fun ThroughputMiniPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.40f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}
