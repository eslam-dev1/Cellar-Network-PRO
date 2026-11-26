package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SignalFluctuationEntity
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Native Jetpack Compose chart component inspired by the Recharts design system
 * (CartesianGrid, AreaChart gradient fill, monotone Bézier curve, reference lines,
 * touch-driven tooltip crosshair, and legend) displaying signal strength fluctuations
 * recorded in the local Room database.
 */
@Composable
fun RechartsSignalFluctuationCard(
    recordedFluctuations: List<SignalFluctuationEntity>,
    onRecordCurrentSnapshot: () -> Unit,
    onSeedSampleFluctuations: () -> Unit,
    onPruneOldRecords: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val s = appStrings()

    var selectedSourceFilter by remember { mutableStateOf("ALL") }
    var selectedPoint by remember { mutableStateOf<SignalFluctuationEntity?>(null) }

    val filteredPoints = remember(recordedFluctuations, selectedSourceFilter) {
        val list = when (selectedSourceFilter) {
            "AUTO_MONITOR" -> recordedFluctuations.filter { it.source == "AUTO_MONITOR" }
            "DIAGNOSTIC" -> recordedFluctuations.filter { it.source == "DIAGNOSTIC" }
            "FIELD_SURVEY" -> recordedFluctuations.filter { it.source == "FIELD_SURVEY" }
            else -> recordedFluctuations
        }
        list.sortedBy { it.timestampMillis }
    }

    val stats by remember(filteredPoints) {
        derivedStateOf {
            if (filteredPoints.isEmpty()) {
                null
            } else {
                val dbms = filteredPoints.map { it.signalDbm }
                val max = dbms.maxOrNull() ?: 0
                val min = dbms.minOrNull() ?: 0
                val avg = dbms.average().roundToInt()
                val swing = (max - min) / 2
                SignalFluctuationStats(
                    maxDbm = max,
                    minDbm = min,
                    avgDbm = avg,
                    swingDbm = swing,
                    count = filteredPoints.size
                )
            }
        }
    }

    NocHudCard(
        shape = MaterialTheme.shapes.large,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        modifier = modifier.testTag("recharts_signal_card")
    ) {
        // 1. Header (Recharts Title + Action Controls)
        NocSectionHeader(
            title = s.rechartsTitle,
            subtitle = s.rechartsSubtitle,
            icon = Icons.Rounded.Timeline,
            iconTint = primaryColor,
            trailing = {
                IconButton(
                    onClick = onRecordCurrentSnapshot,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("record_current_signal_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddCircleOutline,
                        contentDescription = s.rechartsRecordCd,
                        tint = primaryColor
                    )
                }
            }
        )

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Statistical KPI Summary Badges
            if (stats != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RechartsMetricBadge(
                        label = s.rechartsKpiMax,
                        value = "${stats?.maxDbm} dBm",
                        valueColor = telemetryColors.excellent
                    )
                    RechartsMetricBadge(
                        label = s.rechartsKpiMin,
                        value = "${stats?.minDbm} dBm",
                        valueColor = telemetryColors.poor
                    )
                    RechartsMetricBadge(
                        label = s.rechartsKpiAvg,
                        value = "${stats?.avgDbm} dBm",
                        valueColor = telemetryColors.good
                    )
                    RechartsMetricBadge(
                        label = s.rechartsKpiSwing,
                        value = "±${stats?.swingDbm} dBm",
                        valueColor = telemetryColors.fair
                    )
                    RechartsMetricBadge(
                        label = s.rechartsKpiCount,
                        value = "${stats?.count} ${s.rechartsPointsUnit}",
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Filter Chips Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.FilterList,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                listOf(
                    "ALL" to "${s.rechartsFilterAll} (${recordedFluctuations.size})",
                    "AUTO_MONITOR" to s.rechartsFilterAuto,
                    "DIAGNOSTIC" to s.rechartsFilterDiag,
                    "FIELD_SURVEY" to s.rechartsFilterSurvey
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = selectedSourceFilter == key,
                        onClick = { selectedSourceFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("filter_chip_$key")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Interactive Scrubber Tooltip Banner
            val activePoint = selectedPoint
            if (activePoint != null) {
                val timeStr = formatPointTime(activePoint.timestampMillis)
                val pointColor = when {
                    activePoint.signalDbm >= -85 -> telemetryColors.excellent
                    activePoint.signalDbm >= -98 -> telemetryColors.good
                    activePoint.signalDbm >= -110 -> telemetryColors.fair
                    else -> telemetryColors.poor
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = telemetryColors.hudPanel,
                    border = BorderStroke(1.dp, pointColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recharts_tooltip_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(pointColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${activePoint.signalDbm} dBm",
                                        style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                                        color = pointColor
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "• ${activePoint.networkType} (${activePoint.carrierName})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "${s.rechartsSourceLabel} ${sourceToLabel(activePoint.source, s)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = timeStr,
                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                Text(
                    text = s.rechartsTouchHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 5. Canvas Plot or Empty State
            if (filteredPoints.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = s.rechartsEmptyMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRecordCurrentSnapshot,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(s.rechartsRecordCurrentBtn)
                            }
                            OutlinedButton(
                                onClick = onSeedSampleFluctuations,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(s.rechartsSeedSampleBtn)
                            }
                        }
                    }
                }
            } else {
                // Recharts Canvas Container (LTR coordinates for chronological plot)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val minDbmBound = -130f
                    val maxDbmBound = -50f
                    val yTicks = listOf(-50, -70, -85, -100, -115, -130)

                    val firstTs = filteredPoints.first().timestampMillis
                    val lastTs = filteredPoints.last().timestampMillis
                    val timeSpan = (lastTs - firstTs).coerceAtLeast(1L)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .width(40.dp)
                                .height(190.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            yTicks.forEach { tick ->
                                Text(
                                    text = "$tick",
                                    style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .testTag("recharts_fluctuation_canvas")
                                .semantics { contentDescription = s.rechartsContentDesc }
                                .pointerInput(filteredPoints) {
                                    detectTapGestures(
                                        onPress = { offset ->
                                            selectedPoint = findNearestDbPoint(
                                                touchX = offset.x,
                                                canvasWidth = size.width.toFloat(),
                                                points = filteredPoints,
                                                firstTs = firstTs,
                                                timeSpan = timeSpan
                                            )
                                            tryAwaitRelease()
                                            selectedPoint = null
                                        }
                                    )
                                }
                                .pointerInput(filteredPoints) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            selectedPoint = findNearestDbPoint(
                                                touchX = offset.x,
                                                canvasWidth = size.width.toFloat(),
                                                points = filteredPoints,
                                                firstTs = firstTs,
                                                timeSpan = timeSpan
                                            )
                                        },
                                        onDrag = { change, _ ->
                                            selectedPoint = findNearestDbPoint(
                                                touchX = change.position.x,
                                                canvasWidth = size.width.toFloat(),
                                                points = filteredPoints,
                                                firstTs = firstTs,
                                                timeSpan = timeSpan
                                            )
                                        },
                                        onDragEnd = { selectedPoint = null },
                                        onDragCancel = { selectedPoint = null }
                                    )
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            val padV = 8.dp.toPx()
                            val usableH = (h - padV * 2).coerceAtLeast(1f)

                            fun dbmToY(dbm: Float): Float {
                                val norm = ((dbm - minDbmBound) / (maxDbmBound - minDbmBound)).coerceIn(0f, 1f)
                                return padV + usableH * (1f - norm)
                            }

                            fun tsToX(ts: Long): Float {
                                if (filteredPoints.size == 1) return w / 2f
                                val norm = ((ts - firstTs).toFloat() / timeSpan.toFloat()).coerceIn(0f, 1f)
                                return norm * w
                            }

                            yTicks.forEach { tick ->
                                val y = dbmToY(tick.toFloat())
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )
                            }

                            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                                val gx = w * frac
                                drawLine(
                                    color = gridColor.copy(alpha = 0.35f),
                                    start = Offset(gx, padV),
                                    end = Offset(gx, h - padV),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                                )
                            }

                            val yExcellent = dbmToY(-85f)
                            val yCritical = dbmToY(-110f)

                            drawLine(
                                color = telemetryColors.excellent.copy(alpha = 0.55f),
                                start = Offset(0f, yExcellent),
                                end = Offset(w, yExcellent),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )

                            drawLine(
                                color = telemetryColors.poor.copy(alpha = 0.65f),
                                start = Offset(0f, yCritical),
                                end = Offset(w, yCritical),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )

                            val coords = filteredPoints.map {
                                Offset(tsToX(it.timestampMillis), dbmToY(it.signalDbm.toFloat()))
                            }

                            if (coords.size >= 2) {
                                val linePath = Path()
                                val fillPath = Path()

                                linePath.moveTo(coords.first().x, coords.first().y)
                                fillPath.moveTo(coords.first().x, h - padV)
                                fillPath.lineTo(coords.first().x, coords.first().y)

                                for (i in 0 until coords.size - 1) {
                                    val p0 = coords[i]
                                    val p1 = coords[i + 1]
                                    val midX = (p0.x + p1.x) / 2f
                                    linePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                                    fillPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                                }

                                fillPath.lineTo(coords.last().x, h - padV)
                                fillPath.close()

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            primaryColor.copy(alpha = 0.32f),
                                            primaryColor.copy(alpha = 0.08f),
                                            Color.Transparent
                                        ),
                                        startY = padV,
                                        endY = h - padV
                                    )
                                )

                                drawPath(
                                    path = linePath,
                                    color = primaryColor,
                                    style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                                )
                            } else if (coords.size == 1) {
                                val single = coords.first()
                                drawCircle(
                                    color = primaryColor.copy(alpha = 0.3f),
                                    radius = 12.dp.toPx(),
                                    center = single
                                )
                                drawCircle(
                                    color = primaryColor,
                                    radius = 6.dp.toPx(),
                                    center = single
                                )
                            }

                            if (coords.size in 2..35) {
                                coords.forEach { pt ->
                                    drawCircle(
                                        color = surfaceColor,
                                        radius = 3.5.dp.toPx(),
                                        center = pt
                                    )
                                    drawCircle(
                                        color = primaryColor,
                                        radius = 2.dp.toPx(),
                                        center = pt
                                    )
                                }
                            }

                            if (activePoint != null) {
                                val sx = tsToX(activePoint.timestampMillis)
                                val sy = dbmToY(activePoint.signalDbm.toFloat())

                                drawLine(
                                    color = primaryColor.copy(alpha = 0.75f),
                                    start = Offset(sx, padV),
                                    end = Offset(sx, h - padV),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )

                                drawCircle(
                                    color = primaryColor.copy(alpha = 0.25f),
                                    radius = 10.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                                drawCircle(
                                    color = surfaceColor,
                                    radius = 6.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                                drawCircle(
                                    color = primaryColor,
                                    radius = 4.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 46.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val tickCount = 4
                        for (i in 0 until tickCount) {
                            val fraction = i.toFloat() / (tickCount - 1).toFloat()
                            val ts = firstTs + (fraction * timeSpan).toLong()
                            Text(
                                text = formatAxisTime(ts),
                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 6. Recharts-style Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendIndicator(
                    color = primaryColor,
                    label = s.rechartsLegendSignal,
                    isDashed = false
                )
                LegendIndicator(
                    color = telemetryColors.excellent,
                    label = s.rechartsLegendExcellent,
                    isDashed = true
                )
                LegendIndicator(
                    color = telemetryColors.poor,
                    label = s.rechartsLegendCritical,
                    isDashed = true
                )
            }

            NocHairlineDivider(verticalPadding = 10.dp)

            // 7. Database Maintenance Footer Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRecordCurrentSnapshot,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("record_signal_db_button")
                ) {
                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.rechartsRecordPointBtn, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onSeedSampleFluctuations,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("seed_fluctuations_db_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.rechartsGenerateDataBtn, fontSize = 12.sp)
                }
            }
    }
}

@Composable
private fun RechartsMetricBadge(
    label: String,
    value: String,
    valueColor: Color
) {
    val telemetryColors = LocalTelemetryColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = telemetryColors.hudPanel,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.tabularMono().copy(fontWeight = FontWeight.Bold),
                color = valueColor
            )
        }
    }
}

@Composable
private fun LegendIndicator(
    color: Color,
    label: String,
    isDashed: Boolean
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isDashed) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(2.dp)
                    .background(color)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class SignalFluctuationStats(
    val maxDbm: Int,
    val minDbm: Int,
    val avgDbm: Int,
    val swingDbm: Int,
    val count: Int
)

private fun findNearestDbPoint(
    touchX: Float,
    canvasWidth: Float,
    points: List<SignalFluctuationEntity>,
    firstTs: Long,
    timeSpan: Long
): SignalFluctuationEntity? {
    if (points.isEmpty() || canvasWidth <= 0f) return null
    val norm = (touchX / canvasWidth).coerceIn(0f, 1f)
    val targetTs = firstTs + (norm * timeSpan.toFloat()).toLong()
    return points.minByOrNull { abs(it.timestampMillis - targetTs) }
}

private fun formatPointTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.US)
    return sdf.format(Date(timestamp))
}

private fun formatAxisTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.US)
    return sdf.format(Date(timestamp))
}

private fun sourceToLabel(source: String, s: AppStrings): String {
    return when (source) {
        "AUTO_MONITOR" -> s.rechartsFilterAuto
        "DIAGNOSTIC" -> s.rechartsFilterDiag
        "FIELD_SURVEY" -> s.rechartsFilterSurvey
        else -> source
    }
}
