package com.cellzing.networktools.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.components.CellTowerGoogleMapCard
import com.cellzing.networktools.ui.components.CellularSignalMonitorPanel
import com.cellzing.networktools.ui.components.LiveTelemetryChart
import com.cellzing.networktools.ui.components.RsrpSinrD3LiveChartCard
import com.cellzing.networktools.ui.components.SignalCoverageMapSection
import com.cellzing.networktools.ui.components.TelemetryKeyValueRow
import com.cellzing.networktools.ui.components.formatThroughput
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LiveTelemetryScreen(
    state: NetworkUiState,
    onToggleRouteTracking: (Boolean) -> Unit,
    onCaptureRoutePointNow: (Double, Double) -> Unit,
    onClearRouteSamples: () -> Unit,
    onSaveSignalSpot: (zoneCategory: String, latitude: Double, longitude: Double, note: String) -> Unit,
    onDeleteSignalSpot: (Long) -> Unit,
    onOpenFieldTestMode: () -> Unit,
    onSeedVicinitySurvey: () -> Unit = {},
    onPermissionsUpdated: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val snapshot = state.telemetry
    val useMbps = state.preferences.useMbps
    val coroutineScope = rememberCoroutineScope()

    val fineGrantedMsg = stringResource(R.string.fine_location_granted_msg)
    val fineDeniedMsg = stringResource(R.string.fine_location_denied_msg)
    val fineLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        onPermissionsUpdated()
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        onShowMessage(if (fineGranted) fineGrantedMsg else fineDeniedMsg)
    }

    val requestFineLocation: () -> Unit = {
        fineLocationLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Container-based orientation check: Portrait stacks cards by field-movement priority;
        // Landscape switches to a dual-column NOC cockpit putting map & signal side-by-side.
        val isLandscapeLayout = maxWidth > maxHeight && maxWidth >= 520.dp

        if (!isLandscapeLayout) {
            val portraitListState = rememberLazyListState()
            LazyColumn(
                state = portraitListState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("telemetry_portrait_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 0. Field-Movement Live Glance Strip & 1-Tap Quick-Jump Bar (Portrait)
                item(key = "field_glance") {
                    FieldMovementGlanceStrip(
                        snapshot = snapshot,
                        useMbps = useMbps,
                        hasGpsFix = state.currentLocation != null,
                        isRouteTrackingEnabled = state.preferences.routeTrackingEnabled,
                        spotCount = state.signalSpots.size,
                        onJumpToSection = { targetIndex ->
                            coroutineScope.launch {
                                portraitListState.animateScrollToItem(targetIndex)
                            }
                        }
                    )
                }

                // 1. Unified Signal Metrics & Radio Workspace (highest priority while walking)
                item(key = "signal_workspace") {
                    CellularSignalMonitorPanel(
                        snapshot = snapshot,
                        onOpenFieldTestMode = onOpenFieldTestMode
                    )
                }

                // 2. Real-Time 60s RSRP & SINR D3 Line Chart (Green/Amber/Red NOC zones)
                item(key = "rsrp_sinr_60s") {
                    RsrpSinrD3LiveChartCard(snapshot = snapshot)
                }

                // 3. Live Network Throughput (immediately accessible above map in Portrait)
                item(key = "throughput") {
                    LiveThroughputSectionCard(
                        snapshot = snapshot,
                        useMbps = useMbps
                    )
                }

                // 4. Coverage Intensity Heatmap & Signal Coverage Map Overlay
                item(key = "coverage_map") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AnimatedVisibility(visible = !snapshot.hasFineLocationPermission) {
                            FineLocationPermissionBanner(onGrantClick = requestFineLocation)
                        }
                        SignalCoverageMapSection(
                            snapshot = snapshot,
                            currentLocation = state.currentLocation,
                            spots = state.signalSpots,
                            isRouteTrackingEnabled = state.preferences.routeTrackingEnabled,
                            onToggleRouteTracking = { enabled ->
                                if (enabled && !snapshot.hasFineLocationPermission) {
                                    requestFineLocation()
                                }
                                onToggleRouteTracking(enabled)
                                onShowMessage(
                                    if (enabled) s.telemetryRouteStartedMsg
                                    else s.telemetryRouteStoppedMsg
                                )
                            },
                            onCaptureRoutePointNow = { lat, lon ->
                                onCaptureRoutePointNow(lat, lon)
                                onShowMessage(s.telemetryRoutePointAddedMsg)
                            },
                            onClearRouteSamples = {
                                onClearRouteSamples()
                                onShowMessage(s.telemetryRouteClearedMsg)
                            },
                            onSaveSpot = { zone, lat, lon, note ->
                                onSaveSignalSpot(zone, lat, lon, note)
                                onShowMessage(s.telemetrySpotSavedMsg)
                            },
                            onDeleteSpot = { id ->
                                onDeleteSignalSpot(id)
                                onShowMessage(s.telemetrySpotDeletedMsg)
                            },
                            onSeedVicinitySurvey = onSeedVicinitySurvey,
                            onRequestFineLocation = requestFineLocation,
                            onShowMessage = onShowMessage
                        )
                    }
                }

                // 5. Google Maps Spatial Cell Tower & Coverage Direction View
                item(key = "google_maps_towers") {
                    CellTowerGoogleMapCard(
                        snapshot = snapshot,
                        currentLocation = state.currentLocation,
                        spots = state.signalSpots,
                        onRequestFineLocation = requestFineLocation
                    )
                }

                // 6. IP, DNS & Routing Properties (reference details at bottom in Portrait)
                item(key = "network_routing") {
                    NetworkRoutingSectionCard(snapshot = snapshot)
                }
            }
        } else {
            // Landscape NOC Dual-Pane Layout: pairs Signal Metrics beside Coverage Map & Throughput
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .testTag("telemetry_landscape_grid"),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "landscape_signal") {
                        CellularSignalMonitorPanel(
                            snapshot = snapshot,
                            onOpenFieldTestMode = onOpenFieldTestMode
                        )
                    }
                    item(key = "landscape_rsrp_sinr_60s") {
                        RsrpSinrD3LiveChartCard(snapshot = snapshot)
                    }
                    item(key = "landscape_routing") {
                        NetworkRoutingSectionCard(snapshot = snapshot)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "landscape_map") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AnimatedVisibility(visible = !snapshot.hasFineLocationPermission) {
                                FineLocationPermissionBanner(onGrantClick = requestFineLocation)
                            }
                            SignalCoverageMapSection(
                                snapshot = snapshot,
                                currentLocation = state.currentLocation,
                                spots = state.signalSpots,
                                isRouteTrackingEnabled = state.preferences.routeTrackingEnabled,
                                onToggleRouteTracking = { enabled ->
                                    if (enabled && !snapshot.hasFineLocationPermission) {
                                        requestFineLocation()
                                    }
                                    onToggleRouteTracking(enabled)
                                    onShowMessage(
                                        if (enabled) s.telemetryRouteStartedMsg
                                        else s.telemetryRouteStoppedMsg
                                    )
                                },
                                onCaptureRoutePointNow = { lat, lon ->
                                    onCaptureRoutePointNow(lat, lon)
                                    onShowMessage(s.telemetryRoutePointAddedMsg)
                                },
                                onClearRouteSamples = {
                                    onClearRouteSamples()
                                    onShowMessage(s.telemetryRouteClearedMsg)
                                },
                                onSaveSpot = { zone, lat, lon, note ->
                                    onSaveSignalSpot(zone, lat, lon, note)
                                    onShowMessage(s.telemetrySpotSavedMsg)
                                },
                                onDeleteSpot = { id ->
                                    onDeleteSignalSpot(id)
                                    onShowMessage(s.telemetrySpotDeletedMsg)
                                },
                                onSeedVicinitySurvey = onSeedVicinitySurvey,
                                onRequestFineLocation = requestFineLocation,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                    item(key = "landscape_google_maps_towers") {
                        CellTowerGoogleMapCard(
                            snapshot = snapshot,
                            currentLocation = state.currentLocation,
                            spots = state.signalSpots,
                            onRequestFineLocation = requestFineLocation
                        )
                    }
                    item(key = "landscape_throughput") {
                        LiveThroughputSectionCard(
                            snapshot = snapshot,
                            useMbps = useMbps
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldMovementGlanceStrip(
    snapshot: NetworkTelemetrySnapshot,
    useMbps: Boolean,
    hasGpsFix: Boolean,
    isRouteTrackingEnabled: Boolean,
    spotCount: Int,
    onJumpToSection: (Int) -> Unit
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val signalColor = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("field_movement_glance_strip"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlanceTelemetryCell(
                    label = snapshot.cellularTechLabel,
                    value = snapshot.signalDbm?.let { "$it dBm" } ?: "--",
                    accent = signalColor,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.height(28.dp)
                )
                GlanceTelemetryCell(
                    label = s.throughputLiveTitle,
                    value = formatThroughput(snapshot.downloadSpeedBps, useMbps),
                    accent = telemetryColors.download,
                    modifier = Modifier.weight(1.15f)
                )
                VerticalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.height(28.dp)
                )
                GlanceTelemetryCell(
                    label = if (hasGpsFix && isRouteTrackingEnabled) s.mapRouteAutoTitle else s.mapTitle,
                    value = "$spotCount ${s.mapSamplesWord}",
                    accent = if (hasGpsFix) telemetryColors.good else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.95f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(1) },
                    label = { Text(stringResource(R.string.sim_comp_stat_signal), fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.SignalCellularAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("field_jump_signal")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(2) },
                    label = { Text("RSRP & SINR", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("field_jump_rsrp_sinr")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(3) },
                    label = { Text(s.throughputLiveTitle, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("field_jump_throughput")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(4) },
                    label = { Text(s.mapLayerHeatmapOnly, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Map,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("field_jump_map")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(5) },
                    label = { Text(stringResource(R.string.signal_tabs_towers, snapshot.cellTowers.size), fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CellTower,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("field_jump_towers_map")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(6) },
                    label = { Text("IP & DNS", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (hasGpsFix) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("field_jump_network")
                )
            }
        }
    }
}

@Composable
private fun GlanceTelemetryCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TabularMonoStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textDirection = TextDirection.Ltr
            ),
            color = accent,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LiveThroughputSectionCard(
    snapshot: NetworkTelemetrySnapshot,
    useMbps: Boolean
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    TelemetrySectionCard(
        title = s.throughputLiveTitle,
        icon = Icons.Rounded.Speed
    ) {
        LiveTelemetryChart(
            values = snapshot.downloadHistoryKbps,
            lineColor = telemetryColors.good,
            emptyText = s.throughputMeasuring,
            valueFormatter = { kbps ->
                val bytesPerSec = ((kbps * 1000f) / 8f).toLong()
                formatThroughput(bytesPerSec, useMbps)
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(6.dp))
        TelemetryKeyValueRow(
            label = s.linkCapDown,
            value = String.format(Locale.US, "%.1f Mbps", snapshot.linkDownKbps / 1000.0),
            valueColor = telemetryColors.download
        )
        TelemetryKeyValueRow(
            label = s.linkCapUp,
            value = String.format(Locale.US, "%.1f Mbps", snapshot.linkUpKbps / 1000.0),
            valueColor = telemetryColors.upload
        )
    }
}

@Composable
private fun NetworkRoutingSectionCard(
    snapshot: NetworkTelemetrySnapshot
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    TelemetrySectionCard(
        title = s.ipDnsTitle,
        icon = Icons.Rounded.Dns
    ) {
        TelemetryKeyValueRow(s.telemetryNetInterfaceLabel, snapshot.interfaceName)
        TelemetryKeyValueRow(
            s.telemetryInternetValidationLabel,
            if (snapshot.isValidated) s.confirmed else s.unconfirmed,
            valueColor = if (snapshot.isValidated) telemetryColors.excellent else telemetryColors.fair,
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            s.telemetryMeteredLabel,
            if (snapshot.isMetered) s.roamingYes else s.roamingNo,
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            s.telemetryVpnActiveLabel,
            if (snapshot.isVpnActive) s.enabled else s.disabled,
            valueColor = if (snapshot.isVpnActive) telemetryColors.good else MaterialTheme.colorScheme.onSurface,
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            s.telemetryIpv4Label,
            snapshot.ipv4Addresses.firstOrNull() ?: "--"
        )
        TelemetryKeyValueRow(
            s.telemetryIpv6Label,
            snapshot.ipv6Addresses.firstOrNull() ?: "--"
        )
        TelemetryKeyValueRow(
            s.telemetryDnsServersLabel,
            snapshot.dnsServers.joinToString(", ").ifBlank { "--" }
        )
        TelemetryKeyValueRow(
            s.telemetryPrivateDnsLabel,
            if (snapshot.isPrivateDnsActive) (snapshot.privateDnsHost ?: s.autoLabel) else s.disabled,
            isMonoValue = snapshot.isPrivateDnsActive && snapshot.privateDnsHost != null
        )
        snapshot.mtu?.let { mtu ->
            TelemetryKeyValueRow(s.telemetryMtuLabel, "$mtu bytes")
        }
    }
}

@Composable
private fun TelemetrySectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun FineLocationPermissionBanner(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fine_location_permission_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.GpsFixed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.fine_location_banner_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.fine_location_banner_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("grant_fine_location_button")
            ) {
                Text(stringResource(R.string.fine_location_grant_btn))
            }
        }
    }
}
