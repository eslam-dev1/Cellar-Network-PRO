package com.cellzing.networktools.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.ControlLaunchOutcome
import com.cellzing.networktools.data.network.NetworkControlActions
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.i18n.LocalAppLanguage
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle

enum class BandTier(@StringRes val labelRes: Int) {
    ALL(R.string.band_tier_all),
    LOW(R.string.band_tier_low),
    MID(R.string.band_tier_mid),
    HIGH(R.string.band_tier_high)
}

data class BandLocalizedText(
    val bestFor: String,
    val pros: List<String>,
    val cons: List<String>
)

data class FrequencyBandSpec(
    val id: String,
    val title: String,
    val frequencyMhz: String,
    val technology: String,
    val tier: BandTier,
    val arfcnRange: String,
    val rangeScore: Float,
    val speedScore: Float,
    val ar: BandLocalizedText,
    val en: BandLocalizedText,
    val zh: BandLocalizedText,
    val ru: BandLocalizedText
) {
    fun localized(lang: String): BandLocalizedText = when (lang.lowercase()) {
        "ar" -> ar
        "zh" -> zh
        "ru" -> ru
        else -> en
    }
}

private object FrequencyBandCatalog {
    val allBands = listOf(
        FrequencyBandSpec(
            id = "B28",
            title = "Band 28 (APT)",
            frequencyMhz = "700 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.LOW,
            arfcnRange = "EARFCN 9210–9659",
            rangeScore = 0.96f,
            speedScore = 0.42f,
            ar = BandLocalizedText(
                bestFor = "المناطق الريفية والأدوار السفلية",
                pros = listOf(
                    "أقوى اختراق للجدران الخرسانية والأقبية",
                    "تغطية واسعة جداً لمسافات طويلة بعيداً عن البرج",
                    "استهلاك طاقة أقل للمودم أثناء التنقل"
                ),
                cons = listOf(
                    "عرض نطاق محدود نسبياً (غالباً 10–15 MHz)",
                    "سرعة تنزيل أقل عند ازدحام المستخدمين في نفس البرج"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Rural areas, basements, and thick walls",
                pros = listOf(
                    "Strongest concrete wall and basement penetration",
                    "Very wide coverage radius far from the tower",
                    "Lower modem power draw while moving"
                ),
                cons = listOf(
                    "Relatively narrow channel bandwidth (typically 10–15 MHz)",
                    "Lower download speed under heavy tower congestion"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "农村地区、地下室和低楼层室内",
                pros = listOf(
                    "极强的混凝土墙体和地下室穿透能力",
                    "远离基站依然具备广域长距离覆盖",
                    "移动过程中调制解调器功耗更低"
                ),
                cons = listOf(
                    "频段带宽相对较窄（通常 10–15 MHz）",
                    "同基站用户密集时下载速率偏低"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Сельская местность, подвалы и плотная застройка",
                pros = listOf(
                    "Наилучшее проникновение сквозь бетонные стены и в подвалы",
                    "Максимальный радиус покрытия вдали от базовой станции",
                    "Пониженное энергопотребление модема в движении"
                ),
                cons = listOf(
                    "Относительно узкая полоса канала (обычно 10–15 МГц)",
                    "Меньшая скорость загрузки при высокой нагрузке на вышку"
                )
            )
        ),
        FrequencyBandSpec(
            id = "B20",
            title = "Band 20 (DD)",
            frequencyMhz = "800 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.LOW,
            arfcnRange = "EARFCN 6150–6449",
            rangeScore = 0.92f,
            speedScore = 0.48f,
            ar = BandLocalizedText(
                bestFor = "الاستقرار داخل المباني والطرق السريعة",
                pros = listOf(
                    "ثبات ممتاز للإشارة داخل المنازل والمكاتب المغلقة",
                    "يقلل تقطّع الاتصال والتبديل المتكرر بين الأبراج (Handover)",
                    "مناسب للمكالمات الصوتية VoLTE والمراقبة المستمرة"
                ),
                cons = listOf(
                    "عرض قناة محدود قد يسبب بطئاً وقت الذروة",
                    "كمون (Ping) أعلى قليلاً من النطاقات العالية المزدحمة أقل"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Indoor stability and highways",
                pros = listOf(
                    "Excellent signal stability inside homes and enclosed offices",
                    "Reduces dropouts and frequent tower handovers",
                    "Ideal for reliable VoLTE calls and continuous monitoring"
                ),
                cons = listOf(
                    "Limited channel width can slow down at peak hours",
                    "Slightly higher ping than less-congested mid/high bands"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "室内稳定性与高速公路连续覆盖",
                pros = listOf(
                    "家庭与封闭办公室内信号极度稳定",
                    "减少掉线与频繁基站切换（Handover）",
                    "适合 VoLTE 语音通话及持续监控"
                ),
                cons = listOf(
                    "信道带宽有限，高峰时段速率可能偏慢",
                    "时延（Ping）略高于低负载高频段"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Стабильность в помещениях и на трассах",
                pros = listOf(
                    "Отличная стабильность сигнала внутри домов и офисов",
                    "Снижает обрывы связи и частые переключения (Handover)",
                    "Надёжно подходит для звонков VoLTE и фонового мониторинга"
                ),
                cons = listOf(
                    "Ограниченная ширина канала может снижать скорость в часы пик",
                    "Пинг немного выше, чем на менее загруженных высоких частотах"
                )
            )
        ),
        FrequencyBandSpec(
            id = "B8",
            title = "Band 8 (E-GSM)",
            frequencyMhz = "900 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.LOW,
            arfcnRange = "EARFCN 3450–3799",
            rangeScore = 0.88f,
            speedScore = 0.40f,
            ar = BandLocalizedText(
                bestFor = "دعم التغطية في المناطق ذات الإشارة الضعيفة",
                pros = listOf(
                    "مدى تغطية واسع واستقرار جيد في المناطق متوسطة الكثافة",
                    "جيد كقناة أساسية (PCC) لتثبيت الاتصال وتقليل فقدان الشبكة"
                ),
                cons = listOf(
                    "عرض نطاق ضيق جداً (5–10 MHz في أغلب الشبكات)",
                    "غير مناسب لتحميل الملفات الكبيرة بسرعة عالية بمفرده"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Coverage support in weak-signal zones",
                pros = listOf(
                    "Wide coverage range and solid stability in suburban zones",
                    "Great as a primary anchor carrier (PCC) to prevent drops"
                ),
                cons = listOf(
                    "Very narrow spectrum (5–10 MHz on most carriers)",
                    "Not suited for high-speed large downloads by itself"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "弱信号区域的覆盖补盲支持",
                pros = listOf(
                    "中等密度区域覆盖范围广、连接稳定",
                    "适合作为主锚点载波（PCC）稳定链路减少断网"
                ),
                cons = listOf(
                    "大多数运营商频宽很窄（仅 5–10 MHz）",
                    "单独使用时不适于高速下载大文件"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Поддержка покрытия в зонах слабого сигнала",
                pros = listOf(
                    "Широкая зона покрытия и хорошая стабильность в пригороде",
                    "Хорош в качестве опорной несущей (PCC) против обрывов"
                ),
                cons = listOf(
                    "Очень узкий спектр (5–10 МГц у большинства операторов)",
                    "Не подходит для быстрой загрузки больших файлов в одиночку"
                )
            )
        ),
        FrequencyBandSpec(
            id = "B3",
            title = "Band 3 (DCS)",
            frequencyMhz = "1800 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.MID,
            arfcnRange = "EARFCN 1200–1949",
            rangeScore = 0.70f,
            speedScore = 0.78f,
            ar = BandLocalizedText(
                bestFor = "أفضل توازن يومي بين السرعة والثبات",
                pros = listOf(
                    "توازن مثالي بين مدى التغطية وسرعة التنزيل والرفع",
                    "يتوفر غالباً بعرض نطاق 15–20 MHz مع دعم تجميع الموجات (CA)",
                    "كمون منخفض ومناسب للألعاب والبث المباشر"
                ),
                cons = listOf(
                    "يضعف داخل الغرف العميقة مقارنة بنطاق 700/800 MHz",
                    "قد يزدحم في المراكز التجارية وأوقات الذروة المسائية"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Best daily balance between speed and stability",
                pros = listOf(
                    "Ideal balance between reach and download/upload throughput",
                    "Commonly 15–20 MHz wide with Carrier Aggregation (CA)",
                    "Low latency suited for gaming and live streaming"
                ),
                cons = listOf(
                    "Weakens in deep interior rooms compared to 700/800 MHz",
                    "Can get busy in malls and evening peak hours"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "速度与稳定性兼顾的最佳日常频段",
                pros = listOf(
                    "在覆盖半径与上下行吞吐量之间取得理想平衡",
                    "常配备 15–20 MHz 带宽并广泛支持载波聚合（CA）",
                    "时延较低，适合游戏和高清直播"
                ),
                cons = listOf(
                    "室内深处衰减比 700/800 MHz 更明显",
                    "商场及晚高峰期间可能出现拥堵"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Лучший баланс скорости и стабильности на каждый день",
                pros = listOf(
                    "Оптимальный баланс между дальностью и скоростью обмена",
                    "Часто имеет полосу 15–20 МГц с поддержкой агрегации (CA)",
                    "Низкая задержка для игр и онлайн-трансляций"
                ),
                cons = listOf(
                    "Хуже проникает в глубину зданий по сравнению с 700/800 МГц",
                    "Может быть перегружен в ТЦ и в вечерние часы пик"
                )
            )
        ),
        FrequencyBandSpec(
            id = "B1",
            title = "Band 1 (IMT)",
            frequencyMhz = "2100 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.MID,
            arfcnRange = "EARFCN 0–599",
            rangeScore = 0.64f,
            speedScore = 0.76f,
            ar = BandLocalizedText(
                bestFor = "المدن والمناطق الحضرية عالية الكثافة",
                pros = listOf(
                    "سعة بيانات عالية وكمون منخفض في المدن",
                    "ممتاز عند دمجه مع B3 أو B20 عبر تجميع الموجات (CA)"
                ),
                cons = listOf(
                    "اختراق أقل للجدران السميكة مقارنة بالترددات المنخفضة",
                    "يتأثر بسرعة عند الابتعاد عن محطة الإرسال"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Cities and high-density urban zones",
                pros = listOf(
                    "High data capacity and low latency in urban grids",
                    "Pairs cleanly with B3 or B20 via Carrier Aggregation (CA)"
                ),
                cons = listOf(
                    "Lower wall penetration than low-band frequencies",
                    "Signal drops quickly when moving away from the tower"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "城市及高密度人口区域",
                pros = listOf(
                    "城区内具备高数据容量与低延迟",
                    "与 B3 或 B20 进行载波聚合（CA）效果极佳"
                ),
                cons = listOf(
                    "穿厚墙能力弱于低频段",
                    "远离发射基站时信号强度衰减较快"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Города и районы с высокой плотностью застройки",
                pros = listOf(
                    "Высокая ёмкость и низкий пинг в городских сетях",
                    "Отлично объединяется с B3 или B20 через агрегацию (CA)"
                ),
                cons = listOf(
                    "Хуже проходит сквозь толстые стены, чем низкие частоты",
                    "Сигнал быстро затухает при удалении от вышки"
                )
            )
        ),
        FrequencyBandSpec(
            id = "B40",
            title = "Band 40 (TDD)",
            frequencyMhz = "2300 MHz",
            technology = "4G LTE TDD",
            tier = BandTier.HIGH,
            arfcnRange = "EARFCN 38650–39649",
            rangeScore = 0.50f,
            speedScore = 0.86f,
            ar = BandLocalizedText(
                bestFor = "سرعات تنزيل عالية في الأماكن المفتوحة",
                pros = listOf(
                    "سرعة تنزيل ممتازة بفضل تخصيص فترات TDD الأكبر للتنزيل",
                    "ازدحام أقل من النطاقات الافتراضية في بعض المناطق"
                ),
                cons = listOf(
                    "سرعة الرفع أقل مقارنة بنطاقات FDD المتماثلة",
                    "نطاق تغطية أقصر ويضعف سريعاً خلف العوائق"
                )
            ),
            en = BandLocalizedText(
                bestFor = "High download throughput in open areas",
                pros = listOf(
                    "Strong download throughput via downlink-heavy TDD slots",
                    "Often less congested than default FDD bands"
                ),
                cons = listOf(
                    "Lower upload throughput than symmetric FDD bands",
                    "Shorter reach that weakens rapidly behind obstacles"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "开阔场地的高速下载体验",
                pros = listOf(
                    "TDD 下行时隙占比较高，下载速度出色",
                    "部分区域比默认频段更少拥堵"
                ),
                cons = listOf(
                    "上行速率相对对称 FDD 频段较低",
                    "覆盖距离较短，遇到障碍物衰减迅速"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Высокая скорость загрузки на открытой местности",
                pros = listOf(
                    "Отличная скорость скачивания за счёт асимметрии TDD",
                    "Часто менее загружен, чем стандартные диапазоны FDD"
                ),
                cons = listOf(
                    "Скорость отдачи ниже по сравнению с симметричным FDD",
                    "Меньшая дальность и быстрое затухание за препятствиями"
                )
            )
        ),
        FrequencyBandSpec(
            id = "B7",
            title = "Band 7 (IMT-E)",
            frequencyMhz = "2600 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.HIGH,
            arfcnRange = "EARFCN 2750–3449",
            rangeScore = 0.44f,
            speedScore = 0.90f,
            ar = BandLocalizedText(
                bestFor = "أقصى سرعة 4G قرب الأبراج وفي الميادين",
                pros = listOf(
                    "أعلى سرعات 4G LTE بفضل عرض القناة الواسع (20 MHz)",
                    "ازدحام أقل غالباً من B3/B20 مما يقلل التذبذب قرب البرج"
                ),
                cons = listOf(
                    "مدى تغطية قصير وضعف واضح داخل المباني المغلقة",
                    "يرفع استهلاك البطارية إذا كانت الإشارة ضعيفة (-108 dBm فأقل)"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Peak 4G speeds near towers and open squares",
                pros = listOf(
                    "Highest 4G LTE speeds with wide 20 MHz channels",
                    "Typically less congested than B3/B20 near cell sites"
                ),
                cons = listOf(
                    "Short range and noticeable drop indoors",
                    "Increases battery drain if held below -108 dBm"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "基站附近和广场区域的最高 4G 速率",
                pros = listOf(
                    "凭借 20 MHz 宽信道提供顶级的 4G LTE 下载速率",
                    "基站附近拥堵通常低于 B3/B20，波动更小"
                ),
                cons = listOf(
                    "覆盖距离较短，封闭室内衰减明显",
                    "信号低于 -108 dBm 时会增加电池耗电"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Максимальная скорость 4G вблизи вышек и на площадях",
                pros = listOf(
                    "Самые высокие скорости 4G LTE благодаря полосе 20 МГц",
                    "Обычно менее загружен, чем B3/B20 рядом с базовой станцией"
                ),
                cons = listOf(
                    "Короткий радиус действия и сильное ослабление в зданиях",
                    "Повышенный расход батареи при слабом сигнале (-108 dBm и ниже)"
                )
            )
        ),
        FrequencyBandSpec(
            id = "n78",
            title = "Band n78 (C-Band)",
            frequencyMhz = "3500 MHz",
            technology = "5G NR TDD",
            tier = BandTier.HIGH,
            arfcnRange = "NR-ARFCN 620000–680000",
            rangeScore = 0.38f,
            speedScore = 0.98f,
            ar = BandLocalizedText(
                bestFor = "أعلى سرعات 5G وزمن استجابة فائق الانخفاض",
                pros = listOf(
                    "سرعات فائقة تصل إلى مئات الميجابت وكمون فائق الانخفاض",
                    "سعة ضخمة تتحمل الازدحام الشديد دون هبوط ملحوظ"
                ),
                cons = listOf(
                    "أقصر مدى تغطية وأضعف اختراق للجدران والنوافذ العازلة",
                    "يستهلك طاقة أكبر للمودم وقد ينقطع عند التحرك السريع"
                )
            ),
            en = BandLocalizedText(
                bestFor = "Maximum 5G speeds and ultra-low latency",
                pros = listOf(
                    "Multi-hundred Mbps peak speeds and ultra-low latency",
                    "Massive capacity that handles heavy traffic effortlessly"
                ),
                cons = listOf(
                    "Shortest range and weakest penetration through insulated glass/walls",
                    "Higher modem power consumption and can drop at high speed"
                )
            ),
            zh = BandLocalizedText(
                bestFor = "极致 5G 速率与超低网络时延",
                pros = listOf(
                    "可达数百 Mbps 的超高速率与极低时延",
                    "超大网络容量，高拥堵场景依然保持流畅"
                ),
                cons = listOf(
                    "覆盖距离最短，穿透墙体与隔热玻璃能力最弱",
                    "调制解调器功耗较高，高速移动时可能回落"
                )
            ),
            ru = BandLocalizedText(
                bestFor = "Максимальные скорости 5G и сверхнизкая задержка",
                pros = listOf(
                    "Сверхвысокие скорости в сотни Мбит/с и минимальный пинг",
                    "Огромная ёмкость канала при высокой нагрузке"
                ),
                cons = listOf(
                    "Минимальный радиус и слабое прохождение через стены и стеклопакеты",
                    "Повышенное энергопотребление и риск сброса в быстром движении"
                )
            )
        )
    )
}

@Composable
fun BandLockingScreen(
    state: NetworkUiState,
    onApplyBandLock: (Set<String>, (String) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetryColors = LocalTelemetryColors.current
    val savedLockedBands = state.preferences.lockedFrequencyBandIds
    val activeServingBandLabel = state.telemetry.fieldTest.servingCell?.bandLabel ?: "--"

    var draftSelectedBands by remember { mutableStateOf(savedLockedBands) }
    LaunchedEffect(savedLockedBands) {
        draftSelectedBands = savedLockedBands
    }

    var selectedFilter by rememberSaveable { mutableStateOf(BandTier.ALL) }
    val visibleBands = remember(selectedFilter) {
        if (selectedFilter == BandTier.ALL) {
            FrequencyBandCatalog.allBands
        } else {
            FrequencyBandCatalog.allBands.filter { it.tier == selectedFilter }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("band_locking_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Serving Band & Lock Summary Header
        item {
            val isLocked = savedLockedBands.isNotEmpty()
            val accent = if (isLocked) MaterialTheme.colorScheme.primary else telemetryColors.excellent
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = accent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.band_lock_header),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isLocked) {
                                        stringResource(R.string.band_lock_locked_on, savedLockedBands.sorted().joinToString(" + "))
                                    } else {
                                        stringResource(R.string.band_lock_auto_mode_desc)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.band_lock_active_tower_band),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = activeServingBandLabel,
                            style = TabularMonoStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = telemetryColors.good
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.band_lock_modem_status),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = state.modemLockStatus.activeLockSummary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 2. Quick Stability Presets + Apply / Reset Controls
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.band_lock_presets_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = draftSelectedBands.isEmpty(),
                            onClick = { draftSelectedBands = emptySet() },
                            label = { Text(stringResource(R.string.band_lock_preset_auto)) },
                            modifier = Modifier.testTag("band_preset_auto")
                        )
                        FilterChip(
                            selected = draftSelectedBands == setOf("B28", "B20", "B8"),
                            onClick = { draftSelectedBands = setOf("B28", "B20", "B8") },
                            label = { Text(stringResource(R.string.band_lock_preset_indoor)) },
                            modifier = Modifier.testTag("band_preset_indoor")
                        )
                        FilterChip(
                            selected = draftSelectedBands == setOf("B1", "B3", "B20"),
                            onClick = { draftSelectedBands = setOf("B1", "B3", "B20") },
                            label = { Text(stringResource(R.string.band_lock_preset_balanced)) },
                            modifier = Modifier.testTag("band_preset_balanced")
                        )
                        FilterChip(
                            selected = draftSelectedBands == setOf("B3", "B7", "n78"),
                            onClick = { draftSelectedBands = setOf("B3", "B7", "n78") },
                            label = { Text(stringResource(R.string.band_lock_preset_max)) },
                            modifier = Modifier.testTag("band_preset_speed")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onApplyBandLock(draftSelectedBands, onShowMessage) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("apply_band_lock_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (draftSelectedBands.isEmpty()) stringResource(R.string.band_lock_apply_auto)
                                else stringResource(R.string.band_lock_apply_count, draftSelectedBands.size),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                draftSelectedBands = emptySet()
                                onApplyBandLock(emptySet(), onShowMessage)
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reset_band_lock_button")
                        ) {
                            Text(stringResource(R.string.band_lock_unlock_btn))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            when (val outcome = NetworkControlActions.openRadioInfoMenu(context)) {
                                is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
                                is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
                                is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("band_lock_open_radio_info_button")
                    ) {
                        Icon(Icons.Rounded.SettingsInputAntenna, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.band_lock_open_radio_menu))
                    }
                }
            }
        }

        // 3. Tier Filter Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BandTier.entries.forEach { tier ->
                    FilterChip(
                        selected = selectedFilter == tier,
                        onClick = { selectedFilter = tier },
                        label = { Text(stringResource(tier.labelRes), fontSize = 12.sp) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("band_filter_${tier.name}")
                    )
                }
            }
        }

        // 4. Individual Frequency Band Cards with Pros & Cons Breakdown
        items(
            items = visibleBands,
            key = { it.id },
            contentType = { "frequency_band_card" }
        ) { band ->
            val isSelected = band.id in draftSelectedBands
            val isLiveServing = activeServingBandLabel.contains(band.id, ignoreCase = true) ||
                activeServingBandLabel.contains(band.frequencyMhz.substringBefore(" "), ignoreCase = true)

            FrequencyBandDetailCard(
                band = band,
                isSelected = isSelected,
                isLiveServing = isLiveServing,
                onToggle = { checked ->
                    draftSelectedBands = if (checked) {
                        draftSelectedBands + band.id
                    } else {
                        draftSelectedBands - band.id
                    }
                }
            )
        }

        // 5. Transparent Android Modem Constraint Notice
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.band_lock_tech_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FrequencyBandDetailCard(
    band: FrequencyBandSpec,
    isSelected: Boolean,
    isLiveServing: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val localizedText = band.localized(LocalAppLanguage.current)
    val telemetryColors = LocalTelemetryColors.current
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isLiveServing -> telemetryColors.excellent.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        onClick = { onToggle(!isSelected) }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            // Top Row: Band Title, Tech Badge, Live Serving Badge, and Selection Checkbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = band.id,
                            style = TabularMonoStyle.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = band.frequencyMhz,
                            style = TabularMonoStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = band.technology,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${band.title} • ${band.arfcnRange}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isLiveServing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = telemetryColors.excellent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, telemetryColors.excellent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stringResource(R.string.band_lock_connected_now),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = telemetryColors.excellent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("band_lock_toggle_${band.id}")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Range & Penetration vs Speed & Capacity Bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BandCharacteristicMeter(
                    label = stringResource(R.string.band_lock_metric_range),
                    progress = band.rangeScore,
                    color = telemetryColors.excellent,
                    modifier = Modifier.weight(1f)
                )
                BandCharacteristicMeter(
                    label = stringResource(R.string.band_lock_metric_speed),
                    progress = band.speedScore,
                    color = telemetryColors.good,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.band_lock_best_for, localizedText.bestFor),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            // Pros Section
            Text(
                text = stringResource(R.string.band_lock_pros_title),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = telemetryColors.excellent
            )
            Spacer(modifier = Modifier.height(4.dp))
            localizedText.pros.forEach { pro ->
                BandBulletRow(
                    text = pro,
                    icon = Icons.Rounded.CheckCircle,
                    tint = telemetryColors.excellent
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Cons Section
            Text(
                text = stringResource(R.string.band_lock_cons_title),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = telemetryColors.fair
            )
            Spacer(modifier = Modifier.height(4.dp))
            localizedText.cons.forEach { con ->
                BandBulletRow(
                    text = con,
                    icon = Icons.Rounded.WarningAmber,
                    tint = telemetryColors.fair
                )
            }
        }
    }
}

@Composable
private fun BandCharacteristicMeter(
    label: String,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${(progress * 100).toInt()}%",
                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }
}

@Composable
private fun BandBulletRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
