package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val MbpsScaleKnots = listOf(0.0, 1.0, 5.0, 15.0, 50.0, 150.0, 500.0)
private val MbpsScaleLabels = listOf("0", "1", "5", "15", "50", "150", "500")

private val MbPerSecScaleKnots = listOf(0.0, 0.1, 0.5, 2.0, 5.0, 15.0, 60.0)
private val MbPerSecScaleLabels = listOf("0", "0.1", "0.5", "2", "5", "15", "60")

/**
 * Maps a download throughput value (Mbps or MB/s) onto [0f, 1f] using calibrated
 * piecewise-linear knots so both light browsing and 5G bursts produce clear needle motion.
 */
internal fun mapSpeedToGaugeFraction(value: Double, knots: List<Double>): Float {
    if (value <= 0.0 || knots.size < 2) return 0f
    if (value >= knots.last()) return 1f
    val segments = knots.size - 1
    for (i in 0 until segments) {
        val low = knots[i]
        val high = knots[i + 1]
        if (value <= high) {
            val local = ((value - low) / (high - low)).coerceIn(0.0, 1.0)
            return ((i + local) / segments).toFloat()
        }
    }
    return 1f
}

@Composable
fun DownloadSpeedGaugeCard(
    downloadSpeedBps: Long,
    uploadSpeedBps: Long,
    downloadHistoryKbps: List<Float>,
    linkDownKbps: Int,
    isConnected: Boolean,
    transportLabel: String,
    useMbps: Boolean,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current

    val isTrafficActive = isConnected && downloadSpeedBps > 512L
    val currentMbps = (downloadSpeedBps.coerceAtLeast(0L) * 8.0) / 1_000_000.0
    val historyPeakKbps = downloadHistoryKbps.maxOrNull()?.toDouble() ?: 0.0
    val historyPeakBps = ((historyPeakKbps * 1000.0) / 8.0).toLong().coerceAtLeast(0L)
    val peakDownloadBps = maxOf(downloadSpeedBps.coerceAtLeast(0L), historyPeakBps)

    val statusColor = when {
        !isConnected -> telemetryColors.poor
        isTrafficActive -> telemetryColors.download
        else -> telemetryColors.good
    }
    val statusBadge = when {
        !isConnected -> s.liveDownloadGaugeOfflineBadge
        isTrafficActive -> s.liveDownloadGaugeActiveBadge
        else -> s.liveDownloadGaugeIdleBadge
    }
    val subtitleText = if (linkDownKbps > 0 && isConnected) {
        val capLabel = if (useMbps) {
            "${linkDownKbps / 1000} Mbps"
        } else {
            String.format(Locale.US, "%.1f MB/s", linkDownKbps / 8000.0)
        }
        "$transportLabel • ${s.liveDownloadGaugeLinkCapLabel}: $capLabel"
    } else {
        transportLabel
    }

    NocHudCard(
        modifier = modifier.testTag("download_speed_gauge_card"),
        shape = MaterialTheme.shapes.large,
        borderColor = statusColor.copy(alpha = 0.42f),
        accentBarColor = statusColor
    ) {
        NocSectionHeader(
            title = s.liveDownloadGaugeTitle,
            subtitle = subtitleText,
            icon = Icons.Rounded.Speed,
            iconTint = statusColor,
            trailing = {
                NocStatusPill(
                    text = statusBadge,
                    color = statusColor,
                    showDot = true,
                    isMono = false
                )
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            DownloadSpeedGauge(
                downloadSpeedBps = downloadSpeedBps,
                peakDownloadBps = peakDownloadBps,
                isConnected = isConnected,
                useMbps = useMbps,
                modifier = Modifier.testTag("live_download_speed_gauge")
            )
        }

        NocHairlineDivider(verticalPadding = 10.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NocKpiTile(
                label = s.liveDownloadGaugePeakLabel,
                value = formatThroughput(peakDownloadBps, useMbps),
                valueColor = telemetryColors.download,
                centered = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("download_gauge_peak_kpi")
            )
            NocKpiTile(
                label = s.liveDownloadGaugeUploadLabel,
                value = formatThroughput(uploadSpeedBps, useMbps),
                valueColor = telemetryColors.upload,
                centered = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("download_gauge_upload_kpi")
            )
            NocKpiTile(
                label = s.liveDownloadGaugeLinkCapLabel,
                value = if (linkDownKbps > 0) {
                    if (useMbps) {
                        "${(linkDownKbps / 1000.0).let { if (it >= 10) String.format(Locale.US, "%.0f", it) else String.format(Locale.US, "%.1f", it) }} Mbps"
                    } else {
                        String.format(Locale.US, "%.1f MB/s", linkDownKbps / 8000.0)
                    }
                } else {
                    String.format(Locale.US, "%.2f Mbps", currentMbps)
                },
                valueColor = MaterialTheme.colorScheme.onSurface,
                centered = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("download_gauge_cap_kpi")
            )
        }
    }
}

@Composable
fun DownloadSpeedGauge(
    downloadSpeedBps: Long,
    peakDownloadBps: Long,
    isConnected: Boolean,
    useMbps: Boolean,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val textMeasurer = rememberTextMeasurer()

    val safeBps = downloadSpeedBps.coerceAtLeast(0L)
    val safePeakBps = peakDownloadBps.coerceAtLeast(safeBps)
    val currentMbps = (safeBps * 8.0) / 1_000_000.0
    val peakMbps = (safePeakBps * 8.0) / 1_000_000.0

    val knots = if (useMbps) MbpsScaleKnots else MbPerSecScaleKnots
    val labels = if (useMbps) MbpsScaleLabels else MbPerSecScaleLabels

    val rawSpeedInScaleUnit = if (useMbps) currentMbps else safeBps / 1_048_576.0
    val rawPeakInScaleUnit = if (useMbps) peakMbps else safePeakBps / 1_048_576.0

    val targetFraction = if (isConnected) mapSpeedToGaugeFraction(rawSpeedInScaleUnit, knots) else 0f
    val peakFraction = if (isConnected) mapSpeedToGaugeFraction(rawPeakInScaleUnit, knots) else 0f

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "download_gauge_needle"
    )

    val animatedPeakFraction by animateFloatAsState(
        targetValue = peakFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "download_gauge_peak"
    )

    val displayTargetNumber = if (useMbps) {
        currentMbps.toFloat()
    } else {
        val kbps = safeBps / 1024f
        if (kbps >= 1024f) kbps / 1024f else kbps
    }
    val animatedNumber by animateFloatAsState(
        targetValue = displayTargetNumber,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "download_gauge_number"
    )

    val isActiveTraffic = isConnected && safeBps > 512L
    val infiniteTransition = rememberInfiniteTransition(label = "download_gauge_pulse")
    val activeGlowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "download_gauge_glow"
    )
    val glowAlpha = if (isActiveTraffic) activeGlowAlpha else 0.08f

    val primaryAccent = when {
        !isConnected -> telemetryColors.poor
        currentMbps >= 5.0 -> telemetryColors.download
        isActiveTraffic -> telemetryColors.good
        else -> telemetryColors.download
    }
    val secondaryAccent = if (isConnected) telemetryColors.good else telemetryColors.poor
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val minorTickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val labelStyle = MaterialTheme.typography.labelSmall.tabularMono().copy(
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val hubColor = telemetryColors.hudPanel
    val needleCoreColor = MaterialTheme.colorScheme.onSurface

    val formattedValue = if (useMbps) {
        String.format(Locale.US, "%.2f", animatedNumber.coerceAtLeast(0f))
    } else {
        val kbps = safeBps / 1024.0
        if (kbps >= 1024.0) {
            String.format(Locale.US, "%.2f", animatedNumber.coerceAtLeast(0f))
        } else {
            String.format(Locale.US, "%.1f", animatedNumber.coerceAtLeast(0f))
        }
    }
    val unitLabel = if (useMbps) {
        "Mbps"
    } else {
        if (safeBps / 1024.0 >= 1024.0) "MB/s" else "KB/s"
    }

    Box(
        modifier = modifier
            .width(244.dp)
            .height(206.dp)
            .semantics { contentDescription = s.liveDownloadGaugeCd },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            val startAngle = 150f
            val sweepTotal = 240f
            val strokeWidth = 12.dp.toPx()
            val ringMargin = 22.dp.toPx()
            val diameter = (size.minDimension - ringMargin * 2f).coerceAtLeast(48f)
            val center = Offset(size.width / 2f, size.height / 2f + 4.dp.toPx())
            val radius = diameter / 2f
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(diameter, diameter)

            // Subtle HUD radial aura behind the dial
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryAccent.copy(alpha = glowAlpha), Color.Transparent),
                    center = center,
                    radius = radius * 1.15f
                ),
                radius = radius * 1.15f,
                center = center
            )

            // Inner reference bezel ring
            drawCircle(
                color = trackColor.copy(alpha = 0.6f),
                radius = radius - strokeWidth * 0.95f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Background 240-degree track arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active animated gradient sweep arc (rotated so sweepGradient starts cleanly at 150 deg)
            val activeSweep = (sweepTotal * animatedFraction).coerceIn(0f, sweepTotal)
            if (activeSweep > 0.5f) {
                rotate(degrees = startAngle, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to secondaryAccent,
                            0.45f to primaryAccent,
                            0.75f to primaryAccent,
                            1.0f to secondaryAccent,
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = activeSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            // Calibration ticks (30 steps -> 6 major intervals x 5 subdivisions) & numeric labels
            val totalSteps = 30
            val outerTickR = radius + strokeWidth * 0.72f
            val labelR = radius + strokeWidth * 1.26f
            for (i in 0..totalSteps) {
                val frac = i / totalSteps.toFloat()
                val deg = startAngle + sweepTotal * frac
                val rad = deg * PI / 180.0
                val isMajor = i % 5 == 0
                val tickLen = if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                val r1 = outerTickR - tickLen
                val isLit = frac <= animatedFraction + 0.005f
                drawLine(
                    color = if (isLit) primaryAccent.copy(alpha = 0.9f) else minorTickColor,
                    start = Offset((center.x + r1 * cos(rad)).toFloat(), (center.y + r1 * sin(rad)).toFloat()),
                    end = Offset((center.x + outerTickR * cos(rad)).toFloat(), (center.y + outerTickR * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )

                if (isMajor) {
                    val labelIndex = i / 5
                    val text = labels.getOrNull(labelIndex)
                    if (text != null) {
                        val measured = textMeasurer.measure(text = text, style = labelStyle)
                        val lx = (center.x + labelR * cos(rad)).toFloat() - measured.size.width / 2f
                        val ly = (center.y + labelR * sin(rad)).toFloat() - measured.size.height / 2f
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(lx, ly),
                            color = if (isLit) primaryAccent else labelStyle.color
                        )
                    }
                }
            }

            // Recent 60s Peak Hold marker along the rim
            if (animatedPeakFraction > 0.02f) {
                val peakDeg = startAngle + sweepTotal * animatedPeakFraction.coerceIn(0f, 1f)
                val peakRad = peakDeg * PI / 180.0
                val peakX = (center.x + radius * cos(peakRad)).toFloat()
                val peakY = (center.y + radius * sin(peakRad)).toFloat()
                drawCircle(
                    color = primaryAccent.copy(alpha = 0.35f),
                    radius = 6.dp.toPx(),
                    center = Offset(peakX, peakY)
                )
                drawCircle(
                    color = primaryAccent,
                    radius = 3.dp.toPx(),
                    center = Offset(peakX, peakY)
                )
            }

            // Animated speedometer needle
            val needleDeg = startAngle + sweepTotal * animatedFraction.coerceIn(0f, 1f)
            val needleRad = needleDeg * PI / 180.0
            val tipR = radius - strokeWidth * 0.45f
            val tailR = 13.dp.toPx()
            val halfBase = 4.dp.toPx()
            val perpRad = needleRad + PI / 2.0

            val tipOffset = Offset(
                (center.x + tipR * cos(needleRad)).toFloat(),
                (center.y + tipR * sin(needleRad)).toFloat()
            )
            val baseLeft = Offset(
                (center.x - tailR * cos(needleRad) + halfBase * cos(perpRad)).toFloat(),
                (center.y - tailR * sin(needleRad) + halfBase * sin(perpRad)).toFloat()
            )
            val baseRight = Offset(
                (center.x - tailR * cos(needleRad) - halfBase * cos(perpRad)).toFloat(),
                (center.y - tailR * sin(needleRad) - halfBase * sin(perpRad)).toFloat()
            )

            val needlePath = Path().apply {
                moveTo(tipOffset.x, tipOffset.y)
                lineTo(baseLeft.x, baseLeft.y)
                lineTo(baseRight.x, baseRight.y)
                close()
            }
            drawPath(
                path = needlePath,
                color = primaryAccent
            )
            // Needle tip highlight dot
            drawCircle(
                color = needleCoreColor.copy(alpha = 0.9f),
                radius = 2.dp.toPx(),
                center = tipOffset
            )

            // Center pivot hub
            drawCircle(
                color = hubColor,
                radius = 9.dp.toPx(),
                center = center
            )
            drawCircle(
                color = primaryAccent,
                radius = 9.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = primaryAccent,
                radius = 3.dp.toPx(),
                center = center
            )
        }

        // Digital speed readout positioned cleanly in the lower open sector of the 240° dial
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
        ) {
            Text(
                text = formattedValue,
                style = MaterialTheme.typography.headlineMedium.tabularMono().copy(
                    fontSize = 26.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = primaryAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.42f))
            ) {
                Text(
                    text = unitLabel,
                    style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                    color = primaryAccent,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
        }
    }
}
