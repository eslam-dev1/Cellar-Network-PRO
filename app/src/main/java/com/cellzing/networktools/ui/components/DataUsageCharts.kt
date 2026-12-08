package com.cellzing.networktools.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.local.UserPreferences
import com.cellzing.networktools.data.network.AppDataUsageItem
import com.cellzing.networktools.data.network.DailyUsagePoint
import com.cellzing.networktools.data.network.DataUsageNetworkFilter
import com.cellzing.networktools.data.network.DataUsagePeriod
import com.cellzing.networktools.data.network.DataUsageSnapshot
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import java.util.Locale
import kotlin.math.roundToInt

private val ChartPalette = listOf(
    Color(0xFF00E5A3), // Emerald
    Color(0xFF00C8FF), // Cyan
    Color(0xFF8B7BFF), // Violet
    Color(0xFFFFB020), // Amber
    Color(0xFFFF4D6A), // Crimson
    Color(0xFF38BDF8), // Sky
    Color(0xFF64748B)  // Others / Slate
)

@Composable
fun DataLimitQuotaCard(
    snapshot: DataUsageSnapshot,
    preferences: UserPreferences,
    onEditLimitClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val limitBytes = (preferences.monthlyDataLimitGb.toDouble() * 1_073_741_824.0).toLong().coerceAtLeast(1L)
    val usedBytes = snapshot.cycleMobileBytes
    val rawRatio = (usedBytes.toDouble() / limitBytes.toDouble()).toFloat()
    val clampedProgress = rawRatio.coerceIn(0f, 1f)
    val usedPercent = (rawRatio * 100f).roundToInt()

    val animatedArc by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "quota_arc"
    )

    val statusColor = when {
        usedPercent >= 100 -> telemetryColors.poor
        usedPercent >= preferences.dataWarningThresholdPercent -> telemetryColors.fair
        else -> telemetryColors.excellent
    }

    val remainingBytes = (limitBytes - usedBytes).coerceAtLeast(0L)
    val daysRemaining = (snapshot.cycleDaysTotal - snapshot.cycleDaysElapsed + 1).coerceAtLeast(1)
    val dailySafeBudgetBytes = remainingBytes / daysRemaining
    val projectedCycleBytes = (
        (usedBytes.toDouble() / snapshot.cycleDaysElapsed.coerceAtLeast(1)) *
            snapshot.cycleDaysTotal
        ).toLong()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.DataUsage,
                        contentDescription = null,
                        tint = statusColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = s.usageMonthlyQuotaTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${s.usageDayWord} ${snapshot.cycleDaysElapsed} ${s.usageOfWord} ${snapshot.cycleDaysTotal} • ${s.usageRenewsDayPrefix} ${preferences.billingCycleStartDay}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                OutlinedButton(
                    onClick = onEditLimitClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("edit_data_limit_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.dataUsageEditLimitBtn)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Radial Quota Ring
                Box(
                    modifier = Modifier.size(126.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = MaterialTheme.colorScheme.outlineVariant
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        val stroke = 12.dp.toPx()
                        val d = size.minDimension - stroke
                        val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(d, d),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = statusColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedArc,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(d, d),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$usedPercent%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = statusColor
                        )
                        Text(
                            text = s.usageConsumedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${formatDataSize(usedBytes)} / ${preferences.monthlyDataLimitGb.roundToInt()} GB",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    QuotaMiniStatRow(
                        label = s.usageRemainingQuotaLabel,
                        value = formatDataSize(remainingBytes),
                        valueColor = statusColor
                    )
                    QuotaMiniStatRow(
                        label = s.usageDailyBudgetLabel,
                        value = "${formatDataSize(dailySafeBudgetBytes)}${s.usagePerDaySuffix}",
                        valueColor = telemetryColors.download
                    )
                    QuotaMiniStatRow(
                        label = s.usageProjectedCycleLabel,
                        value = formatDataSize(projectedCycleBytes),
                        valueColor = if (projectedCycleBytes > limitBytes) telemetryColors.poor else telemetryColors.excellent
                    )
                }
            }

            AnimatedVisibility(
                visible = preferences.dataUsageAlertEnabled &&
                    usedPercent >= preferences.dataWarningThresholdPercent
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (usedPercent >= 100) {
                                "${s.usageLimitExceededPrefix} (${preferences.monthlyDataLimitGb.roundToInt()} GB)!"
                            } else {
                                "${s.usageWarningThresholdPart1} $usedPercent% ${s.usageWarningThresholdPart2} (${preferences.dataWarningThresholdPercent}%)."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotaMiniStatRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = valueColor
        )
    }
}

private data class DonutSlice(
    val uid: Int?,
    val label: String,
    val bytes: Long,
    val rxBytes: Long,
    val txBytes: Long,
    val bgBytes: Long,
    val fraction: Float,
    val color: Color
)

@Composable
fun AppShareDonutChart(
    apps: List<AppDataUsageItem>,
    networkFilter: DataUsageNetworkFilter,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val cdDonut = stringResource(R.string.cd_data_donut_chart)
    val slices = remember(apps, s) {
        if (apps.isEmpty()) {
            emptyList()
        } else {
            val total = apps.sumOf { it.totalBytes }.coerceAtLeast(1L)
            val top5 = apps.take(5)
            val others = apps.drop(5)
            buildList {
                top5.forEachIndexed { idx, app ->
                    add(
                        DonutSlice(
                            uid = app.uid,
                            label = app.appName,
                            bytes = app.totalBytes,
                            rxBytes = app.rxBytes,
                            txBytes = app.txBytes,
                            bgBytes = app.backgroundBytes,
                            fraction = (app.totalBytes.toDouble() / total.toDouble()).toFloat(),
                            color = ChartPalette[idx % (ChartPalette.size - 1)]
                        )
                    )
                }
                if (others.isNotEmpty()) {
                    val othersBytes = others.sumOf { it.totalBytes }
                    if (othersBytes > 0L) {
                        add(
                            DonutSlice(
                                uid = null,
                                label = "${s.usageOtherAppsPrefix} (${others.size})",
                                bytes = othersBytes,
                                rxBytes = others.sumOf { it.rxBytes },
                                txBytes = others.sumOf { it.txBytes },
                                bgBytes = others.sumOf { it.backgroundBytes },
                                fraction = (othersBytes.toDouble() / total.toDouble()).toFloat(),
                                color = ChartPalette.last()
                            )
                        )
                    }
                }
            }
        }
    }

    var selectedIndex by remember(slices) { mutableIntStateOf(0) }
    val selectedSlice = slices.getOrNull(selectedIndex)
    val totalConsumed = remember(apps) { apps.sumOf { it.totalBytes } }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = s.usageAppShareTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${s.usageAppShareSubtitlePrefix} (${networkFilter.localizedLabel(s)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (slices.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = s.usageNoPeriodDataMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .semantics { contentDescription = cdDonut },
                        contentAlignment = Alignment.Center
                    ) {
                        val gapDeg = if (slices.size > 1) 2.5f else 0f
                        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            val strokeBase = 18.dp.toPx()
                            val d = size.minDimension - strokeBase
                            val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
                            var startAngle = -90f
                            slices.forEachIndexed { idx, slice ->
                                val sweep = (slice.fraction * 360f - gapDeg).coerceAtLeast(1.5f)
                                val isSelected = idx == selectedIndex
                                drawArc(
                                    color = if (isSelected) slice.color else slice.color.copy(alpha = 0.72f),
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = Size(d, d),
                                    style = Stroke(
                                        width = if (isSelected) strokeBase + 4.dp.toPx() else strokeBase,
                                        cap = StrokeCap.Butt
                                    )
                                )
                                startAngle += slice.fraction * 360f
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatDataSize(totalConsumed),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = s.usageTotalLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Legend list
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        slices.forEachIndexed { idx, slice ->
                            val isSelected = idx == selectedIndex
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    slice.color.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedIndex = idx }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(slice.color)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = String.format(Locale.US, "%.0f%%", slice.fraction * 100f),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = slice.color
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedSlice != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, selectedSlice.color.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedSlice.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = selectedSlice.color,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatDataSize(selectedSlice.bytes),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "↓ ${s.speedTestDownLabel}: ${formatDataSize(selectedSlice.rxBytes)}   •   ↑ ${s.speedTestUpLabel}: ${formatDataSize(selectedSlice.txBytes)}   •   ${s.usageBackgroundShort}: ${formatDataSize(selectedSlice.bgBytes)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailyUsageTrendChart(
    points: List<DailyUsagePoint>,
    period: DataUsagePeriod,
    networkFilter: DataUsageNetworkFilter,
    monthlyLimitGb: Float,
    cycleDaysTotal: Int,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val cdDailyChart = stringResource(R.string.cd_data_daily_chart)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val mobileColor = telemetryColors.excellent
    val wifiColor = telemetryColors.download
    val budgetColor = telemetryColors.fair

    val dailySafeLimitBytes = remember(monthlyLimitGb, cycleDaysTotal) {
        val totalBytes = monthlyLimitGb.toDouble() * 1_073_741_824.0
        (totalBytes / cycleDaysTotal.coerceAtLeast(1)).toLong()
    }

    var selectedIdx by remember(points) {
        mutableIntStateOf((points.lastIndex).coerceAtLeast(0))
    }

    fun valueForPoint(pt: DailyUsagePoint): Long = when (networkFilter) {
        DataUsageNetworkFilter.MOBILE -> pt.mobileBytes
        DataUsageNetworkFilter.WIFI -> pt.wifiBytes
        DataUsageNetworkFilter.ALL -> pt.totalBytes
    }

    val maxPointBytes = remember(points, networkFilter, dailySafeLimitBytes, period) {
        val dataMax = points.maxOfOrNull { valueForPoint(it) } ?: 0L
        val includeBudget = period != DataUsagePeriod.TODAY &&
            networkFilter != DataUsageNetworkFilter.WIFI
        val refMax = if (includeBudget) maxOf(dataMax, dailySafeLimitBytes) else dataMax
        refMax.coerceAtLeast(1_048_576L)
    }

    val selectedPoint = points.getOrNull(selectedIdx)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (period == DataUsagePeriod.TODAY) {
                            s.usageTodayHourlyTitle
                        } else {
                            s.usageDailyChartTitle
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (points.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = s.usageDailyChartNoPermMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                // Selected bar inspector pill
                if (selectedPoint != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedPoint.label,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${s.usageMobileShort}: ${formatDataSize(selectedPoint.mobileBytes)}  •  ${s.dataUsageWifiFilter}: ${formatDataSize(selectedPoint.wifiBytes)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .semantics { contentDescription = cdDailyChart }
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                if (points.isNotEmpty() && size.width > 0) {
                                    val idx = ((offset.x / size.width.toFloat()) * points.size)
                                        .toInt()
                                        .coerceIn(0, points.lastIndex)
                                    selectedIdx = idx
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padTop = 10.dp.toPx()
                    val padBottom = 10.dp.toPx()
                    val usableH = (h - padTop - padBottom).coerceAtLeast(1f)

                    // Grid lines
                    for (i in 0..3) {
                        val y = padTop + usableH * (i / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Daily Safe Limit dashed threshold
                    if (period != DataUsagePeriod.TODAY && networkFilter != DataUsageNetworkFilter.WIFI) {
                        val budgetRatio = (dailySafeLimitBytes.toDouble() / maxPointBytes.toDouble())
                            .toFloat()
                            .coerceIn(0f, 1f)
                        val budgetY = padTop + usableH * (1f - budgetRatio)
                        drawLine(
                            color = budgetColor,
                            start = Offset(0f, budgetY),
                            end = Offset(w, budgetY),
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    val slotW = w / points.size.coerceAtLeast(1)
                    val barW = (slotW * 0.62f).coerceIn(6.dp.toPx(), 26.dp.toPx())

                    points.forEachIndexed { idx, pt ->
                        val centerX = slotW * idx + slotW / 2f
                        val left = centerX - barW / 2f
                        val isSelected = idx == selectedIdx
                        val alphaMult = if (isSelected) 1f else 0.78f

                        when (networkFilter) {
                            DataUsageNetworkFilter.MOBILE -> {
                                val ratio = (pt.mobileBytes.toDouble() / maxPointBytes.toDouble())
                                    .toFloat()
                                    .coerceIn(0f, 1f)
                                val barH = (usableH * ratio).coerceAtLeast(if (pt.mobileBytes > 0) 3.dp.toPx() else 0f)
                                if (barH > 0f) {
                                    drawRoundRect(
                                        color = mobileColor.copy(alpha = alphaMult),
                                        topLeft = Offset(left, padTop + usableH - barH),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    )
                                }
                            }
                            DataUsageNetworkFilter.WIFI -> {
                                val ratio = (pt.wifiBytes.toDouble() / maxPointBytes.toDouble())
                                    .toFloat()
                                    .coerceIn(0f, 1f)
                                val barH = (usableH * ratio).coerceAtLeast(if (pt.wifiBytes > 0) 3.dp.toPx() else 0f)
                                if (barH > 0f) {
                                    drawRoundRect(
                                        color = wifiColor.copy(alpha = alphaMult),
                                        topLeft = Offset(left, padTop + usableH - barH),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    )
                                }
                            }
                            DataUsageNetworkFilter.ALL -> {
                                val mobH = (usableH * (pt.mobileBytes.toDouble() / maxPointBytes.toDouble()).toFloat())
                                    .coerceAtLeast(if (pt.mobileBytes > 0) 2.dp.toPx() else 0f)
                                val wifiH = (usableH * (pt.wifiBytes.toDouble() / maxPointBytes.toDouble()).toFloat())
                                    .coerceAtLeast(if (pt.wifiBytes > 0) 2.dp.toPx() else 0f)

                                val mobTop = padTop + usableH - mobH
                                if (mobH > 0f) {
                                    drawRoundRect(
                                        color = mobileColor.copy(alpha = alphaMult),
                                        topLeft = Offset(left, mobTop),
                                        size = Size(barW, mobH),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                    )
                                }
                                if (wifiH > 0f) {
                                    drawRoundRect(
                                        color = wifiColor.copy(alpha = alphaMult),
                                        topLeft = Offset(left, (mobTop - wifiH).coerceAtLeast(padTop)),
                                        size = Size(barW, wifiH),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Axis legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = points.firstOrNull()?.label ?: "",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (networkFilter != DataUsageNetworkFilter.WIFI) {
                            ChartDotLegend(s.usageMobileShort, mobileColor)
                        }
                        if (networkFilter != DataUsageNetworkFilter.MOBILE) {
                            ChartDotLegend(s.dataUsageWifiFilter, wifiColor)
                        }
                        if (period != DataUsagePeriod.TODAY && networkFilter != DataUsageNetworkFilter.WIFI) {
                            ChartDotLegend(s.usageDailyLimitLegend, budgetColor)
                        }
                    }
                    Text(
                        text = points.lastOrNull()?.label ?: "",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartDotLegend(label: String, color: Color) {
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

@Composable
fun TopAppsHorizontalBarChart(
    apps: List<AppDataUsageItem>,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val topApps = remember(apps) { apps.take(7) }
    val maxAppBytes = remember(topApps) {
        (topApps.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = s.usageTopAppsChartTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChartDotLegend("${s.speedTestDownLabel} (RX)", telemetryColors.download)
                ChartDotLegend("${s.speedTestUpLabel} (TX)", telemetryColors.upload)
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (topApps.isEmpty()) {
                Text(
                    text = s.usageTopAppsEmptyMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topApps.forEachIndexed { idx, app ->
                        val totalFraction = (app.totalBytes.toDouble() / maxAppBytes.toDouble())
                            .toFloat()
                            .coerceIn(0.03f, 1f)
                        val rxFractionOfBar = if (app.totalBytes > 0L) {
                            (app.rxBytes.toDouble() / app.totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                        } else {
                            1f
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (app.appIcon != null) {
                                        Image(
                                            bitmap = app.appIcon,
                                            contentDescription = app.appName,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ChartPalette[idx % ChartPalette.size].copy(alpha = 0.2f),
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Apps,
                                                    contentDescription = null,
                                                    tint = ChartPalette[idx % ChartPalette.size],
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${formatDataSize(app.totalBytes)} (${String.format(Locale.US, "%.1f%%", app.percentageOfTotal)})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))

                            // Horizontal stacked bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth(totalFraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                ) {
                                    if (rxFractionOfBar > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(rxFractionOfBar.coerceAtLeast(0.01f))
                                                .fillMaxHeight()
                                                .background(telemetryColors.download)
                                        )
                                    }
                                    val txFrac = 1f - rxFractionOfBar
                                    if (txFrac > 0.01f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(txFrac)
                                                .fillMaxHeight()
                                                .background(telemetryColors.upload)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataLimitConfigDialog(
    currentLimitGb: Float,
    currentWarningPercent: Int,
    currentBillingStartDay: Int,
    currentAlertEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (limitGb: Float, warningPct: Int, billingDay: Int, alertsEnabled: Boolean) -> Unit
) {
    val s = appStrings()
    var limitGb by remember { mutableFloatStateOf(currentLimitGb.coerceIn(1f, 300f)) }
    var warningPct by remember { mutableIntStateOf(currentWarningPercent) }
    var billingDay by remember { mutableIntStateOf(currentBillingStartDay) }
    var alertsEnabled by remember { mutableStateOf(currentAlertEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = s.usageLimitDialogTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${s.usageMonthlyLimitPrefix}: ${limitGb.roundToInt()} GB",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = limitGb,
                    onValueChange = { limitGb = it.roundToInt().toFloat() },
                    valueRange = 1f..200f,
                    modifier = Modifier.testTag("data_limit_slider")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 20, 50, 100).forEach { gb ->
                        FilterChip(
                            selected = limitGb.roundToInt() == gb,
                            onClick = { limitGb = gb.toFloat() },
                            label = { Text("$gb GB") },
                            modifier = Modifier.testTag("limit_preset_$gb")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = s.usageWarningThresholdTitle,
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(70, 80, 90).forEach { pct ->
                        FilterChip(
                            selected = warningPct == pct,
                            onClick = { warningPct = pct },
                            label = { Text("$pct%") },
                            modifier = Modifier.testTag("warning_pct_chip_$pct")
                        )
                    }
                }

                Text(
                    text = s.usageBillingDayTitle,
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1, 5, 10, 15, 20, 25).forEach { day ->
                        FilterChip(
                            selected = billingDay == day,
                            onClick = { billingDay = day },
                            label = { Text("${s.usageDayWord} $day") },
                            modifier = Modifier.testTag("billing_day_chip_$day")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.usageShowLimitAlertsLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = alertsEnabled,
                        onCheckedChange = { alertsEnabled = it },
                        modifier = Modifier.testTag("data_limit_alert_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(limitGb, warningPct, billingDay, alertsEnabled) },
                modifier = Modifier.testTag("save_data_limit_button")
            ) {
                Text(s.usageSaveLimitBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    )
}
