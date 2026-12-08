package com.cellzing.networktools.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SignalCellularAlt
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.data.network.SignalSample
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle
import com.cellzing.networktools.ui.theme.tabularMono

/**
 * Real-time 60-second signal fluctuation chart combining Recharts visual components
 * (CartesianGrid, gradient Area + monotone Line, ReferenceLines for thresholds & rolling Avg,
 * KPI strip, legend, and touch-driven Tooltip) with D3 continuous scales and Fritsch-Carlson
 * monotone cubic spline interpolation ([D3TelemetryScale]).
 */
@Composable
fun RealtimeSignal60sRechartsCard(
    snapshot: NetworkTelemetrySnapshot,
    onOpenFullMonitor: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val s = appStrings()

    var isFrozen by rememberSaveable { mutableStateOf(false) }
    var showSinrOverlay by rememberSaveable { mutableStateOf(false) }
    var frozenSamples by remember { mutableStateOf<List<SignalSample>>(emptyList()) }
    var frozenNowMillis by remember { mutableStateOf(snapshot.lastUpdatedMillis) }

    val activeSamples = if (isFrozen && frozenSamples.isNotEmpty()) {
        frozenSamples
    } else {
        snapshot.signalSamplesLastMinute
    }
    val activeNowMillis = if (isFrozen && frozenSamples.isNotEmpty()) {
        frozenNowMillis
    } else {
        snapshot.lastUpdatedMillis
    }

    var inspectedSample by remember(activeSamples) { mutableStateOf<SignalSample?>(null) }

    val summary by remember(activeSamples) {
        derivedStateOf { D3TelemetryScale.computeFluctuationStats(activeSamples) }
    }
    val hasSinrData by remember(activeSamples) {
        derivedStateOf { activeSamples.any { it.sinrDb != null } }
    }

    val latestColor = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.primary
    }

    val pulseTransition = rememberInfiniteTransition(label = "signal_60s_live_pulse")
    val pulseRadiusFactor by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_radius"
    )

    val stabilityPercent = summary?.stabilityPercent ?: snapshot.signalStabilityPercent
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

    NocHudCard(
        shape = MaterialTheme.shapes.large,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        modifier = modifier.testTag("realtime_60s_recharts_card")
    ) {
        // 1. Header Row with Live/Freeze Toggle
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
                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                    contentDescription = null,
                    tint = latestColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = s.chart60sTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (summary != null) {
                            "${s.chart60sSwing} ±${summary?.swingDbm ?: 0} dBm • ${summary?.sampleCount ?: 0} ${s.chart60sReadings}"
                        } else {
                            s.chart60sCollecting
                        },
                        style = MaterialTheme.typography.labelSmall.tabularMono(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                NocStatusPill(
                    text = if (isFrozen) s.stopped else "$stabilityPercent%",
                    color = if (isFrozen) telemetryColors.fair else stabilityColor,
                    showDot = true,
                    isMono = true
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        if (!isFrozen) {
                            frozenSamples = snapshot.signalSamplesLastMinute
                            frozenNowMillis = snapshot.lastUpdatedMillis
                            isFrozen = true
                        } else {
                            isFrozen = false
                            frozenSamples = emptyList()
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("realtime_60s_freeze_btn")
                ) {
                    Icon(
                        imageVector = if (isFrozen) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = stringResource(
                            if (isFrozen) R.string.spectrum_resume_cd else R.string.spectrum_pause_cd
                        ),
                        tint = if (isFrozen) telemetryColors.fair else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. Recharts-Style Metric KPI Strip (Latest, Min, Avg, Max, Swing)
        val currentStats = summary
        if (currentStats != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RechartsMetricBadge(
                    label = s.now,
                    value = "${currentStats.latestDbm} dBm",
                    valueColor = latestColor
                )
                RechartsMetricBadge(
                    label = s.rechartsKpiMin,
                    value = "${currentStats.minDbm} dBm",
                    valueColor = telemetryColors.poor
                )
                RechartsMetricBadge(
                    label = s.rechartsKpiAvg,
                    value = "${currentStats.avgDbm} dBm",
                    valueColor = telemetryColors.good
                )
                RechartsMetricBadge(
                    label = s.rechartsKpiMax,
                    value = "${currentStats.maxDbm} dBm",
                    valueColor = telemetryColors.excellent
                )
                RechartsMetricBadge(
                    label = s.rechartsKpiSwing,
                    value = "±${currentStats.swingDbm} dBm",
                    valueColor = telemetryColors.fair
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        // 3. Optional Series Overlay Switcher (Signal dBm vs Signal + SINR)
        if (hasSinrData) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showSinrOverlay,
                    onClick = { showSinrOverlay = false },
                    label = { Text(stringResource(R.string.d3_mode_rsrp), fontSize = 11.sp) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("realtime_60s_mode_signal")
                )
                FilterChip(
                    selected = showSinrOverlay,
                    onClick = { showSinrOverlay = true },
                    label = { Text(stringResource(R.string.d3_mode_both), fontSize = 11.sp) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("realtime_60s_mode_both")
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // 4. Touch/Drag Crosshair Tooltip Banner
        val activePoint = inspectedSample
        if (activePoint != null) {
            val secAgo = ((activeNowMillis - activePoint.timestampMillis) / 1000L).coerceIn(0L, 60L)
            val pointZoneColor = when (D3TelemetryScale.classifyRsrpZone(activePoint.dbm)) {
                NocThresholdZone.GREEN -> telemetryColors.excellent
                NocThresholdZone.AMBER -> telemetryColors.fair
                NocThresholdZone.RED -> telemetryColors.poor
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, pointZoneColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("realtime_60s_tooltip")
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
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(pointZoneColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${s.chart60sSelectedReading} ${activePoint.dbm} dBm",
                            style = TabularMonoStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                            color = pointZoneColor
                        )
                        activePoint.sinrDb?.let { sinr ->
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "• SINR ${sinr} dB",
                                style = TabularMonoStyle.copy(fontSize = 11.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = if (secAgo == 0L) s.now else "$secAgo ${s.chart60sSecondsAgo}",
                        style = TabularMonoStyle.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        } else {
            Text(
                text = "$stabilityLabel • ${s.rechartsTouchHint}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        // 5. Recharts + D3 Interactive Canvas Plot or Empty State
        if (activeSamples.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = s.chart60sCollecting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            RealtimeD3LineCanvas(
                samples = activeSamples,
                referenceNowMillis = activeNowMillis,
                avgDbm = currentStats?.avgDbm,
                showSinrOverlay = showSinrOverlay && hasSinrData,
                isStreamingLive = !isFrozen,
                pulseRadiusFactor = pulseRadiusFactor,
                inspectedSample = activePoint,
                onInspectSample = { inspectedSample = it }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 6. Recharts-Style Legend Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendIndicator(
                color = latestColor,
                label = s.rechartsLegendSignal,
                isDashed = false
            )
            LegendIndicator(
                color = telemetryColors.good,
                label = s.rechartsKpiAvg,
                isDashed = true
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

        if (onOpenFullMonitor != null) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenFullMonitor,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("realtime_60s_open_monitor_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.nav_telemetry), fontSize = 12.5.sp)
            }
        }
    }
}

@Composable
private fun RealtimeD3LineCanvas(
    samples: List<SignalSample>,
    referenceNowMillis: Long,
    avgDbm: Int?,
    showSinrOverlay: Boolean,
    isStreamingLive: Boolean,
    pulseRadiusFactor: Float,
    inspectedSample: SignalSample?,
    onInspectSample: (SignalSample?) -> Unit
) {
    val telemetryColors = LocalTelemetryColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    val sinrColor = MaterialTheme.colorScheme.tertiary
    val cdChart = stringResource(R.string.cd_live_chart)
    val nowLabel = appStrings().now

    val yTicks = listOf(-50, -70, -90, -110, -130)
    val windowStartMs = referenceNowMillis - D3TelemetryScale.WINDOW_MS

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = telemetryColors.hudPanel,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(182.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Y-Axis (dBm scale)
                    Column(
                        modifier = Modifier
                            .width(38.dp)
                            .height(168.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        yTicks.forEach { tick ->
                            Text(
                                text = "$tick",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .testTag("realtime_60s_canvas")
                            .semantics { contentDescription = cdChart }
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
                                        onInspectSample(D3TelemetryScale.bisectNearestSample(samples, targetTs))
                                        tryAwaitRelease()
                                        onInspectSample(null)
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
                                        onInspectSample(D3TelemetryScale.bisectNearestSample(samples, targetTs))
                                    },
                                    onDrag = { change, _ ->
                                        val targetTs = D3TelemetryScale.invertTimeX(
                                            touchX = change.position.x,
                                            windowStartMs = windowStartMs,
                                            windowEndMs = referenceNowMillis,
                                            leftPx = 0f,
                                            rightPx = size.width.toFloat()
                                        )
                                        onInspectSample(D3TelemetryScale.bisectNearestSample(samples, targetTs))
                                    },
                                    onDragEnd = { onInspectSample(null) },
                                    onDragCancel = { onInspectSample(null) }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val padV = 8.dp.toPx()
                        val topPx = padV
                        val bottomPx = h - padV

                        fun xFor(ts: Long): Float = D3TelemetryScale.scaleTimeX(
                            timestampMs = ts,
                            windowStartMs = windowStartMs,
                            windowEndMs = referenceNowMillis,
                            leftPx = 0f,
                            rightPx = w
                        )

                        fun yForDbm(dbm: Float): Float = D3TelemetryScale.scaleLinear(
                            value = dbm,
                            domainMin = D3TelemetryScale.RSRP_MIN_DBM,
                            domainMax = D3TelemetryScale.RSRP_MAX_DBM,
                            rangeMin = bottomPx,
                            rangeMax = topPx
                        )

                        fun yForSinr(sinr: Float): Float = D3TelemetryScale.scaleLinear(
                            value = sinr,
                            domainMin = D3TelemetryScale.SINR_MIN_DB,
                            domainMax = D3TelemetryScale.SINR_MAX_DB,
                            rangeMin = bottomPx,
                            rangeMax = topPx
                        )

                        // Subtle Zone Bands
                        val yExcellent = yForDbm(D3TelemetryScale.RSRP_GREEN_THRESHOLD)
                        val yCritical = yForDbm(-110f)
                        drawRect(
                            color = telemetryColors.excellent.copy(alpha = 0.055f),
                            topLeft = Offset(0f, topPx),
                            size = Size(w, (yExcellent - topPx).coerceAtLeast(0f))
                        )
                        drawRect(
                            color = telemetryColors.poor.copy(alpha = 0.055f),
                            topLeft = Offset(0f, yCritical),
                            size = Size(w, (bottomPx - yCritical).coerceAtLeast(0f))
                        )

                        // Recharts CartesianGrid (Horizontal & 15s Vertical Dashed Gridlines)
                        val dashedGrid = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                        yTicks.forEach { tick ->
                            val y = yForDbm(tick.toFloat())
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashedGrid
                            )
                        }
                        listOf(0.25f, 0.50f, 0.75f).forEach { frac ->
                            val gx = w * frac
                            drawLine(
                                color = gridColor.copy(alpha = 0.45f),
                                start = Offset(gx, topPx),
                                end = Offset(gx, bottomPx),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashedGrid
                            )
                        }

                        // ReferenceLines: Excellent (-85 dBm), Critical (-110 dBm), and Rolling Avg
                        val refDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        drawLine(
                            color = telemetryColors.excellent.copy(alpha = 0.5f),
                            start = Offset(0f, yExcellent),
                            end = Offset(w, yExcellent),
                            strokeWidth = 1.1.dp.toPx(),
                            pathEffect = refDash
                        )
                        drawLine(
                            color = telemetryColors.poor.copy(alpha = 0.55f),
                            start = Offset(0f, yCritical),
                            end = Offset(w, yCritical),
                            strokeWidth = 1.1.dp.toPx(),
                            pathEffect = refDash
                        )
                        avgDbm?.let { avg ->
                            val yAvg = yForDbm(avg.toFloat())
                            drawLine(
                                color = telemetryColors.good.copy(alpha = 0.70f),
                                start = Offset(0f, yAvg),
                                end = Offset(w, yAvg),
                                strokeWidth = 1.3.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                            )
                        }

                        // Plot primary Signal Strength Monotone Line + Threshold Gradient Fill
                        val signalPoints = samples.map { sample ->
                            Offset(xFor(sample.timestampMillis), yForDbm(sample.dbm.toFloat()))
                        }

                        val greenStop = ((D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_GREEN_THRESHOLD) /
                            (D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_MIN_DBM)).coerceIn(0.05f, 0.90f)
                        val amberStop = ((D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_AMBER_THRESHOLD) /
                            (D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_MIN_DBM)).coerceIn(greenStop + 0.05f, 0.95f)

                        val lineGradient = Brush.verticalGradient(
                            0.0f to telemetryColors.excellent,
                            greenStop to telemetryColors.excellent,
                            (greenStop + 0.04f).coerceAtMost(amberStop) to telemetryColors.fair,
                            amberStop to telemetryColors.fair,
                            (amberStop + 0.04f).coerceAtMost(0.99f) to telemetryColors.poor,
                            1.0f to telemetryColors.poor,
                            startY = topPx,
                            endY = bottomPx
                        )

                        if (signalPoints.size >= 2) {
                            val linePath = D3TelemetryScale.buildMonotoneCubicPath(signalPoints)
                            val areaPath = D3TelemetryScale.buildMonotoneAreaPath(linePath, signalPoints, bottomPx)

                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    0.0f to telemetryColors.excellent.copy(alpha = 0.24f),
                                    greenStop to telemetryColors.good.copy(alpha = 0.14f),
                                    amberStop to telemetryColors.poor.copy(alpha = 0.08f),
                                    1.0f to Color.Transparent,
                                    startY = topPx,
                                    endY = bottomPx
                                )
                            )
                            drawPath(
                                path = linePath,
                                brush = lineGradient,
                                style = Stroke(
                                    width = 2.7.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // Optional SINR Dashed Monotone Overlay
                        if (showSinrOverlay) {
                            val sinrPoints = samples.mapNotNull { sample ->
                                sample.sinrDb?.let { sinr ->
                                    Offset(xFor(sample.timestampMillis), yForSinr(sinr.toFloat()))
                                }
                            }
                            if (sinrPoints.size >= 2) {
                                val sinrPath = D3TelemetryScale.buildMonotoneCubicPath(sinrPoints)
                                drawPath(
                                    path = sinrPath,
                                    color = sinrColor.copy(alpha = 0.85f),
                                    style = Stroke(
                                        width = 1.8.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 5f), 0f)
                                    )
                                )
                            }
                        }

                        // Latest Sample Live Beacon
                        val latestPoint = signalPoints.last()
                        val latestZoneColor = when (D3TelemetryScale.classifyRsrpZone(samples.last().dbm)) {
                            NocThresholdZone.GREEN -> telemetryColors.excellent
                            NocThresholdZone.AMBER -> telemetryColors.fair
                            NocThresholdZone.RED -> telemetryColors.poor
                        }
                        if (isStreamingLive) {
                            drawCircle(
                                color = latestZoneColor.copy(alpha = 0.22f),
                                radius = (5.2f * pulseRadiusFactor).dp.toPx(),
                                center = latestPoint
                            )
                        }
                        drawCircle(
                            color = surfaceColor,
                            radius = 4.8.dp.toPx(),
                            center = latestPoint
                        )
                        drawCircle(
                            color = latestZoneColor,
                            radius = 3.5.dp.toPx(),
                            center = latestPoint
                        )

                        // Interactive Crosshair Inspector
                        if (inspectedSample != null) {
                            val sx = xFor(inspectedSample.timestampMillis)
                            val sy = yForDbm(inspectedSample.dbm.toFloat())
                            drawLine(
                                color = crosshairColor,
                                start = Offset(sx, topPx),
                                end = Offset(sx, bottomPx),
                                strokeWidth = 1.3.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                            )
                            drawCircle(
                                color = surfaceColor,
                                radius = 6.dp.toPx(),
                                center = Offset(sx, sy)
                            )
                            drawCircle(
                                color = crosshairColor,
                                radius = 4.dp.toPx(),
                                center = Offset(sx, sy)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // X-Axis Time Markers (-60s .. Now)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("-60s", "-45s", "-30s", "-15s", nowLabel).forEach { label ->
                        Text(
                            text = label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = TabularMonoStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1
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
                    .width(14.dp)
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
