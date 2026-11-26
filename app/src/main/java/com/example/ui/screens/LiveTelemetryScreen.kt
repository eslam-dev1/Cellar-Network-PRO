package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.NetworkUiState
import com.example.ui.components.CellularSignalMonitorPanel
import com.example.ui.components.LiveTelemetryChart
import com.example.ui.components.NocHairlineDivider
import com.example.ui.components.NocHudCard
import com.example.ui.components.NocSectionHeader
import com.example.ui.components.NocStatusPill
import com.example.ui.components.SignalCoverageMapSection
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.components.formatThroughput
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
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
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val snapshot = state.telemetry
    val telemetryColors = LocalTelemetryColors.current
    val useMbps = state.preferences.useMbps

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Real-Time Cellular Signal Strength (dBm) Monitor
        item {
            CellularSignalMonitorPanel(snapshot = snapshot)
        }

        // 1.5 Quick launch banner for Field Test Mode (Cell ID, Bandwidth, CA, Carrier)
        item {
            val serving = snapshot.fieldTest.servingCell
            NocHudCard(
                shape = MaterialTheme.shapes.medium,
                containerColor = telemetryColors.hudPanel,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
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
                        Icon(
                            imageVector = Icons.Rounded.SettingsInputAntenna,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = s.fieldTestBannerTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "CI ${serving?.cellId ?: "--"} • PCI ${serving?.pciOrPsc ?: "--"} • ${serving?.bandwidthLabel ?: "--"}",
                                style = MaterialTheme.typography.labelSmall.tabularMono(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onOpenFieldTestMode,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("telemetry_open_field_test_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(s.open)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
            }
        }

        // 2. Coverage Intensity Heatmap & Signal Coverage Map Overlay
        item {
            SignalCoverageMapSection(
                snapshot = snapshot,
                currentLocation = state.currentLocation,
                spots = state.signalSpots,
                isRouteTrackingEnabled = state.preferences.routeTrackingEnabled,
                onToggleRouteTracking = { enabled ->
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
                onShowMessage = onShowMessage
            )
        }

        // 3. Live Download Throughput Waveform
        item {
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
                NocHairlineDivider(verticalPadding = 8.dp)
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

        // 4. Cellular Radio & SIM Details
        item {
            TelemetrySectionCard(
                title = s.radioSimDetailsTitle,
                icon = Icons.Rounded.SimCard
            ) {
                TelemetryKeyValueRow(s.carrierLabel, snapshot.carrierName, isMonoValue = false)
                TelemetryKeyValueRow(s.simOperatorLabel, snapshot.simOperatorName, isMonoValue = false)
                TelemetryKeyValueRow(s.mccMncLabel, snapshot.mccMnc)
                TelemetryKeyValueRow(s.countryIsoLabel, snapshot.countryIso)
                TelemetryKeyValueRow(s.techLabel, snapshot.cellularTechLabel, valueColor = telemetryColors.excellent)
                TelemetryKeyValueRow(
                    s.dbmAsuLabel,
                    "${snapshot.signalDbm ?: "--"} dBm  /  ${snapshot.signalAsu ?: "--"} asu"
                )
                if (snapshot.rsrpDbm != null || snapshot.rsrqDb != null || snapshot.snrDb != null) {
                    TelemetryKeyValueRow(
                        "RSRP / RSRQ / SNR",
                        "${snapshot.rsrpDbm ?: "--"} / ${snapshot.rsrqDb ?: "--"} / ${snapshot.snrDb ?: "--"}"
                    )
                }
                TelemetryKeyValueRow(
                    s.roamingLabel,
                    if (snapshot.isRoaming) s.active else s.inactive,
                    valueColor = if (snapshot.isRoaming) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
                    isMonoValue = false
                )
                TelemetryKeyValueRow(
                    s.dataSaverLabel,
                    snapshot.dataSaverState.localizedLabel(s),
                    isMonoValue = false
                )

                if (snapshot.subscriptions.isNotEmpty()) {
                    NocHairlineDivider(verticalPadding = 8.dp)
                    Text(
                        text = "${s.activeSimsLabel} (${snapshot.subscriptions.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    snapshot.subscriptions.forEach { sim ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = telemetryColors.hudPanel,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SIM ${sim.slotIndex}: ${sim.displayName}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${sim.carrierName} • ${sim.countryIso}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (sim.isDefaultData) {
                                    NocStatusPill(
                                        text = s.telemetryDefaultDataBadge,
                                        color = telemetryColors.excellent,
                                        showDot = false,
                                        isMono = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Cell Towers Info
        item {
            TelemetrySectionCard(
                title = s.cellTowersTitle,
                icon = Icons.Rounded.CellTower
            ) {
                if (snapshot.cellTowers.isEmpty()) {
                    Text(
                        text = if (snapshot.hasCoarseLocationPermission) {
                            s.telemetryTowersEmptyPerm
                        } else {
                            s.telemetryTowersEmptyNoPerm
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot.cellTowers.forEach { tower ->
                            val towerColor = if (tower.isRegistered) telemetryColors.excellent else MaterialTheme.colorScheme.outlineVariant
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = telemetryColors.hudPanel,
                                border = BorderStroke(
                                    1.dp,
                                    if (tower.isRegistered) telemetryColors.excellent.copy(alpha = 0.45f) else towerColor
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = tower.technology,
                                                style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                                                color = if (tower.isRegistered) telemetryColors.excellent else MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            NocStatusPill(
                                                text = if (tower.isRegistered) s.telemetryCellConnected else s.telemetryCellNeighbor,
                                                color = if (tower.isRegistered) telemetryColors.excellent else telemetryColors.good,
                                                showDot = tower.isRegistered,
                                                isMono = false
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${tower.cellIdentity}  |  ${tower.trackingArea}",
                                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = tower.bandOrChannel,
                                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = tower.strengthDbm?.let { "$it dBm" } ?: "--",
                                        style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                                        color = if (tower.isRegistered) telemetryColors.excellent else telemetryColors.good
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. IP, DNS & Routing Properties
        item {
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
    }
}

@Composable
private fun TelemetrySectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    NocHudCard(
        shape = MaterialTheme.shapes.large,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        NocSectionHeader(
            title = title,
            icon = icon,
            iconTint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}
