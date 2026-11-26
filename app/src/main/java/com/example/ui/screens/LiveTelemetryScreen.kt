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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.components.SignalCoverageMapSection
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.components.formatThroughput
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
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
    val telemetryColors = LocalTelemetryColors.current
    val useMbps = state.preferences.useMbps

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Real-Time Cellular Signal Strength (dBm) Monitor
        item {
            CellularSignalMonitorPanel(snapshot = snapshot)
        }

        // 1.5 Quick launch banner for Field Test Mode (Cell ID, Bandwidth, CA, Carrier)
        item {
            val serving = snapshot.fieldTest.servingCell
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                text = "وضع الاختبار الميداني (Field Test)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "CI ${serving?.cellId ?: "--"} • PCI ${serving?.pciOrPsc ?: "--"} • ${serving?.bandwidthLabel ?: "--"}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onOpenFieldTestMode,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("telemetry_open_field_test_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("فتح")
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

        // 2. Live Download Throughput Waveform
        item {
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

        // 3. Cellular Radio & SIM Details
        item {
            TelemetrySectionCard(
                title = "تفاصيل الراديو والمشغل",
                icon = Icons.Rounded.SimCard
            ) {
                TelemetryKeyValueRow("مشغل الشبكة", snapshot.carrierName, isMonoValue = false)
                TelemetryKeyValueRow("مشغل الشريحة (SIM)", snapshot.simOperatorName, isMonoValue = false)
                TelemetryKeyValueRow("رمز الشبكة (MCC/MNC)", snapshot.mccMnc)
                TelemetryKeyValueRow("الدولة (ISO)", snapshot.countryIso)
                TelemetryKeyValueRow("تقنية الاتصال", snapshot.cellularTechLabel, valueColor = telemetryColors.excellent)
                TelemetryKeyValueRow(
                    "قوة الإشارة (dBm / ASU)",
                    "${snapshot.signalDbm ?: "--"} dBm  /  ${snapshot.signalAsu ?: "--"} asu"
                )
                if (snapshot.rsrpDbm != null || snapshot.rsrqDb != null || snapshot.snrDb != null) {
                    TelemetryKeyValueRow(
                        "RSRP / RSRQ / SNR",
                        "${snapshot.rsrpDbm ?: "--"} / ${snapshot.rsrqDb ?: "--"} / ${snapshot.snrDb ?: "--"}"
                    )
                }
                TelemetryKeyValueRow(
                    "التجوال (Roaming)",
                    if (snapshot.isRoaming) "نشط" else "غير نشط",
                    valueColor = if (snapshot.isRoaming) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
                    isMonoValue = false
                )
                TelemetryKeyValueRow(
                    "موفر البيانات (Data Saver)",
                    snapshot.dataSaverState.arabicLabel,
                    isMonoValue = false
                )

                if (snapshot.subscriptions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "الشرائح النشطة (${snapshot.subscriptions.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    snapshot.subscriptions.forEach { sim ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                                Column {
                                    Text(
                                        text = "SIM ${sim.slotIndex}: ${sim.displayName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${sim.carrierName} • ${sim.countryIso}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (sim.isDefaultData) {
                                    Surface(
                                        color = telemetryColors.excellent.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "بيانات افتراضية",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = telemetryColors.excellent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Cell Towers Info
        item {
            TelemetrySectionCard(
                title = "أبراج التغطية القريبة",
                icon = Icons.Rounded.CellTower
            ) {
                if (snapshot.cellTowers.isEmpty()) {
                    Text(
                        text = if (snapshot.hasCoarseLocationPermission) {
                            "لم يتم الإبلاغ عن معلومات الأبراج من شريحة المودم حالياً."
                        } else {
                            "يتطلب عرض معرفات الأبراج (PCI / TAC / ARFCN) منح إذن الموقع التقريبي من لوحة التحكم أو الإعدادات."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    snapshot.cellTowers.forEachIndexed { idx, tower ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${tower.technology} ${if (tower.isRegistered) "• متصل" else "• مجاور"}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (tower.isRegistered) telemetryColors.excellent else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${tower.cellIdentity}  |  ${tower.trackingArea}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = tower.bandOrChannel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = tower.strengthDbm?.let { "$it dBm" } ?: "--",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = telemetryColors.good
                            )
                        }
                    }
                }
            }
        }

        // 5. IP, DNS & Routing Properties
        item {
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
