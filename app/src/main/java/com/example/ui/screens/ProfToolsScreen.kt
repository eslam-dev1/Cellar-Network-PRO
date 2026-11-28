package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.theme.JetBrainsMonoFontFamily
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.NetworkUiState
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.theme.LocalTelemetryColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SimRfProfile(val id: String, val arabicName: String) {
    EXCELLENT_5G("ex_5g", "5G CA ممتاز"),
    LOW_SINR("low_sinr", "إشارة ضعيفة / Low SINR"),
    HANDOVER_DROP("handover_drop", "تذبذب الأبراج Handover"),
    HEAVY_BUFFERbloat("bufferbloat", "تضخم المخازن Bufferbloat")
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

@Composable
fun ProfToolsScreen(
    state: NetworkUiState,
    onOpenSimComparison: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetryColors = LocalTelemetryColors.current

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
    val sinrHistory = remember { mutableListOf<Float>() }
    val rsrpHistory = remember { mutableListOf<Int>() }

    // Advanced speed test simulation states (TCP Handshake, Slow Start, Congestion)
    var advTestStage by remember { mutableStateOf("جاهز للاختبار") }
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
        advTestStage = "مرحلة 1: مصافحة TCP (TCP Handshake)"

        CoroutineScope(Dispatchers.Main).launch {
            for (p in 1..20) {
                delay(50L)
                advTestProgress = p / 100f
                advTcpHandshakeMs = (10f + (Math.random() * 6f)).toFloat()
            }

            advTestStage = "مرحلة 2: البداية البطيئة (TCP Slow Start Window)"
            for (p in 21..50) {
                delay(60L)
                advTestProgress = p / 100f
                val curSpeed = ((p - 20) * 4f).coerceAtMost(60f)
                advDownloadMbps = curSpeed
                advThroughputHistory.add(curSpeed)
            }

            advTestStage = "مرحلة 3: تجنب الازدحام والسرعة القصوى (Congestion & Peak Throughput)"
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

            advTestStage = "اكتمل الاختبار بنجاح (TCP Flow Completed)"
            isRunningAdvTest = false
            onShowMessage("اكتمل اختبار السرعة المتقدم بنجاح - تنزيل: ${String.format(Locale.US, "%.1f", advDownloadMbps)} Mbps")
        }
    }

    var eventLogs = remember {
        mutableListOf(
            RfEventLogEntry(System.currentTimeMillis() - 25000, "بدء جلسة الراديو", "اتصال مستقر على الخلية PCI #284"),
            RfEventLogEntry(System.currentTimeMillis() - 10000, "تثبيت النطاق الأساسي", "تم قفل PCC على نطاق n78 (3500MHz) مع CA")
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
    LaunchedEffect(selectedProfile, lockedPci) {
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
                            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), "انتقال برج (Handover)", "تم التحويل إلى PCI #${target.pci} بـ RSRP $rsrp dBm", true))
                            if (eventLogs.size > 20) eventLogs.removeLast()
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
        eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), "إعادة تشغيل القياس", "تمت تهيئة سجلات الراديو والعدادات اللحظية"))
        onShowMessage("تمت إعادة تشغيل القياس اللحظي بنجاح")
    }

    fun toggleCellLock(cell: SimNeighborCell) {
        if (lockedPci == cell.pci) {
            lockedPci = null
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), "إلغاء قفل البرج", "العودة للتبديل التلقائي للأبراج (Auto Network Selection)"))
            onShowMessage("تم تفعيل التبديل التلقائي للأبراج")
        } else {
            lockedPci = cell.pci
            handoverCount++
            rsrp = cell.baseRsrp
            sinr = cell.baseSinr
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), "قفل يدوي على البرج", "تم قفل الاتصال على PCI #${cell.pci} (${cell.band}) بـ RSRP ${cell.baseRsrp} dBm", true))
            onShowMessage("تم قفل الاتصال على البرج PCI #${cell.pci} بنجاح (محاكاة)")
        }
    }

    fun resetToAutoSelection() {
        lockedPci = null
        eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), "اختيار تلقائي للأبراج", "تم ضبط اختيار البرج على الوضع التلقائي للنظام"))
        onShowMessage("تمت استعادة الوضع التلقائي لاختيار الأبراج")
    }

    fun openOpenCellId() {
        val lat = state.currentLocation?.latitude ?: 24.7136
        val lon = state.currentLocation?.longitude ?: 46.6753
        val url = "https://www.opencellid.org/#zoom=16&lat=$lat&lon=$lon"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            onShowMessage("تعذر فتح المتصفح؛ يمكنك البحث يدوياً في OpenCelliD عن Cell ID: ${activeCell.cellId}")
        }
    }

    fun runBufferbloatTest() {
        isRunningBufferTest = true
        onShowMessage("بدء فحص تضخم المخازن (Bufferbloat) تحت الضغط...")
        CoroutineScope(Dispatchers.Main).launch {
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
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), "اختبار Bufferbloat", "النتيجة: $bufferbloatGrade (Loaded: ${bufferbloatLoadedPing}ms)"))
            onShowMessage("اكتمل اختبار Bufferbloat بنجاح - التقدير: $bufferbloatGrade")
        }
    }

    val reportText = buildString {
        appendLine("=== تقرير أدوات المحترفين (Deep RF & Modem Diagnostics) ===")
        appendLine("الوقت: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine("سيناريو المحاكاة النشط: ${selectedProfile.arabicName}")
        appendLine("حالة قفل البرج: ${if (lockedPci != null) "مقفل على PCI #$lockedPci" else "تلقائي (Auto Selection)"}")
        appendLine()
        appendLine("--- قراءات مؤشرات RF اللحظية ---")
        appendLine(" - RSRP: $rsrp dBm")
        appendLine(" - RSRQ: $rsrq dB")
        appendLine(" - SINR: $sinr dB")
        appendLine(" - RSSI: $rssi dBm")
        appendLine()
        appendLine("--- بيانات الخلية النشطة (Serving Cell) ---")
        appendLine(" - مشغل الشبكة: ${state.telemetry.carrierName.ifBlank { "STC / Telecom" }}")
        appendLine(" - MCC: 420 | MNC: 01")
        appendLine(" - TAC: 41920 (Tracking Area Code)")
        appendLine(" - PCI: ${activeCell.pci}")
        appendLine(" - Cell ID (ECI/NCI): ${activeCell.cellId}")
        appendLine(" - نوع الاتصال: ${activeCell.tech} • ${activeCell.band}")
        appendLine(" - التردد والقناة (ARFCN): ${activeCell.arfcn}")
        appendLine(" - النطاق التقريبي: ~${activeCell.approxDistanceMeters} متر (تقديري عبر RSRP)")
        appendLine()
        appendLine("--- سجل التبديل والسقوط (Handovers & Drops) ---")
        appendLine(" - عدد تنقلات الأبراج: $handoverCount")
        appendLine(" - مرات الهبوط لـ 4G: $nrFallbacks")
        appendLine()
        appendLine("--- نتائج اختبار Bufferbloat ---")
        appendLine(" - التقدير: $bufferbloatGrade")
        appendLine(" - Idle Ping: ${bufferbloatIdlePing} ms")
        appendLine(" - Loaded Ping: ${bufferbloatLoadedPing} ms")
        appendLine()
        appendLine("--- سجل أحداث الشبكة الأخيرة ---")
        eventLogs.take(10).forEach { log ->
            appendLine(" [${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestampMillis))}] ${log.title}: ${log.detail}")
        }
    }

    if (isExportDialogVisible) {
        AlertDialog(
            onDismissRequest = { isExportDialogVisible = false },
            title = { Text("تصدير تقرير التشخيص الاحترافي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختر صيغة التصدير المناسبة لمشاركة أو حفظ البيانات الشاملة:")
                    Button(
                        onClick = {
                            isExportDialogVisible = false
                            val exporter = com.example.data.network.NetworkExportManager(context)
                            val file = exporter.exportDiagnosticLogsToCsv(state.diagnosticLogs)
                            if (file != null) exporter.shareFile(file, "تصدير تقرير Prof Tools (CSV)")
                            onShowMessage("تم تصدير تقرير CSV بنجاح")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تصدير بصيغة CSV")
                    }
                    OutlinedButton(
                        onClick = {
                            isExportDialogVisible = false
                            val file = File(context.cacheDir, "prof_tools_report_${System.currentTimeMillis()}.json")
                            file.writeText(reportText)
                            val exporter = com.example.data.network.NetworkExportManager(context)
                            exporter.shareFile(file, "تصدير تقرير Prof Tools (JSON)")
                            onShowMessage("تم تصدير تقرير JSON بنجاح")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تصدير بصيغة JSON")
                    }
                    OutlinedButton(
                        onClick = {
                            isExportDialogVisible = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Prof Tools Report", reportText)
                            clipboard.setPrimaryClip(clip)
                            onShowMessage("تم نسخ التقرير الشامل للحافظة بنجاح")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("نسخ ملخص نصي شامل (Copy)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { isExportDialogVisible = false }) {
                    Text("إغلاق")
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
                                text = "محاكي سيناريوهات الراديو والتشخيص",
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
                            Text("تصدير تقرير", fontSize = 11.sp)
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
                        Text("فتح شاشة مقارنة الشريحتين (Dual-SIM Benchmark)")
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "اختر سيناريو الاتصالات لتقييم سلوك الشريحة والمودم تحت ظروف مختلفة:",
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
                                label = { Text(profile.arabicName, maxLines = 1, fontSize = 11.sp) },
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
                        Text("إعادة تشغيل القياس اللحظي")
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
                rsrp >= -85 -> "ممتاز"
                rsrp >= -100 -> "جيد"
                rsrp >= -110 -> "متوسط"
                else -> "ضعيف"
            }
            val sinrColor = when {
                sinr >= 15f -> telemetryColors.excellent
                sinr >= 8f -> telemetryColors.good
                sinr >= 0f -> telemetryColors.fair
                else -> telemetryColors.poor
            }
            val sinrLabel = when {
                sinr >= 15f -> "ممتاز"
                sinr >= 8f -> "جيد"
                sinr >= 0f -> "متوسط"
                else -> "ضعيف"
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
                                text = "مؤشرات الإشارة الحية (Live RF Metrics)",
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
                        TelemetryKeyValueRow("RSRP (قوة الإشارة)", "$rsrp dBm ($rsrpLabel)", rsrpColor, true)
                        TelemetryKeyValueRow("RSRQ (جودة الإشارة)", "$rsrq dB", MaterialTheme.colorScheme.onSurface, true)
                        TelemetryKeyValueRow("SINR (نسبة الضوضاء)", "${"%.1f".format(sinr)} dB ($sinrLabel)", sinrColor, true)
                        TelemetryKeyValueRow("RSSI (إجمالي الاستقبال)", "$rssi dBm", MaterialTheme.colorScheme.onSurface, true)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مخطط تذبذب RSRP و SINR اللحظي (Live Sparkline)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

                            // 1. Draw SINR Line (Cyan)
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

                            // 2. Draw RSRP Line (Amber)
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CellTower, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "الخلايا القريبة وقفل البرج (Cell & Tower Lock)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        if (lockedPci != null) {
                            AssistChip(
                                onClick = ::resetToAutoSelection,
                                label = { Text("إلغاء القفل (Auto)", fontSize = 11.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.primary)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "الخلية النشطة حالياً (Serving Cell):",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    TelemetryKeyValueRow("معرف المشغل (MCC / MNC)", "420 / 01 (${state.telemetry.carrierName.ifBlank { "Telecom" }})", isMonoValue = true)
                    TelemetryKeyValueRow("معرف المنطقة (TAC)", "41920 (Tracking Area Code)", isMonoValue = true)
                    TelemetryKeyValueRow("معرف الخلية (PCI)", "${activeCell.pci} (Physical Cell ID)", isMonoValue = true)
                    TelemetryKeyValueRow("معرف البرج العالمي (ECI / NCI)", "${activeCell.cellId}", telemetryColors.excellent, true)
                    TelemetryKeyValueRow("نوع الاتصال والتردد", "${activeCell.tech} • ${activeCell.band}", isMonoValue = false)
                    TelemetryKeyValueRow("قناة التردد (ARFCN)", "${activeCell.arfcn}", isMonoValue = true)
                    TelemetryKeyValueRow(
                        label = "المسافة والنطاق التقريبي للبرج",
                        value = "~${activeCell.approxDistanceMeters} متر (تقديري)",
                        valueColor = telemetryColors.good,
                        isMonoValue = false
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "تنويه: موقع ونطاق البرج تقريبي ومحسوب عبر المودم وليس إحداثيات رسمية من المشغل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = ::openOpenCellId,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_opencellid_btn")
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("البحث عن البرج على OpenCelliD")
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "قائمة الخلايا المجاورة (Neighbor Cells):",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        TextButton(onClick = ::resetToAutoSelection) {
                            Text("تلقائي (Auto)")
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
                                                text = if (isLocked) "مقفل ونشط" else "الخلية النشطة حالياً",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isLocked) MaterialTheme.colorScheme.primary else telemetryColors.excellent
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${cell.tech} • ${cell.band} | RSRP: ${cell.baseRsrp} dBm | ~${cell.approxDistanceMeters}م",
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
                                    Text(if (isLocked) "إلغاء القفل" else "تبديل / قفل")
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
                            text = "ملاحظة فنية: إجبار الهاتف وقفل المودم على برج محدد في الأجهزة الحقيقية يتطلب مودم مخصص بصلاحيات روت/مودم نظام (Qualcomm QXDM / MediaTek Engineer Mode) وقد يسبب انقطاعاً مؤقتاً للخدمة.",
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
                            text = "مراقب التبديل والسقوط (Handover & Drop Tracker)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            TelemetryKeyValueRow("عدد تنقلات الأبراج", "$handoverCount Handovers", if (handoverCount > 5) telemetryColors.poor else telemetryColors.excellent, true)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            TelemetryKeyValueRow("هبوط 5G إلى 4G", "$nrFallbacks Fallbacks", if (nrFallbacks > 0) telemetryColors.fair else telemetryColors.excellent, true)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "سجل الأحداث وتغيرات الخلايا الحية:",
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
                                text = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestampMillis)),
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "اختبار تضخم المخازن (Bufferbloat)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "التقدير: $bufferbloatGrade",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = gradeColor
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "يقيس ارتفاع زمن الاستجابة (Latency) أثناء تحميل ورفع البيانات بالحد الأقصى للاتصال، لتقييم كفاءة طوابير الانتظار في المودم والبرج.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    TelemetryKeyValueRow("زمن الاستجابة الخامل (Idle Ping)", "${bufferbloatIdlePing} ms", telemetryColors.excellent, true)
                    TelemetryKeyValueRow("زمن الاستجابة تحت الحمل (Loaded Ping)", "${bufferbloatLoadedPing} ms", gradeColor, true)

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = ::runBufferbloatTest,
                        enabled = !isRunningBufferTest,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_bufferbloat_btn")
                    ) {
                        Text(if (isRunningBufferTest) "جاري اختبار تضخم المخازن..." else "بدء اختبار Bufferbloat تحت الضغط")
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "محاكي اختبار السرعة المتقدم (TCP & Congestion)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "يستعرض مراحل الاتصال الحقيقية: مصافحة TCP، نمو النافذة الأسي (Slow Start)، وخوارزميات تجنب الازدحام (Congestion Avoidance).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = advTestStage,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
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
                        TelemetryKeyValueRow("زمن المصافحة (TCP Handshake)", "${String.format(Locale.US, "%.1f", advTcpHandshakeMs)} ms", telemetryColors.excellent, true)
                        TelemetryKeyValueRow("سرعة التنزيل (Download)", "${String.format(Locale.US, "%.1f", advDownloadMbps)} Mbps", telemetryColors.download, true)
                        TelemetryKeyValueRow("سرعة الرفع (Upload)", "${String.format(Locale.US, "%.1f", advUploadMbps)} Mbps", telemetryColors.upload, true)
                        TelemetryKeyValueRow("حالة النافذة (TCP Window)", if (isRunningAdvTest) "نشط (Active)" else "خامل (Idle)", MaterialTheme.colorScheme.onSurface, false)
                    }

                    if (advThroughputHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "مخطط تدفق البيانات اللحظي عبر مراحل الاختبار:",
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
                        Text(if (isRunningAdvTest) "جاري تشغيل الاختبار المتقدم..." else "بدء اختبار السرعة المتقدم (TCP Flow Test)")
                    }
                }
            }
        }
    }
}

