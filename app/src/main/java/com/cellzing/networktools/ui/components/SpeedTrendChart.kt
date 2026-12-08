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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.cellzing.networktools.data.local.DiagnosticLogEntity
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle
import com.cellzing.networktools.util.DateTimeFormatters
import java.util.Locale
import kotlin.math.abs

const val SPEED_TREND_WINDOW_MS = 24L * 60L * 60L * 1000L

enum class SpeedSeriesFilter(@StringRes val labelRes: Int) {
    BOTH(R.string.speed_filter_both),
    DOWNLOAD_ONLY(R.string.speed_filter_down),
    UPLOAD_ONLY(R.string.speed_filter_up)
}

data class SpeedTrendPoint(
    val id: Long,
    val timestampMillis: Long,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val pingMs: Double?,
    val networkType: String,
    val signalDbm: Int?,
    val isSuccess: Boolean
)

data class SpeedTrendSummary(
    val points: List<SpeedTrendPoint>,
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val avgDownloadMbps: Double?,
    val peakDownloadMbps: Double?,
    val minDownloadMbps: Double?,
    val avgUploadMbps: Double?,
    val peakUploadMbps: Double?,
    val minUploadMbps: Double?,
    val fluctuationPercent: Int?,
    val yAxisCeilingMbps: Double
)

object SpeedTrendAnalyzer {

    fun build24HourSummary(
        logs: List<DiagnosticLogEntity>,
        referenceNowMillis: Long
    ): SpeedTrendSummary {
        val windowStart = referenceNowMillis - SPEED_TREND_WINDOW_MS
        val points = logs
            .asSequence()
            .filter { log ->
                (log.downloadMbps != null || log.uploadMbps != null) &&
                    log.timestampMillis in windowStart..referenceNowMillis
            }
            .sortedBy { it.timestampMillis }
            .map { log ->
                SpeedTrendPoint(
                    id = log.id,
                    timestampMillis = log.timestampMillis,
                    downloadMbps = log.downloadMbps?.coerceAtLeast(0.0),
                    uploadMbps = log.uploadMbps?.coerceAtLeast(0.0),
                    pingMs = log.tcpLatencyMs,
                    networkType = log.networkType,
                    signalDbm = log.signalDbm,
                    isSuccess = log.isSuccess
                )
            }
            .toList()

        val downloads = points.mapNotNull { it.downloadMbps }
        val uploads = points.mapNotNull { it.uploadMbps }

        val avgDown = downloads.takeIf { it.isNotEmpty() }?.average()
        val peakDown = downloads.maxOrNull()
        val minDown = downloads.minOrNull()

        val avgUp = uploads.takeIf { it.isNotEmpty() }?.average()
        val peakUp = uploads.maxOrNull()
        val minUp = uploads.minOrNull()

        val fluctuationPct = if (peakDown != null && minDown != null && peakDown > 0.05 && downloads.size >= 2) {
            (((peakDown - minDown) / peakDown) * 100.0).toInt().coerceIn(0, 100)
        } else if (peakUp != null && minUp != null && peakUp > 0.05 && uploads.size >= 2) {
            (((peakUp - minUp) / peakUp) * 100.0).toInt().coerceIn(0, 100)
        } else {
            null
        }

        val rawMax = maxOf(peakDown ?: 0.0, peakUp ?: 0.0)
        val ceiling = computeNiceCeilingMbps(rawMax)

        return SpeedTrendSummary(
            points = points,
            windowStartMillis = windowStart,
            windowEndMillis = referenceNowMillis,
            avgDownloadMbps = avgDown,
            peakDownloadMbps = peakDown,
            minDownloadMbps = minDown,
            avgUploadMbps = avgUp,
            peakUploadMbps = peakUp,
            minUploadMbps = minUp,
            fluctuationPercent = fluctuationPct,
            yAxisCeilingMbps = ceiling
        )
    }

    fun computeNiceCeilingMbps(rawMaxMbps: Double): Double {
        if (rawMaxMbps <= 0.0) return 20.0
        val padded = rawMaxMbps * 1.18
        val steps = listOf(5.0, 10.0, 20.0, 30.0, 50.0, 75.0, 100.0, 150.0, 200.0, 300.0, 500.0, 750.0, 1000.0, 1500.0, 2000.0)
        return steps.firstOrNull { it >= padded } ?: (kotlin.math.ceil(padded / 500.0) * 500.0)
    }

    fun findNearestPoint(
        touchX: Float,
        canvasWidth: Float,
        summary: SpeedTrendSummary
    ): SpeedTrendPoint? {
        if (summary.points.isEmpty() || canvasWidth <= 0f) return null
        val spanMs = (summary.windowEndMillis - summary.windowStartMillis).coerceAtLeast(1L)
        val fraction = (touchX / canvasWidth).coerceIn(0f, 1f)
        val targetTs = summary.windowStartMillis + (fraction * spanMs).toLong()
        return summary.points.minByOrNull { abs(it.timestampMillis - targetTs) }
    }
}

@Composable
fun SpeedHistoryTrendCard(
    speedLogs: List<DiagnosticLogEntity>,
    useMbps: Boolean,
    isSpeedTestRunning: Boolean,
    onStartSpeedTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val latestTimestamp = speedLogs.maxOfOrNull { it.timestampMillis } ?: 0L
    val referenceNow = remember(latestTimestamp, speedLogs.size) {
        maxOf(System.currentTimeMillis(), latestTimestamp)
    }
    val summary = remember(speedLogs, referenceNow) {
        SpeedTrendAnalyzer.build24HourSummary(speedLogs, referenceNow)
    }

    var seriesFilter by rememberSaveable { mutableStateOf(SpeedSeriesFilter.BOTH) }
    var selectedPoint by remember(summary.points) { mutableStateOf<SpeedTrendPoint?>(null) }

    val s = appStrings()
    val fluctuationColor = when (val pct = summary.fluctuationPercent) {
        null -> MaterialTheme.colorScheme.primary
        in 0..22 -> telemetryColors.excellent
        in 23..48 -> telemetryColors.good
        in 49..70 -> telemetryColors.fair
        else -> telemetryColors.poor
    }
    val fluctuationLabel = when (val pct = summary.fluctuationPercent) {
        null -> if (summary.points.size == 1) stringResource(R.string.speed_trend_one_sample) else stringResource(R.string.speed_trend_no_samples)
        in 0..22 -> stringResource(R.string.speed_trend_fluct_excellent, pct)
        in 23..48 -> stringResource(R.string.speed_trend_fluct_good, pct)
        in 49..70 -> stringResource(R.string.speed_trend_fluct_fair, pct)
        else -> stringResource(R.string.speed_trend_fluct_poor, pct)
    }

    val showDownload = seriesFilter != SpeedSeriesFilter.UPLOAD_ONLY
    val showUpload = seriesFilter != SpeedSeriesFilter.DOWNLOAD_ONLY

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("speed_history_24h_card"),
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
                        imageVector = Icons.Rounded.Timeline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.speed_trend_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${stringResource(R.string.speed_trend_kpi_count)}: ${summary.points.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = fluctuationColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, fluctuationColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = fluctuationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = fluctuationColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Series Filter & Legend Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpeedSeriesFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = seriesFilter == filter,
                        onClick = { seriesFilter = filter },
                        leadingIcon = when (filter) {
                            SpeedSeriesFilter.BOTH -> null
                            SpeedSeriesFilter.DOWNLOAD_ONLY -> {
                                {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(telemetryColors.download)
                                    )
                                }
                            }
                            SpeedSeriesFilter.UPLOAD_ONLY -> {
                                {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(telemetryColors.upload)
                                    )
                                }
                            }
                        },
                        label = {
                            Text(
                                text = stringResource(filter.labelRes),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("speed_trend_filter_${filter.name}")
                    )
                }
            }

            // KPI Strip (Avg / Peak / Swing)
            if (summary.points.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrendKpiPill(
                        title = stringResource(R.string.speed_trend_kpi_avg_down),
                        primaryValue = summary.avgDownloadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                        secondaryValue = summary.peakDownloadMbps?.let { "${stringResource(R.string.speed_trend_kpi_peak_down)}: ${formatShortSpeed(it, useMbps)}" } ?: "--",
                        accent = telemetryColors.download,
                        modifier = Modifier.weight(1f)
                    )
                    TrendKpiPill(
                        title = stringResource(R.string.speed_trend_kpi_avg_up),
                        primaryValue = summary.avgUploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                        secondaryValue = summary.peakUploadMbps?.let { "Max ${formatShortSpeed(it, useMbps)}" } ?: "--",
                        accent = telemetryColors.upload,
                        modifier = Modifier.weight(1f)
                    )
                    val downSwing = if (summary.peakDownloadMbps != null && summary.minDownloadMbps != null) {
                        summary.peakDownloadMbps - summary.minDownloadMbps
                    } else null
                    TrendKpiPill(
                        title = stringResource(R.string.speed_trend_kpi_peak_down),
                        primaryValue = summary.peakDownloadMbps?.let { formatShortSpeed(it, useMbps) } ?: "--",
                        secondaryValue = downSwing?.let { "Δ ${formatShortSpeed(it, useMbps)}" } ?: stringResource(R.string.speed_trend_one_sample),
                        accent = fluctuationColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Interactive Inspector Banner
            val activePoint = selectedPoint
            if (activePoint != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateTimeFormatters.formatMinuteDate(activePoint.timestampMillis),
                                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append(activePoint.networkType)
                                    activePoint.signalDbm?.let { append(" • $it dBm") }
                                    activePoint.pingMs?.let { append(String.format(Locale.US, " • %.0f ms", it)) }
                                },
                                style = TabularMonoStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = telemetryColors.download,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = activePoint.downloadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                                    style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = telemetryColors.download
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = telemetryColors.upload,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = activePoint.uploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                                    style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = telemetryColors.upload
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // NOC Dark Chart Surface or Empty State
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (summary.points.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.speed_trend_no_samples),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.speed_trend_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onStartSpeedTest,
                            enabled = !isSpeedTestRunning,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("speed_trend_empty_run_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSpeedTestRunning) s.speedTestPhaseDownload else stringResource(R.string.speed_trend_run_btn))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Noc24HourSpeedPlot(
                            summary = summary,
                            useMbps = useMbps,
                            showDownload = showDownload,
                            showUpload = showUpload,
                            selectedPoint = activePoint,
                            onSelectPoint = { selectedPoint = it }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Legend + Interaction Hint
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (showDownload) {
                                    SpeedLegendItem("${s.speedTestDownLabel} (DL)", telemetryColors.download)
                                }
                                if (showUpload) {
                                    SpeedLegendItem("${s.speedTestUpLabel} (UL)", telemetryColors.upload)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Noc24HourSpeedPlot(
    summary: SpeedTrendSummary,
    useMbps: Boolean,
    showDownload: Boolean,
    showUpload: Boolean,
    selectedPoint: SpeedTrendPoint?,
    onSelectPoint: (SpeedTrendPoint?) -> Unit
) {
    val telemetryColors = LocalTelemetryColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val cdTrendChart = stringResource(R.string.cd_speed_trend_chart)

    val yCeiling = summary.yAxisCeilingMbps
    val yTicks = listOf(yCeiling, yCeiling * 0.66, yCeiling * 0.33, 0.0)
    val spanMs = (summary.windowEndMillis - summary.windowStartMillis).coerceAtLeast(1L)

    // Force LTR coordinate space inside time-series plot so -24h is on the left and Now is on the right
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Y-Axis Labels
                Column(
                    modifier = Modifier
                        .width(46.dp)
                        .height(166.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    yTicks.forEach { valueMbps ->
                        Text(
                            text = formatAxisSpeedLabel(valueMbps, useMbps),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Interactive Canvas Plot
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .testTag("speed_24h_trend_canvas")
                        .semantics { contentDescription = cdTrendChart }
                        .pointerInput(summary) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val nearest = SpeedTrendAnalyzer.findNearestPoint(
                                        touchX = offset.x,
                                        canvasWidth = size.width.toFloat(),
                                        summary = summary
                                    )
                                    onSelectPoint(if (nearest?.id == selectedPoint?.id) null else nearest)
                                }
                            )
                        }
                        .pointerInput(summary) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    onSelectPoint(
                                        SpeedTrendAnalyzer.findNearestPoint(
                                            touchX = offset.x,
                                            canvasWidth = size.width.toFloat(),
                                            summary = summary
                                        )
                                    )
                                },
                                onDrag = { change, _ ->
                                    onSelectPoint(
                                        SpeedTrendAnalyzer.findNearestPoint(
                                            touchX = change.position.x,
                                            canvasWidth = size.width.toFloat(),
                                            summary = summary
                                        )
                                    )
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padH = 8.dp.toPx()
                    val padV = 10.dp.toPx()
                    val usableW = (w - padH * 2).coerceAtLeast(1f)
                    val usableH = (h - padV * 2).coerceAtLeast(1f)

                    fun tsToX(ts: Long): Float {
                        val elapsed = (ts - summary.windowStartMillis).coerceIn(0L, spanMs)
                        return padH + (elapsed.toFloat() / spanMs.toFloat()) * usableW
                    }

                    fun mbpsToY(mbps: Double): Float {
                        val norm = (mbps / yCeiling).toFloat().coerceIn(0f, 1f)
                        return padV + usableH * (1f - norm)
                    }

                    val dashedGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    // 1. Horizontal Gridlines (0%, 33%, 66%, 100%)
                    for (i in 0..3) {
                        val y = padV + usableH * (i / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padH, y),
                            end = Offset(w - padH, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (i == 3) null else dashedGrid
                        )
                    }

                    // 2. Vertical 6-hour Gridlines (-24h, -18h, -12h, -6h, Now)
                    for (q in 0..4) {
                        val x = padH + usableW * (q / 4f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.65f),
                            start = Offset(x, padV),
                            end = Offset(x, h - padV),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashedGrid
                        )
                    }

                    // 3. Optional Avg Download reference line
                    if (showDownload && summary.avgDownloadMbps != null && summary.points.size >= 2) {
                        val avgY = mbpsToY(summary.avgDownloadMbps)
                        drawLine(
                            color = telemetryColors.download.copy(alpha = 0.38f),
                            start = Offset(padH, avgY),
                            end = Offset(w - padH, avgY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        )
                    }

                    // Helper to plot a speed series with smooth curve, gradient fill, and glowing nodes
                    fun plotSeries(
                        color: Color,
                        extractor: (SpeedTrendPoint) -> Double?
                    ) {
                        val coords = summary.points.mapNotNull { pt ->
                            val v = extractor(pt) ?: return@mapNotNull null
                            Triple(pt, tsToX(pt.timestampMillis), mbpsToY(v))
                        }
                        if (coords.isEmpty()) return

                        if (coords.size >= 2) {
                            val linePath = Path()
                            val fillPath = Path()
                            val baseY = h - padV

                            coords.forEachIndexed { idx, (_, x, y) ->
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, baseY)
                                    fillPath.lineTo(x, y)
                                } else {
                                    val prevX = coords[idx - 1].second
                                    val prevY = coords[idx - 1].third
                                    val midX = (prevX + x) / 2f
                                    linePath.cubicTo(midX, prevY, midX, y, x, y)
                                    fillPath.cubicTo(midX, prevY, midX, y, x, y)
                                }
                            }
                            fillPath.lineTo(coords.last().second, baseY)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(color.copy(alpha = 0.24f), Color.Transparent),
                                    startY = padV,
                                    endY = baseY
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = color,
                                style = Stroke(
                                    width = 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // Plot crisp nodes
                        coords.forEach { (pt, x, y) ->
                            val isSelected = selectedPoint?.id == pt.id
                            val outerRadius = if (isSelected) 7.5.dp.toPx() else 4.5.dp.toPx()
                            val coreRadius = if (isSelected) 4.2.dp.toPx() else 2.8.dp.toPx()
                            drawCircle(
                                color = color.copy(alpha = if (isSelected) 0.35f else 0.22f),
                                radius = outerRadius,
                                center = Offset(x, y)
                            )
                            drawCircle(
                                color = color,
                                radius = coreRadius,
                                center = Offset(x, y)
                            )
                            drawCircle(
                                color = surfaceColor,
                                radius = coreRadius * 0.45f,
                                center = Offset(x, y)
                            )
                        }
                    }

                    // Upload plotted first, Download on top so primary RX line stays crisp
                    if (showUpload) {
                        plotSeries(telemetryColors.upload) { it.uploadMbps }
                    }
                    if (showDownload) {
                        plotSeries(telemetryColors.download) { it.downloadMbps }
                    }

                    // 4. Active Scrubbing Crosshair
                    if (selectedPoint != null) {
                        val x = tsToX(selectedPoint.timestampMillis)
                        drawLine(
                            color = crosshairColor,
                            start = Offset(x, padV),
                            end = Offset(x, h - padV),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // X-Axis Time Labels (-24h .. Now)
            val nowLabel = appStrings().now
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("-24h", "-18h", "-12h", "-6h", nowLabel).forEach { label ->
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
private fun TrendKpiPill(
    title: String,
    primaryValue: String,
    secondaryValue: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = primaryValue,
                    style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = secondaryValue,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpeedLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatShortSpeed(mbps: Double, useMbps: Boolean): String {
    return if (useMbps) {
        String.format(Locale.US, "%.1fM", mbps)
    } else {
        val mbPerSec = mbps / 8.0
        if (mbPerSec >= 1.0) String.format(Locale.US, "%.1f MB/s", mbPerSec)
        else String.format(Locale.US, "%.0f KB/s", mbPerSec * 1024.0)
    }
}

private fun formatAxisSpeedLabel(mbps: Double, useMbps: Boolean): String {
    if (mbps <= 0.01) return "0"
    return if (useMbps) {
        if (mbps < 10.0) String.format(Locale.US, "%.1fM", mbps)
        else String.format(Locale.US, "%.0fM", mbps)
    } else {
        val mbPerSec = mbps / 8.0
        if (mbPerSec >= 1.0) String.format(Locale.US, "%.1fMB", mbPerSec)
        else String.format(Locale.US, "%.0fKB", mbPerSec * 1024.0)
    }
}
