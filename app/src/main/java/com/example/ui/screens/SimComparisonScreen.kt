package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.ControlLaunchOutcome
import com.example.data.network.NetworkControlActions
import com.example.data.network.SignalQuality
import com.example.data.network.SimComparisonEvaluator
import com.example.data.network.SimComparisonVerdict
import com.example.data.network.SimSlotMeasurement
import com.example.data.network.SimSubscriptionSummary
import com.example.data.network.SimWinnerSlot
import com.example.ui.NetworkUiState
import com.example.ui.components.formatSpeedValue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.TabularMonoStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SimComparisonScreen(
    state: NetworkUiState,
    onSelectTestSizeMb: (Int) -> Unit,
    onRunSequentialComparison: () -> Unit,
    onMeasureSimSlot: (Int) -> Unit,
    onClearComparison: () -> Unit,
    onRefreshNow: () -> Unit,
    onPermissionsUpdated: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetryColors = LocalTelemetryColors.current
    val snapshot = state.telemetry
    val comp = state.simComparison
    val useMbps = state.preferences.useMbps

    val sim1Live = snapshot.subscriptions.firstOrNull { it.slotIndex == 1 } ?: snapshot.subscriptions.getOrNull(0)
    val sim2Live = snapshot.subscriptions.firstOrNull { it.slotIndex == 2 } ?: snapshot.subscriptions.getOrNull(1)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsUpdated()
    }

    fun openMobileSimSettings() {
        when (val outcome = NetworkControlActions.openMobileNetworkSettings(context)) {
            is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Permission banner if READ_PHONE_STATE missing
        item {
            AnimatedVisibility(visible = !snapshot.hasPhonePermission) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "يتطلب فحص الشريحتين إذن الهاتف والموقع",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "امنح صلاحية قراءة حالة الهاتف والموقع الدقيق للتعرف على شريحتي SIM، قياس قوة التغطية لكل شريحة، وتثبيت نفس الموقع الجغرافي أثناء الاختبار.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_PHONE_STATE,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sim_comparison_grant_permissions")
                        ) {
                            Text("منح الأذونات المطلوبة")
                        }
                    }
                }
            }
        }

        // 2. Same-Location & Synchronized Run Control Header Card
        item {
            val anchor = comp.anchorLocation ?: state.currentLocation
            val isRunningAny = comp.activeTestingSlot != null || comp.isSequentialRunning

            Card(
                shape = MaterialTheme.shapes.large,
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CompareArrows,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "اختبار المقارنة في نفس الموقع والوقت",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "قياس مباشر للتغطية والسرعة والكمون عبر مسار كل شريحة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onRefreshNow,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sim_comparison_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "تحديث الشرائح", modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Location anchor bar
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = if (anchor != null) telemetryColors.excellent else telemetryColors.fair,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (anchor != null) {
                                        val accSuffix = anchor.accuracyMeters?.let { " (±${it.roundToInt()}m)" } ?: ""
                                        String.format(
                                            Locale.US,
                                            "نقطة القياس: %.5f, %.5f%s",
                                            anchor.latitude,
                                            anchor.longitude,
                                            accSuffix
                                        )
                                    } else {
                                        "الموقع الجغرافي: غير مقفل (حافظ على ثبات موقعك يدوياً)"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            comp.verdict?.sameLocationConfirmed?.let { sameSpot ->
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = (if (sameSpot) telemetryColors.excellent else telemetryColors.fair).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (sameSpot) "نفس الموقع ✓" else "تغيّر ${comp.verdict.locationDeltaMeters?.roundToInt()}م",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (sameSpot) telemetryColors.excellent else telemetryColors.fair,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Payload size selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حجم العينة:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(1 to "1 MB سريع", 2 to "2 MB متوازن", 5 to "5 MB دقيق").forEach { (sizeMb, label) ->
                            FilterChip(
                                selected = comp.testSizeMb == sizeMb,
                                onClick = { if (!isRunningAny) onSelectTestSizeMb(sizeMb) },
                                label = { Text(label, fontFamily = JetBrainsMonoFontFamily) },
                                enabled = !isRunningAny,
                                modifier = Modifier.testTag("sim_size_${sizeMb}mb_chip")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Run Dual-SIM test CTA + Reset
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRunSequentialComparison,
                            enabled = !isRunningAny && snapshot.subscriptions.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("run_dual_sim_comparison_button")
                        ) {
                            if (isRunningAny) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جارٍ قياس SIM ${comp.activeTestingSlot ?: ""}...")
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مقارنة الشريحتين الآن")
                            }
                        }

                        if (comp.sim1Result != null || comp.sim2Result != null) {
                            OutlinedButton(
                                onClick = onClearComparison,
                                enabled = !isRunningAny,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_sim_comparison_button")
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = "إعادة ضبط المقارنة")
                            }
                        }
                    }

                    if (snapshot.hasPhonePermission && snapshot.subscriptions.size < 2) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = telemetryColors.fair.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, telemetryColors.fair.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "تم اكتشاف ${snapshot.subscriptions.size} شريحة نشطة فقط. لمقارنة شبكتين جنباً إلى جنب، فعّل شريحتين (Dual SIM / eSIM) من إعدادات الجهاز.",
                                style = MaterialTheme.typography.bodySmall,
                                color = telemetryColors.fair,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. SIM 1 vs SIM 2 Live Telemetry & Speed Cards (adaptive layout)
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 600.dp
                val isAnyRunning = comp.activeTestingSlot != null
                if (sideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SimSlotComparisonCard(
                            slotIndex = 1,
                            liveSub = sim1Live,
                            measurement = comp.sim1Result,
                            useMbps = useMbps,
                            isAnyTestRunning = isAnyRunning,
                            onMeasureClick = { onMeasureSimSlot(1) },
                            onOpenMobileSettings = ::openMobileSimSettings,
                            modifier = Modifier.weight(1f)
                        )
                        SimSlotComparisonCard(
                            slotIndex = 2,
                            liveSub = sim2Live,
                            measurement = comp.sim2Result,
                            useMbps = useMbps,
                            isAnyTestRunning = isAnyRunning,
                            onMeasureClick = { onMeasureSimSlot(2) },
                            onOpenMobileSettings = ::openMobileSimSettings,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SimSlotComparisonCard(
                            slotIndex = 1,
                            liveSub = sim1Live,
                            measurement = comp.sim1Result,
                            useMbps = useMbps,
                            isAnyTestRunning = isAnyRunning,
                            onMeasureClick = { onMeasureSimSlot(1) },
                            onOpenMobileSettings = ::openMobileSimSettings
                        )
                        SimSlotComparisonCard(
                            slotIndex = 2,
                            liveSub = sim2Live,
                            measurement = comp.sim2Result,
                            useMbps = useMbps,
                            isAnyTestRunning = isAnyRunning,
                            onMeasureClick = { onMeasureSimSlot(2) },
                            onOpenMobileSettings = ::openMobileSimSettings
                        )
                    }
                }
            }
        }

        // 4. Head-to-Head Comparison Chart & Winner Verdict Card
        val verdict = comp.verdict
        if (verdict != null && comp.sim1Result != null && comp.sim2Result != null) {
            item {
                DualSimVerdictAndMatrixCard(
                    sim1 = comp.sim1Result,
                    sim2 = comp.sim2Result,
                    verdict = verdict,
                    useMbps = useMbps
                )
            }
        }
    }
}

@Composable
private fun SimSlotComparisonCard(
    slotIndex: Int,
    liveSub: SimSubscriptionSummary?,
    measurement: SimSlotMeasurement?,
    useMbps: Boolean,
    isAnyTestRunning: Boolean,
    onMeasureClick: () -> Unit,
    onOpenMobileSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val accent = if (slotIndex == 1) telemetryColors.excellent else telemetryColors.good
    val carrier = measurement?.carrierName?.takeIf { it != "--" } ?: liveSub?.carrierName ?: "منفذ فارغ"
    val displayName = measurement?.displayName ?: liveSub?.displayName ?: "SIM $slotIndex"
    val isDefaultData = liveSub?.isDefaultData ?: measurement?.isDefaultData ?: false
    val tech = measurement?.networkTypeLabel?.takeIf { it != "--" } ?: liveSub?.networkTypeLabel ?: "--"
    val band = measurement?.bandLabel?.takeIf { it != "--" } ?: liveSub?.bandLabel ?: "--"
    val dbm = measurement?.signalDbm ?: liveSub?.signalDbm
    val rsrp = measurement?.rsrpDbm ?: liveSub?.rsrpDbm
    val sinr = measurement?.sinrDb ?: liveSub?.sinrDb
    val quality = liveSub?.signalQuality?.takeIf { it != SignalQuality.NONE }
        ?: measurement?.signalQuality
        ?: SignalQuality.NONE

    val qualityColor = when (quality) {
        SignalQuality.EXCELLENT -> telemetryColors.excellent
        SignalQuality.GOOD -> telemetryColors.good
        SignalQuality.FAIR -> telemetryColors.fair
        SignalQuality.POOR -> telemetryColors.poor
        SignalQuality.NONE -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sim_slot_card_$slotIndex"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (measurement?.isMeasuring == true) 1.5.dp else 1.dp,
            color = if (measurement?.isMeasuring == true) accent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SimCard,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "SIM $slotIndex",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = carrier,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$displayName • $tech",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isDefaultData) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = telemetryColors.excellent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "بيانات نشطة",
                            style = MaterialTheme.typography.labelSmall,
                            color = telemetryColors.excellent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live Coverage Telemetry Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SimMiniStat("الإشارة", dbm?.let { "$it dBm" } ?: "--", qualityColor)
                    SimMiniStat("RSRP", rsrp?.let { "$it dBm" } ?: "--", accent)
                    SimMiniStat("SINR", sinr?.let { "$it dB" } ?: "--", telemetryColors.good)
                    SimMiniStat("النطاق", band.take(11), MaterialTheme.colorScheme.onSurface)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Speed & Ping Metrics Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SimSpeedBox(
                    label = "التنزيل",
                    value = measurement?.downloadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                    icon = Icons.Rounded.ArrowDownward,
                    accent = telemetryColors.download,
                    modifier = Modifier.weight(1f)
                )
                SimSpeedBox(
                    label = "الرفع",
                    value = measurement?.uploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                    icon = Icons.Rounded.ArrowUpward,
                    accent = telemetryColors.upload,
                    modifier = Modifier.weight(1f)
                )
                SimSpeedBox(
                    label = "الكمون",
                    value = measurement?.pingMs?.let { "${it.roundToInt()} ms" } ?: "--",
                    icon = Icons.Rounded.NetworkPing,
                    accent = telemetryColors.fair,
                    modifier = Modifier.weight(1f)
                )
            }

            if (measurement?.isMeasuring == true) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { measurement.progressFraction.coerceIn(0.03f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            if (!measurement?.statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(measurement!!.timestampMillis))
                Text(
                    text = "[$timeStr] ${measurement.statusMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (measurement.requiresDataSwitchHint) telemetryColors.fair else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (measurement?.requiresDataSwitchHint == true) {
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onOpenMobileSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("switch_data_sim_${slotIndex}_button")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تبديل بيانات الجوال إلى SIM $slotIndex")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onMeasureClick,
                enabled = !isAnyTestRunning && liveSub != null,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("measure_sim_${slotIndex}_button")
            ) {
                Icon(Icons.Rounded.SignalCellularAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (liveSub != null) "قياس SIM $slotIndex الآن" else "لا توجد شريحة في المنفذ $slotIndex"
                )
            }
        }
    }
}

@Composable
private fun SimMiniStat(
    label: String,
    value: String,
    valueColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularMonoStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textDirection = TextDirection.Ltr
            ),
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun SimSpeedBox(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = TabularMonoStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textDirection = TextDirection.Ltr
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DualSimVerdictAndMatrixCard(
    sim1: SimSlotMeasurement,
    sim2: SimSlotMeasurement,
    verdict: SimComparisonVerdict,
    useMbps: Boolean
) {
    val telemetryColors = LocalTelemetryColors.current
    val winnerAccent = when (verdict.overallWinner) {
        SimWinnerSlot.SIM_1 -> telemetryColors.excellent
        SimWinnerSlot.SIM_2 -> telemetryColors.good
        SimWinnerSlot.TIE -> telemetryColors.fair
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sim_comparison_verdict_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, winnerAccent.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Winner Header Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = winnerAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, winnerAccent.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = winnerAccent,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = verdict.headline,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = winnerAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = verdict.recommendation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScoreChip(
                            label = "SIM 1 (${sim1.carrierName})",
                            score = verdict.sim1Score.roundToInt(),
                            accent = telemetryColors.excellent,
                            modifier = Modifier.weight(1f)
                        )
                        ScoreChip(
                            label = "SIM 2 (${sim2.carrierName})",
                            score = verdict.sim2Score.roundToInt(),
                            accent = telemetryColors.good,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "الفاصل الزمني بين الاختبارين: ${verdict.timeDeltaSeconds} ثانية" +
                            (verdict.locationDeltaMeters?.let { " • فرق المسافة: ${it.roundToInt()} م" } ?: ""),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "المقارنة التفصيلية وجهاً لوجه",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            HeadToHeadMetricRow(
                title = "سرعة التنزيل (Download)",
                sim1Value = sim1.downloadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                sim2Value = sim2.downloadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                sim1Ratio = computeRelativeBarRatio(sim1.downloadMbps, sim2.downloadMbps),
                sim2Ratio = computeRelativeBarRatio(sim2.downloadMbps, sim1.downloadMbps),
                winner = verdict.downloadWinner
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))

            HeadToHeadMetricRow(
                title = "سرعة الرفع (Upload)",
                sim1Value = sim1.uploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                sim2Value = sim2.uploadMbps?.let { formatSpeedValue(it, useMbps) } ?: "--",
                sim1Ratio = computeRelativeBarRatio(sim1.uploadMbps, sim2.uploadMbps),
                sim2Ratio = computeRelativeBarRatio(sim2.uploadMbps, sim1.uploadMbps),
                winner = verdict.uploadWinner
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))

            val invPing1 = sim1.pingMs?.let { 1000.0 / it.coerceAtLeast(1.0) }
            val invPing2 = sim2.pingMs?.let { 1000.0 / it.coerceAtLeast(1.0) }
            HeadToHeadMetricRow(
                title = "زمن الاستجابة (Ping — الأقل أفضل)",
                sim1Value = sim1.pingMs?.let { "${it.roundToInt()} ms" } ?: "--",
                sim2Value = sim2.pingMs?.let { "${it.roundToInt()} ms" } ?: "--",
                sim1Ratio = computeRelativeBarRatio(invPing1, invPing2),
                sim2Ratio = computeRelativeBarRatio(invPing2, invPing1),
                winner = verdict.latencyWinner
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))

            val cov1 = SimComparisonEvaluator.computeCoverageScore(sim1)
            val cov2 = SimComparisonEvaluator.computeCoverageScore(sim2)
            HeadToHeadMetricRow(
                title = "التغطية والجودة (RSRP/dBm & SINR)",
                sim1Value = (sim1.rsrpDbm ?: sim1.signalDbm)?.let { "$it dBm" } ?: "--",
                sim2Value = (sim2.rsrpDbm ?: sim2.signalDbm)?.let { "$it dBm" } ?: "--",
                sim1Ratio = cov1?.toFloat() ?: 0f,
                sim2Ratio = cov2?.toFloat() ?: 0f,
                winner = verdict.coverageWinner
            )
        }
    }
}

@Composable
private fun ScoreChip(
    label: String,
    score: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$score / 100",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun HeadToHeadMetricRow(
    title: String,
    sim1Value: String,
    sim2Value: String,
    sim1Ratio: Float,
    sim2Ratio: Float,
    winner: SimWinnerSlot
) {
    val telemetryColors = LocalTelemetryColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            val badgeText = when (winner) {
                SimWinnerSlot.SIM_1 -> "الأفضل: SIM 1"
                SimWinnerSlot.SIM_2 -> "الأفضل: SIM 2"
                SimWinnerSlot.TIE -> "متقارب"
            }
            val badgeColor = when (winner) {
                SimWinnerSlot.SIM_1 -> telemetryColors.excellent
                SimWinnerSlot.SIM_2 -> telemetryColors.good
                SimWinnerSlot.TIE -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeColor
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("SIM 1", style = MaterialTheme.typography.labelSmall, color = telemetryColors.excellent)
                    Text(
                        text = sim1Value,
                        style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(sim1Ratio.coerceIn(0f, 1f))
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(telemetryColors.excellent)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("SIM 2", style = MaterialTheme.typography.labelSmall, color = telemetryColors.good)
                    Text(
                        text = sim2Value,
                        style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(sim2Ratio.coerceIn(0f, 1f))
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(telemetryColors.good)
                    )
                }
            }
        }
    }
}

private fun computeRelativeBarRatio(value: Double?, other: Double?): Float {
    if (value == null) return 0f
    val maxVal = maxOf(value, other ?: value, 0.001)
    return (value / maxVal).toFloat().coerceIn(0.06f, 1f)
}
