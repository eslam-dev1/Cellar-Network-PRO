package com.cellzing.networktools.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cellzing.networktools.data.network.ModemNetworkLockStatus
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.tabularMono

@Composable
fun PreferredNetworkToggleCard(
    selectedModeId: String,
    activeCellularTechLabel: String,
    modemLockStatus: ModemNetworkLockStatus,
    onSelectMode: (PreferredNetworkTarget) -> Unit,
    onOpenRadioInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val s = appStrings()
    val verifiedTarget = modemLockStatus.detectedTargetId?.let { PreferredNetworkTarget.fromId(it) }
    val selectedTarget = verifiedTarget ?: if (modemLockStatus.canApplyDirectlyInApp) {
        PreferredNetworkTarget.fromId(selectedModeId)
    } else {
        null
    }

    val liveModeColor = when {
        activeCellularTechLabel.contains("5G", ignoreCase = true) -> telemetryColors.excellent
        activeCellularTechLabel.contains("4G", ignoreCase = true) ||
            activeCellularTechLabel.contains("LTE", ignoreCase = true) -> telemetryColors.good
        activeCellularTechLabel.contains("3G", ignoreCase = true) -> telemetryColors.fair
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    NocHudCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        NocSectionHeader(
            title = s.prefNetTitle,
            subtitle = s.prefNetSubtitle,
            icon = Icons.Rounded.SwapHoriz,
            iconTint = MaterialTheme.colorScheme.primary,
            trailing = {
                NocStatusPill(
                    text = activeCellularTechLabel,
                    color = liveModeColor,
                    showDot = true,
                    isMono = true
                )
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Primary 2-button hero row: 5G Only & 4G Only
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrimaryLockOptionButton(
                target = PreferredNetworkTarget.NR_ONLY_5G,
                displayLabel = PreferredNetworkTarget.NR_ONLY_5G.localizedShortLabel(s),
                subtitle = s.nrOnlySubtitle,
                isSelected = selectedTarget == PreferredNetworkTarget.NR_ONLY_5G,
                accent = telemetryColors.excellent,
                onClick = { onSelectMode(PreferredNetworkTarget.NR_ONLY_5G) },
                modifier = Modifier.weight(1f)
            )
            PrimaryLockOptionButton(
                target = PreferredNetworkTarget.LTE_ONLY_4G,
                displayLabel = PreferredNetworkTarget.LTE_ONLY_4G.localizedShortLabel(s),
                subtitle = s.lteOnlySubtitle,
                isSelected = selectedTarget == PreferredNetworkTarget.LTE_ONLY_4G,
                accent = telemetryColors.good,
                onClick = { onSelectMode(PreferredNetworkTarget.LTE_ONLY_4G) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Secondary segmented row: Auto 5G/4G, 3G Only, 2G Only
        val secondaryModes = listOf(
            PreferredNetworkTarget.AUTO_5G,
            PreferredNetworkTarget.WCDMA_3G,
            PreferredNetworkTarget.GSM_2G
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = telemetryColors.hudPanel,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                secondaryModes.forEach { target ->
                    val isSelected = target == selectedTarget
                    val pillColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    }
                    val textColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = pillColor,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(7.dp))
                            .testTag("network_mode_toggle_${target.id}")
                            .clickable { onSelectMode(target) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = target.localizedShortLabel(s),
                                style = MaterialTheme.typography.labelMedium.tabularMono().copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        NocHairlineDivider(verticalPadding = 10.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (modemLockStatus.canApplyDirectlyInApp) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.Lock
                        },
                        contentDescription = null,
                        tint = if (modemLockStatus.canApplyDirectlyInApp) {
                            telemetryColors.excellent
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "${s.modemLabelPrefix} ${modemLockStatus.activeLockSummary}",
                        style = MaterialTheme.typography.labelMedium.tabularMono().copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = selectedTarget?.localizedDescription(s) ?: s.prefNetSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedButton(
                onClick = onOpenRadioInfo,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_open_radio_info_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SettingsInputAntenna,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(s.radioMenuBtn, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PrimaryLockOptionButton(
    target: PreferredNetworkTarget,
    displayLabel: String,
    subtitle: String,
    isSelected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) accent.copy(alpha = 0.14f) else telemetryColors.hudPanel,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .testTag("network_mode_toggle_${target.id}")
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold),
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
