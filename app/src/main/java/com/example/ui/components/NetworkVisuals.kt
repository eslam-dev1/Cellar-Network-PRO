package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.network.SignalQuality
import com.example.ui.i18n.appStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SignalArcGauge(
    signalDbm: Int?,
    signalLevel: Int,
    quality: SignalQuality,
    techLabel: String,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val normalizedFraction = when {
        signalDbm != null -> ((signalDbm + 130f) / 75f).coerceIn(0.05f, 1f)
        signalLevel > 0 -> (signalLevel / 4f).coerceIn(0.15f, 1f)
        else -> 0.04f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = normalizedFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "signal_gauge_progress"
    )

    val activeColor = when (quality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.outline
    }
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val cdGauge = stringResource(R.string.cd_signal_gauge)

    Box(
        modifier = modifier
            .size(164.dp)
            .semantics { contentDescription = cdGauge },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = 12.dp.toPx()
            val diameter = size.minDimension - strokeWidth - 8.dp.toPx()
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = diameter / 2f + strokeWidth * 0.65f
            val innerBezelRadius = diameter / 2f - strokeWidth * 0.8f

            // Subtle inner HUD bezel ring
            drawCircle(
                color = trackColor.copy(alpha = 0.65f),
                radius = innerBezelRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Outer RF dial calibration ticks along 150°..390°
            val tickCount = 16
            for (i in 0..tickCount) {
                val deg = 150.0 + (240.0 * i / tickCount)
                val rad = deg * PI / 180.0
                val isMajor = i % 4 == 0
                val tickLen = if (isMajor) 4.5.dp.toPx() else 2.5.dp.toPx()
                val r1 = outerRadius - tickLen
                val r2 = outerRadius
                drawLine(
                    color = if (i / tickCount.toFloat() <= animatedProgress) activeColor.copy(alpha = 0.7f) else tickColor,
                    start = Offset(
                        (center.x + r1 * cos(rad)).toFloat(),
                        (center.y + r1 * sin(rad)).toFloat()
                    ),
                    end = Offset(
                        (center.x + r2 * cos(rad)).toFloat(),
                        (center.y + r2 * sin(rad)).toFloat()
                    ),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Background arc (240 degrees sweep starting at 150)
            drawArc(
                color = trackColor,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active gradient arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(activeColor.copy(alpha = 0.55f), activeColor)
                ),
                startAngle = 150f,
                sweepAngle = 240f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                color = activeColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, activeColor.copy(alpha = 0.45f))
            ) {
                Text(
                    text = techLabel,
                    color = activeColor,
                    style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = signalDbm?.let { "$it" } ?: "L$signalLevel",
                style = MaterialTheme.typography.displaySmall.tabularMono().copy(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (signalDbm != null) "dBm • ${quality.localizedLabel(s)}" else quality.localizedLabel(s),
                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.SemiBold),
                color = activeColor
            )
        }
    }
}

@Composable
fun LiveTelemetryChart(
    values: List<Float>,
    lineColor: Color,
    emptyText: String,
    valueFormatter: (Float) -> String,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val cdChart = stringResource(R.string.cd_live_chart)

    if (values.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val minVal = values.minOrNull() ?: 0f
    val maxVal = (values.maxOrNull() ?: 1f).let { if (it <= minVal) minVal + 1f else it }
    val latestVal = values.last()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${s.chartMaxPrefix} ${valueFormatter(maxVal)}",
                style = MaterialTheme.typography.labelSmall.tabularMono(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${s.chartCurrentPrefix} ${valueFormatter(latestVal)}",
                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                color = lineColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = LocalTelemetryColors.current.hudPanel,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .semantics { contentDescription = cdChart }
            ) {
                val w = size.width
                val h = size.height
                val padTop = 8.dp.toPx()
                val padBottom = 8.dp.toPx()
                val usableH = (h - padTop - padBottom).coerceAtLeast(1f)

                // Horizontal reference lines
                for (i in 0..3) {
                    val y = padTop + (usableH * i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val linePath = Path()
                val fillPath = Path()
                val stepX = w / (values.size - 1).coerceAtLeast(1)

                values.forEachIndexed { index, v ->
                    val x = index * stepX
                    val ratio = ((v - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
                    val y = padTop + usableH * (1f - ratio)
                    if (index == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }

                fillPath.lineTo(w, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
fun ControlActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TelemetryKeyValueRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    isMonoValue: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = if (isMonoValue) {
                MaterialTheme.typography.bodyMedium.tabularMono().copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            },
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun formatThroughput(bytesPerSec: Long, useMbps: Boolean): String {
    return if (useMbps) {
        val mbps = (bytesPerSec * 8.0) / 1_000_000.0
        String.format(Locale.US, "%.2f Mbps", mbps)
    } else {
        val kbps = bytesPerSec / 1024.0
        if (kbps >= 1024.0) {
            String.format(Locale.US, "%.2f MB/s", kbps / 1024.0)
        } else {
            String.format(Locale.US, "%.1f KB/s", kbps)
        }
    }
}

fun formatDataSize(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
