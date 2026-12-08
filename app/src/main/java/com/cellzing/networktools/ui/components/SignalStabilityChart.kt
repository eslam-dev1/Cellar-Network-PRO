package com.cellzing.networktools.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import com.cellzing.networktools.data.network.SignalSample
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.tabularMono

@Composable
fun SignalLastMinuteChart(
    samples: List<SignalSample>,
    referenceNowMillis: Long,
    stabilityPercent: Int,
    swingDbm: Int,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val s = appStrings()

    val stabilityColor = when {
        stabilityPercent >= 85 -> telemetryColors.excellent
        stabilityPercent >= 65 -> telemetryColors.good
        stabilityPercent >= 45 -> telemetryColors.fair
        else -> telemetryColors.poor
    }
    val stabilityLabel = when {
        stabilityPercent >= 85 -> s.chart60sVeryStable
        stabilityPercent >= 65 -> s.chart60sStable
        stabilityPercent >= 45 -> s.chart60sSlightlyUnstable
        else -> s.chart60sHighFluctuation
    }

    val rollingStats = remember(samples) { D3TelemetryScale.computeFluctuationStats(samples) }
    var selectedSample by remember(samples) { mutableStateOf<SignalSample?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Stability Summary Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.chart60sTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                val statSuffix = rollingStats?.let { " • ${s.rechartsKpiMin} ${it.minDbm} / ${s.rechartsKpiAvg} ${it.avgDbm} / ${s.rechartsKpiMax} ${it.maxDbm}" } ?: ""
                Text(
                    text = "${s.chart60sSwing} ±$swingDbm dBm • ${samples.size} ${s.chart60sReadings}$statSuffix",
                    style = MaterialTheme.typography.labelSmall.tabularMono(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            NocStatusPill(
                text = "$stabilityLabel • $stabilityPercent%",
                color = stabilityColor,
                showDot = true,
                isMono = true
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Interactive Tooltip Banner (when user touches/drags on chart)
        val activeSample = selectedSample
        if (activeSample != null) {
            val secondsAgo = ((referenceNowMillis - activeSample.timestampMillis) / 1000L).coerceIn(0L, 60L)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, lineColor.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${s.chart60sSelectedReading} ${activeSample.dbm} dBm",
                        style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                        color = lineColor
                    )
                    Text(
                        text = if (secondsAgo == 0L) s.now else "$secondsAgo ${s.chart60sSecondsAgo}",
                        style = MaterialTheme.typography.labelSmall.tabularMono(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (samples.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(165.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = s.chart60sCollecting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        // Force LTR coordinate layout inside the time-series plot so -60s is left and "Now" is right
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val minDbmBound = -130f
            val maxDbmBound = -50f
            val yTicks = listOf(-50, -70, -90, -110, -130)
            val windowStartMs = referenceNowMillis - 60_000L

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Y-Axis dBm Labels
                        Column(
                            modifier = Modifier
                                .width(38.dp)
                                .height(160.dp),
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

                        // Interactive Canvas Plot
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .testTag("signal_60s_chart")
                                .semantics { contentDescription = s.chart60sTitle }
                                .pointerInput(samples, referenceNowMillis) {
                                    detectTapGestures(
                                        onPress = { offset ->
                                            val targetTs = D3TelemetryScale.invertTimeX(
                                                touchX = offset.x,
                                                windowStartMs = windowStartMs,
                                                windowEndMs = referenceNowMillis,
                                                leftPx = 0f,
                                                rightPx = size.width.toFloat()
                                            )
                                            selectedSample = D3TelemetryScale.bisectNearestSample(samples, targetTs)
                                            tryAwaitRelease()
                                            selectedSample = null
                                        }
                                    )
                                }
                                .pointerInput(samples, referenceNowMillis) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val targetTs = D3TelemetryScale.invertTimeX(
                                                touchX = offset.x,
                                                windowStartMs = windowStartMs,
                                                windowEndMs = referenceNowMillis,
                                                leftPx = 0f,
                                                rightPx = size.width.toFloat()
                                            )
                                            selectedSample = D3TelemetryScale.bisectNearestSample(samples, targetTs)
                                        },
                                        onDrag = { change, _ ->
                                            val targetTs = D3TelemetryScale.invertTimeX(
                                                touchX = change.position.x,
                                                windowStartMs = windowStartMs,
                                                windowEndMs = referenceNowMillis,
                                                leftPx = 0f,
                                                rightPx = size.width.toFloat()
                                            )
                                            selectedSample = D3TelemetryScale.bisectNearestSample(samples, targetTs)
                                        },
                                        onDragEnd = { selectedSample = null },
                                        onDragCancel = { selectedSample = null }
                                    )
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            val padV = 8.dp.toPx()
                            val bottomPx = h - padV

                            fun dbmToY(dbm: Float): Float = D3TelemetryScale.scaleLinear(
                                value = dbm,
                                domainMin = minDbmBound,
                                domainMax = maxDbmBound,
                                rangeMin = bottomPx,
                                rangeMax = padV
                            )

                            fun tsToX(ts: Long): Float = D3TelemetryScale.scaleTimeX(
                                timestampMs = ts,
                                windowStartMs = windowStartMs,
                                windowEndMs = referenceNowMillis,
                                leftPx = 0f,
                                rightPx = w
                            )

                            // Subtle Quality Zone Background Bands
                            val y85 = dbmToY(-85f)
                            val y98 = dbmToY(-98f)
                            val y110 = dbmToY(-110f)
                            drawRect(
                                color = telemetryColors.excellent.copy(alpha = 0.05f),
                                topLeft = Offset(0f, padV),
                                size = Size(w, (y85 - padV).coerceAtLeast(0f))
                            )
                            drawRect(
                                color = telemetryColors.good.copy(alpha = 0.04f),
                                topLeft = Offset(0f, y85),
                                size = Size(w, (y98 - y85).coerceAtLeast(0f))
                            )
                            drawRect(
                                color = telemetryColors.fair.copy(alpha = 0.04f),
                                topLeft = Offset(0f, y98),
                                size = Size(w, (y110 - y98).coerceAtLeast(0f))
                            )
                            drawRect(
                                color = telemetryColors.poor.copy(alpha = 0.05f),
                                topLeft = Offset(0f, y110),
                                size = Size(w, (h - padV - y110).coerceAtLeast(0f))
                            )

                            // Horizontal dBm Grid Lines
                            yTicks.forEach { tick ->
                                val y = dbmToY(tick.toFloat())
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Dashed warning threshold line at -98 dBm
                            drawLine(
                                color = telemetryColors.fair.copy(alpha = 0.45f),
                                start = Offset(0f, y98),
                                end = Offset(w, y98),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )

                            // Vertical 15s grid lines
                            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                                val gx = w * frac
                                drawLine(
                                    color = gridColor.copy(alpha = 0.4f),
                                    start = Offset(gx, padV),
                                    end = Offset(gx, h - padV),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Rolling 60s average reference line (Recharts ReferenceLine style)
                            rollingStats?.let { stats ->
                                val yAvg = dbmToY(stats.avgDbm.toFloat())
                                drawLine(
                                    color = telemetryColors.good.copy(alpha = 0.65f),
                                    start = Offset(0f, yAvg),
                                    end = Offset(w, yAvg),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                                )
                            }

                            // D3 Monotone Cubic Spline (curveMonotoneX) + Area Gradient Fill
                            val points = samples.map { Offset(tsToX(it.timestampMillis), dbmToY(it.dbm.toFloat())) }
                            if (points.size >= 2) {
                                val linePath = D3TelemetryScale.buildMonotoneCubicPath(points)
                                val fillPath = D3TelemetryScale.buildMonotoneAreaPath(linePath, points, bottomPx)

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent),
                                        startY = padV,
                                        endY = bottomPx
                                    )
                                )
                                drawPath(
                                    path = linePath,
                                    color = lineColor,
                                    style = Stroke(
                                        width = 2.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            // Latest live point highlight
                            val latestPt = points.last()
                            drawCircle(
                                color = lineColor.copy(alpha = 0.25f),
                                radius = 7.dp.toPx(),
                                center = latestPt
                            )
                            drawCircle(
                                color = lineColor,
                                radius = 3.8.dp.toPx(),
                                center = latestPt
                            )

                            // Touch crosshair & selected sample dot
                            if (activeSample != null) {
                                val sx = tsToX(activeSample.timestampMillis)
                                val sy = dbmToY(activeSample.dbm.toFloat())
                                drawLine(
                                    color = lineColor.copy(alpha = 0.8f),
                                    start = Offset(sx, padV),
                                    end = Offset(sx, h - padV),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )
                                drawCircle(
                                    color = surfaceColor,
                                    radius = 6.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                                drawCircle(
                                    color = lineColor,
                                    radius = 4.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }

                    // X-Axis Time Markers
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 44.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("-60s", "-45s", "-30s", "-15s", s.now).forEach { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
