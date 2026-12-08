package com.cellzing.networktools.ui.screens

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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.ControlLaunchOutcome
import com.cellzing.networktools.data.network.NetworkControlActions
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.components.ControlActionTile
import com.cellzing.networktools.ui.components.PreferredNetworkToggleCard
import com.cellzing.networktools.ui.components.RealtimeSignal60sRechartsCard
import com.cellzing.networktools.ui.components.SignalArcGauge
import com.cellzing.networktools.ui.components.formatDataSize
import com.cellzing.networktools.ui.components.formatThroughput
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import kotlin.math.roundToInt

@Composable
fun ControlDashboardScreen(
    state: NetworkUiState,
    onPermissionsUpdated: () -> Unit,
    onRefreshNow: () -> Unit,
    onQuickDiagnosticsClick: () -> Unit,
    onOpenDataUsageClick: () -> Unit,
    onOpenSimComparison: () -> Unit = {},
    onOpenLiveTelemetry: () -> Unit = {},
    onSelectPreferredNetworkMode: (PreferredNetworkTarget) -> Unit,
    onStartQuickNetworkReset: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = appStrings()
    val snapshot = state.telemetry
    val telemetryColors = LocalTelemetryColors.current
    val useMbps = state.preferences.useMbps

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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Atmospheric Hero & Live Signal Gauge Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_network_hero),
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        alpha = 0.24f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(268.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(268.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                                    )
                                )
                            )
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val statusColor = when {
                                    snapshot.isConnected && snapshot.isValidated -> telemetryColors.excellent
                                    snapshot.isConnected -> telemetryColors.fair
                                    else -> telemetryColors.poor
                                }
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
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
                                    color = statusColor
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.sunlightStatus.isHighContrastActive) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = telemetryColors.fair.copy(alpha = 0.20f),
                                        border = BorderStroke(1.2.dp, telemetryColors.fair),
                                        modifier = Modifier.testTag("sunlight_contrast_badge")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.WbSunny,
                                                contentDescription = stringResource(R.string.sunlight_mode_badge),
                                                tint = telemetryColors.fair,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            val luxLabel = state.sunlightStatus.currentLux?.let { "${it.toInt()} Lux" } ?: s.active
                                            Text(
                                                text = "${stringResource(R.string.sunlight_mode_badge)} • $luxLabel",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }

                                if (state.autoSwitch.isBelowThreshold && !state.autoSwitch.isAlertVisible) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = telemetryColors.poor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, telemetryColors.poor.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("signal_watchdog_countdown_badge")
                                    ) {
                                        Text(
                                            text = "${s.weakWatchdogPrefix} ${state.autoSwitch.lowSignalElapsedSec}/${state.autoSwitch.thresholdDurationSec}${s.secondsUnit}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = telemetryColors.poor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }

                                if (state.isBackgroundServiceRunning) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = telemetryColors.good.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, telemetryColors.good.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("background_monitoring_active_badge")
                                    ) {
                                        Text(
                                            text = s.backgroundActiveBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = telemetryColors.good,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }

                                if (state.batterySaver.isBatterySavingActive) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = telemetryColors.fair.copy(alpha = 0.16f),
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
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${s.batterySavingBadgePrefix} ${state.batterySaver.effectiveScanIntervalSec}${s.secondsUnit}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = telemetryColors.fair
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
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
                        }

                        Spacer(modifier = Modifier.height(6.dp))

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
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (snapshot.activeTransport == TransportType.CELLULAR) {
                                        "${s.cellularNetworkPrefix} ${snapshot.cellularTechLabel}"
                                    } else {
                                        "${s.operatorPrefix} ${snapshot.simOperatorName} (${snapshot.cellularTechLabel})"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            SignalArcGauge(
                                signalDbm = snapshot.signalDbm,
                                signalLevel = snapshot.signalLevel,
                                quality = snapshot.signalQuality,
                                techLabel = if (snapshot.cellularTechLabel.isNotBlank() &&
                                    snapshot.cellularTechLabel != "غير محدد" &&
                                    snapshot.cellularTechLabel != "--"
                                ) {
                                    snapshot.cellularTechLabel
                                } else {
                                    snapshot.activeTransport.localizedLabel(s)
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Live Rx / Tx throughput chips with uniform size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThroughputMiniPill(
                                icon = Icons.Rounded.ArrowDownward,
                                label = formatThroughput(snapshot.downloadSpeedBps, useMbps),
                                color = telemetryColors.download,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            ThroughputMiniPill(
                                icon = Icons.Rounded.ArrowUpward,
                                label = formatThroughput(snapshot.uploadSpeedBps, useMbps),
                                color = telemetryColors.upload,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${s.sessionMobileUsagePrefix} ↓ ${formatDataSize(snapshot.sessionMobileRxBytes)}  ↑ ${formatDataSize(snapshot.sessionMobileTxBytes)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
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
                                tint = MaterialTheme.colorScheme.tertiary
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
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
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

        // 2.5 Real-Time 60-Second Signal Fluctuation Chart (Recharts/D3)
        item(key = "dashboard_realtime_60s_chart") {
            RealtimeSignal60sRechartsCard(
                snapshot = snapshot,
                onOpenFullMonitor = onOpenLiveTelemetry
            )
        }

        // 3. Primary Quick Toggle Panel & Radio Info Highlight Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { dispatchControl(NetworkControlActions.openInternetPanel(context)) },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("internet_panel_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.quickInternetPanelBtn)
                }

                FilledTonalButton(
                    onClick = onQuickDiagnosticsClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("quick_diagnostics_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.checkNetworkNowBtn)
                }
            }
        }

        // 3.15 Quick Network Reset Card (Airplane Mode Toggle Assistant)
        item {
            OutlinedButton(
                onClick = onStartQuickNetworkReset,
                border = BorderStroke(1.dp, telemetryColors.poor.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = telemetryColors.poor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quick_network_reset_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = s.quickNetworkResetBtn,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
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
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, quotaColor.copy(alpha = 0.4f)),
                onClick = onOpenDataUsageClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_data_usage_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.DataUsage,
                                contentDescription = null,
                                tint = quotaColor
                            )
                            Spacer(modifier = Modifier.width(8.dp))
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
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = quotaColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "$pct%",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = quotaColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { ratio.coerceAtLeast(0.02f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = quotaColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onOpenDataUsageClick,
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

        // 4. Network Control Deck Title
        item {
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
                    Text("*#*#4636#*#*", fontFamily = JetBrainsMonoFontFamily)
                }
            }
        }

        // 5. Responsive Grid of Real Android System Network Controls
        item {
            val simCompTitle = stringResource(R.string.sim_comparison_title)
            val simCompSubtitle = stringResource(R.string.sim_comparison_card_subtitle)
            val tiles = remember(s, telemetryColors, simCompTitle, simCompSubtitle, context, onOpenSimComparison, onStartQuickNetworkReset, onShowMessage) {
                listOf(
                    ControlTileSpec(
                        title = simCompTitle,
                        subtitle = simCompSubtitle,
                        icon = Icons.Rounded.SimCard,
                        accent = telemetryColors.good,
                        tag = "control_sim_comparison",
                        action = onOpenSimComparison
                    ),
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
                        accent = Color(0xFF8B7BFF),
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
                        accent = Color(0xFF38BDF8),
                        tag = "control_vpn",
                        action = { dispatchControl(NetworkControlActions.openVpnSettings(context)) }
                    )
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoColumns = maxWidth >= 560.dp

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
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    textDirection = TextDirection.Ltr
                ),
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
