package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.NetworkTelemetrySnapshot
import com.example.data.network.SignalQuality
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors

@Composable
fun CellularSignalMonitorPanel(
    snapshot: NetworkTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val qualityColor = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.outline
    }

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
            // Top Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        tint = qualityColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "مراقب قوة الإشارة الحية (dBm)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${snapshot.signalSourceLabel} • ${snapshot.cellularTechLabel}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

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
                            text = "${snapshot.signalQuality.arabicLabel} • ${snapshot.signalQualityPercent}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = qualityColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary dBm Readout + Animated 4-Bar Cellular Meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = snapshot.signalDbm?.toString() ?: "--",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 38.sp,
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
                        text = "${snapshot.carrierName} • مستوى الإشارة ${snapshot.signalLevel}/4",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SignalBarsIndicator(
                    level = snapshot.signalLevel,
                    activeColor = qualityColor
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // dBm Spectrum Reference Scale Bar
            DbmReferenceScaleBar(
                signalDbm = snapshot.signalDbm,
                markerColor = qualityColor
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Session Min / Avg / Max Stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SignalStatBox(
                    label = "الأدنى (Min)",
                    value = snapshot.signalMinDbm?.let { "$it dBm" } ?: "--",
                    accent = telemetryColors.poor,
                    modifier = Modifier.weight(1f)
                )
                SignalStatBox(
                    label = "المتوسط (Avg)",
                    value = snapshot.signalAvgDbm?.let { "$it dBm" } ?: "--",
                    accent = telemetryColors.good,
                    modifier = Modifier.weight(1f)
                )
                SignalStatBox(
                    label = "الأعلى (Max)",
                    value = snapshot.signalMaxDbm?.let { "$it dBm" } ?: "--",
                    accent = telemetryColors.excellent,
                    modifier = Modifier.weight(1f)
                )
            }

            // Radio Metrics Pills (RSRP / RSRQ / SNR / ASU / CQI)
            val radioMetrics = buildList {
                snapshot.rsrpDbm?.let { add("RSRP" to "$it dBm") }
                snapshot.rsrqDb?.let { add("RSRQ" to "$it dB") }
                snapshot.snrDb?.let { add("SNR" to "$it dB") }
                snapshot.signalAsu?.let { add("ASU" to "$it") }
                snapshot.cqi?.let { add("CQI" to "$it") }
            }
            if (radioMetrics.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    radioMetrics.forEach { (k, v) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = k,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = v,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            // Live 60-Second dBm Stability Chart
            SignalLastMinuteChart(
                samples = snapshot.signalSamplesLastMinute,
                referenceNowMillis = snapshot.lastUpdatedMillis,
                stabilityPercent = snapshot.signalStabilityPercent,
                swingDbm = snapshot.signalSwingDbm,
                lineColor = qualityColor
            )
        }
    }
}

@Composable
fun SignalBarsIndicator(
    level: Int,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val clampedLevel = level.coerceIn(0, 4)

    Canvas(
        modifier = modifier
            .size(width = 56.dp, height = 42.dp)
            .semantics { contentDescription = "مستوى الإشارة $clampedLevel من 4" }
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
                text = "-130 dBm (ضعيفة)",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "-95 dBm (جيدة)",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "-55 dBm (ممتازة)",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SignalStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}
