package com.cellzing.networktools.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle

@Composable
fun CellularSignalMonitorPanel(
    snapshot: NetworkTelemetrySnapshot,
    onOpenFieldTestMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val qualityColor = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.outline
    }

    var selectedWorkspaceTab by rememberSaveable { mutableIntStateOf(0) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cellular_signal_monitor_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, qualityColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // 1. Unified Workspace Header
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
                        imageVector = Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        tint = qualityColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.signal_workspace_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${snapshot.signalSourceLabel} • ${snapshot.cellularTechLabel}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = qualityColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, qualityColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(qualityColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${snapshot.signalQuality.localizedLabel(s)} • ${snapshot.signalQualityPercent}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = qualityColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Primary dBm Readout + Animated 4-Bar Cellular Meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = snapshot.signalDbm?.toString() ?: "--",
                            style = TabularMonoStyle.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 38.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("signal_dbm_readout")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "dBm",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.titleMedium,
                            color = qualityColor,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Text(
                        text = "${snapshot.carrierName} • ${s.signalLevelOutOf4} ${snapshot.signalLevel}/4",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SignalBarsIndicator(
                    level = snapshot.signalLevel,
                    activeColor = qualityColor
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. dBm Spectrum Reference Scale Bar
            DbmReferenceScaleBar(
                signalDbm = snapshot.signalDbm,
                markerColor = qualityColor
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Unified Signal Metrics Matrix (replaces separate Min/Avg/Max, RF pills, and Field Test boxes)
            val radioMetrics = buildList {
                snapshot.rsrpDbm?.let { add("RSRP" to "$it dBm") }
                snapshot.rsrqDb?.let { add("RSRQ" to "$it dB") }
                snapshot.snrDb?.let { add("SNR" to "$it dB") }
                snapshot.signalAsu?.let { add("ASU" to "$it") }
                snapshot.cqi?.let { add("CQI" to "$it") }
            }
            val serving = snapshot.fieldTest.servingCell

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Row A: Min / Avg / Max in one shared strip with hairline dividers
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UnifiedMetricCell(
                            label = s.signalMinLabel,
                            value = snapshot.signalMinDbm?.let { "$it dBm" } ?: "--",
                            valueColor = telemetryColors.poor,
                            modifier = Modifier.weight(1f)
                        )
                        VerticalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)
                        )
                        UnifiedMetricCell(
                            label = s.signalAvgLabel,
                            value = snapshot.signalAvgDbm?.let { "$it dBm" } ?: "--",
                            valueColor = telemetryColors.good,
                            modifier = Modifier.weight(1f)
                        )
                        VerticalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)
                        )
                        UnifiedMetricCell(
                            label = s.signalMaxLabel,
                            value = snapshot.signalMaxDbm?.let { "$it dBm" } ?: "--",
                            valueColor = telemetryColors.excellent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row B: Radio Metrics (RSRP / RSRQ / SNR / ASU / CQI) inside the same unified container
                    if (radioMetrics.isNotEmpty()) {
                        val rows = if (radioMetrics.size <= 3) listOf(radioMetrics) else radioMetrics.chunked(3)
                        rows.forEach { rowItems ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowItems.forEachIndexed { idx, (key, value) ->
                                    if (idx > 0) {
                                        VerticalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)
                                        )
                                    }
                                    UnifiedMetricCell(
                                        label = key,
                                        value = value,
                                        valueColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Row C: Integrated Serving Cell & Field Test Quick Bar
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.signal_serving_field_test),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "CI ${serving?.cellId ?: "--"} • PCI ${serving?.pciOrPsc ?: "--"} • ${serving?.bandwidthLabel ?: "--"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onOpenFieldTestMode,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("telemetry_open_field_test_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.signal_field_test_btn),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5. Shared Workspace Tab Switcher (Stability / Radio & SIM / Nearby Towers)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WorkspaceTabButton(
                        title = stringResource(R.string.signal_tabs_stability),
                        icon = Icons.AutoMirrored.Rounded.ShowChart,
                        selected = selectedWorkspaceTab == 0,
                        onClick = { selectedWorkspaceTab = 0 },
                        testTag = "signal_workspace_tab_stability",
                        modifier = Modifier.weight(1f)
                    )
                    WorkspaceTabButton(
                        title = stringResource(R.string.signal_tabs_radio),
                        icon = Icons.Rounded.SimCard,
                        selected = selectedWorkspaceTab == 1,
                        onClick = { selectedWorkspaceTab = 1 },
                        testTag = "signal_workspace_tab_radio",
                        modifier = Modifier.weight(1f)
                    )
                    WorkspaceTabButton(
                        title = stringResource(R.string.signal_tabs_towers, snapshot.cellTowers.size),
                        icon = Icons.Rounded.CellTower,
                        selected = selectedWorkspaceTab == 2,
                        onClick = { selectedWorkspaceTab = 2 },
                        testTag = "signal_workspace_tab_towers",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 6. Shared Workspace Content Area
            AnimatedContent(
                targetState = selectedWorkspaceTab,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                label = "signal_workspace_content"
            ) { tabIndex ->
                when (tabIndex) {
                    0 -> {
                        SignalLastMinuteChart(
                            samples = snapshot.signalSamplesLastMinute,
                            referenceNowMillis = snapshot.lastUpdatedMillis,
                            stabilityPercent = snapshot.signalStabilityPercent,
                            swingDbm = snapshot.signalSwingDbm,
                            lineColor = qualityColor
                        )
                    }
                    1 -> {
                        UnifiedRadioAndSimPane(snapshot = snapshot)
                    }
                    else -> {
                        UnifiedCellTowersPane(snapshot = snapshot)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = TabularMonoStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textDirection = TextDirection.Ltr
            ),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun WorkspaceTabButton(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
    val borderColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = bgColor,
        border = if (selected) BorderStroke(1.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnifiedRadioAndSimPane(snapshot: NetworkTelemetrySnapshot) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        TelemetryKeyValueRow(s.carrierLabel, snapshot.carrierName, isMonoValue = false)
        TelemetryKeyValueRow(s.simOperatorLabel, snapshot.simOperatorName, isMonoValue = false)
        TelemetryKeyValueRow(s.mccMncLabel, snapshot.mccMnc)
        TelemetryKeyValueRow(s.countryIsoLabel, snapshot.countryIso)
        TelemetryKeyValueRow(s.techLabel, snapshot.cellularTechLabel, valueColor = telemetryColors.excellent)
        TelemetryKeyValueRow(
            s.roamingLabel,
            if (snapshot.isRoaming) s.roamingYes else s.roamingNo,
            valueColor = if (snapshot.isRoaming) telemetryColors.fair else MaterialTheme.colorScheme.onSurface,
            isMonoValue = false
        )
        TelemetryKeyValueRow(
            s.dataSaverLabel,
            snapshot.dataSaverState.localizedLabel(s),
            isMonoValue = false
        )

        if (snapshot.subscriptions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${s.activeSimsLabel} (${snapshot.subscriptions.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            snapshot.subscriptions.forEachIndexed { idx, sim ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                                text = s.telemetryDefaultDataBadge,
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

@Composable
private fun UnifiedCellTowersPane(snapshot: NetworkTelemetrySnapshot) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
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
                            text = "${tower.technology} • ${if (tower.isRegistered) s.telemetryCellConnected else s.telemetryCellNeighbor}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (tower.isRegistered) telemetryColors.excellent else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${tower.cellIdentity}  |  ${tower.trackingArea}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tower.bandOrChannel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tower.strengthDbm?.let { "$it dBm" } ?: "--",
                        style = TabularMonoStyle.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textDirection = TextDirection.Ltr
                        ),
                        color = telemetryColors.good
                    )
                }
            }
        }
    }
}

@Composable
fun SignalBarsIndicator(
    level: Int,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val clampedLevel = level.coerceIn(0, 4)

    Canvas(
        modifier = modifier
            .size(width = 56.dp, height = 42.dp)
            .semantics { contentDescription = "${s.signalLevelOutOf4} $clampedLevel/4" }
    ) {
        val barCount = 4
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val fraction = (i + 1) / barCount.toFloat()
            val barHeight = size.height * (0.28f + 0.72f * fraction)
            val x = i * (barWidth + gap)
            val y = size.height - barHeight
            val barColor = if (i < clampedLevel) activeColor else inactiveColor
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
    }
}

@Composable
fun DbmReferenceScaleBar(
    signalDbm: Int?,
    markerColor: Color,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val targetFraction = if (signalDbm != null) {
        ((signalDbm + 130f) / 75f).coerceIn(0.02f, 0.98f)
    } else 0.02f

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dbm_scale_marker"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
        ) {
            val barHeight = 8.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        telemetryColors.poor,
                        telemetryColors.fair,
                        telemetryColors.good,
                        telemetryColors.excellent
                    )
                ),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
            )
            if (signalDbm != null) {
                val markerX = (size.width * animatedFraction).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx())
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(markerX, size.height / 2f)
                )
                drawCircle(
                    color = markerColor,
                    radius = 4.5.dp.toPx(),
                    center = Offset(markerX, size.height / 2f)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "-130 dBm (${s.qualityPoor})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "-95 dBm (${s.qualityGood})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "-55 dBm (${s.qualityExcellent})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
