package com.cellzing.networktools.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.R
import com.cellzing.networktools.di.AppContainer
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.components.TelemetryKeyValueRow
import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.util.DateTimeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class SimRfProfile(val id: String) {
    EXCELLENT_5G("ex_5g"),
    LOW_SINR("low_sinr"),
    HANDOVER_DROP("handover_drop"),
    HEAVY_BUFFERbloat("bufferbloat");

    fun localizedLabel(s: AppStrings): String = when (this) {
        EXCELLENT_5G -> s.ptSimEx5g
        LOW_SINR -> s.ptSimLowSinr
        HANDOVER_DROP -> s.ptSimHandover
        HEAVY_BUFFERbloat -> s.ptSimBufferbloat
    }
}

enum class AdvTestStage(@StringRes val labelRes: Int) {
    READY(R.string.pt_stage_ready),
    HANDSHAKE(R.string.pt_stage_handshake),
    SLOW_START(R.string.pt_stage_slow_start),
    CONGESTION(R.string.pt_stage_congestion),
    DONE(R.string.pt_stage_done)
}

data class RfEventLogEntry(
    val timestampMillis: Long,
    val title: String,
    val detail: String,
    val isAlert: Boolean = false
)

data class SimNeighborCell(
    val pci: Int,
    val cellId: Long,
    val tech: String,
    val band: String,
    val arfcn: Int,
    val baseRsrp: Int,
    val baseSinr: Float,
    val approxDistanceMeters: Int
)

private fun localizedRfEventPair(lang: String, key: String, extra: String = ""): Pair<String, String> {
    return when (key) {
        "init_session" -> when (lang) {
            "ar" -> "بدء جلسة الراديو" to "اتصال مستقر على الخلية PCI #284"
            "zh" -> "射频会话启动" to "已在 PCI #284 小区稳定连接"
            "ru" -> "Запуск RF-сессии" to "Стабильное подключение к соте PCI #284"
            else -> "Radio Session Started" to "Stable connection on cell PCI #284"
        }
        "init_pcc" -> when (lang) {
            "ar" -> "تثبيت النطاق الأساسي" to "تم قفل PCC على نطاق n78 (3500MHz) مع CA"
            "zh" -> "主载波频段锁定" to "PCC 已锁定至 n78 (3500MHz) 载波聚合"
            "ru" -> "Фиксация основной несущей" to "PCC зафиксирован на n78 (3500MHz) с CA"
            else -> "Primary Carrier Locked" to "PCC anchored on n78 (3500MHz) with CA"
        }
        "handover" -> when (lang) {
            "ar" -> "انتقال برج (Handover)" to "تم التحويل إلى $extra"
            "zh" -> "基站切换 (Handover)" to "已切换至 $extra"
            "ru" -> "Хэндовер соты (Handover)" to "Переключено на $extra"
            else -> "Cell Handover" to "Switched to $extra"
        }
        "restart" -> when (lang) {
            "ar" -> "إعادة تشغيل القياس" to "تمت تهيئة سجلات الراديو والعدادات اللحظية"
            "zh" -> "重启实时测量" to "已重置射频日志与实时计数器"
            "ru" -> "Перезапуск измерений" to "Журнал RF и счетчики сброшены"
            else -> "Measurement Restarted" to "Radio logs and live counters reset"
        }
        "unlock" -> when (lang) {
            "ar" -> "إلغاء قفل البرج" to "العودة للتبديل التلقائي للأبراج"
            "zh" -> "解除基站锁定" to "已恢复自动基站选择"
            "ru" -> "Блокировка снята" to "Восстановлен автоматический выбор соты"
            else -> "Tower Lock Released" to "Returned to automatic cell selection"
        }
        "lock" -> when (lang) {
            "ar" -> "قفل يدوي على البرج" to extra
            "zh" -> "手动锁定基站" to extra
            "ru" -> "Ручная фиксация соты" to extra
            else -> "Manual Cell Lock" to extra
        }
        "auto" -> when (lang) {
            "ar" -> "اختيار تلقائي للأبراج" to "تم ضبط اختيار البرج على الوضع التلقائي"
            "zh" -> "自动基站选择" to "系统基站选择已设为自动模式"
            "ru" -> "Автовыбор соты" to "Выбор соты установлен в автоматический режим"
            else -> "Auto Cell Selection" to "Tower selection set to system automatic"
        }
        else -> "Bufferbloat" to extra
    }
}

@Composable
fun ProfToolsScreen(
    state: NetworkUiState,
    onOpenSimComparison: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val context = LocalContext.current
    val telemetryColors = LocalTelemetryColors.current

    val coroutineScope = rememberCoroutineScope()
    var selectedProfile by remember { mutableStateOf(SimRfProfile.EXCELLENT_5G) }
    var isExportDialogVisible by remember { mutableStateOf(false) }

    // Dynamic RF parameters
    var rsrp by remember { mutableIntStateOf(-82) }
    var rsrq by remember { mutableIntStateOf(-9) }
    var sinr by remember { mutableFloatStateOf(22.5f) }
    var rssi by remember { mutableIntStateOf(-65) }

    // Tower & Cell Lock state
    val availableCells = remember {
        listOf(
            SimNeighborCell(
                pci = 284,
                cellId = 134217740L,
                tech = "5G NR NSA",
                band = "n78 (3500MHz)",
                arfcn = 632640,
                baseRsrp = -82,
                baseSinr = 22.5f,
                approxDistanceMeters = 380
            ),
            SimNeighborCell(
                pci = 342,
                cellId = 134217751L,
                tech = "5G NR SA",
                band = "n41 (2500MHz)",
                arfcn = 512000,
                baseRsrp = -95,
                baseSinr = 11.0f,
                approxDistanceMeters = 720
            ),
            SimNeighborCell(
                pci = 118,
                cellId = 50284210L,
                tech = "LTE Advanced",
                band = "B3 (1800MHz)",
                arfcn = 1650,
                baseRsrp = -88,
                baseSinr = 14.5f,
                approxDistanceMeters = 540
            ),
            SimNeighborCell(
                pci = 405,
                cellId = 50284225L,
                tech = "LTE",
                band = "B20 (800MHz)",
                arfcn = 6300,
                baseRsrp = -104,
                baseSinr = 2.0f,
                approxDistanceMeters = 1350
            )
        )
    }

    var lockedPci by remember { mutableStateOf<Int?>(null) }
    val activeCell = availableCells.firstOrNull { it.pci == (lockedPci ?: 284) } ?: availableCells[0]

    // Handover & Fallback counters
    var handoverCount by remember { mutableIntStateOf(0) }
    var nrFallbacks by remember { mutableIntStateOf(0) }

    // Bufferbloat testing
    var bufferbloatIdlePing by remember { mutableFloatStateOf(14.2f) }
    var bufferbloatLoadedPing by remember { mutableFloatStateOf(28.5f) }
    var bufferbloatGrade by remember { mutableStateOf("A") }
    var isRunningBufferTest by remember { mutableStateOf(false) }

    // Dual sparkline histories
    val sinrHistory = remember { mutableStateListOf<Float>() }
    val rsrpHistory = remember { mutableStateListOf<Int>() }

    // Advanced speed test simulation states (TCP Handshake, Slow Start, Congestion)
    var advTestStage by remember { mutableStateOf(AdvTestStage.READY) }
    var advTestProgress by remember { mutableFloatStateOf(0f) }
    var advDownloadMbps by remember { mutableFloatStateOf(0f) }
    var advUploadMbps by remember { mutableFloatStateOf(0f) }
    var advTcpHandshakeMs by remember { mutableFloatStateOf(0f) }
    var isRunningAdvTest by remember { mutableStateOf(false) }
    val advThroughputHistory = remember { mutableStateListOf<Float>() }

    fun runAdvancedSpeedTest() {
        isRunningAdvTest = true
        advThroughputHistory.clear()
        advTestProgress = 0f
        advDownloadMbps = 0f
        advUploadMbps = 0f
        advTcpHandshakeMs = 0f
        advTestStage = AdvTestStage.HANDSHAKE

        coroutineScope.launch {
            for (p in 1..20) {
                delay(50L)
                advTestProgress = p / 100f
                advTcpHandshakeMs = (10f + (Math.random() * 6f)).toFloat()
            }

            advTestStage = AdvTestStage.SLOW_START
            for (p in 21..50) {
                delay(60L)
                advTestProgress = p / 100f
                val curSpeed = ((p - 20) * 4f).coerceAtMost(60f)
                advDownloadMbps = curSpeed
                advThroughputHistory.add(curSpeed)
            }

            advTestStage = AdvTestStage.CONGESTION
            val peakDl = when (selectedProfile) {
                SimRfProfile.EXCELLENT_5G -> 450.0f
                SimRfProfile.LOW_SINR -> 16.5f
                SimRfProfile.HANDOVER_DROP -> 82.0f
                SimRfProfile.HEAVY_BUFFERbloat -> 155.0f
            }
            val peakUl = peakDl * 0.38f

            for (p in 51..100) {
                delay(50L)
                advTestProgress = p / 100f
                val jitter = (Math.random() * 20f - 10f).toFloat()
                val dl = (peakDl * ((p - 50) / 50f) + jitter).coerceIn(5f, peakDl)
                advDownloadMbps = dl
                advUploadMbps = (dl * 0.38f).coerceIn(2f, peakUl)
                advThroughputHistory.add(dl)
                if (advThroughputHistory.size > 25) advThroughputHistory.removeAt(0)
            }

            advTestStage = AdvTestStage.DONE
            isRunningAdvTest = false
            val doneLabel = context.getString(R.string.pt_stage_done)
            val downLabel = context.getString(R.string.pt_tcp_down_label)
            onShowMessage("$doneLabel — $downLabel: ${String.format(Locale.US, "%.1f", advDownloadMbps)} Mbps")
        }
    }

    val eventLogs = remember(s.langCode) {
        val (t1, d1) = localizedRfEventPair(s.langCode, "init_session")
        val (t2, d2) = localizedRfEventPair(s.langCode, "init_pcc")
        mutableStateListOf(
            RfEventLogEntry(System.currentTimeMillis() - 25000, t1, d1),
            RfEventLogEntry(System.currentTimeMillis() - 10000, t2, d2)
        )
    }

    // Initialize or adjust profile
    LaunchedEffect(selectedProfile, lockedPci) {
        sinrHistory.clear()
        rsrpHistory.clear()

        if (lockedPci != null) {
            val cell = availableCells.firstOrNull { it.pci == lockedPci } ?: availableCells[0]
            rsrp = cell.baseRsrp
            sinr = cell.baseSinr
            rsrq = -11
            rssi = rsrp + 20
        } else {
            when (selectedProfile) {
                SimRfProfile.EXCELLENT_5G -> {
                    rsrp = -82
                    rsrq = -9
                    sinr = 22.5f
                    rssi = -65
                    handoverCount = 1
                    nrFallbacks = 0
                    bufferbloatIdlePing = 12.0f
                    bufferbloatLoadedPing = 22.0f
                    bufferbloatGrade = "A+"
                }
                SimRfProfile.LOW_SINR -> {
                    rsrp = -114
                    rsrq = -17
                    sinr = -2.5f
                    rssi = -98
                    handoverCount = 3
                    nrFallbacks = 1
                    bufferbloatIdlePing = 45.0f
                    bufferbloatLoadedPing = 140.0f
                    bufferbloatGrade = "C"
                }
                SimRfProfile.HANDOVER_DROP -> {
                    rsrp = -105
                    rsrq = -14
                    sinr = 4.0f
                    rssi = -88
                    handoverCount = 12
                    nrFallbacks = 4
                    bufferbloatIdlePing = 32.0f
                    bufferbloatLoadedPing = 195.0f
                    bufferbloatGrade = "D"
                }
                SimRfProfile.HEAVY_BUFFERbloat -> {
                    rsrp = -92
                    rsrq = -11
                    sinr = 14.0f
                    rssi = -76
                    handoverCount = 2
                    nrFallbacks = 0
                    bufferbloatIdlePing = 18.0f
                    bufferbloatLoadedPing = 340.0f
                    bufferbloatGrade = "F"
                }
            }
        }

        for (i in 0..15) {
            sinrHistory.add(sinr + (Math.random().toFloat() * 1.5f - 0.75f))
            rsrpHistory.add(rsrp + (-2..2).random())
        }
    }

    // Dynamic 2-second telemetry loop
    LaunchedEffect(selectedProfile, lockedPci, s.langCode) {
        while (true) {
            delay(2000L)
            if (lockedPci != null) {
                val targetCell = availableCells.firstOrNull { it.pci == lockedPci } ?: availableCells[0]
                rsrp = targetCell.baseRsrp + (-2..2).random()
                sinr = targetCell.baseSinr + (Math.random().toFloat() * 2f - 1f)
            } else {
                when (selectedProfile) {
                    SimRfProfile.EXCELLENT_5G -> {
                        rsrp = (-85..-80).random()
                        sinr = 20f + Math.random().toFloat() * 5f
                    }
                    SimRfProfile.LOW_SINR -> {
                        rsrp = (-118..-112).random()
                        sinr = -4f + Math.random().toFloat() * 4f
                    }
                    SimRfProfile.HANDOVER_DROP -> {
                        rsrp = (-116..-98).random()
                        sinr = -2f + Math.random().toFloat() * 10f
                        if ((0..3).random() == 0) {
                            handoverCount++
                            val target = if (rsrp < -108) availableCells[2] else availableCells[1]
                            val (title, detail) = localizedRfEventPair(
                                s.langCode,
                                "handover",
                                "PCI #${target.pci} ($rsrp dBm)"
                            )
                            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail, true))
                            if (eventLogs.size > 20) eventLogs.removeAt(eventLogs.lastIndex)
                        }
                    }
                    SimRfProfile.HEAVY_BUFFERbloat -> {
                        rsrp = (-95..-90).random()
                        sinr = 12f + Math.random().toFloat() * 4f
                    }
                }
            }
            sinrHistory.add(sinr)
            rsrpHistory.add(rsrp)
            if (sinrHistory.size > 20) sinrHistory.removeAt(0)
            if (rsrpHistory.size > 20) rsrpHistory.removeAt(0)
        }
    }

    fun restartLiveMeasurement() {
        sinrHistory.clear()
        rsrpHistory.clear()
        for (i in 0..15) {
            sinrHistory.add(sinr + (Math.random().toFloat() * 2f - 1f))
            rsrpHistory.add(rsrp + (-2..2).random())
        }
        val (title, detail) = localizedRfEventPair(s.langCode, "restart")
        eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail))
        onShowMessage(s.ptRestartSuccessMsg)
    }

    fun toggleCellLock(cell: SimNeighborCell) {
        if (lockedPci == cell.pci) {
            lockedPci = null
            val (title, detail) = localizedRfEventPair(s.langCode, "unlock")
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail))
            onShowMessage(s.ptAutoSelectMsg)
        } else {
            lockedPci = cell.pci
            handoverCount++
            rsrp = cell.baseRsrp
            sinr = cell.baseSinr
            val (title, detail) = localizedRfEventPair(
                s.langCode,
                "lock",
                "PCI #${cell.pci} (${cell.band}) • ${cell.baseRsrp} dBm"
            )
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail, true))
            onShowMessage("${s.ptLockedCellMsgPrefix} PCI #${cell.pci}")
        }
    }

    fun resetToAutoSelection() {
        lockedPci = null
        val (title, detail) = localizedRfEventPair(s.langCode, "auto")
        eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail))
        onShowMessage(s.ptAutoRestoredMsg)
    }

    fun openOpenCellId() {
        val lat = state.currentLocation?.latitude ?: 24.7136
        val lon = state.currentLocation?.longitude ?: 46.6753
        val url = "https://www.opencellid.org/#zoom=16&lat=$lat&lon=$lon"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            onShowMessage("${s.ptBrowserFailedMsg} ${activeCell.cellId}")
        }
    }

    fun runBufferbloatTest() {
        isRunningBufferTest = true
        onShowMessage(s.ptBufferStartMsg)
        coroutineScope.launch {
            delay(2500L)
            when (selectedProfile) {
                SimRfProfile.EXCELLENT_5G -> {
                    bufferbloatIdlePing = 11.5f
                    bufferbloatLoadedPing = 24.0f
                    bufferbloatGrade = "A+"
                }
                SimRfProfile.LOW_SINR -> {
                    bufferbloatIdlePing = 42.0f
                    bufferbloatLoadedPing = 185.0f
                    bufferbloatGrade = "C"
                }
                SimRfProfile.HANDOVER_DROP -> {
                    bufferbloatIdlePing = 35.0f
                    bufferbloatLoadedPing = 220.0f
                    bufferbloatGrade = "D"
                }
                SimRfProfile.HEAVY_BUFFERbloat -> {
                    bufferbloatIdlePing = 19.0f
                    bufferbloatLoadedPing = 410.0f
                    bufferbloatGrade = "F"
                }
            }
            isRunningBufferTest = false
            eventLogs.add(
                0,
                RfEventLogEntry(
                    System.currentTimeMillis(),
                    "Bufferbloat",
                    "${s.ptGradePrefix} $bufferbloatGrade (Loaded: ${bufferbloatLoadedPing}ms)"
                )
            )
            onShowMessage("${s.ptBufferDoneMsgPrefix} $bufferbloatGrade")
        }
    }

    val exporter = remember(context) { AppContainer.getInstance(context).exportManager }

    fun currentReportPayload(): ProfToolsReportPayload = ProfToolsReportPayload(
        profileLabel = selectedProfile.localizedLabel(s),
        lockedPci = lockedPci,
        rsrpDbm = rsrp,
        rsrqDb = rsrq.toFloat(),
        sinrDb = sinr,
        rssiDbm = rssi,
        carrierName = state.telemetry.carrierName,
        activeCell = activeCell,
        handoverCount = handoverCount,
        nrFallbacks = nrFallbacks,
        bufferbloatGrade = bufferbloatGrade,
        bufferbloatIdlePingMs = bufferbloatIdlePing,
        bufferbloatLoadedPingMs = bufferbloatLoadedPing,
        recentEvents = eventLogs.toList()
    )

    if (isExportDialogVisible) {
        AlertDialog(
            onDismissRequest = { isExportDialogVisible = false },
            title = { Text(s.ptExportTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.ptExportPrompt)
                    Button(
                        onClick = {
                            isExportDialogVisible = false
                            val logsSnapshot = state.diagnosticLogs
                            val title = "${s.ptExportTitle} (CSV)"
                            val doneMsg = s.ptCsvExportedMsg
                            coroutineScope.launch {
                                val file = exporter.exportDiagnosticLogsToCsvAsync(logsSnapshot)
                                if (file != null) {
                                    exporter.shareFile(file, title)
                                }
                                onShowMessage(doneMsg)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text(s.ptExportCsvBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            isExportDialogVisible = false
                            val payload = currentReportPayload()
                            val title = "${s.ptExportTitle} (JSON)"
                            val doneMsg = s.ptJsonExportedMsg
                            coroutineScope.launch {
                                val jsonText = withContext(Dispatchers.Default) {
                                    ProfToolsReportBuilder.buildJsonReport(payload)
                                }
                                val file = exporter.exportTextReportAsync("prof_tools_report", "json", jsonText)
                                if (file != null) {
                                    exporter.shareFile(file, title, "application/json")
                                }
                                onShowMessage(doneMsg)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text(s.ptExportJsonBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            isExportDialogVisible = false
                            val reportText = ProfToolsReportBuilder.buildTextReport(currentReportPayload(), s)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = ClipData.newPlainText("Prof Tools Report", reportText)
                            clipboard?.setPrimaryClip(clip)
                            onShowMessage(s.ptSummaryCopiedMsg)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text(s.ptCopySummaryBtn)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { isExportDialogVisible = false }) {
                    Text(s.close)
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("prof_tools_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Top Control & Simulation Bar
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.profToolsRfProfileTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Button(
                            onClick = { isExportDialogVisible = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("prof_export_btn")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.ptExportReportBtn, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenSimComparison,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("prof_open_sim_comparison_btn")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.pt_open_dual_sim_btn))
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = s.ptScenarioPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SimRfProfile.values().forEach { profile ->
                            FilterChip(
                                selected = selectedProfile == profile,
                                onClick = {
                                    selectedProfile = profile
                                    lockedPci = null
                                },
                                label = { Text(profile.localizedLabel(s), maxLines = 1, fontSize = 11.sp) },
                                modifier = Modifier.testTag("profile_chip_${profile.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = ::restartLiveMeasurement,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("prof_restart_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.ptRestartBtn)
                    }
                }
            }
        }

        // 2. Live RF Metrics Card
        item {
            val rsrpColor = when {
                rsrp >= -85 -> telemetryColors.excellent
                rsrp >= -100 -> telemetryColors.good
                rsrp >= -110 -> telemetryColors.fair
                else -> telemetryColors.poor
            }
            val rsrpLabel = when {
                rsrp >= -85 -> s.qualityExcellent
                rsrp >= -100 -> s.qualityGood
                rsrp >= -110 -> s.qualityFair
                else -> s.qualityPoor
            }
            val sinrColor = when {
                sinr >= 15f -> telemetryColors.excellent
                sinr >= 8f -> telemetryColors.good
                sinr >= 0f -> telemetryColors.fair
                else -> telemetryColors.poor
            }
            val sinrLabel = when {
                sinr >= 15f -> s.qualityExcellent
                sinr >= 8f -> s.qualityGood
                sinr >= 0f -> s.qualityFair
                else -> s.qualityPoor
            }

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Timeline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.ptLiveRfTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TelemetryKeyValueRow(s.ptRsrpLabel, "$rsrp dBm ($rsrpLabel)", rsrpColor, true)
                        TelemetryKeyValueRow(s.ptRsrqLabel, "$rsrq dB", MaterialTheme.colorScheme.onSurface, true)
                        TelemetryKeyValueRow(s.ptSinrLabel, "${"%.1f".format(Locale.US, sinr)} dB ($sinrLabel)", sinrColor, true)
                        TelemetryKeyValueRow(s.ptRssiLabel, "$rssi dBm", MaterialTheme.colorScheme.onSurface, true)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.ptSparklineTitle,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp, 8.dp).padding(1.dp)) {
                                    Canvas(modifier = Modifier.fillMaxSize()) { drawCircle(Color(0xFF38BDF8)) }
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("SINR", fontSize = 10.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp, 8.dp).padding(1.dp)) {
                                    Canvas(modifier = Modifier.fillMaxSize()) { drawCircle(Color(0xFFF59E0B)) }
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("RSRP", fontSize = 10.sp, color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    val surfaceVariantColor = MaterialTheme.colorScheme.outlineVariant
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("prof_sparkline_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            for (i in 0..3) {
                                val y = h * (i / 3f)
                                drawLine(
                                    color = surfaceVariantColor.copy(alpha = 0.4f),
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = 1f
                                )
                            }

                            if (sinrHistory.size > 1) {
                                val pathSinr = Path()
                                val stepX = w / (sinrHistory.size - 1)
                                val maxSinr = 25f
                                val minSinr = -5f
                                val rangeSinr = maxSinr - minSinr

                                sinrHistory.forEachIndexed { index, value ->
                                    val norm = ((value - minSinr) / rangeSinr).coerceIn(0f, 1f)
                                    val x = index * stepX
                                    val y = h - (norm * h)
                                    if (index == 0) pathSinr.moveTo(x, y) else pathSinr.lineTo(x, y)
                                }
                                drawPath(
                                    path = pathSinr,
                                    color = Color(0xFF38BDF8),
                                    style = Stroke(width = 2.5.dp.toPx())
                                )
                            }

                            if (rsrpHistory.size > 1) {
                                val pathRsrp = Path()
                                val stepX = w / (rsrpHistory.size - 1)
                                val maxRsrp = -75f
                                val minRsrp = -125f
                                val rangeRsrp = maxRsrp - minRsrp

                                rsrpHistory.forEachIndexed { index, value ->
                                    val norm = ((value.toFloat() - minRsrp) / rangeRsrp).coerceIn(0f, 1f)
                                    val x = index * stepX
                                    val y = h - (norm * h)
                                    if (index == 0) pathRsrp.moveTo(x, y) else pathRsrp.lineTo(x, y)
                                }
                                drawPath(
                                    path = pathRsrp,
                                    color = Color(0xFFF59E0B),
                                    style = Stroke(width = 2.5.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Cell & Tower Lock Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.CellTower, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.profToolsNeighborLockTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        if (lockedPci != null) {
                            AssistChip(
                                onClick = ::resetToAutoSelection,
                                label = { Text(s.ptUnlockBtn, fontSize = 11.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.primary)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = s.ptServingCellHeader,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    TelemetryKeyValueRow(stringResource(R.string.pt_mcc_mnc_label), "420 / 01 (${state.telemetry.carrierName.ifBlank { "Telecom" }})", isMonoValue = true)
                    TelemetryKeyValueRow(stringResource(R.string.pt_tac_label), "41920", isMonoValue = true)
                    TelemetryKeyValueRow(stringResource(R.string.pt_pci_label), "${activeCell.pci}", isMonoValue = true)
                    TelemetryKeyValueRow(stringResource(R.string.pt_eci_label), "${activeCell.cellId}", telemetryColors.excellent, true)
                    TelemetryKeyValueRow(stringResource(R.string.pt_tech_band_label), "${activeCell.tech} • ${activeCell.band}", isMonoValue = false)
                    TelemetryKeyValueRow(stringResource(R.string.pt_arfcn_label), "${activeCell.arfcn}", isMonoValue = true)
                    TelemetryKeyValueRow(
                        label = s.ptApproxDistanceLabel,
                        value = "~${activeCell.approxDistanceMeters} ${s.metersUnit}",
                        valueColor = telemetryColors.good,
                        isMonoValue = false
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = s.ptApproxDistanceNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = ::openOpenCellId,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_opencellid_btn")
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.ptSearchOpenCellIdBtn)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.profToolsNeighborLockTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = ::resetToAutoSelection) {
                            Text(s.ptAutoModeBtn)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    availableCells.forEach { cell ->
                        val isCurrentActive = activeCell.pci == cell.pci
                        val isLocked = lockedPci == cell.pci
                        Card(
                            shape = MaterialTheme.shapes.small,
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrentActive) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isLocked) MaterialTheme.colorScheme.primary
                                else if (isCurrentActive) telemetryColors.excellent.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "PCI #${cell.pci}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        if (isCurrentActive) {
                                            Text(
                                                text = if (isLocked) s.ptLockedActiveBadge else s.ptActiveCellBadge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isLocked) MaterialTheme.colorScheme.primary else telemetryColors.excellent
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${cell.tech} • ${cell.band} | RSRP: ${cell.baseRsrp} dBm | ~${cell.approxDistanceMeters}${s.metersUnit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { toggleCellLock(cell) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("lock_cell_${cell.pci}")
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isLocked) s.ptUnlockBtn else s.ptLockSwitchBtn)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = s.ptRootNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 4. Handover & Drop Tracker Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = s.ptHandoverTrackerTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val handoverUnit = stringResource(R.string.pt_handover_unit)
                    val fallbackUnit = stringResource(R.string.pt_fallback_unit)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            TelemetryKeyValueRow(
                                s.ptHandoverCountLabel,
                                "$handoverCount $handoverUnit",
                                if (handoverCount > 5) telemetryColors.poor else telemetryColors.excellent,
                                true
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            TelemetryKeyValueRow(
                                s.ptNrFallbackLabel,
                                "$nrFallbacks $fallbackUnit",
                                if (nrFallbacks > 0) telemetryColors.fair else telemetryColors.excellent,
                                true
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = s.ptLiveEventsTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    eventLogs.take(5).forEach { log ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (log.isAlert) telemetryColors.poor else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = log.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = DateTimeFormatters.formatTimeWithSeconds(log.timestampMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 5. Bufferbloat Under Pressure Card
        item {
            val gradeColor = when (bufferbloatGrade) {
                "A+", "A" -> telemetryColors.excellent
                "B" -> telemetryColors.good
                "C" -> telemetryColors.fair
                else -> telemetryColors.poor
            }

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.profToolsBufferbloatTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "${s.ptGradePrefix} $bufferbloatGrade",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = gradeColor
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = s.ptBufferbloatDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    TelemetryKeyValueRow(s.ptIdlePingLabel, "$bufferbloatIdlePing ms", telemetryColors.excellent, true)
                    TelemetryKeyValueRow(s.ptLoadedPingLabel, "$bufferbloatLoadedPing ms", gradeColor, true)

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = ::runBufferbloatTest,
                        enabled = !isRunningBufferTest,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_bufferbloat_btn")
                    ) {
                        Text(if (isRunningBufferTest) s.ptRunningBufferBtn else s.profToolsRunBufferbloatBtn)
                    }
                }
            }
        }

        // 6. Advanced Speed Test Simulator Card (TCP Handshake, Slow Start, Congestion)
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.pt_tcp_sim_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.pt_tcp_sim_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(advTestStage.labelRes),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${(advTestProgress * 100).toInt()}%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { advTestProgress.coerceAtLeast(0.01f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TelemetryKeyValueRow(
                            stringResource(R.string.pt_tcp_handshake_label),
                            "${String.format(Locale.US, "%.1f", advTcpHandshakeMs)} ms",
                            telemetryColors.excellent,
                            true
                        )
                        TelemetryKeyValueRow(
                            stringResource(R.string.pt_tcp_down_label),
                            "${String.format(Locale.US, "%.1f", advDownloadMbps)} Mbps",
                            telemetryColors.download,
                            true
                        )
                        TelemetryKeyValueRow(
                            stringResource(R.string.pt_tcp_up_label),
                            "${String.format(Locale.US, "%.1f", advUploadMbps)} Mbps",
                            telemetryColors.upload,
                            true
                        )
                        TelemetryKeyValueRow(
                            stringResource(R.string.pt_tcp_window_label),
                            stringResource(if (isRunningAdvTest) R.string.pt_tcp_window_active else R.string.pt_tcp_window_idle),
                            MaterialTheme.colorScheme.onSurface,
                            false
                        )
                    }

                    if (advThroughputHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.pt_tcp_chart_title),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(95.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp))
                                .padding(6.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val maxVal = (advThroughputHistory.maxOrNull() ?: 100f).coerceAtLeast(50f)
                                val stepX = w / (advThroughputHistory.size - 1).coerceAtLeast(1)

                                val path = Path()
                                advThroughputHistory.forEachIndexed { index, v ->
                                    val x = index * stepX
                                    val ratio = (v / maxVal).coerceIn(0f, 1f)
                                    val y = h - (ratio * h)
                                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }

                                drawPath(
                                    path = path,
                                    color = telemetryColors.download,
                                    style = Stroke(width = 2.5.dp.toPx())
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = ::runAdvancedSpeedTest,
                        enabled = !isRunningAdvTest,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_adv_speed_test_btn")
                    ) {
                        Text(stringResource(if (isRunningAdvTest) R.string.pt_tcp_btn_running else R.string.pt_tcp_btn_start))
                    }
                }
            }
        }
    }
}
