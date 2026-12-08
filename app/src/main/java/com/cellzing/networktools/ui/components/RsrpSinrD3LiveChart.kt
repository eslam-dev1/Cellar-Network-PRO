package com.cellzing.networktools.ui.components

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
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Path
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
import androidx.annotation.StringRes
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.SignalSample
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle
import kotlin.math.abs

enum class NocThresholdZone {
    GREEN,
    AMBER,
    RED
}

enum class RsrpSinrSeriesMode(@StringRes val labelRes: Int) {
    BOTH(R.string.d3_mode_both),
    RSRP_ONLY(R.string.d3_mode_rsrp),
    SINR_ONLY(R.string.d3_mode_sinr)
}

/**
 * Pure D3-inspired continuous scales, monotone cubic spline (curveMonotoneX),
 * threshold zone classifiers, and bisector lookup for 60-second RF telemetry.
 */
object D3TelemetryScale {

    const val WINDOW_MS = 60_000L
    const val RSRP_MIN_DBM = -130f
    const val RSRP_MAX_DBM = -50f
    const val SINR_MIN_DB = -10f
    const val SINR_MAX_DB = 30f

    const val RSRP_GREEN_THRESHOLD = -85f
    const val RSRP_AMBER_THRESHOLD = -105f
    const val SINR_GREEN_THRESHOLD = 13f
    const val SINR_AMBER_THRESHOLD = 0f

    fun scaleLinear(
        value: Float,
        domainMin: Float,
        domainMax: Float,
        rangeMin: Float,
        rangeMax: Float
    ): Float {
        val span = (domainMax - domainMin).takeIf { abs(it) > 1e-6f } ?: return rangeMin
        val t = ((value - domainMin) / span).coerceIn(0f, 1f)
        return rangeMin + t * (rangeMax - rangeMin)
    }

    fun scaleTimeX(
        timestampMs: Long,
        windowStartMs: Long,
        windowEndMs: Long,
        leftPx: Float,
        rightPx: Float
    ): Float {
        val span = (windowEndMs - windowStartMs).coerceAtLeast(1L).toFloat()
        val elapsed = (timestampMs - windowStartMs).coerceIn(0L, span.toLong()).toFloat()
        return leftPx + (elapsed / span) * (rightPx - leftPx)
    }

    fun invertTimeX(
        touchX: Float,
        windowStartMs: Long,
        windowEndMs: Long,
        leftPx: Float,
        rightPx: Float
    ): Long {
        val width = (rightPx - leftPx).coerceAtLeast(1f)
        val fraction = ((touchX - leftPx) / width).coerceIn(0f, 1f)
        val span = (windowEndMs - windowStartMs).coerceAtLeast(1L)
        return windowStartMs + (fraction * span).toLong()
    }

    fun bisectNearestSample(
        samples: List<SignalSample>,
        targetTimestampMs: Long
    ): SignalSample? {
        if (samples.isEmpty()) return null
        if (samples.size == 1) return samples.first()
        var low = 0
        var high = samples.lastIndex
        while (low < high) {
            val mid = (low + high) ushr 1
            if (samples[mid].timestampMillis < targetTimestampMs) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        val right = samples[low]
        val left = samples[(low - 1).coerceAtLeast(0)]
        return if (abs(left.timestampMillis - targetTimestampMs) <= abs(right.timestampMillis - targetTimestampMs)) {
            left
        } else {
            right
        }
    }

    fun classifyRsrpZone(rsrpDbm: Int): NocThresholdZone = when {
        rsrpDbm >= RSRP_GREEN_THRESHOLD.toInt() -> NocThresholdZone.GREEN
        rsrpDbm > RSRP_AMBER_THRESHOLD.toInt() -> NocThresholdZone.AMBER
        else -> NocThresholdZone.RED
    }

    fun classifySinrZone(sinrDb: Int): NocThresholdZone = when {
        sinrDb >= SINR_GREEN_THRESHOLD.toInt() -> NocThresholdZone.GREEN
        sinrDb > SINR_AMBER_THRESHOLD.toInt() -> NocThresholdZone.AMBER
        else -> NocThresholdZone.RED
    }

    /**
     * Computes Fritsch-Carlson monotone tangents (equivalent to d3.curveMonotoneX)
     * so curves stay smooth without overshooting threshold lines.
     */
    fun computeMonotoneSlopes(points: List<Offset>): FloatArray {
        val n = points.size
        val tangents = FloatArray(n)
        if (n < 2) return tangents

        val secants = FloatArray(n - 1)
        for (i in 0 until n - 1) {
            val dx = (points[i + 1].x - points[i].x).takeIf { abs(it) > 1e-3f } ?: 1e-3f
            secants[i] = (points[i + 1].y - points[i].y) / dx
        }

        tangents[0] = secants[0]
        tangents[n - 1] = secants[n - 2]

        for (i in 1 until n - 1) {
            val s0 = secants[i - 1]
            val s1 = secants[i]
            tangents[i] = if (s0 * s1 <= 0f) {
                0f
            } else {
                (s0 + s1) * 0.5f
            }
        }

        for (i in 0 until n - 1) {
            val sk = secants[i]
            if (abs(sk) < 1e-5f) {
                tangents[i] = 0f
                tangents[i + 1] = 0f
            } else {
                val a = tangents[i] / sk
                val b = tangents[i + 1] / sk
                val hypotSq = a * a + b * b
                if (hypotSq > 9f) {
                    val scale = 3f / kotlin.math.sqrt(hypotSq)
                    tangents[i] = scale * a * sk
                    tangents[i + 1] = scale * b * sk
                }
            }
        }
        return tangents
    }

    fun buildMonotoneCubicPath(points: List<Offset>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points.first().x, points.first().y)
        if (points.size == 1) return path
        if (points.size == 2) {
            path.lineTo(points[1].x, points[1].y)
            return path
        }
        val slopes = computeMonotoneSlopes(points)
        for (i in 0 until points.size - 1) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val dx = (p1.x - p0.x) / 3f
            path.cubicTo(
                p0.x + dx,
                p0.y + slopes[i] * dx,
                p1.x - dx,
                p1.y - slopes[i + 1] * dx,
                p1.x,
                p1.y
            )
        }
        return path
    }

    fun buildMonotoneAreaPath(
        linePath: Path,
        points: List<Offset>,
        baselineY: Float
    ): Path {
        val areaPath = Path()
        if (points.isEmpty()) return areaPath
        areaPath.addPath(linePath)
        areaPath.lineTo(points.last().x, baselineY)
        areaPath.lineTo(points.first().x, baselineY)
        areaPath.close()
        return areaPath
    }

    data class SignalFluctuationSummary(
        val latestDbm: Int,
        val minDbm: Int,
        val maxDbm: Int,
        val avgDbm: Int,
        val swingDbm: Int,
        val deltaFromWindowStartDbm: Int,
        val sampleCount: Int,
        val stabilityPercent: Int
    )

    fun computeFluctuationStats(samples: List<SignalSample>): SignalFluctuationSummary? {
        if (samples.isEmpty()) return null
        var minVal = Int.MAX_VALUE
        var maxVal = Int.MIN_VALUE
        var sumVal = 0L
        var stepDeltaSum = 0L
        for (i in samples.indices) {
            val v = samples[i].dbm
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
            sumVal += v
            if (i > 0) {
                stepDeltaSum += abs(v - samples[i - 1].dbm)
            }
        }
        val count = samples.size
        val avgVal = (sumVal.toDouble() / count.toDouble()).toInt()
        val swing = (maxVal - minVal).coerceAtLeast(0)
        val avgStepDelta = if (count >= 2) stepDeltaSum.toDouble() / (count - 1).toDouble() else 0.0
        val stability = (100.0 - (avgStepDelta * 6.0) - (swing * 1.1)).toInt().coerceIn(0, 100)
        val delta = samples.last().dbm - samples.first().dbm
        return SignalFluctuationSummary(
            latestDbm = samples.last().dbm,
            minDbm = minVal,
            maxDbm = maxVal,
            avgDbm = avgVal,
            swingDbm = swing,
            deltaFromWindowStartDbm = delta,
            sampleCount = count,
            stabilityPercent = stability
        )
    }
}

@Composable
fun RsrpSinrD3LiveChartCard(
    snapshot: NetworkTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val greenColor = telemetryColors.excellent
    val amberColor = telemetryColors.fair
    val redColor = telemetryColors.poor

    var seriesMode by rememberSaveable { mutableStateOf(RsrpSinrSeriesMode.BOTH) }
    val samples = snapshot.signalSamplesLastMinute
    var inspectedSample by remember(samples) { mutableStateOf<SignalSample?>(null) }

    val latestSample = samples.lastOrNull()
    val latestRsrp = latestSample?.rsrpDbm ?: latestSample?.dbm ?: snapshot.rsrpDbm ?: snapshot.signalDbm
    val latestSinr = latestSample?.sinrDb ?: snapshot.fieldTest.servingCell?.sinrDb ?: snapshot.snrDb

    fun zoneColor(zone: NocThresholdZone): Color = when (zone) {
        NocThresholdZone.GREEN -> greenColor
        NocThresholdZone.AMBER -> amberColor
        NocThresholdZone.RED -> redColor
    }

    val rsrpBadgeColor = latestRsrp?.let { zoneColor(D3TelemetryScale.classifyRsrpZone(it)) }
        ?: MaterialTheme.colorScheme.onSurfaceVariant
    val sinrBadgeColor = latestSinr?.let { zoneColor(D3TelemetryScale.classifySinrZone(it)) }
        ?: MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("rsrp_sinr_60s_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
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
                        tint = rsrpBadgeColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.d3_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.d3_subtitle, samples.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live Threshold Status Badges (Green / Amber / Red)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricThresholdBadge(
                    title = stringResource(R.string.d3_current_rsrp),
                    value = latestRsrp?.let { "$it dBm" } ?: "--",
                    thresholdHint = when (latestRsrp?.let { D3TelemetryScale.classifyRsrpZone(it) }) {
                        NocThresholdZone.GREEN -> stringResource(R.string.d3_zone_green_rsrp)
                        NocThresholdZone.AMBER -> stringResource(R.string.d3_zone_amber_rsrp)
                        NocThresholdZone.RED -> stringResource(R.string.d3_zone_red_rsrp)
                        null -> stringResource(R.string.d3_zone_waiting)
                    },
                    accent = rsrpBadgeColor,
                    modifier = Modifier.weight(1f)
                )
                MetricThresholdBadge(
                    title = stringResource(R.string.d3_current_sinr),
                    value = latestSinr?.let { "$it dB" } ?: "--",
                    thresholdHint = when (latestSinr?.let { D3TelemetryScale.classifySinrZone(it) }) {
                        NocThresholdZone.GREEN -> stringResource(R.string.d3_zone_green_sinr)
                        NocThresholdZone.AMBER -> stringResource(R.string.d3_zone_amber_sinr)
                        NocThresholdZone.RED -> stringResource(R.string.d3_zone_red_sinr)
                        null -> stringResource(R.string.d3_zone_unavailable)
                    },
                    accent = sinrBadgeColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Series Toggle Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RsrpSinrSeriesMode.entries.forEach { mode ->
                    FilterChip(
                        selected = seriesMode == mode,
                        onClick = { seriesMode = mode },
                        label = { Text(stringResource(mode.labelRes), fontSize = 11.sp, maxLines = 1) },
                        modifier = Modifier.testTag("rsrp_sinr_mode_${mode.name}")
                    )
                }
            }

            // D3 Bisector Scrubbing Inspector Banner
            val active = inspectedSample
            if (active != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val s = appStrings()
                val secAgo = ((snapshot.lastUpdatedMillis - active.timestampMillis) / 1000L).coerceIn(0L, 60L)
                val rsrpVal = active.rsrpDbm ?: active.dbm
                val sinrVal = active.sinrDb
                val rsrpColor = zoneColor(D3TelemetryScale.classifyRsrpZone(rsrpVal))
                val sinrColor = sinrVal?.let { zoneColor(D3TelemetryScale.classifySinrZone(it)) }
                    ?: MaterialTheme.colorScheme.onSurfaceVariant

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (secAgo == 0L) s.now else "-${secAgo}${s.resetSecondsShort}",
                            style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "RSRP: $rsrpVal dBm",
                            style = TabularMonoStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = rsrpColor
                        )
                        Text(
                            text = "SINR: ${sinrVal?.let { "$it dB" } ?: "--"}",
                            style = TabularMonoStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = sinrColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Dark NOC D3 Plot Surface
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (samples.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.d3_collecting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        D3DualLineCanvasPlot(
                            samples = samples,
                            referenceNowMillis = snapshot.lastUpdatedMillis,
                            seriesMode = seriesMode,
                            greenColor = greenColor,
                            amberColor = amberColor,
                            redColor = redColor,
                            inspectedSample = active,
                            onInspectSample = { inspectedSample = it }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Legend Row (NOC Threshold Colors + Line Styles)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (seriesMode != RsrpSinrSeriesMode.SINR_ONLY) {
                                Text(
                                    text = "━━ RSRP (dBm)",
                                    style = TabularMonoStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (seriesMode != RsrpSinrSeriesMode.RSRP_ONLY) {
                                Text(
                                    text = "- - SINR (dB)",
                                    style = TabularMonoStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            NocZoneDot(stringResource(R.string.d3_zone_excellent), greenColor)
                            NocZoneDot(stringResource(R.string.d3_zone_fair), amberColor)
                            NocZoneDot(stringResource(R.string.d3_zone_critical), redColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun D3DualLineCanvasPlot(
    samples: List<SignalSample>,
    referenceNowMillis: Long,
    seriesMode: RsrpSinrSeriesMode,
    greenColor: Color,
    amberColor: Color,
    redColor: Color,
    inspectedSample: SignalSample?,
    onInspectSample: (SignalSample?) -> Unit
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
    val cdChart = stringResource(R.string.cd_rsrp_sinr_chart)

    val windowStartMs = referenceNowMillis - D3TelemetryScale.WINDOW_MS
    val showRsrp = seriesMode != RsrpSinrSeriesMode.SINR_ONLY
    val showSinr = seriesMode != RsrpSinrSeriesMode.RSRP_ONLY

    val rsrpTicks = listOf(-50, -70, -90, -110, -130)
    val sinrTicks = listOf(30, 20, 10, 0, -10)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Dual-Axis Header Micro-Labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "RSRP dBm",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "SINR dB",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Y-Axis (RSRP dBm)
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .height(166.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    rsrpTicks.forEach { tick ->
                        Text(
                            text = "$tick",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(5.dp))

                // D3 Interactive Canvas Plot
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .testTag("rsrp_sinr_60s_canvas")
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
                    val usableH = (h - padV * 2).coerceAtLeast(1f)
                    val topPx = padV
                    val bottomPx = h - padV

                    fun xFor(ts: Long): Float = D3TelemetryScale.scaleTimeX(
                        timestampMs = ts,
                        windowStartMs = windowStartMs,
                        windowEndMs = referenceNowMillis,
                        leftPx = 0f,
                        rightPx = w
                    )

                    fun yRsrp(rsrp: Float): Float = D3TelemetryScale.scaleLinear(
                        value = rsrp,
                        domainMin = D3TelemetryScale.RSRP_MIN_DBM,
                        domainMax = D3TelemetryScale.RSRP_MAX_DBM,
                        rangeMin = bottomPx,
                        rangeMax = topPx
                    )

                    fun ySinr(sinr: Float): Float = D3TelemetryScale.scaleLinear(
                        value = sinr,
                        domainMin = D3TelemetryScale.SINR_MIN_DB,
                        domainMax = D3TelemetryScale.SINR_MAX_DB,
                        rangeMin = bottomPx,
                        rangeMax = topPx
                    )

                    // 1. Subtle NOC Green / Amber / Red Background Threshold Bands
                    val yGreenCut = yRsrp(D3TelemetryScale.RSRP_GREEN_THRESHOLD)
                    val yAmberCut = yRsrp(D3TelemetryScale.RSRP_AMBER_THRESHOLD)
                    drawRect(
                        color = greenColor.copy(alpha = 0.06f),
                        topLeft = Offset(0f, topPx),
                        size = Size(w, (yGreenCut - topPx).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = amberColor.copy(alpha = 0.05f),
                        topLeft = Offset(0f, yGreenCut),
                        size = Size(w, (yAmberCut - yGreenCut).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = redColor.copy(alpha = 0.06f),
                        topLeft = Offset(0f, yAmberCut),
                        size = Size(w, (bottomPx - yAmberCut).coerceAtLeast(0f))
                    )

                    // 2. D3 Gridlines (4 horizontal + 4 vertical 15s ticks)
                    val dashedGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    for (i in 0..4) {
                        val gy = topPx + usableH * (i / 4f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashedGrid
                        )
                    }
                    for (q in 1..3) {
                        val gx = w * (q / 4f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.5f),
                            start = Offset(gx, topPx),
                            end = Offset(gx, bottomPx),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashedGrid
                        )
                    }

                    // 3. RSRP Monotone Line with D3 Green/Amber/Red Threshold Gradient
                    if (showRsrp) {
                        val rsrpPoints = samples.map { s ->
                            val rsrpVal = (s.rsrpDbm ?: s.dbm).toFloat()
                            Offset(xFor(s.timestampMillis), yRsrp(rsrpVal))
                        }

                        // Normalized Y stops from top (-50) to bottom (-130)
                        val greenStop = ((D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_GREEN_THRESHOLD) /
                            (D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_MIN_DBM)).coerceIn(0.05f, 0.90f)
                        val amberStop = ((D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_AMBER_THRESHOLD) /
                            (D3TelemetryScale.RSRP_MAX_DBM - D3TelemetryScale.RSRP_MIN_DBM)).coerceIn(greenStop + 0.05f, 0.95f)

                        val rsrpLineBrush = Brush.verticalGradient(
                            0.0f to greenColor,
                            greenStop to greenColor,
                            (greenStop + 0.04f).coerceAtMost(amberStop) to amberColor,
                            amberStop to amberColor,
                            (amberStop + 0.04f).coerceAtMost(0.99f) to redColor,
                            1.0f to redColor,
                            startY = topPx,
                            endY = bottomPx
                        )

                        if (rsrpPoints.size >= 2) {
                            val linePath = D3TelemetryScale.buildMonotoneCubicPath(rsrpPoints)
                            val areaPath = Path().apply {
                                addPath(linePath)
                                lineTo(rsrpPoints.last().x, bottomPx)
                                lineTo(rsrpPoints.first().x, bottomPx)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    0.0f to greenColor.copy(alpha = 0.20f),
                                    greenStop to amberColor.copy(alpha = 0.14f),
                                    amberStop to redColor.copy(alpha = 0.10f),
                                    1.0f to Color.Transparent,
                                    startY = topPx,
                                    endY = bottomPx
                                )
                            )
                            drawPath(
                                path = linePath,
                                brush = rsrpLineBrush,
                                style = Stroke(
                                    width = 2.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // Latest RSRP Glow Node
                        val lastPt = rsrpPoints.last()
                        val lastRsrpColor = when (D3TelemetryScale.classifyRsrpZone(samples.last().rsrpDbm ?: samples.last().dbm)) {
                            NocThresholdZone.GREEN -> greenColor
                            NocThresholdZone.AMBER -> amberColor
                            NocThresholdZone.RED -> redColor
                        }
                        drawCircle(
                            color = lastRsrpColor.copy(alpha = 0.28f),
                            radius = 7.dp.toPx(),
                            center = lastPt
                        )
                        drawCircle(
                            color = lastRsrpColor,
                            radius = 3.8.dp.toPx(),
                            center = lastPt
                        )
                    }

                    // 4. SINR Dashed Monotone Line with D3 Green/Amber/Red Threshold Gradient
                    if (showSinr) {
                        val sinrEntries = samples.mapNotNull { s ->
                            val sinr = s.sinrDb ?: return@mapNotNull null
                            s to Offset(xFor(s.timestampMillis), ySinr(sinr.toFloat()))
                        }
                        if (sinrEntries.isNotEmpty()) {
                            val sinrPoints = sinrEntries.map { it.second }
                            val sinrGreenStop = ((D3TelemetryScale.SINR_MAX_DB - D3TelemetryScale.SINR_GREEN_THRESHOLD) /
                                (D3TelemetryScale.SINR_MAX_DB - D3TelemetryScale.SINR_MIN_DB)).coerceIn(0.05f, 0.90f)
                            val sinrAmberStop = ((D3TelemetryScale.SINR_MAX_DB - D3TelemetryScale.SINR_AMBER_THRESHOLD) /
                                (D3TelemetryScale.SINR_MAX_DB - D3TelemetryScale.SINR_MIN_DB)).coerceIn(sinrGreenStop + 0.05f, 0.95f)

                            val sinrLineBrush = Brush.verticalGradient(
                                0.0f to greenColor,
                                sinrGreenStop to greenColor,
                                (sinrGreenStop + 0.04f).coerceAtMost(sinrAmberStop) to amberColor,
                                sinrAmberStop to amberColor,
                                (sinrAmberStop + 0.04f).coerceAtMost(0.99f) to redColor,
                                1.0f to redColor,
                                startY = topPx,
                                endY = bottomPx
                            )

                            if (sinrPoints.size >= 2) {
                                val sinrPath = D3TelemetryScale.buildMonotoneCubicPath(sinrPoints)
                                drawPath(
                                    path = sinrPath,
                                    brush = sinrLineBrush,
                                    style = Stroke(
                                        width = 2.0.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                    )
                                )
                            }

                            // Distinct Hollow Ring Nodes for SINR samples (last + sparse points)
                            val lastSinrEntry = sinrEntries.last()
                            val lastSinrColor = when (D3TelemetryScale.classifySinrZone(lastSinrEntry.first.sinrDb ?: 0)) {
                                NocThresholdZone.GREEN -> greenColor
                                NocThresholdZone.AMBER -> amberColor
                                NocThresholdZone.RED -> redColor
                            }
                            drawCircle(
                                color = surfaceColor,
                                radius = 4.2.dp.toPx(),
                                center = lastSinrEntry.second
                            )
                            drawCircle(
                                color = lastSinrColor,
                                radius = 4.2.dp.toPx(),
                                center = lastSinrEntry.second,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    // 5. Interactive D3 Bisector Crosshair
                    if (inspectedSample != null) {
                        val ix = xFor(inspectedSample.timestampMillis)
                        drawLine(
                            color = crosshairColor,
                            start = Offset(ix, topPx),
                            end = Offset(ix, bottomPx),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                        )
                        if (showRsrp) {
                            val iyRsrp = yRsrp((inspectedSample.rsrpDbm ?: inspectedSample.dbm).toFloat())
                            drawCircle(
                                color = crosshairColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(ix, iyRsrp)
                            )
                        }
                        if (showSinr && inspectedSample.sinrDb != null) {
                            val iySinr = ySinr(inspectedSample.sinrDb.toFloat())
                            drawCircle(
                                color = surfaceColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(ix, iySinr)
                            )
                            drawCircle(
                                color = crosshairColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(ix, iySinr),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(5.dp))

                // Right Y-Axis (SINR dB)
                Column(
                    modifier = Modifier
                        .width(26.dp)
                        .height(166.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start
                ) {
                    sinrTicks.forEach { tick ->
                        Text(
                            text = if (tick > 0) "+$tick" else "$tick",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // X-Axis Time Labels (-60s .. Now)
            val nowLabel = appStrings().now
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 39.dp, end = 31.dp),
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

@Composable
private fun MetricThresholdBadge(
    title: String,
    value: String,
    thresholdHint: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = TabularMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1
                )
            }
            Text(
                text = thresholdHint,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NocZoneDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
