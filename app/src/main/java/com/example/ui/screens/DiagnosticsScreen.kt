package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DiagnosticLogEntity
import com.example.data.network.DiagnosticProbeResult
import com.example.ui.NetworkUiState
import com.example.ui.components.NocHairlineDivider
import com.example.ui.components.NocHudCard
import com.example.ui.components.NocSectionHeader
import com.example.ui.components.NocStatusPill
import com.example.ui.components.SpeedTestCard
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.components.formatSpeedValue
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    state: NetworkUiState,
    onTargetHostChange: (String) -> Unit,
    onRunStandardDiagnostics: () -> Unit,
    onRunCellularDiagnostics: () -> Unit,
    onSelectSpeedTestSizeMb: (Int) -> Unit,
    onStartSpeedTest: () -> Unit,
    onCancelSpeedTest: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val diag = state.diagnostics
    val telemetryColors = LocalTelemetryColors.current
    val presets = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9", "google.com")

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Network Speed Test (Download & Upload)
        item {
            SpeedTestCard(
                progress = diag.speedTest,
                selectedSizeMb = diag.selectedSpeedTestSizeMb,
                useMbps = state.preferences.useMbps,
                onSelectSizeMb = onSelectSpeedTestSizeMb,
                onStartSpeedTest = onStartSpeedTest,
                onCancelSpeedTest = onCancelSpeedTest
            )
        }

        // 1. Target Host & Ping Probe Card
        item {
            NocHudCard(
                shape = MaterialTheme.shapes.large,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                NocSectionHeader(
                    title = stringResource(R.string.diagnostics_title),
                    icon = Icons.Rounded.NetworkPing,
                    iconTint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = diag.targetHostInput,
                    onValueChange = onTargetHostChange,
                    label = { Text(s.diagHostLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ping_host_input"),
                    textStyle = MaterialTheme.typography.bodyMedium.tabularMono()
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = diag.targetHostInput.trim() == preset,
                            onClick = { onTargetHostChange(preset) },
                            label = {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelMedium.tabularMono()
                                )
                            },
                            modifier = Modifier.testTag("preset_chip_$preset")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRunStandardDiagnostics,
                        enabled = !diag.isRunning,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("run_standard_diag_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.diagRunCurrentBtn, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onRunCellularDiagnostics,
                        enabled = !diag.isRunning,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("run_cellular_diag_button")
                    ) {
                        Icon(Icons.Rounded.CellTower, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.diagRunCellularBtn, maxLines = 1)
                    }
                }

                AnimatedVisibility(visible = diag.isRunning) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = diag.progressMessage.ifBlank { s.diagRunningDefault },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 2. Latest Probe Result Card
        diag.latestResult?.let { result ->
            item {
                LatestProbeResultCard(result = result)
            }
        }

        // 3. History Section Header
        item {
            Column {
                NocHairlineDivider(verticalPadding = 4.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${s.diagSavedHistoryTitle} (${state.diagnosticLogs.size})",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    if (state.diagnosticLogs.isNotEmpty()) {
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = s.diagClearLogsCd,
                                tint = telemetryColors.poor
                            )
                        }
                    }
                }
            }
        }

        // 4. Empty state or saved diagnostic logs
        if (state.diagnosticLogs.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = telemetryColors.hudPanel,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkPing,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = s.diagNoLogsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = s.diagNoLogsDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.diagnosticLogs, key = { it.id }) { log ->
                DiagnosticLogItemCard(
                    log = log,
                    useMbps = state.preferences.useMbps
                )
            }
        }
    }
}

@Composable
private fun LatestProbeResultCard(result: DiagnosticProbeResult) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val accent = if (result.isSuccess) telemetryColors.excellent else telemetryColors.poor

    NocHudCard(
        shape = MaterialTheme.shapes.large,
        containerColor = telemetryColors.hudPanel,
        borderColor = accent.copy(alpha = 0.50f),
        accentBarColor = accent
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${s.diagResultPrefix} ${result.targetHost}",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = accent,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            NocStatusPill(
                text = result.pathType,
                color = accent,
                showDot = true,
                isMono = true
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = result.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        NocHairlineDivider(verticalPadding = 8.dp)

        TelemetryKeyValueRow(
            label = s.diagAvgPingLabel,
            value = result.tcpLatencyAvgMs?.let { String.format(Locale.US, "%.1f ms", it) } ?: "--",
            valueColor = accent
        )
        TelemetryKeyValueRow(
            label = s.diagMinMaxLabel,
            value = if (result.tcpLatencyMinMs != null && result.tcpLatencyMaxMs != null) {
                String.format(Locale.US, "%.1f / %.1f ms", result.tcpLatencyMinMs, result.tcpLatencyMaxMs)
            } else "--"
        )
        TelemetryKeyValueRow(
            label = s.diagJitterLabel,
            value = result.jitterMs?.let { String.format(Locale.US, "%.1f ms", it) } ?: "--"
        )
        TelemetryKeyValueRow(
            label = s.diagPacketLossLabel,
            value = "${result.packetLossPercent}%",
            valueColor = if (result.packetLossPercent == 0) telemetryColors.excellent else telemetryColors.fair
        )
        TelemetryKeyValueRow(
            label = s.diagDnsTimeLabel,
            value = result.dnsLookupMs?.let { String.format(Locale.US, "%.1f ms", it) } ?: "--"
        )
        result.httpLatencyMs?.let { httpMs ->
            TelemetryKeyValueRow(
                label = s.diagHttp204Label,
                value = String.format(Locale.US, "%.1f ms", httpMs)
            )
        }
        if (result.resolvedIps.isNotEmpty()) {
            TelemetryKeyValueRow(
                label = s.diagResolvedIpsLabel,
                value = result.resolvedIps.first()
            )
        }
    }
}

@Composable
private fun DiagnosticLogItemCard(
    log: DiagnosticLogEntity,
    useMbps: Boolean
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val accent = if (log.isSuccess) telemetryColors.excellent else telemetryColors.poor
    val formatter = SimpleDateFormat("HH:mm:ss • dd/MM", Locale.US)

    val headlineMetric = when {
        log.downloadMbps != null -> {
            val down = formatSpeedValue(log.downloadMbps, useMbps)
            val up = log.uploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--"
            "↓ $down • ↑ $up"
        }
        log.tcpLatencyMs != null -> String.format(Locale.US, "%.1f ms", log.tcpLatencyMs)
        else -> s.failedLabel
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${log.targetHost} (${log.pathType})",
                        style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = headlineMetric,
                    style = MaterialTheme.typography.labelLarge.tabularMono().copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "${log.networkType} • ${log.carrierName} • ${log.signalDbm?.let { "$it dBm" } ?: "--"} • ${s.diagLossPrefix} ${log.packetLossPercent}%",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatter.format(Date(log.timestampMillis)),
                style = MaterialTheme.typography.labelSmall.tabularMono(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
