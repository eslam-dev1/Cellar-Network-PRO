package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.NetworkTelemetrySnapshot
import com.example.data.network.SignalQuality
import com.example.ui.NetworkUiState
import com.example.ui.components.CellTowerGoogleMapCard
import com.example.ui.components.CellularSignalMonitorPanel
import com.example.ui.components.LiveTelemetryChart
import com.example.ui.components.RsrpSinrD3LiveChartCard
import com.example.ui.components.SignalCoverageMapSection
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.components.formatThroughput
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.TabularMonoStyle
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
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot = state.telemetry
    val useMbps = state.preferences.useMbps
    val coroutineScope = rememberCoroutineScope()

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
                    SignalCoverageMapSection(
                        snapshot = snapshot,
                        currentLocation = state.currentLocation,
                        spots = state.signalSpots,
                        isRouteTrackingEnabled = state.preferences.routeTrackingEnabled,
                        onToggleRouteTracking = { enabled ->
                            onToggleRouteTracking(enabled)
                            onShowMessage(
                                if (enabled) "تم تفعيل التسجيل التلقائي لنقاط المسار"
                                else "تم إيقاف التسجيل التلقائي لنقاط المسار"
                            )
                        },
                        onCaptureRoutePointNow = { lat, lon ->
                            onCaptureRoutePointNow(lat, lon)
                            onShowMessage("تمت إضافة قراءة الإشارة الحالية إلى المسار")
                        },
                        onClearRouteSamples = {
                            onClearRouteSamples()
                            onShowMessage("تم مسح نقاط المسار المسجلة")
                        },
                        onSaveSpot = { zone, lat, lon, note ->
                            onSaveSignalSpot(zone, lat, lon, note)
                            onShowMessage("تم حفظ نقطة التغطية على الخريطة")
                        },
                        onDeleteSpot = { id ->
                            onDeleteSignalSpot(id)
                            onShowMessage("تم حذف النقطة من الخريطة")
                        },
                        onSeedVicinitySurvey = onSeedVicinitySurvey,
                        onShowMessage = onShowMessage
                    )
                }

                // 5. Google Maps Spatial Cell Tower & Coverage Direction View
                item(key = "google_maps_towers") {
                    CellTowerGoogleMapCard(
                        snapshot = snapshot,
                        currentLocation = state.currentLocation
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
                        SignalCoverageMapSection(
                            snapshot = snapshot,
                            currentLocation = state.currentLocation,
                            spots = state.signalSpots,
                            isRouteTrackingEnabled = state.preferences.routeTrackingEnabled,
                            onToggleRouteTracking = { enabled ->
                                onToggleRouteTracking(enabled)
                                onShowMessage(
                                    if (enabled) "تم تفعيل التسجيل التلقائي لنقاط المسار"
                                    else "تم إيقاف التسجيل التلقائي لنقاط المسار"
                                )
                            },
                            onCaptureRoutePointNow = { lat, lon ->
                                onCaptureRoutePointNow(lat, lon)
                                onShowMessage("تمت إضافة قراءة الإشارة الحالية إلى المسار")
                            },
                            onClearRouteSamples = {
                                onClearRouteSamples()
                                onShowMessage("تم مسح نقاط المسار المسجلة")
                            },
                            onSaveSpot = { zone, lat, lon, note ->
                                onSaveSignalSpot(zone, lat, lon, note)
                                onShowMessage("تم حفظ نقطة التغطية على الخريطة")
                            },
                            onDeleteSpot = { id ->
                                onDeleteSignalSpot(id)
                                onShowMessage("تم حذف النقطة من الخريطة")
                            },
                            onSeedVicinitySurvey = onSeedVicinitySurvey,
                            onShowMessage = onShowMessage
                        )
                    }
                    item(key = "landscape_google_maps_towers") {
                        CellTowerGoogleMapCard(
                            snapshot = snapshot,
                            currentLocation = state.currentLocation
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
                    label = "التدفق الحي",
                    value = formatThroughput(snapshot.downloadSpeedBps, useMbps),
                    accent = telemetryColors.download,
                    modifier = Modifier.weight(1.15f)
                )
                VerticalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.height(28.dp)
                )
                GlanceTelemetryCell(
                    label = if (hasGpsFix && isRouteTrackingEnabled) "تتبع GPS نشط" else "نقاط التغطية",
                    value = "$spotCount نقطة",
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
                    label = { Text("الإشارة", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.SignalCellularAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("field_jump_signal")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(2) },
                    label = { Text("RSRP & SINR", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("field_jump_rsrp_sinr")
                )
                FilterChip(
                    selected = false,
                    onClick = { onJumpToSection(3) },
                    label = { Text("التدفق", fontSize = 12.sp) },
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
                    label = { Text("الخريطة الحرارية", fontSize = 12.sp) },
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
                    label = { Text("الأبراج (Maps)", fontSize = 12.sp) },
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
    val telemetryColors = LocalTelemetryColors.current
    TelemetrySectionCard(
        title = "معدل التدفق الحي للشبكة",
        icon = Icons.Rounded.Speed
    ) {
        LiveTelemetryChart(
            values = snapshot.downloadHistoryKbps,
            lineColor = telemetryColors.good,
            emptyText = "جارٍ قياس حركة البيانات الفورية...",
            valueFormatter = { kbps ->
                val bytesPerSec = ((kbps * 1000f) / 8f).toLong()
                formatThroughput(bytesPerSec, useMbps)
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(6.dp))
        TelemetryKeyValueRow(
            label = "سعة الرابط المقدرة (تنزيل)",
            value = String.format(Locale.US, "%.1f Mbps", snapshot.linkDownKbps / 1000.0),
            valueColor = telemetryColors.download
        )
        TelemetryKeyValueRow(
            label = "سعة الرابط المقدرة (رفع)",
            value = String.format(Locale.US, "%.1f Mbps", snapshot.linkUpKbps / 1000.0),
            valueColor = telemetryColors.upload
        )
    }
}

@Composable
private fun NetworkRoutingSectionCard(
    snapshot: NetworkTelemetrySnapshot
) {
    val telemetryColors = LocalTelemetryColors.current
    TelemetrySectionCard(
        title = "عناوين الشبكة والـ DNS",
        icon = Icons.Rounded.Dns
    ) {
        TelemetryKeyValueRow("واجهة الشبكة", snapshot.interfaceName)
        TelemetryKeyValueRow(
            "حالة التحقق (Internet)",
            if (snapshot.isValidated) "مؤكد" else "غير مؤكد",
            valueColor = if (snapshot.isValidated) telemetryColors.excellent else telemetryColors.fair,
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            "شبكة محدودة (Metered)",
            if (snapshot.isMetered) "نعم" else "لا",
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            "VPN نشط",
            if (snapshot.isVpnActive) "مفعّل" else "غير مفعّل",
            valueColor = if (snapshot.isVpnActive) telemetryColors.good else MaterialTheme.colorScheme.onSurface,
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            "عنوان IPv4",
            snapshot.ipv4Addresses.firstOrNull() ?: "--"
        )
        TelemetryKeyValueRow(
            "عنوان IPv6",
            snapshot.ipv6Addresses.firstOrNull() ?: "--"
        )
        TelemetryKeyValueRow(
            "خوادم DNS",
            snapshot.dnsServers.joinToString(", ").ifBlank { "--" }
        )
        TelemetryKeyValueRow(
            "DNS الخاص (Private DNS)",
            if (snapshot.isPrivateDnsActive) (snapshot.privateDnsHost ?: "تلقائي") else "معطّل",
            isMonoValue = snapshot.isPrivateDnsActive && snapshot.privateDnsHost != null
        )
        snapshot.mtu?.let { mtu ->
            TelemetryKeyValueRow("حجم MTU", "$mtu bytes")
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
