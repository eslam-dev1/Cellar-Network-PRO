package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.SpeedTestPhase
import com.example.data.network.SpeedTestProgress
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import java.util.Locale

@Composable
fun SpeedTestCard(
    progress: SpeedTestProgress,
    selectedSizeMb: Int,
    useMbps: Boolean,
    onSelectSizeMb: (Int) -> Unit,
    onStartSpeedTest: () -> Unit,
    onCancelSpeedTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val isRunning = progress.phase == SpeedTestPhase.PING ||
        progress.phase == SpeedTestPhase.DOWNLOAD ||
        progress.phase == SpeedTestPhase.UPLOAD

    val animatedBar by animateFloatAsState(
        targetValue = progress.progressFraction.coerceIn(0f, 1f),
        label = "speed_test_bar"
    )

    val activeAccent = when (progress.phase) {
        SpeedTestPhase.DOWNLOAD -> telemetryColors.download
        SpeedTestPhase.UPLOAD -> telemetryColors.upload
        SpeedTestPhase.PING -> telemetryColors.fair
        SpeedTestPhase.COMPLETED -> telemetryColors.excellent
        SpeedTestPhase.FAILED -> telemetryColors.poor
        SpeedTestPhase.IDLE -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("speed_test_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.45f))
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = activeAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "اختبار سرعة التنزيل والرفع",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "الخادم: ${progress.serverLabel}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = activeAccent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = progress.phase.arabicLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = activeAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // File Size Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "حجم ملف الاختبار:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf(1, 2, 5).forEach { mb ->
                    FilterChip(
                        selected = selectedSizeMb == mb,
                        enabled = !isRunning,
                        onClick = { onSelectSizeMb(mb) },
                        label = {
                            Text(
                                text = "$mb MB",
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        },
                        modifier = Modifier.testTag("speed_size_chip_$mb")
                    )
                }
            }

            // Live Speedometer & Progress Bar while active
            AnimatedVisibility(visible = isRunning) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = formatSpeedValue(progress.currentLiveMbps, useMbps),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp,
                            color = activeAccent
                        )
                        Text(
                            text = progress.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { animatedBar },
                        color = activeAccent,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            if (!isRunning && progress.statusMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = progress.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (progress.phase == SpeedTestPhase.FAILED) telemetryColors.poor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3 Metric Result Boxes (Download / Upload / Ping)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeedResultTile(
                    title = "التنزيل",
                    value = progress.downloadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                    subValue = if (progress.downloadedBytes > 0) formatDataSize(progress.downloadedBytes) else null,
                    icon = Icons.Rounded.ArrowDownward,
                    accent = telemetryColors.download,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("speed_download_result")
                )
                SpeedResultTile(
                    title = "الرفع",
                    value = progress.uploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                    subValue = if (progress.uploadedBytes > 0) formatDataSize(progress.uploadedBytes) else null,
                    icon = Icons.Rounded.ArrowUpward,
                    accent = telemetryColors.upload,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("speed_upload_result")
                )
                SpeedResultTile(
                    title = "الكمون",
                    value = progress.pingMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "--",
                    subValue = "HTTP",
                    icon = Icons.Rounded.NetworkCheck,
                    accent = telemetryColors.fair,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("speed_ping_result")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = if (isRunning) onCancelSpeedTest else onStartSpeedTest,
                colors = if (isRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = telemetryColors.poor,
                        contentColor = Color.White
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("start_speed_test_button")
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Close else Icons.Rounded.Speed,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) "إيقاف اختبار السرعة" else "بدء اختبار السرعة (تنزيل ورفع)"
                )
            }
        }
    }
}

@Composable
private fun SpeedResultTile(
    title: String,
    value: String,
    subValue: String?,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            if (subValue != null) {
                Text(
                    text = subValue,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun formatSpeedValue(mbps: Double, useMbps: Boolean): String {
    return if (useMbps) {
        String.format(Locale.US, "%.2f Mbps", mbps)
    } else {
        val mbPerSec = mbps / 8.0
        if (mbPerSec >= 1.0) {
            String.format(Locale.US, "%.2f MB/s", mbPerSec)
        } else {
            String.format(Locale.US, "%.0f KB/s", mbPerSec * 1024.0)
        }
    }
}
