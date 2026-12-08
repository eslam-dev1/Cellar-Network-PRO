package com.cellzing.networktools.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.data.network.NetworkResetPhase
import com.cellzing.networktools.data.network.QuickResetState
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors

@Composable
fun QuickNetworkResetDialog(
    state: QuickResetState,
    onSelectHoldDuration: (Int) -> Unit,
    onOpenAirplaneSettings: () -> Unit,
    onOpenInternetPanel: () -> Unit,
    onSilentRevalidate: () -> Unit,
    onRestartReset: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isDialogVisible) return

    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(state.phase, state.countdownRemainingSec) {
        if (state.phase == NetworkResetPhase.COUNTDOWN_IN_AIRPLANE && state.countdownRemainingSec == 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val phaseColor = when (state.phase) {
        NetworkResetPhase.AWAITING_AIRPLANE_ON -> telemetryColors.fair
        NetworkResetPhase.COUNTDOWN_IN_AIRPLANE -> if (state.countdownRemainingSec == 0) telemetryColors.excellent else MaterialTheme.colorScheme.primary
        NetworkResetPhase.REACQUIRING_TOWER -> telemetryColors.download
        NetworkResetPhase.COMPLETED -> telemetryColors.excellent
        NetworkResetPhase.IDLE -> MaterialTheme.colorScheme.primary
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AirplanemodeActive,
                    contentDescription = null,
                    tint = phaseColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = s.resetDialogTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Airplane mode status badge
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = phaseColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, phaseColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.resetAirplaneStatusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (state.isAirplaneModeOn) s.resetAirplaneOn else s.resetAirplaneOff,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (state.isAirplaneModeOn) telemetryColors.fair else telemetryColors.excellent
                        )
                    }
                }

                when (state.phase) {
                    NetworkResetPhase.AWAITING_AIRPLANE_ON, NetworkResetPhase.IDLE -> {
                        Text(
                            text = s.resetInstructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 5, 8).forEach { sec ->
                                FilterChip(
                                    selected = state.holdDurationSec == sec,
                                    onClick = { onSelectHoldDuration(sec) },
                                    label = { Text("$sec ${s.secondsUnit}") },
                                    modifier = Modifier.testTag("reset_duration_chip_$sec")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAirplaneSettings,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_open_airplane_button")
                            ) {
                                Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.resetDialogOpenAirplane, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = onOpenInternetPanel,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_open_panel_button")
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.resetDialogOpenPanel, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        OutlinedButton(
                            onClick = onSilentRevalidate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("reset_silent_revalidate_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.resetSilentCheckBtn)
                        }
                    }

                    NetworkResetPhase.COUNTDOWN_IN_AIRPLANE -> {
                        val progress by animateFloatAsState(
                            targetValue = (state.countdownRemainingSec.toFloat() / state.holdDurationSec.coerceAtLeast(1))
                                .coerceIn(0f, 1f),
                            label = "airplane_countdown_arc"
                        )
                        val trackColor = MaterialTheme.colorScheme.outlineVariant

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(116.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                    val stroke = 10.dp.toPx()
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
                                        color = phaseColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * progress,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = Size(d, d),
                                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                                    )
                                }
                                Text(
                                    text = if (state.countdownRemainingSec > 0) "${state.countdownRemainingSec}${s.resetSecondsShort}" else s.now,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    color = phaseColor
                                )
                            }

                            Text(
                                text = state.statusMessage,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (state.countdownRemainingSec == 0) {
                                Button(
                                    onClick = onOpenAirplaneSettings,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("reset_turn_off_airplane_button")
                                ) {
                                    Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.resetTurnOffAirplaneBtn)
                                }
                            }
                        }
                    }

                    NetworkResetPhase.REACQUIRING_TOWER -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                            Column {
                                Text(
                                    text = s.resetSearchingTowerTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = state.statusMessage.ifBlank { s.resetSearchingTowerDefault },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    NetworkResetPhase.COMPLETED -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = telemetryColors.excellent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = state.statusMessage,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = telemetryColors.excellent
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val deltaText = if (state.beforeDbm != null && state.afterDbm != null) {
                                    val delta = state.afterDbm - state.beforeDbm
                                    val sign = if (delta >= 0) "+" else ""
                                    " ($sign$delta dB)"
                                } else {
                                    ""
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CellTower,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = s.resetComparisonTitle,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                TelemetryKeyValueRow(
                                    label = s.resetBeforeLabel,
                                    value = "${state.beforeDbm ?: "--"} dBm • ${state.beforeTech}"
                                )
                                TelemetryKeyValueRow(
                                    label = s.resetAfterLabel,
                                    value = "${state.afterDbm ?: "--"} dBm$deltaText • ${state.afterTech}",
                                    valueColor = telemetryColors.excellent
                                )
                                if (state.beforeTower != "--" || state.afterTower != "--") {
                                    TelemetryKeyValueRow(
                                        label = s.resetConnectedTowerLabel,
                                        value = "${state.beforeTower} ← ${state.afterTower}"
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onRestartReset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("reset_restart_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.resetNewCycleBtn)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("reset_dialog_close_button")
            ) {
                Text(if (state.phase == NetworkResetPhase.COMPLETED) s.done else s.close)
            }
        }
    )
}
