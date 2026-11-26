package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono

@Composable
fun CellularSignalMonitorPanel(
    snapshot: NetworkTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val s = appStrings()
    val qualityColor = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.outline
    }

    NocHudCard(
        modifier = modifier.testTag("cellular_signal_monitor_card"),
        shape = MaterialTheme.shapes.large,
        borderColor = qualityColor.copy(alpha = 0.45f),
        accentBarColor = qualityColor
    ) {
        NocSectionHeader(
            title = s.signalMonitorTitle,
            subtitle = "${snapshot.signalSourceLabel} • ${snapshot.cellularTechLabel}",
            icon = Icons.Rounded.SignalCellularAlt,
            iconTint = qualityColor,
            trailing = {
                NocStatusPill(
                    text = "${snapshot.signalQuality.localizedLabel(s)} • ${snapshot.signalQualityPercent}%",
                    color = qualityColor,
                    showDot = true,
                    isMono = true
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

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
                        style = MaterialTheme.typography.displaySmall.tabularMono().copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 40.sp,
                            lineHeight = 44.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("signal_dbm_readout")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "dBm",
                        style = MaterialTheme.typography.titleMedium.tabularMono(),
                        color = qualityColor,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Text(
                    text = "${snapshot.carrierName} • ${s.signalLevelOutOf4} ${snapshot.signalLevel}/4",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SignalBarsIndicator(
                level = snapshot.signalLevel,
                activeColor = qualityColor
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // dBm Spectrum Reference Scale Bar
        DbmReferenceScaleBar(
            signalDbm = snapshot.signalDbm,
            markerColor = qualityColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Session Min / Avg / Max Stats
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NocKpiTile(
                label = s.signalMinLabel,
                value = snapshot.signalMinDbm?.let { "$it dBm" } ?: "--",
                valueColor = telemetryColors.poor,
                borderColor = telemetryColors.poor.copy(alpha = 0.28f),
                centered = true,
                modifier = Modifier.weight(1f)
            )
            NocKpiTile(
                label = s.signalAvgLabel,
                value = snapshot.signalAvgDbm?.let { "$it dBm" } ?: "--",
                valueColor = telemetryColors.good,
                borderColor = telemetryColors.good.copy(alpha = 0.28f),
                centered = true,
                modifier = Modifier.weight(1f)
            )
            NocKpiTile(
                label = s.signalMaxLabel,
                value = snapshot.signalMaxDbm?.let { "$it dBm" } ?: "--",
                valueColor = telemetryColors.excellent,
                borderColor = telemetryColors.excellent.copy(alpha = 0.28f),
                centered = true,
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
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                radioMetrics.forEach { (k, v) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = telemetryColors.hudPanel,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = k,
                                style = MaterialTheme.typography.labelSmall.tabularMono(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = v,
                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        NocHairlineDivider(verticalPadding = 12.dp)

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

@Composable
fun SignalBarsIndicator(
    level: Int,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val clampedLevel = level.coerceIn(0, 4)
    val s = appStrings()

    Canvas(
        modifier = modifier
            .size(width = 56.dp, height = 42.dp)
            .semantics { contentDescription = "${s.signalLevelOutOf4} $clampedLevel / 4" }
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
    val s = appStrings()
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
            val barHeight = 7.dp.toPx()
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
                text = s.scalePoor,
                style = MaterialTheme.typography.labelSmall.tabularMono(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = s.scaleGood,
                style = MaterialTheme.typography.labelSmall.tabularMono(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = s.scaleExcellent,
                style = MaterialTheme.typography.labelSmall.tabularMono(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
