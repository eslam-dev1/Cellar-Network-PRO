package com.cellzing.networktools.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.cellzing.networktools.MainActivity
import com.cellzing.networktools.R
import com.cellzing.networktools.ROUTE_CONTROL
import com.cellzing.networktools.ROUTE_DIAGNOSTICS
import com.cellzing.networktools.data.network.SignalQuality
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.service.NetworkMonitorServiceController
import com.cellzing.networktools.ui.i18n.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class NetworkStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NetworkStatusWidget()
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        if (NetworkMonitorServiceController.isRunning.value) {
            NetworkMonitorServiceController.forceRefresh(context)
        }
        NetworkWidgetUpdater.updateSingle(context, glanceId)
    }
}

object NetworkWidgetUpdater {
    suspend fun updateSingle(context: Context, glanceId: GlanceId) {
        val widget = NetworkStatusWidget()
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[NetworkStatusWidget.KEY_REFRESH_REV] =
                (prefs[NetworkStatusWidget.KEY_REFRESH_REV] ?: 0) + 1
        }
        widget.update(context, glanceId)
    }

    suspend fun updateAll(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        val glanceIds = manager.getGlanceIds(NetworkStatusWidget::class.java)
        if (glanceIds.isEmpty()) return
        val widget = NetworkStatusWidget()
        for (glanceId in glanceIds) {
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[NetworkStatusWidget.KEY_REFRESH_REV] =
                    (prefs[NetworkStatusWidget.KEY_REFRESH_REV] ?: 0) + 1
            }
            widget.update(context, glanceId)
        }
    }
}

private object WidgetColors {
    val textPrimary = ColorProvider(
        day = Color(0xFF0B192C),
        night = Color(0xFFEAF2FA)
    )
    val textSecondary = ColorProvider(
        day = Color(0xFF475E75),
        night = Color(0xFF93AAC2)
    )
    val emerald = ColorProvider(
        day = Color(0xFF00875A),
        night = Color(0xFF00E5A3)
    )
    val cyan = ColorProvider(
        day = Color(0xFF0077B6),
        night = Color(0xFF00C8FF)
    )
    val amber = ColorProvider(
        day = Color(0xFFB86E00),
        night = Color(0xFFFFB020)
    )
    val crimson = ColorProvider(
        day = Color(0xFFC81E3E),
        night = Color(0xFFFF4D6A)
    )
    val barInactive = ColorProvider(
        day = Color(0xFFC4D3E3),
        night = Color(0xFF243850)
    )
}

class NetworkStatusWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withContext(Dispatchers.IO) {
            WidgetDataReader.readSnapshot(context)
        }

        val openControlIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_START_ROUTE, ROUTE_CONTROL)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openDiagnosticsIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_START_ROUTE, ROUTE_DIAGNOSTICS)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        provideContent {
            // Read state key so updateAppWidgetState triggers recomposition reliably
            @Suppress("UNUSED_VARIABLE")
            val revision = currentState<Preferences>()[KEY_REFRESH_REV] ?: 0
            GlanceTheme {
                NetworkWidgetContent(
                    snapshot = snapshot,
                    openControlIntent = openControlIntent,
                    openDiagnosticsIntent = openDiagnosticsIntent,
                    refreshActionDescription = context.getString(R.string.cd_widget_refresh)
                )
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        val lang = AppStrings.resolveLanguage("system")
        val errorMsg = when (lang) {
            "en" -> "Failed to load network widget"
            "zh" -> "网络小组件加载失败"
            "ru" -> "Ошибка загрузки виджета сети"
            "hi" -> "नेटवर्क विजेट लोड करने में विफल"
            "es" -> "Error al cargar el widget de red"
            "tr" -> "Ağ widget'ı yüklenemedi"
            "fr" -> "Échec du chargement du widget réseau"
            else -> "تعذر تحميل ودجت الشبكة"
        }
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, errorMsg)
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        val KEY_REFRESH_REV = intPreferencesKey("widget_refresh_revision")
        private val COMPACT_SIZE = DpSize(150.dp, 110.dp)
        private val WIDE_SIZE = DpSize(240.dp, 110.dp)
        private val EXPANDED_SIZE = DpSize(240.dp, 185.dp)
        private val RESPONSIVE_BUCKETS = setOf(COMPACT_SIZE, WIDE_SIZE, EXPANDED_SIZE)
    }
}

@Composable
private fun NetworkWidgetContent(
    snapshot: NetworkWidgetSnapshot,
    openControlIntent: Intent,
    openDiagnosticsIntent: Intent,
    refreshActionDescription: String
) {
    val size = LocalSize.current
    val isCompact = size.width < 210.dp
    val isExpanded = size.height >= 165.dp

    val signalAccent = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> WidgetColors.emerald
        SignalQuality.GOOD -> WidgetColors.cyan
        SignalQuality.FAIR -> WidgetColors.amber
        SignalQuality.POOR -> WidgetColors.crimson
        SignalQuality.NONE -> WidgetColors.textSecondary
    }

    val lang = snapshot.languageCode
    val s = AppStrings.forLanguage(lang)
    val updatedClock = WidgetDataReader.formatClockTime(snapshot.updatedAtMillis)
    val secUnit = s.secondsUnit
    val modeLabel = when {
        snapshot.isBackgroundMonitoringActive && snapshot.isBatterySavingActive -> when (lang) {
            "en" -> "Battery saver (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "zh" -> "省电模式 (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "ru" -> "Экономия (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "hi" -> "बैटरी सेवर (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "es" -> "Ahorro de batería (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "tr" -> "Pil tasarrufu (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "fr" -> "Économie d'énergie (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            else -> "توفير طاقة (${snapshot.effectiveSyncIntervalSec}$secUnit)"
        }
        snapshot.isBackgroundMonitoringActive -> when (lang) {
            "en" -> "Background monitor (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "zh" -> "后台监测 (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "ru" -> "Фоновый режим (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "hi" -> "पृष्ठभूमि मॉनिटर (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "es" -> "Monitor en segundo plano (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "tr" -> "Arka plan izleme (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            "fr" -> "Surveillance arrière-plan (${snapshot.effectiveSyncIntervalSec}$secUnit)"
            else -> "مراقبة خلفية (${snapshot.effectiveSyncIntervalSec}$secUnit)"
        }
        else -> when (lang) {
            "en" -> "Manual refresh"
            "zh" -> "手动刷新"
            "ru" -> "Вручную"
            "hi" -> "मैनुअल रिफ़्रेश"
            "es" -> "Actualización manual"
            "tr" -> "Manuel yenileme"
            "fr" -> "Actualisation manuelle"
            else -> "تحديث يدوي"
        }
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_surface_bg))
            .padding(if (isCompact) 10.dp else 12.dp)
    ) {
        // Header bar: network badge + refresh button (works immediately without opening app)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openControlIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_tower),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(signalAccent),
                    modifier = GlanceModifier.size(16.dp)
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Column {
                    Text(
                        text = if (isCompact) {
                            snapshot.techLabel
                        } else {
                            "${snapshot.techLabel} • ${snapshot.carrierName}"
                        },
                        maxLines = 1,
                        style = TextStyle(
                            color = WidgetColors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (!isCompact) {
                        Text(
                            text = if (snapshot.isConnected) {
                                "$modeLabel • $updatedClock"
                            } else {
                                "${s.disconnected} • $updatedClock"
                            },
                            maxLines = 1,
                            style = TextStyle(
                                color = if (snapshot.isBatterySavingActive) WidgetColors.amber else WidgetColors.textSecondary,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            Box(
                modifier = GlanceModifier
                    .size(34.dp)
                    .background(ImageProvider(R.drawable.widget_chip_bg))
                    .cornerRadius(10.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = refreshActionDescription,
                    colorFilter = ColorFilter.tint(WidgetColors.cyan),
                    modifier = GlanceModifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (isCompact) {
            CompactMetricsBody(
                snapshot = snapshot,
                signalAccent = signalAccent,
                openControlIntent = openControlIntent,
                openDiagnosticsIntent = openDiagnosticsIntent
            )
        } else {
            WideMetricsBody(
                snapshot = snapshot,
                signalAccent = signalAccent,
                isExpanded = isExpanded,
                openControlIntent = openControlIntent,
                openDiagnosticsIntent = openDiagnosticsIntent
            )
        }
    }
}

@Composable
private fun CompactMetricsBody(
    snapshot: NetworkWidgetSnapshot,
    signalAccent: androidx.glance.unit.ColorProvider,
    openControlIntent: Intent,
    openDiagnosticsIntent: Intent
) {
    val lang = snapshot.languageCode
    val s = AppStrings.forLanguage(lang)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ImageProvider(R.drawable.widget_inner_card_bg))
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .clickable(actionStartActivity(openControlIntent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = snapshot.signalDbm?.let { "$it dBm" } ?: "-- dBm",
                    maxLines = 1,
                    style = TextStyle(
                        color = signalAccent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = snapshot.signalQuality.localizedLabel(s),
                    maxLines = 1,
                    style = TextStyle(
                        color = WidgetColors.textSecondary,
                        fontSize = 10.sp
                    )
                )
            }
            SignalBarsIndicator(
                level = snapshot.signalLevel,
                activeColor = signalAccent
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(ImageProvider(R.drawable.widget_inner_card_bg))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clickable(actionStartActivity(openDiagnosticsIntent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (snapshot.lastDownloadMbps != null) {
                Text(
                    text = String.format(Locale.US, "↓%.1f", snapshot.lastDownloadMbps),
                    maxLines = 1,
                    style = TextStyle(
                        color = WidgetColors.emerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = snapshot.lastUploadMbps?.let {
                        String.format(Locale.US, "↑%.1f Mbps", it)
                    } ?: "Mbps",
                    maxLines = 1,
                    style = TextStyle(
                        color = WidgetColors.cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            } else {
                Text(
                    text = when (lang) {
                        "en" -> "No speed test"
                        "zh" -> "暂无测速记录"
                        "ru" -> "Нет тестов скорости"
                        "hi" -> "कोई स्पीड टेस्ट नहीं"
                        "es" -> "Sin prueba de velocidad"
                        "tr" -> "Hız testi yok"
                        "fr" -> "Aucun test de débit"
                        else -> "لا يوجد فحص سرعة"
                    },
                    maxLines = 1,
                    style = TextStyle(
                        color = WidgetColors.textSecondary,
                        fontSize = 11.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun WideMetricsBody(
    snapshot: NetworkWidgetSnapshot,
    signalAccent: androidx.glance.unit.ColorProvider,
    isExpanded: Boolean,
    openControlIntent: Intent,
    openDiagnosticsIntent: Intent
) {
    val lang = snapshot.languageCode
    val s = AppStrings.forLanguage(lang)
    val signalTitle = when (lang) {
        "en" -> "Signal Strength"
        "zh" -> "信号强度"
        "ru" -> "Сигнал"
        "hi" -> "सिग्नल शक्ति"
        "es" -> "Intensidad de señal"
        "tr" -> "Sinyal Gücü"
        "fr" -> "Force du signal"
        else -> "قوة الإشارة"
    }
    val simWord = when (lang) {
        "en" -> "SIM"
        "zh" -> "SIM卡"
        "ru" -> "SIM"
        "hi" -> "SIM"
        "es" -> "SIM"
        "tr" -> "SIM"
        "fr" -> "SIM"
        else -> "شريحة"
    }
    val lastSpeedTitle = when (lang) {
        "en" -> "Last Speed Test"
        "zh" -> "上次测速"
        "ru" -> "Посл. скорость"
        "hi" -> "अंतिम स्पीड टेस्ट"
        "es" -> "Último test de velocidad"
        "tr" -> "Son Hız Testi"
        "fr" -> "Dernier test de débit"
        else -> "آخر فحص سرعة"
    }
    val noTestLabel = when (lang) {
        "en" -> "No test yet"
        "zh" -> "暂无测速"
        "ru" -> "Нет тестов"
        "hi" -> "अभी कोई टेस्ट नहीं"
        "es" -> "Aún sin pruebas"
        "tr" -> "Henüz test yok"
        "fr" -> "Aucun test"
        else -> "لا يوجد فحص"
    }
    val tapToStartLabel = when (lang) {
        "en" -> "Tap to start test"
        "zh" -> "点击开始测速"
        "ru" -> "Нажмите для теста"
        "hi" -> "टेस्ट शुरू करने के लिए टैप करें"
        "es" -> "Toca para iniciar"
        "tr" -> "Testi başlatmak için dokunun"
        "fr" -> "Appuyer pour lancer le test"
        else -> "اضغط لبدء الاختبار"
    }
    val readyLabel = when (lang) {
        "en" -> "Ready"
        "zh" -> "就绪"
        "ru" -> "Готово"
        "hi" -> "तैयार"
        "es" -> "Listo"
        "tr" -> "Hazır"
        "fr" -> "Prêt"
        else -> "جاهز"
    }
    val latencyLabel = when (lang) {
        "en" -> "Ping"
        "zh" -> "延迟"
        "ru" -> "Пинг"
        "hi" -> "पिंग"
        "es" -> "Ping"
        "tr" -> "Ping"
        "fr" -> "Ping"
        else -> "الكمون"
    }

    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
        ) {
            // Card 1: Live Signal Strength
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(ImageProvider(R.drawable.widget_inner_card_bg))
                    .padding(10.dp)
                    .clickable(actionStartActivity(openControlIntent))
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = signalTitle,
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(
                            color = WidgetColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    SignalBarsIndicator(
                        level = snapshot.signalLevel,
                        activeColor = signalAccent
                    )
                }

                Spacer(modifier = GlanceModifier.height(6.dp))

                Text(
                    text = snapshot.signalDbm?.let { "$it dBm" } ?: "-- dBm",
                    maxLines = 1,
                    style = TextStyle(
                        color = signalAccent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )

                Spacer(modifier = GlanceModifier.height(2.dp))

                val signalSubline = if (
                    snapshot.activeTransport == TransportType.WIFI &&
                    snapshot.cellularSignalDbm != null &&
                    snapshot.cellularSignalDbm != snapshot.signalDbm
                ) {
                    "${snapshot.signalQuality.localizedLabel(s)} • $simWord ${snapshot.cellularSignalDbm} dBm"
                } else {
                    snapshot.signalQuality.localizedLabel(s)
                }
                Text(
                    text = signalSubline,
                    maxLines = 1,
                    style = TextStyle(
                        color = WidgetColors.textSecondary,
                        fontSize = 11.sp
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            // Card 2: Last Speed Test Result
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(ImageProvider(R.drawable.widget_inner_card_bg))
                    .padding(10.dp)
                    .clickable(actionStartActivity(openDiagnosticsIntent))
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_speed),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(WidgetColors.cyan),
                        modifier = GlanceModifier.size(13.dp)
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Text(
                        text = lastSpeedTitle,
                        maxLines = 1,
                        style = TextStyle(
                            color = WidgetColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.height(6.dp))

                if (snapshot.lastDownloadMbps != null || snapshot.lastUploadMbps != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_download),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(WidgetColors.emerald),
                            modifier = GlanceModifier.size(13.dp)
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Text(
                            text = snapshot.lastDownloadMbps?.let {
                                String.format(Locale.US, "%.1f Mbps", it)
                            } ?: "--",
                            maxLines = 1,
                            style = TextStyle(
                                color = WidgetColors.emerald,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Spacer(modifier = GlanceModifier.height(3.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_upload),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(WidgetColors.cyan),
                            modifier = GlanceModifier.size(13.dp)
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Text(
                            text = snapshot.lastUploadMbps?.let {
                                String.format(Locale.US, "%.1f Mbps", it)
                            } ?: "--",
                            maxLines = 1,
                            style = TextStyle(
                                color = WidgetColors.cyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                } else {
                    Text(
                        text = noTestLabel,
                        maxLines = 1,
                        style = TextStyle(
                            color = WidgetColors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = tapToStartLabel,
                        maxLines = 1,
                        style = TextStyle(
                            color = WidgetColors.cyan,
                            fontSize = 10.sp
                        )
                    )
                }
            }
        }

        if (isExpanded) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_chip_bg))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .clickable(actionStartActivity(openDiagnosticsIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pingLabel = snapshot.lastPingMs?.let { "${it.toInt()} ms" } ?: "-- ms"
                val ageLabel = snapshot.lastSpeedTimestampMillis?.let {
                    WidgetDataReader.formatRelativeSpeedAge(it, lang)
                } ?: readyLabel
                val serverLabel = snapshot.lastSpeedServer ?: "Cloudflare Edge"

                Text(
                    text = "$latencyLabel: $pingLabel • $serverLabel",
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = WidgetColors.textSecondary,
                        fontSize = 11.sp
                    )
                )
                Text(
                    text = ageLabel,
                    maxLines = 1,
                    style = TextStyle(
                        color = WidgetColors.cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun SignalBarsIndicator(
    level: Int,
    activeColor: androidx.glance.unit.ColorProvider
) {
    val heights = listOf(6.dp, 9.dp, 12.dp, 15.dp)
    Row(verticalAlignment = Alignment.Bottom) {
        heights.forEachIndexed { index, barHeight ->
            val filled = level >= (index + 1)
            Box(
                modifier = GlanceModifier
                    .width(4.dp)
                    .height(barHeight)
                    .background(if (filled) activeColor else WidgetColors.barInactive)
                    .cornerRadius(2.dp)
            ) {}
            if (index < heights.lastIndex) {
                Spacer(modifier = GlanceModifier.width(2.dp))
            }
        }
    }
}
