package com.example.ui.components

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
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.network.NetworkScanResult
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono

@Composable
fun NetworkScanCard(
    isScanning: Boolean,
    scanResult: NetworkScanResult?,
    onRunScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val s = appStrings()

    NocHudCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        NocSectionHeader(
            title = s.scanTitle,
            subtitle = s.scanSubtitle,
            icon = Icons.Rounded.Radar,
            iconTint = MaterialTheme.colorScheme.primary,
            trailing = {
                Button(
                    onClick = onRunScan,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("run_network_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (isScanning) s.scanRunning else s.scanAction)
                }
            }
        )

        if (isScanning) {
            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (scanResult != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${s.scanNetworkTypePrefix} ${scanResult.networkType}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        NocStatusPill(
                            text = if (scanResult.isConnected) s.connected else s.disconnected,
                            color = if (scanResult.isConnected) telemetryColors.excellent else telemetryColors.poor,
                            showDot = true,
                            isMono = false
                        )
                    }

                    NocHairlineDivider(verticalPadding = 8.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${s.scanSignalPrefix} ${scanResult.signalStrengthDbm?.let { "$it dBm" } ?: "--"}",
                            style = MaterialTheme.typography.bodySmall.tabularMono(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${s.scanCarrierPrefix} ${scanResult.carrierName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${s.scanLinkSpeedPrefix} ↓ ${scanResult.linkDownstreamKbps / 1000} Mbps  ↑ ${scanResult.linkUpstreamKbps / 1000} Mbps",
                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (scanResult.dnsServers.isNotEmpty()) {
                            Text(
                                text = "DNS: ${scanResult.dnsServers.first()}",
                                style = MaterialTheme.typography.labelSmall.tabularMono(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (scanResult.summaryMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = scanResult.summaryMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
