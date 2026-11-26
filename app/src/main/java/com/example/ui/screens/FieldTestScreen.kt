package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.FieldTestCellDetail
import com.example.data.network.NetworkTelemetrySnapshot
import com.example.data.network.TransportType
import com.example.ui.NetworkUiState
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.components.formatThroughput
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FieldTestScreen(
    state: NetworkUiState,
    onRefreshNow: () -> Unit,
    onPermissionsUpdated: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetryColors = LocalTelemetryColors.current
    val useMbps = state.preferences.useMbps

    var frozenSnapshot by remember { mutableStateOf<NetworkTelemetrySnapshot?>(null) }
    val isFrozen = frozenSnapshot != null
    val snapshot = frozenSnapshot ?: state.telemetry
    val fieldTest = snapshot.fieldTest
    val servingCell = fieldTest.servingCell

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsUpdated()
        onRefreshNow()
    }

    val signalAccent = when {
        snapshot.signalDbm == null -> MaterialTheme.colorScheme.onSurfaceVariant
        snapshot.signalDbm >= -85 -> telemetryColors.excellent
        snapshot.signalDbm >= -98 -> telemetryColors.good
        snapshot.signalDbm >= -110 -> telemetryColors.fair
        else -> telemetryColors.poor
    }

    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val updatedTimeText = remember(snapshot.lastUpdatedMillis) {
        timeFormatter.format(Date(snapshot.lastUpdatedMillis))
    }

    fun copyTechnicalSnapshot() {
        val report = buildFieldTestReport(snapshot)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("NetControl Field Test", report))
        onShowMessage("تم نسخ تقرير الاختبار الميداني التقني")
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("field_test_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Engineering Header & Controls
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, signalAccent.copy(alpha = 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    signalAccent.copy(alpha = 0.14f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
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
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (isFrozen) telemetryColors.fair else telemetryColors.excellent)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isFrozen) "قراءة مجمّدة • $updatedTimeText" else "مباشر • $updatedTimeText",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isFrozen) telemetryColors.fair else telemetryColors.excellent
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = fieldTest.overrideDisplayMode.takeIf { it != "قياسي" && it != "--" }
                                        ?: snapshot.cellularTechLabel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = signalAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = snapshot.carrierName,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${fieldTest.serviceStateLabel} • PLMN ${snapshot.mccMnc} • ${servingCell?.bandLabel ?: "--"}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = snapshot.signalDbm?.let { "$it dBm" } ?: "-- dBm",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = signalAccent
                                )
                                Text(
                                    text = "PCI ${servingCell?.pciOrPsc ?: "--"} • ${servingCell?.bandwidthLabel ?: "--"}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    frozenSnapshot = if (isFrozen) null else state.telemetry
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("field_test_freeze_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFrozen) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isFrozen) "استئناف البث" else "تجميد القراءة", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    frozenSnapshot = null
                                    onRefreshNow()
                                    onShowMessage("تم تحديث قراءات الاختبار الميداني")
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("field_test_refresh_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "تحديث",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تحديث", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = ::copyTechnicalSnapshot,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("field_test_copy_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "نسخ التقرير",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("نسخ", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Permission Prompt if Phone or Location missing
        if (!snapshot.hasPhonePermission || !snapshot.hasCoarseLocationPermission) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "أذونات مطلوبة لبيانات الأبراج والنطاق الترددي",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "يتطلب نظام أندرويد إذن الهاتف والموقع التقريبي لقراءة معرف البرج (Cell ID / PCI)، التردد (ARFCN)، وعرض النطاق الترددي.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("field_test_grant_permissions_button")
                        ) {
                            Text("منح الأذونات وقراءة البرج")
                        }
                    }
                }
            }
        }

        // 2. Serving Cell Identity (Cell ID, eNodeB/NCI, PCI, TAC, ARFCN, TA)
        item {
            FieldTestSectionCard(
                title = "معرّف البرج والخادوم المتصل (Serving Cell)",
                icon = Icons.Rounded.CellTower
            ) {
                if (servingCell == null) {
                    Text(
                        text = if (snapshot.hasCoarseLocationPermission) {
                            "لم يُبلّغ المودم عن خلية نشطة حالياً (تأكد من تفعيل الشريحة وعدم تفعيل وضع الطيران)."
                        } else {
                            "امنح إذن الموقع التقريبي أعلاه لعرض Cell ID و PCI و TAC و ARFCN."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val enbTitle = when (servingCell.technology) {
                        "5G NR" -> "NCI (Hex)"
                        "3G WCDMA" -> "RNC ID"
                        else -> "eNodeB ID"
                    }
                    val sectorTitle = when (servingCell.technology) {
                        "5G NR" -> "نوع الشبكة"
                        "3G WCDMA" -> "Local CID"
                        else -> "Sector / Cell"
                    }
                    val sectorValue = if (servingCell.technology == "5G NR") {
                        fieldTest.overrideDisplayMode
                    } else {
                        servingCell.sectorId
                    }

                    FieldMetricGrid(
                        items = listOf(
                            FieldMetricPair("معرف البرج (Cell ID)", servingCell.cellId, telemetryColors.excellent),
                            FieldMetricPair(enbTitle, servingCell.enbOrGnbId, telemetryColors.good),
                            FieldMetricPair(sectorTitle, sectorValue, MaterialTheme.colorScheme.onSurface),
                            FieldMetricPair("PCI / PSC", servingCell.pciOrPsc, MaterialTheme.colorScheme.primary),
                            FieldMetricPair("رمز المنطقة (TAC / LAC)", servingCell.tacOrLac, MaterialTheme.colorScheme.onSurface),
                            FieldMetricPair(
                                servingCell.arfcnLabel,
                                servingCell.arfcnNumber?.toString()
                                    ?: fieldTest.servingChannelNumber?.toString()
                                    ?: "--",
                                telemetryColors.good
                            ),
                            FieldMetricPair("النطاق الترددي (Band)", servingCell.bandLabel, telemetryColors.excellent),
                            FieldMetricPair(
                                "توقيت المسافة (TA)",
                                if (servingCell.timingAdvance != null) {
                                    "${servingCell.timingAdvance} (~${servingCell.estimatedDistanceMeters ?: "--"} م)"
                                } else {
                                    "--"
                                },
                                MaterialTheme.colorScheme.onSurface
                            )
                        )
                    )
                }
            }
        }

        // 3. Bandwidth, Carrier Aggregation & Link Capacity
        item {
            FieldTestSectionCard(
                title = "عرض النطاق الترددي وتجميع الموجات (Bandwidth & CA)",
                icon = Icons.Rounded.SettingsInputAntenna
            ) {
                val bwList = fieldTest.channelBandwidthsMhz
                val caStatusText = when {
                    fieldTest.isCarrierAggregation && bwList.size > 1 ->
                        "نشط (${bwList.size} موجات مجمّعة)"
                    fieldTest.isCarrierAggregation ->
                        "نشط (${fieldTest.overrideDisplayMode})"
                    servingCell != null ->
                        "موجة واحدة (Single Carrier)"
                    else -> "--"
                }

                FieldMetricGrid(
                    items = listOf(
                        FieldMetricPair(
                            "عرض القناة (Channel BW)",
                            servingCell?.bandwidthLabel ?: "--",
                            telemetryColors.excellent
                        ),
                        FieldMetricPair(
                            "إجمالي العرض الترددي",
                            fieldTest.totalAggregateBandwidthMhz?.let { "$it MHz" }
                                ?: servingCell?.bandwidthLabel
                                ?: "--",
                            telemetryColors.good
                        ),
                        FieldMetricPair(
                            "تجميع الموجات (CA)",
                            caStatusText,
                            if (fieldTest.isCarrierAggregation) telemetryColors.excellent else MaterialTheme.colorScheme.onSurface
                        ),
                        FieldMetricPair(
                            "نمط الإرسال (Duplex)",
                            fieldTest.duplexModeLabel,
                            MaterialTheme.colorScheme.onSurface
                        )
                    )
                )

                if (bwList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "الموجات المجمّعة (Component Carriers)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bwList.forEachIndexed { idx, mhz ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (idx == 0) {
                                    telemetryColors.excellent.copy(alpha = 0.14f)
                                } else {
                                    telemetryColors.good.copy(alpha = 0.14f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (idx == 0) telemetryColors.excellent.copy(alpha = 0.45f)
                                    else telemetryColors.good.copy(alpha = 0.45f)
                                )
                            ) {
                                Text(
                                    text = "${if (idx == 0) "PCC" else "SCC$idx"}: $mhz MHz",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (idx == 0) telemetryColors.excellent else telemetryColors.good,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                TelemetryKeyValueRow(
                    label = "سعة الرابط التقديرية (تنزيل / رفع)",
                    value = String.format(
                        Locale.US,
                        "↓ %.1f / ↑ %.1f Mbps",
                        snapshot.linkDownKbps / 1000.0,
                        snapshot.linkUpKbps / 1000.0
                    ),
                    valueColor = telemetryColors.download
                )
                TelemetryKeyValueRow(
                    label = "السرعة الحية الفعلية (RX / TX)",
                    value = "↓ ${formatThroughput(snapshot.downloadSpeedBps, useMbps)}  |  ↑ ${formatThroughput(snapshot.uploadSpeedBps, useMbps)}",
                    valueColor = telemetryColors.upload
                )
                TelemetryKeyValueRow(
                    label = "القناة الخادمة (ServiceState Ch)",
                    value = fieldTest.servingChannelNumber?.toString() ?: "--"
                )
            }
        }

        // 4. Live RF Signal Metrics (RSRP, RSRQ, SINR, RSSI, CQI, Stability)
        item {
            val rsrp = servingCell?.rsrpDbm ?: snapshot.rsrpDbm
            val rsrq = servingCell?.rsrqDb ?: snapshot.rsrqDb
            val sinr = servingCell?.sinrDb ?: snapshot.snrDb
            val rssi = servingCell?.rssiDbm
            val cqi = servingCell?.cqi ?: snapshot.cqi

            FieldTestSectionCard(
                title = "مقاييس جودة الإشارة الراديوية (RF Metrics)",
                icon = Icons.Rounded.GraphicEq
            ) {
                RfSignalBarRow(
                    label = "RSRP (قدرة الإشارة المرجعية)",
                    valueText = rsrp?.let { "$it dBm" } ?: "--",
                    fraction = rsrp?.let { ((it + 135f) / 65f).coerceIn(0.05f, 1f) } ?: 0f,
                    color = when {
                        rsrp == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        rsrp >= -85 -> telemetryColors.excellent
                        rsrp >= -100 -> telemetryColors.good
                        rsrp >= -112 -> telemetryColors.fair
                        else -> telemetryColors.poor
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))

                RfSignalBarRow(
                    label = "RSRQ (جودة الإشارة المرجعية)",
                    valueText = rsrq?.let { "$it dB" } ?: "--",
                    fraction = rsrq?.let { ((it + 22f) / 19f).coerceIn(0.05f, 1f) } ?: 0f,
                    color = when {
                        rsrq == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        rsrq >= -10 -> telemetryColors.excellent
                        rsrq >= -15 -> telemetryColors.good
                        rsrq >= -18 -> telemetryColors.fair
                        else -> telemetryColors.poor
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))

                RfSignalBarRow(
                    label = "SINR / SNR (نسبة الإشارة إلى الضجيج)",
                    valueText = sinr?.let { "$it dB" } ?: "--",
                    fraction = sinr?.let { ((it + 10f) / 38f).coerceIn(0.05f, 1f) } ?: 0f,
                    color = when {
                        sinr == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        sinr >= 15 -> telemetryColors.excellent
                        sinr >= 6 -> telemetryColors.good
                        sinr >= 0 -> telemetryColors.fair
                        else -> telemetryColors.poor
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))
                FieldMetricGrid(
                    items = listOf(
                        FieldMetricPair("RSSI", rssi?.let { "$it dBm" } ?: "--", MaterialTheme.colorScheme.onSurface),
                        FieldMetricPair("ASU / CQI", "${snapshot.signalAsu ?: "--"} / ${cqi ?: "--"}", telemetryColors.good),
                        FieldMetricPair(
                            "نطاق التذبذب (60ث)",
                            "${snapshot.signalMinDbm ?: "--"} .. ${snapshot.signalMaxDbm ?: "--"} dBm",
                            MaterialTheme.colorScheme.onSurface
                        ),
                        FieldMetricPair(
                            "الاستقرار والمصدر",
                            "${snapshot.signalStabilityPercent}% • ${snapshot.signalSourceLabel.substringBefore(" ")}",
                            telemetryColors.excellent
                        )
                    )
                )
            }
        }

        // 5. Carrier, PLMN, SIM & Transport Details
        item {
            FieldTestSectionCard(
                title = "معلومات الناقل والشريحة والاتصال (Carrier & SIM)",
                icon = Icons.Rounded.SimCard
            ) {
                TelemetryKeyValueRow("مشغل الشبكة (Carrier)", snapshot.carrierName, isMonoValue = false)
                TelemetryKeyValueRow("معرّف المشغل (Carrier ID)", "${fieldTest.simCarrierIdName} (${fieldTest.simCarrierId ?: "--"})")
                TelemetryKeyValueRow("MCC / MNC للشبكة", "${fieldTest.networkMcc} / ${fieldTest.networkMnc} (${snapshot.countryIso})")
                TelemetryKeyValueRow("مشغل الشريحة (SIM)", "${snapshot.simOperatorName} • ${fieldTest.simMccMnc} (${fieldTest.simCountryIso})", isMonoValue = false)
                TelemetryKeyValueRow("حالة الشريحة (SIM State)", fieldTest.simStateLabel, isMonoValue = false)
                TelemetryKeyValueRow("حالة الخدمة (ServiceState)", fieldTest.serviceStateLabel, valueColor = telemetryColors.excellent, isMonoValue = false)
                TelemetryKeyValueRow("تقنية البيانات / الصوت", "${fieldTest.dataNetworkTypeLabel}  |  ${fieldTest.voiceNetworkTypeLabel}")
                TelemetryKeyValueRow("حالة ونشاط البيانات", "${fieldTest.dataStateLabel} • ${fieldTest.dataActivityLabel}", isMonoValue = false)
                TelemetryKeyValueRow(
                    "الناقل النشط والواجهة",
                    "${snapshot.activeTransport.arabicLabel} (${snapshot.interfaceName})",
                    valueColor = if (snapshot.activeTransport == TransportType.CELLULAR) telemetryColors.excellent else telemetryColors.good,
                    isMonoValue = false
                )
                TelemetryKeyValueRow(
                    "التجوال (Roaming)",
                    if (snapshot.isRoaming) "نشط" else "غير نشط",
                    valueColor = if (snapshot.isRoaming) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
                    isMonoValue = false
                )
                if (snapshot.subscriptions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    snapshot.subscriptions.forEach { sim ->
                        TelemetryKeyValueRow(
                            label = "شريحة SIM ${sim.slotIndex} (${sim.carrierName})",
                            value = if (sim.isDefaultData) "${sim.displayName} • افتراضية" else sim.displayName,
                            valueColor = if (sim.isDefaultData) telemetryColors.excellent else MaterialTheme.colorScheme.onSurface,
                            isMonoValue = false
                        )
                    }
                }
            }
        }

        // 6. Neighboring Cells Matrix
        item {
            FieldTestSectionCard(
                title = "الأبراج والخلايا المجاورة (${fieldTest.neighborCells.size})",
                icon = Icons.Rounded.Speed
            ) {
                if (fieldTest.neighborCells.isEmpty()) {
                    Text(
                        text = if (snapshot.hasCoarseLocationPermission) {
                            "لم يكتشف المودم خلايا مجاورة إضافية في هذه اللحظة."
                        } else {
                            "يتطلب عرض قائمة الخلايا المجاورة إذن الموقع التقريبي."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    fieldTest.neighborCells.forEachIndexed { idx, cell ->
                        if (idx > 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        NeighborCellCard(
                            cell = cell,
                            servingDbm = servingCell?.dbm ?: snapshot.signalDbm
                        )
                    }
                }
            }
        }
    }
}

private data class FieldMetricPair(
    val label: String,
    val value: String,
    val valueColor: Color
)

@Composable
private fun FieldMetricGrid(items: List<FieldMetricPair>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { metric ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                            Text(
                                text = metric.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = metric.value,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = metric.valueColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RfSignalBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun NeighborCellCard(
    cell: FieldTestCellDetail,
    servingDbm: Int?
) {
    val telemetryColors = LocalTelemetryColors.current
    val dbm = cell.dbm
    val delta = if (dbm != null && servingDbm != null) dbm - servingDbm else null
    val cellColor = when {
        dbm == null -> MaterialTheme.colorScheme.onSurfaceVariant
        dbm >= -90 -> telemetryColors.excellent
        dbm >= -104 -> telemetryColors.good
        dbm >= -114 -> telemetryColors.fair
        else -> telemetryColors.poor
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = cell.technology,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "PCI ${cell.pciOrPsc} • ${cell.bandLabel}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${cell.arfcnLabel} ${cell.arfcnNumber ?: "--"} • TAC ${cell.tacOrLac} • CI ${cell.cellId}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = dbm?.let { "$it dBm" } ?: "--",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = cellColor
                )
                if (delta != null) {
                    val sign = if (delta > 0) "+" else ""
                    Text(
                        text = "${sign}$delta dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (delta >= 0) telemetryColors.excellent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FieldTestSectionCard(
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

private fun buildFieldTestReport(snapshot: NetworkTelemetrySnapshot): String {
    val ft = snapshot.fieldTest
    val cell = ft.servingCell
    return buildString {
        appendLine("=== NetControl Field Test Report ===")
        appendLine("Carrier: ${snapshot.carrierName} (PLMN ${snapshot.mccMnc}, ${snapshot.countryIso})")
        appendLine("Carrier ID: ${ft.simCarrierIdName} (${ft.simCarrierId ?: "--"})")
        appendLine("ServiceState: ${ft.serviceStateLabel} | Tech: ${snapshot.cellularTechLabel} | Mode: ${ft.overrideDisplayMode}")
        appendLine("Signal: ${snapshot.signalDbm ?: "--"} dBm | RSRP: ${cell?.rsrpDbm ?: snapshot.rsrpDbm ?: "--"} dBm | RSRQ: ${cell?.rsrqDb ?: snapshot.rsrqDb ?: "--"} dB | SINR: ${cell?.sinrDb ?: snapshot.snrDb ?: "--"} dB")
        appendLine("Serving Cell ID: ${cell?.cellId ?: "--"} | eNB/Hex: ${cell?.enbOrGnbId ?: "--"} | Sector: ${cell?.sectorId ?: "--"} | PCI: ${cell?.pciOrPsc ?: "--"} | TAC: ${cell?.tacOrLac ?: "--"}")
        appendLine("Band: ${cell?.bandLabel ?: "--"} | ${cell?.arfcnLabel ?: "ARFCN"}: ${cell?.arfcnNumber ?: "--"} | Channel BW: ${cell?.bandwidthLabel ?: "--"}")
        appendLine("CA: ${ft.isCarrierAggregation} | Components (MHz): ${ft.channelBandwidthsMhz.joinToString("+").ifBlank { "--" }} | Total BW: ${ft.totalAggregateBandwidthMhz ?: "--"} MHz | Duplex: ${ft.duplexModeLabel}")
        appendLine("Neighbors (${ft.neighborCells.size}): " + ft.neighborCells.joinToString("; ") {
            "${it.technology} PCI=${it.pciOrPsc} ${it.arfcnLabel}=${it.arfcnNumber ?: "--"} ${it.dbm ?: "--"}dBm"
        })
    }
}
