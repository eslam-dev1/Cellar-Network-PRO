package com.cellzing.networktools.ui.screens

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import com.cellzing.networktools.data.network.FieldTestCellDetail
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.components.NocHairlineDivider
import com.cellzing.networktools.ui.components.NocHudCard
import com.cellzing.networktools.ui.components.NocKpiTile
import com.cellzing.networktools.ui.components.NocSectionHeader
import com.cellzing.networktools.ui.components.NocStatusPill
import com.cellzing.networktools.ui.components.TelemetryKeyValueRow
import com.cellzing.networktools.ui.components.formatThroughput
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.tabularMono
import com.cellzing.networktools.util.DateTimeFormatters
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
    val s = appStrings()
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

    val updatedTimeText = remember(snapshot.lastUpdatedMillis) {
        DateTimeFormatters.formatTimeWithSeconds(snapshot.lastUpdatedMillis)
    }

    fun copyTechnicalSnapshot() {
        val report = buildFieldTestReport(snapshot)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("NetControl Field Test", report))
        onShowMessage(s.ftReportCopiedMsg)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("field_test_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Engineering HUD Header & Controls
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, signalAccent.copy(alpha = 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    signalAccent.copy(alpha = 0.12f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(signalAccent.copy(alpha = 0.85f))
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
                            NocStatusPill(
                                text = if (isFrozen) "${s.ftFrozenLabel} • $updatedTimeText" else "${s.ftLiveLabel} • $updatedTimeText",
                                color = if (isFrozen) telemetryColors.fair else telemetryColors.excellent,
                                showDot = true,
                                isMono = true
                            )

                            NocStatusPill(
                                text = fieldTest.overrideDisplayMode.takeIf {
                                    it != "قياسي" && it != s.standard && it != "--"
                                } ?: snapshot.cellularTechLabel,
                                color = signalAccent,
                                showDot = false,
                                isMono = true
                            )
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
                                    style = MaterialTheme.typography.labelMedium.tabularMono(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = snapshot.signalDbm?.let { "$it dBm" } ?: "-- dBm",
                                    style = MaterialTheme.typography.headlineSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                                    color = signalAccent
                                )
                                Text(
                                    text = "PCI ${servingCell?.pciOrPsc ?: "--"} • ${servingCell?.bandwidthLabel ?: "--"}",
                                    style = MaterialTheme.typography.labelSmall.tabularMono(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        NocHairlineDivider(verticalPadding = 10.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    frozenSnapshot = if (isFrozen) null else state.telemetry
                                },
                                shape = RoundedCornerShape(10.dp),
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
                                Text(if (isFrozen) s.fieldTestResumeBtn else s.fieldTestFreezeBtn, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    frozenSnapshot = null
                                    onRefreshNow()
                                    onShowMessage(s.ftRefreshedMsg)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("field_test_refresh_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = s.refresh,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.refresh, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = ::copyTechnicalSnapshot,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("field_test_copy_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = s.fieldTestCopyBtn,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.copy, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Permission Prompt if Phone or Location missing
        if (!snapshot.hasPhonePermission || !snapshot.hasCoarseLocationPermission) {
            item {
                NocHudCard(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = telemetryColors.fair.copy(alpha = 0.12f),
                    borderColor = telemetryColors.fair.copy(alpha = 0.45f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = telemetryColors.fair
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = s.ftPermsNeededTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = s.ftPermsNeededDesc,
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
                            containerColor = telemetryColors.fair,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("field_test_grant_permissions_button")
                    ) {
                        Text(s.ftGrantPermsBtn)
                    }
                }
            }
        }

        // 2. Serving Cell Identity (Cell ID, eNodeB/NCI, PCI, TAC, ARFCN, TA)
        item {
            FieldTestSectionCard(
                title = s.fieldTestServingCellTitle,
                icon = Icons.Rounded.CellTower
            ) {
                if (servingCell == null) {
                    Text(
                        text = if (snapshot.hasCoarseLocationPermission) {
                            s.ftServingNoCellPerm
                        } else {
                            s.ftServingNoCellNoPerm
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
                        "5G NR" -> s.ftNetworkTypeLabel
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
                            FieldMetricPair(s.ftCellIdLabel, servingCell.cellId, telemetryColors.excellent),
                            FieldMetricPair(enbTitle, servingCell.enbOrGnbId, telemetryColors.good),
                            FieldMetricPair(sectorTitle, sectorValue, MaterialTheme.colorScheme.onSurface),
                            FieldMetricPair("PCI / PSC", servingCell.pciOrPsc, MaterialTheme.colorScheme.primary),
                            FieldMetricPair(s.ftTacLacLabel, servingCell.tacOrLac, MaterialTheme.colorScheme.onSurface),
                            FieldMetricPair(
                                servingCell.arfcnLabel,
                                servingCell.arfcnNumber?.toString()
                                    ?: fieldTest.servingChannelNumber?.toString()
                                    ?: "--",
                                telemetryColors.good
                            ),
                            FieldMetricPair(s.ftBandLabel, servingCell.bandLabel, telemetryColors.excellent),
                            FieldMetricPair(
                                s.ftTimingAdvanceLabel,
                                if (servingCell.timingAdvance != null) {
                                    "${servingCell.timingAdvance} (~${servingCell.estimatedDistanceMeters ?: "--"} ${s.metersUnit})"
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
                title = s.ftBwCaTitle,
                icon = Icons.Rounded.SettingsInputAntenna
            ) {
                val bwList = fieldTest.channelBandwidthsMhz
                val caStatusText = when {
                    fieldTest.isCarrierAggregation && bwList.size > 1 ->
                        "${s.active} (${bwList.size} ${s.ftCaActiveWord})"
                    fieldTest.isCarrierAggregation ->
                        "${s.active} (${fieldTest.overrideDisplayMode})"
                    servingCell != null ->
                        s.ftSingleCarrier
                    else -> "--"
                }

                FieldMetricGrid(
                    items = listOf(
                        FieldMetricPair(
                            s.ftChannelBwLabel,
                            servingCell?.bandwidthLabel ?: "--",
                            telemetryColors.excellent
                        ),
                        FieldMetricPair(
                            s.ftTotalBwLabel,
                            fieldTest.totalAggregateBandwidthMhz?.let { "$it MHz" }
                                ?: servingCell?.bandwidthLabel
                                ?: "--",
                            telemetryColors.good
                        ),
                        FieldMetricPair(
                            s.ftCaLabel,
                            caStatusText,
                            if (fieldTest.isCarrierAggregation) telemetryColors.excellent else MaterialTheme.colorScheme.onSurface
                        ),
                        FieldMetricPair(
                            s.ftDuplexModeLabel,
                            fieldTest.duplexModeLabel,
                            MaterialTheme.colorScheme.onSurface
                        )
                    )
                )

                if (bwList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = s.ftComponentCarriersTitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bwList.forEachIndexed { idx, mhz ->
                            val ccAccent = if (idx == 0) telemetryColors.excellent else telemetryColors.good
                            NocStatusPill(
                                text = "${if (idx == 0) "PCC" else "SCC$idx"}: $mhz MHz",
                                color = ccAccent,
                                showDot = false,
                                isMono = true
                            )
                        }
                    }
                }

                NocHairlineDivider(verticalPadding = 10.dp)

                TelemetryKeyValueRow(
                    label = s.ftEstLinkCapLabel,
                    value = String.format(
                        Locale.US,
                        "↓ %.1f / ↑ %.1f Mbps",
                        snapshot.linkDownKbps / 1000.0,
                        snapshot.linkUpKbps / 1000.0
                    ),
                    valueColor = telemetryColors.download
                )
                TelemetryKeyValueRow(
                    label = s.ftLiveThroughputLabel,
                    value = "↓ ${formatThroughput(snapshot.downloadSpeedBps, useMbps)}  |  ↑ ${formatThroughput(snapshot.uploadSpeedBps, useMbps)}",
                    valueColor = telemetryColors.upload
                )
                TelemetryKeyValueRow(
                    label = s.ftServingChannelLabel,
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
                title = s.ftRfMetricsTitle,
                icon = Icons.Rounded.GraphicEq
            ) {
                RfSignalBarRow(
                    label = s.ftRsrpDescLabel,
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
                    label = s.ftRsrqDescLabel,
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
                    label = s.ftSinrDescLabel,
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
                            s.ftSwingRange60sLabel,
                            "${snapshot.signalMinDbm ?: "--"} .. ${snapshot.signalMaxDbm ?: "--"} dBm",
                            MaterialTheme.colorScheme.onSurface
                        ),
                        FieldMetricPair(
                            s.ftStabilitySourceLabel,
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
                title = s.ftCarrierSimTitle,
                icon = Icons.Rounded.SimCard
            ) {
                TelemetryKeyValueRow(s.carrierLabel, snapshot.carrierName, isMonoValue = false)
                TelemetryKeyValueRow(s.ftCarrierIdLabel, "${fieldTest.simCarrierIdName} (${fieldTest.simCarrierId ?: "--"})")
                TelemetryKeyValueRow(s.ftNetworkPlmnLabel, "${fieldTest.networkMcc} / ${fieldTest.networkMnc} (${snapshot.countryIso})")
                TelemetryKeyValueRow(s.simOperatorLabel, "${snapshot.simOperatorName} • ${fieldTest.simMccMnc} (${fieldTest.simCountryIso})", isMonoValue = false)
                TelemetryKeyValueRow(s.ftSimStateLabel, fieldTest.simStateLabel, isMonoValue = false)
                TelemetryKeyValueRow(s.ftServiceStateLabel, fieldTest.serviceStateLabel, valueColor = telemetryColors.excellent, isMonoValue = false)
                TelemetryKeyValueRow(s.ftDataVoiceTechLabel, "${fieldTest.dataNetworkTypeLabel}  |  ${fieldTest.voiceNetworkTypeLabel}")
                TelemetryKeyValueRow(s.ftDataActivityLabel, "${fieldTest.dataStateLabel} • ${fieldTest.dataActivityLabel}", isMonoValue = false)
                TelemetryKeyValueRow(
                    s.ftActiveTransportLabel,
                    "${snapshot.activeTransport.localizedLabel(s)} (${snapshot.interfaceName})",
                    valueColor = if (snapshot.activeTransport == TransportType.CELLULAR) telemetryColors.excellent else telemetryColors.good,
                    isMonoValue = false
                )
                TelemetryKeyValueRow(
                    s.roamingLabel,
                    if (snapshot.isRoaming) s.active else s.inactive,
                    valueColor = if (snapshot.isRoaming) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
                    isMonoValue = false
                )
                if (snapshot.subscriptions.isNotEmpty()) {
                    NocHairlineDivider(verticalPadding = 8.dp)
                    snapshot.subscriptions.forEach { sim ->
                        TelemetryKeyValueRow(
                            label = "${s.ftSimSlotPrefix} ${sim.slotIndex} (${sim.carrierName})",
                            value = if (sim.isDefaultData) "${sim.displayName} • ${s.ftDefaultSimSuffix}" else sim.displayName,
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
                title = "${s.fieldTestNeighborCellsTitle} (${fieldTest.neighborCells.size})",
                icon = Icons.Rounded.Speed
            ) {
                if (fieldTest.neighborCells.isEmpty()) {
                    Text(
                        text = if (snapshot.hasCoarseLocationPermission) {
                            s.ftNeighborsEmptyPerm
                        } else {
                            s.ftNeighborsEmptyNoPerm
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        fieldTest.neighborCells.forEach { cell ->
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
                    NocKpiTile(
                        label = metric.label,
                        value = metric.value,
                        valueColor = metric.valueColor,
                        modifier = Modifier.weight(1f)
                    )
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
                style = MaterialTheme.typography.labelLarge.tabularMono().copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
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
        color = telemetryColors.hudPanel,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
                    ) {
                        Text(
                            text = cell.technology,
                            style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "PCI ${cell.pciOrPsc} • ${cell.bandLabel}",
                        style = MaterialTheme.typography.labelMedium.tabularMono().copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${cell.arfcnLabel} ${cell.arfcnNumber ?: "--"} • TAC ${cell.tacOrLac} • CI ${cell.cellId}",
                    style = MaterialTheme.typography.labelSmall.tabularMono(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = dbm?.let { "$it dBm" } ?: "--",
                    style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                    color = cellColor
                )
                if (delta != null) {
                    val sign = if (delta > 0) "+" else ""
                    Text(
                        text = "${sign}$delta dB",
                        style = MaterialTheme.typography.labelSmall.tabularMono(),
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
