package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.NetworkUiState
import com.example.ui.components.NocHairlineDivider
import com.example.ui.components.NocHudCard
import com.example.ui.components.NocKpiTile
import com.example.ui.components.NocSectionHeader
import com.example.ui.components.NocStatusPill
import com.example.ui.components.TelemetryKeyValueRow
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.tabularMono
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
    HEAVY_BUFFERbloat("bufferbloat", "تضخم المخازن Bufferbloat");

    fun localizedName(s: AppStrings): String = when (this) {
        EXCELLENT_5G -> s.ptSimEx5g
        LOW_SINR -> s.ptSimLowSinr
        HANDOVER_DROP -> s.ptSimHandover
        HEAVY_BUFFERbloat -> s.ptSimBufferbloat
    }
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
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = appStrings()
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

    val eventLogs = remember(s.langCode) {
        mutableListOf(
            RfEventLogEntry(
                System.currentTimeMillis() - 25000,
                when (s.langCode) {
                    "en" -> "Radio Session Started"
                    "zh" -> "射频会话已启动"
                    "ru" -> "Радиосессия запущена"
                    "hi" -> "रेडियो सत्र प्रारंभ हुआ"
                    "es" -> "Sesión de radio iniciada"
                    "tr" -> "Radyo Oturumu Başlatıldı"
                    "fr" -> "Session radio démarrée"
                    else -> "بدء جلسة الراديو"
                },
                when (s.langCode) {
                    "en" -> "Stable connection on PCI #284"
                    "zh" -> "已稳定连接到小区 PCI #284"
                    "ru" -> "Стабильное соединение на PCI #284"
                    "hi" -> "PCI #284 पर स्थिर कनेक्शन"
                    "es" -> "Conexión estable en PCI #284"
                    "tr" -> "PCI #284 üzerinde kararlı bağlantı"
                    "fr" -> "Connexion stable sur PCI #284"
                    else -> "اتصال مستقر على الخلية PCI #284"
                }
            ),
            RfEventLogEntry(
                System.currentTimeMillis() - 10000,
                when (s.langCode) {
                    "en" -> "Primary Band Anchored"
                    "zh" -> "主频段已锁定"
                    "ru" -> "Основной диапазон закреплён"
                    "hi" -> "प्राथमिक बैंड लॉक किया गया"
                    "es" -> "Banda primaria fijada"
                    "tr" -> "Birincil Bant Sabitlendi"
                    "fr" -> "Bande principale ancrée"
                    else -> "تثبيت النطاق الأساسي"
                },
                when (s.langCode) {
                    "en" -> "PCC anchored on band n78 (3500MHz) with CA"
                    "zh" -> "PCC 已在 n78 (3500MHz) 频段启用载波聚合"
                    "ru" -> "PCC закреплён на диапазоне n78 (3500MHz) с CA"
                    "hi" -> "CA के साथ बैंड n78 (3500MHz) पर PCC एंकर किया गया"
                    "es" -> "PCC anclado en la banda n78 (3500MHz) con CA"
                    "tr" -> "PCC, CA ile n78 (3500MHz) bandına sabitlendi"
                    "fr" -> "PCC ancré sur la bande n78 (3500MHz) avec CA"
                    else -> "تم قفل PCC على نطاق n78 (3500MHz) مع CA"
                }
            )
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
                            val hoTitle = when (s.langCode) {
                                "en" -> "Tower Handover"
                                "zh" -> "基站切换 (Handover)"
                                "ru" -> "Хэндовер соты"
                                "hi" -> "टावर हैंडओवर"
                                "es" -> "Traspaso de torre (Handover)"
                                "tr" -> "Baz İstasyonu Geçişi (Handover)"
                                "fr" -> "Basculement d'antenne (Handover)"
                                else -> "انتقال برج (Handover)"
                            }
                            val hoDetail = when (s.langCode) {
                                "en" -> "Switched to PCI #${target.pci} at RSRP $rsrp dBm"
                                "zh" -> "已切换至 PCI #${target.pci} (RSRP $rsrp dBm)"
                                "ru" -> "Переключено на PCI #${target.pci}, RSRP $rsrp dBm"
                                "hi" -> "RSRP $rsrp dBm पर PCI #${target.pci} पर स्विच किया गया"
                                "es" -> "Cambiado a PCI #${target.pci} con RSRP $rsrp dBm"
                                "tr" -> "RSRP $rsrp dBm ile PCI #${target.pci} hücresine geçildi"
                                "fr" -> "Basculé sur PCI #${target.pci} à RSRP $rsrp dBm"
                                else -> "تم التحويل إلى PCI #${target.pci} بـ RSRP $rsrp dBm"
                            }
                            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), hoTitle, hoDetail, true))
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
        val title = when (s.langCode) {
            "en" -> "Measurement Restarted"
            "zh" -> "测量已重置"
            "ru" -> "Измерение перезапущено"
            "hi" -> "माप पुनः प्रारंभ हुआ"
            "es" -> "Medición reiniciada"
            "tr" -> "Ölçüm Yeniden Başlatıldı"
            "fr" -> "Mesure redémarrée"
            else -> "إعادة تشغيل القياس"
        }
        val detail = when (s.langCode) {
            "en" -> "Radio logs and live counters reinitialized"
            "zh" -> "已重置射频日志与实时计数器"
            "ru" -> "Радиожурналы и счётчики сброшены"
            "hi" -> "रेडियो लॉग और लाइव काउंटर पुनः प्रारंभ किए गए"
            "es" -> "Registros de radio y contadores en vivo reinicializados"
            "tr" -> "Radyo günlükleri ve canlı sayaçlar sıfırlandı"
            "fr" -> "Journaux radio et compteurs en direct réinitialisés"
            else -> "تمت تهيئة سجلات الراديو والعدادات اللحظية"
        }
        eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail))
        onShowMessage(s.ptRestartSuccessMsg)
    }

    fun toggleCellLock(cell: SimNeighborCell) {
        if (lockedPci == cell.pci) {
            lockedPci = null
            val title = when (s.langCode) {
                "en" -> "Tower Unlock"
                "zh" -> "解除基站锁定"
                "ru" -> "Снятие фиксации"
                "hi" -> "टावर अनलॉक"
                "es" -> "Desbloqueo de torre"
                "tr" -> "Kule Kilidini Açma"
                "fr" -> "Déverrouillage de l'antenne"
                else -> "إلغاء قفل البرج"
            }
            val detail = when (s.langCode) {
                "en" -> "Restored automatic network cell selection"
                "zh" -> "已恢复系统自动网络选网模式"
                "ru" -> "Восстановлен автовыбор соты"
                "hi" -> "स्वचालित नेटवर्क सेल चयन बहाल किया गया"
                "es" -> "Se restauró la selección automática de celda de red"
                "tr" -> "Otomatik ağ hücresi seçimi geri yüklendi"
                "fr" -> "Sélection automatique de cellule réseau restaurée"
                else -> "العودة للتبديل التلقائي للأبراج (Auto Network Selection)"
            }
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail))
            onShowMessage(s.ptAutoSelectMsg)
        } else {
            lockedPci = cell.pci
            handoverCount++
            rsrp = cell.baseRsrp
            sinr = cell.baseSinr
            val title = when (s.langCode) {
                "en" -> "Manual Cell Lock"
                "zh" -> "手动锁定小区"
                "ru" -> "Ручная фиксация соты"
                "hi" -> "मैनुअल सेल लॉक"
                "es" -> "Bloqueo manual de celda"
                "tr" -> "Manuel Hücre Kilidi"
                "fr" -> "Verrouillage manuel de cellule"
                else -> "قفل يدوي على البرج"
            }
            val detail = when (s.langCode) {
                "en" -> "Locked on PCI #${cell.pci} (${cell.band}) at RSRP ${cell.baseRsrp} dBm"
                "zh" -> "已锁定 PCI #${cell.pci} (${cell.band})，RSRP ${cell.baseRsrp} dBm"
                "ru" -> "Фиксация PCI #${cell.pci} (${cell.band}), RSRP ${cell.baseRsrp} dBm"
                "hi" -> "RSRP ${cell.baseRsrp} dBm पर PCI #${cell.pci} (${cell.band}) पर लॉक किया गया"
                "es" -> "Bloqueado en PCI #${cell.pci} (${cell.band}) a RSRP ${cell.baseRsrp} dBm"
                "tr" -> "RSRP ${cell.baseRsrp} dBm ile PCI #${cell.pci} (${cell.band}) kilitlendi"
                "fr" -> "Verrouillé sur PCI #${cell.pci} (${cell.band}) à RSRP ${cell.baseRsrp} dBm"
                else -> "تم قفل الاتصال على PCI #${cell.pci} (${cell.band}) بـ RSRP ${cell.baseRsrp} dBm"
            }
            eventLogs.add(0, RfEventLogEntry(System.currentTimeMillis(), title, detail, true))
            onShowMessage("${s.ptLockedCellMsgPrefix} PCI #${cell.pci}")
        }
    }

    fun resetToAutoSelection() {
        lockedPci = null
        val title = when (s.langCode) {
            "en" -> "Auto Tower Selection"
            "zh" -> "自动基站选择"
            "ru" -> "Автовыбор соты"
            "hi" -> "ऑटो टावर चयन"
            "es" -> "Selección automática de torre"
            "tr" -> "Otomatik Kule Seçimi"
            "fr" -> "Sélection automatique d'antenne"
            else -> "اختيار تلقائي للأبراج"
        }
        val detail = when (s.langCode) {
            "en" -> "Cell selection restored to system Auto mode"
            "zh" -> "基站选择已恢复为系统自动模式"
            "ru" -> "Выбор соты переключён в автоматический режим"
            "hi" -> "सेल चयन सिस्टम ऑटो मोड पर बहाल किया गया"
            "es" -> "Selección de celda restaurada al modo automático del sistema"
            "tr" -> "Hücre seçimi sistem Otomatik moduna geri yüklendi"
            "fr" -> "Sélection de cellule rétablie en mode automatique système"
            else -> "تم ضبط اختيار البرج على الوضع التلقائي للنظام"
        }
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
            onShowMessage("${s.ptBrowserFailedMsg} (${activeCell.cellId})")
        }
    }

    fun runBufferbloatTest() {
        isRunningBufferTest = true
        onShowMessage(s.ptBufferStartMsg)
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

    val reportText = buildString {
        appendLine("=== NetControl Prof Tools Report ===")
        appendLine("Timestamp: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine("Active Profile: ${selectedProfile.localizedName(s)}")
        appendLine("Tower Lock: ${if (lockedPci != null) "PCI #$lockedPci" else s.ptAutoModeBtn}")
        appendLine()
        appendLine("--- Live RF Metrics ---")
        appendLine(" - RSRP: $rsrp dBm | RSRQ: $rsrq dB | SINR: $sinr dB | RSSI: $rssi dBm")
        appendLine("--- Serving Cell ---")
        appendLine(" - Carrier: ${state.telemetry.carrierName.ifBlank { "Telecom" }} | MCC/MNC: 420/01 | TAC: 41920")
        appendLine(" - PCI: ${activeCell.pci} | Cell ID: ${activeCell.cellId}")
        appendLine(" - Tech/Band: ${activeCell.tech} • ${activeCell.band} | ARFCN: ${activeCell.arfcn}")
        appendLine(" - Approx Range: ~${activeCell.approxDistanceMeters} m")
        appendLine("--- Handovers & Bufferbloat ---")
        appendLine(" - Handovers: $handoverCount | 5G->4G Fallbacks: $nrFallbacks")
        appendLine(" - Bufferbloat: $bufferbloatGrade (Idle: ${bufferbloatIdlePing} ms, Loaded: ${bufferbloatLoadedPing} ms)")
        appendLine("--- Recent Events ---")
        eventLogs.take(10).forEach { log ->
            appendLine(" [${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestampMillis))}] ${log.title}: ${log.detail}")
        }
    }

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
                            val exporter = com.example.data.network.NetworkExportManager(context)
                            val file = exporter.exportDiagnosticLogsToCsv(state.diagnosticLogs)
                            if (file != null) exporter.shareFile(file, s.ptExportCsvBtn)
                            onShowMessage(s.ptCsvExportedMsg)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(s.ptExportCsvBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            isExportDialogVisible = false
                            val file = File(context.cacheDir, "prof_tools_report_${System.currentTimeMillis()}.json")
                            file.writeText(reportText)
                            val exporter = com.example.data.network.NetworkExportManager(context)
                            exporter.shareFile(file, s.ptExportJsonBtn)
                            onShowMessage(s.ptJsonExportedMsg)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(s.ptExportJsonBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            isExportDialogVisible = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Prof Tools Report", reportText)
                            clipboard.setPrimaryClip(clip)
                            onShowMessage(s.ptSummaryCopiedMsg)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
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
        modifier = modifier
            .fillMaxSize()
            .testTag("prof_tools_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Top Control, Scenario Selector & Report Export Bar
        item {
            NocHudCard(
                shape = MaterialTheme.shapes.large,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                NocSectionHeader(
                    title = s.profToolsTitle,
                    icon = Icons.Rounded.Memory,
                    iconTint = MaterialTheme.colorScheme.primary,
                    trailing = {
                        Button(
                            onClick = { isExportDialogVisible = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("prof_export_btn")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.ptExportReportBtn)
                        }
                    }
                )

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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SimRfProfile.values().forEach { profile ->
                        FilterChip(
                            selected = selectedProfile == profile,
                            onClick = {
                                selectedProfile = profile
                                lockedPci = null
                            },
                            label = { Text(profile.localizedName(s), maxLines = 1, fontSize = 11.sp) },
                            modifier = Modifier.testTag("profile_chip_${profile.id}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = ::restartLiveMeasurement,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("prof_restart_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.ptRestartBtn)
                }
            }
        }

        // 2. Live RF Metrics & Dual-Trace Sparkline Card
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

            NocHudCard(
                shape = MaterialTheme.shapes.large,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                NocSectionHeader(
                    title = s.ptLiveRfTitle,
                    icon = Icons.Rounded.Timeline,
                    iconTint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NocKpiTile(
                        label = s.ptRsrpLabel,
                        value = "$rsrp dBm",
                        subValue = rsrpLabel,
                        valueColor = rsrpColor,
                        borderColor = rsrpColor.copy(alpha = 0.30f),
                        modifier = Modifier.weight(1f)
                    )
                    NocKpiTile(
                        label = s.ptSinrLabel,
                        value = "${String.format(Locale.US, "%.1f", sinr)} dB",
                        subValue = sinrLabel,
                        valueColor = sinrColor,
                        borderColor = sinrColor.copy(alpha = 0.30f),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NocKpiTile(
                        label = s.ptRsrqLabel,
                        value = "$rsrq dB",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    NocKpiTile(
                        label = s.ptRssiLabel,
                        value = "$rssi dBm",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                NocHairlineDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.ptSparklineTitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(telemetryColors.good)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "SINR",
                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = telemetryColors.good
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(telemetryColors.fair)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "RSRP",
                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = telemetryColors.fair
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                val surfaceVariantColor = MaterialTheme.colorScheme.outlineVariant
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = telemetryColors.hudPanel,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(114.dp)
                            .padding(8.dp)
                            .testTag("prof_sparkline_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            for (i in 0..3) {
                                val y = h * (i / 3f)
                                drawLine(
                                    color = surfaceVariantColor.copy(alpha = 0.55f),
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = 1f
                                )
                            }

                            // 1. Draw SINR Line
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
                                    color = telemetryColors.good,
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }

                            // 2. Draw RSRP Line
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
                                    color = telemetryColors.fair,
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Cell & Tower Lock Card
        item {
            NocHudCard(
                shape = MaterialTheme.shapes.large,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                NocSectionHeader(
                    title = s.profToolsNeighborLockTitle,
                    icon = Icons.Rounded.CellTower,
                    iconTint = MaterialTheme.colorScheme.primary,
                    trailing = if (lockedPci != null) {
                        {
                            AssistChip(
                                onClick = ::resetToAutoSelection,
                                label = { Text(s.ptUnlockBtn, fontSize = 11.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.primary)
                            )
                        }
                    } else null
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = s.ptServingCellHeader,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = telemetryColors.hudPanel,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        TelemetryKeyValueRow("MCC / MNC", "420 / 01 (${state.telemetry.carrierName.ifBlank { "Telecom" }})", isMonoValue = true)
                        TelemetryKeyValueRow("TAC", "41920 (Tracking Area Code)", isMonoValue = true)
                        TelemetryKeyValueRow("PCI", "${activeCell.pci} (Physical Cell ID)", isMonoValue = true)
                        TelemetryKeyValueRow("ECI / NCI", "${activeCell.cellId}", telemetryColors.excellent, true)
                        TelemetryKeyValueRow(s.ftNetworkTypeLabel, "${activeCell.tech} • ${activeCell.band}", isMonoValue = false)
                        TelemetryKeyValueRow("ARFCN", "${activeCell.arfcn}", isMonoValue = true)
                        TelemetryKeyValueRow(
                            label = s.ptApproxDistanceLabel,
                            value = "~${activeCell.approxDistanceMeters} ${s.metersUnit}",
                            valueColor = telemetryColors.good,
                            isMonoValue = true
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = s.ptApproxDistanceNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = ::openOpenCellId,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("open_opencellid_btn")
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.ptSearchOpenCellIdBtn)
                }

                NocHairlineDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.fieldTestNeighborCellsTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    TextButton(onClick = ::resetToAutoSelection) {
                        Text(s.ptAutoModeBtn)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableCells.forEach { cell ->
                        val isCurrentActive = activeCell.pci == cell.pci
                        val isLocked = lockedPci == cell.pci
                        val borderCol = when {
                            isLocked -> MaterialTheme.colorScheme.primary
                            isCurrentActive -> telemetryColors.excellent.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrentActive) telemetryColors.hudPanel else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, borderCol)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "PCI #${cell.pci}",
                                            style = MaterialTheme.typography.titleSmall.tabularMono().copy(fontWeight = FontWeight.Bold)
                                        )
                                        if (isCurrentActive) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            NocStatusPill(
                                                text = if (isLocked) s.ptLockedActiveBadge else s.ptActiveCellBadge,
                                                color = if (isLocked) MaterialTheme.colorScheme.primary else telemetryColors.excellent,
                                                showDot = true,
                                                isMono = false
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "${cell.tech} • ${cell.band} | RSRP: ${cell.baseRsrp} dBm | ~${cell.approxDistanceMeters}${s.metersUnit}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { toggleCellLock(cell) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("lock_cell_${cell.pci}")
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
                        modifier = Modifier.size(16.dp)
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

        // 4. Handover & Drop Tracker Card
        item {
            NocHudCard(
                shape = MaterialTheme.shapes.large,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                NocSectionHeader(
                    title = s.ptHandoverTrackerTitle,
                    icon = Icons.Rounded.SwapHoriz,
                    iconTint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NocKpiTile(
                        label = s.ptHandoverCountLabel,
                        value = "$handoverCount Handovers",
                        valueColor = if (handoverCount > 5) telemetryColors.poor else telemetryColors.excellent,
                        modifier = Modifier.weight(1f)
                    )
                    NocKpiTile(
                        label = s.ptNrFallbackLabel,
                        value = "$nrFallbacks Fallbacks",
                        valueColor = if (nrFallbacks > 0) telemetryColors.fair else telemetryColors.excellent,
                        modifier = Modifier.weight(1f)
                    )
                }

                NocHairlineDivider(verticalPadding = 12.dp)
                Text(
                    text = s.ptLiveEventsTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(6.dp))

                eventLogs.take(5).forEach { log ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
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
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestampMillis)),
                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

            NocHudCard(
                shape = MaterialTheme.shapes.large,
                borderColor = gradeColor.copy(alpha = 0.45f),
                accentBarColor = gradeColor
            ) {
                NocSectionHeader(
                    title = s.profToolsBufferbloatTitle,
                    icon = Icons.Rounded.Speed,
                    iconTint = gradeColor,
                    trailing = {
                        NocStatusPill(
                            text = "${s.ptGradePrefix} $bufferbloatGrade",
                            color = gradeColor,
                            showDot = false,
                            isMono = true
                        )
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = s.ptBufferbloatDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NocKpiTile(
                        label = s.ptIdlePingLabel,
                        value = "$bufferbloatIdlePing ms",
                        valueColor = telemetryColors.excellent,
                        modifier = Modifier.weight(1f)
                    )
                    NocKpiTile(
                        label = s.ptLoadedPingLabel,
                        value = "$bufferbloatLoadedPing ms",
                        valueColor = gradeColor,
                        borderColor = gradeColor.copy(alpha = 0.35f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = ::runBufferbloatTest,
                    enabled = !isRunningBufferTest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("run_bufferbloat_btn")
                ) {
                    Text(if (isRunningBufferTest) s.ptRunningBufferBtn else s.profToolsRunBufferbloatBtn)
                }
            }
        }
    }
}
