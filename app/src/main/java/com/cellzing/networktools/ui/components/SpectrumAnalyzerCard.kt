package com.cellzing.networktools.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.StringRes
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.TransportType
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SpectrumScenario(@StringRes val labelRes: Int) {
    LIVE_ADAPTIVE(R.string.spectrum_scen_live),
    CO_CHANNEL(R.string.spectrum_scen_co_channel),
    ADJACENT_CHANNEL(R.string.spectrum_scen_aci),
    BROADBAND_NOISE(R.string.spectrum_scen_broadband)
}

enum class InterferenceSeverity(@StringRes val labelRes: Int) {
    LOW(R.string.spectrum_sev_low),
    MODERATE(R.string.spectrum_sev_mod),
    HIGH(R.string.spectrum_sev_high)
}

enum class RecommendationPriority {
    CRITICAL,
    IMPROVE,
    HEALTHY
}

data class SpectrumRecommendation(
    val title: String,
    val detail: String,
    val actionHint: String,
    val priority: RecommendationPriority
)

data class SpectrumSpurMarker(
    val binIndex: Int,
    val freqMhz: Double,
    val powerDbm: Float,
    val label: String
)

data class SpectrumSweepSnapshot(
    val bandDisplayName: String,
    val centerFreqMhz: Double,
    val spanMhz: Double,
    val channelBandwidthMhz: Double,
    val binFrequenciesMhz: List<Double>,
    val binPowersDbm: List<Float>,
    val noiseFloorDbm: Float,
    val carrierPeakDbm: Float,
    val estimatedSinrDb: Float,
    val interferenceScorePercent: Int,
    val severity: InterferenceSeverity,
    val interferenceLabel: String,
    val spurs: List<SpectrumSpurMarker>,
    val recommendations: List<SpectrumRecommendation>
)

object SpectrumAnalyzerEngine {

    private const val BIN_COUNT = 65
    private const val MIN_DBM = -125f
    private const val MAX_DBM = -35f

    fun resolveCenterFreqAndSpan(snapshot: NetworkTelemetrySnapshot): Triple<String, Double, Double> {
        if (snapshot.activeTransport == TransportType.WIFI) {
            return Triple("Wi-Fi 2.4/5 GHz", 2437.0, 20.0)
        }
        val band = snapshot.fieldTest.servingCell?.bandLabel.orEmpty()
        val bwFromField = snapshot.fieldTest.channelBandwidthsMhz.firstOrNull()?.toDouble()
            ?: parseBandwidthMhz(snapshot.fieldTest.servingCell?.bandwidthLabel)

        fun hasToken(token: String): Boolean =
            Regex("""(?i)\b${Regex.escape(token)}\b""").containsMatchIn(band)

        return when {
            hasToken("n78") || hasToken("3500") ->
                Triple("5G n78 (3500 MHz)", 3500.0, bwFromField ?: 40.0)
            hasToken("n77") ->
                Triple("5G n77 (3700 MHz)", 3700.0, bwFromField ?: 40.0)
            hasToken("n41") ->
                Triple("5G n41 (2500 MHz)", 2595.0, bwFromField ?: 40.0)
            hasToken("B28") || hasToken("700") ->
                Triple("4G B28 (700 MHz)", 773.0, bwFromField ?: 10.0)
            hasToken("B20") || hasToken("800") ->
                Triple("4G B20 (800 MHz)", 806.0, bwFromField ?: 10.0)
            hasToken("B8") || hasToken("900") ->
                Triple("4G B8 (900 MHz)", 942.5, bwFromField ?: 10.0)
            hasToken("B3") || hasToken("1800") ->
                Triple("4G B3 (1800 MHz)", 1842.5, bwFromField ?: 20.0)
            hasToken("B1") || hasToken("2100") ->
                Triple("4G B1 (2100 MHz)", 2140.0, bwFromField ?: 15.0)
            hasToken("B40") || hasToken("2300") ->
                Triple("4G B40 (2300 MHz)", 2350.0, bwFromField ?: 20.0)
            hasToken("B7") || hasToken("2600") ->
                Triple("4G B7 (2600 MHz)", 2655.0, bwFromField ?: 20.0)
            band.isNotBlank() && band != "--" ->
                Triple(band, 1842.5, bwFromField ?: 20.0)
            else ->
                Triple("4G B3 (1800 MHz)", 1842.5, bwFromField ?: 20.0)
        }
    }

    private fun parseBandwidthMhz(label: String?): Double? {
        if (label.isNullOrBlank() || label == "--") return null
        val digits = Regex("""(\d+(?:\.\d+)?)""").find(label)?.groupValues?.getOrNull(1)
        return digits?.toDoubleOrNull()?.takeIf { it in 1.0..100.0 }
    }

    fun generateSweep(
        snapshot: NetworkTelemetrySnapshot,
        scenario: SpectrumScenario,
        tick: Int,
        lang: String = "ar"
    ): SpectrumSweepSnapshot {
        val (bandName, centerFreqMhz, channelBwMhz) = resolveCenterFreqAndSpan(snapshot)
        val spanMhz = maxOf(50.0, channelBwMhz * 2.4)
        val startFreq = centerFreqMhz - spanMhz / 2.0
        val stepMhz = spanMhz / (BIN_COUNT - 1)

        val liveRsrp = (snapshot.rsrpDbm ?: snapshot.signalDbm ?: -88).toFloat().coerceIn(-125f, -45f)
        val liveSinr = (snapshot.fieldTest.servingCell?.sinrDb ?: snapshot.snrDb ?: 12).toFloat().coerceIn(-10f, 30f)
        val liveRsrq = (snapshot.fieldTest.servingCell?.rsrqDb ?: snapshot.rsrqDb ?: -10).toFloat().coerceIn(-25f, -3f)
        val neighborCount = snapshot.fieldTest.neighborCells.size

        // Derive noise floor & interference characteristics by scenario + live telemetry
        val baseNoiseFloor = when (scenario) {
            SpectrumScenario.BROADBAND_NOISE -> -94f
            SpectrumScenario.CO_CHANNEL -> -103f
            SpectrumScenario.ADJACENT_CHANNEL -> -106f
            SpectrumScenario.LIVE_ADAPTIVE -> {
                val sinrPenalty = ((15f - liveSinr).coerceAtLeast(0f)) * 0.55f
                (-111f + sinrPenalty).coerceIn(-114f, -92f)
            }
        }

        val rng = Random(tick * 7919 + scenario.ordinal * 131 + bandName.hashCode())
        val halfBw = channelBwMhz / 2.0
        val carrierPeakTarget = (liveRsrp + 14f).coerceIn(-100f, -44f)

        val binFreqs = ArrayList<Double>(BIN_COUNT)
        val binPowers = ArrayList<Float>(BIN_COUNT)

        // Co-channel & adjacent interference parameters
        val coChannelBoost = when (scenario) {
            SpectrumScenario.CO_CHANNEL -> 17f
            SpectrumScenario.LIVE_ADAPTIVE -> {
                val rsrqStress = ((-liveRsrq - 9f).coerceAtLeast(0f)) * 1.1f
                val neighborStress = (neighborCount.coerceAtMost(6) * 1.2f)
                (rsrqStress + neighborStress).coerceIn(0f, 16f)
            }
            else -> 2f
        }

        val aciOffsetMhz = halfBw + (spanMhz * 0.14)
        val aciBoost = when (scenario) {
            SpectrumScenario.ADJACENT_CHANNEL -> 24f
            SpectrumScenario.LIVE_ADAPTIVE -> if (liveSinr < 8f) 11f else 4f
            else -> 3f
        }

        val spurs = mutableListOf<SpectrumSpurMarker>()
        var coChannelSpurIdx = -1
        var aciRightSpurIdx = -1
        var aciLeftSpurIdx = -1

        for (i in 0 until BIN_COUNT) {
            val freq = startFreq + i * stepMhz
            val delta = freq - centerFreqMhz
            binFreqs.add(freq)

            // Main serving OFDM flat-top spectral envelope
            val normalizedInBand = abs(delta) / halfBw.coerceAtLeast(2.0)
            val ofdmShape = when {
                normalizedInBand <= 0.82 -> {
                    val ripple = sin((delta * 1.3) + tick * 0.45).toFloat() * 1.6f
                    carrierPeakTarget + ripple
                }
                normalizedInBand <= 1.25 -> {
                    val rolloff = ((normalizedInBand - 0.82) / 0.43).toFloat()
                    val target = carrierPeakTarget - rolloff * (carrierPeakTarget - baseNoiseFloor)
                    target
                }
                else -> baseNoiseFloor
            }

            // Broadband / thermal ripple
            val thermalJitter = (rng.nextFloat() - 0.5f) * when (scenario) {
                SpectrumScenario.BROADBAND_NOISE -> 8.5f
                else -> 3.6f
            }

            // Co-channel narrowband interference inside passband (e.g. PCI Mod-3 collision)
            val coOffset = sin(tick * 0.25) * (halfBw * 0.22)
            val coDist = abs(delta - coOffset) / (channelBwMhz * 0.14)
            val coComponent = (coChannelBoost * exp(-coDist * coDist)).toFloat()

            // Adjacent Channel Interference (ACI) shoulder right & left
            val aciDistRight = abs(delta - aciOffsetMhz) / (channelBwMhz * 0.22)
            val aciRight = (aciBoost * exp(-aciDistRight * aciDistRight)).toFloat()

            val aciDistLeft = abs(delta + aciOffsetMhz * 0.92) / (channelBwMhz * 0.2)
            val aciLeft = ((aciBoost * 0.68f) * exp(-aciDistLeft * aciDistLeft)).toFloat()

            // Broadband pulse spikes
            val pulseSpike = if (scenario == SpectrumScenario.BROADBAND_NOISE) {
                val pulseFreq = cos(tick * 0.5 + i * 0.35)
                if (pulseFreq > 0.72) 11f else 0f
            } else {
                0f
            }

            var power = maxOf(ofdmShape, baseNoiseFloor) + thermalJitter + pulseSpike
            if (coComponent > 1.5f) {
                power = maxOf(power, (carrierPeakTarget - 8f) + coComponent)
                if (coChannelSpurIdx == -1 && coComponent > 6f && abs(delta - coOffset) < stepMhz * 1.2) {
                    coChannelSpurIdx = i
                }
            }
            if (aciRight > 2f) {
                power = maxOf(power, baseNoiseFloor + aciRight + 8f)
                if (aciRightSpurIdx == -1 && aciRight > 9f && abs(delta - aciOffsetMhz) < stepMhz * 1.2) {
                    aciRightSpurIdx = i
                }
            }
            if (aciLeft > 2f) {
                power = maxOf(power, baseNoiseFloor + aciLeft + 6f)
                if (aciLeftSpurIdx == -1 && aciLeft > 8f && abs(delta + aciOffsetMhz * 0.92) < stepMhz * 1.2) {
                    aciLeftSpurIdx = i
                }
            }

            binPowers.add(power.coerceIn(MIN_DBM, MAX_DBM))
        }

        if (coChannelSpurIdx in 0 until BIN_COUNT && coChannelBoost >= 7f) {
            spurs.add(
                SpectrumSpurMarker(
                    binIndex = coChannelSpurIdx,
                    freqMhz = binFreqs[coChannelSpurIdx],
                    powerDbm = binPowers[coChannelSpurIdx],
                    label = when (lang) {
                        "ar" -> "تداخل نفس القناة (Co-Channel)"
                        "zh" -> "同频干扰 (Co-Channel)"
                        "ru" -> "Внутриканальная помеха (Co-Channel)"
                        else -> "Co-Channel Interference"
                    }
                )
            )
        }
        if (aciRightSpurIdx in 0 until BIN_COUNT && aciBoost >= 10f) {
            spurs.add(
                SpectrumSpurMarker(
                    binIndex = aciRightSpurIdx,
                    freqMhz = binFreqs[aciRightSpurIdx],
                    powerDbm = binPowers[aciRightSpurIdx],
                    label = when (lang) {
                        "ar" -> "تداخل قناة مجاورة (+ACI)"
                        "zh" -> "邻道干扰 (+ACI)"
                        "ru" -> "Помеха соседнего канала (+ACI)"
                        else -> "Adjacent Channel (+ACI)"
                    }
                )
            )
        }
        if (aciLeftSpurIdx in 0 until BIN_COUNT && aciBoost >= 15f) {
            spurs.add(
                SpectrumSpurMarker(
                    binIndex = aciLeftSpurIdx,
                    freqMhz = binFreqs[aciLeftSpurIdx],
                    powerDbm = binPowers[aciLeftSpurIdx],
                    label = when (lang) {
                        "ar" -> "تسرب طيفي (-ACI)"
                        "zh" -> "频谱泄漏 (-ACI)"
                        "ru" -> "Спектральная утечка (-ACI)"
                        else -> "Spectral Leakage (-ACI)"
                    }
                )
            )
        }

        val estimatedSinr = when (scenario) {
            SpectrumScenario.LIVE_ADAPTIVE -> liveSinr
            SpectrumScenario.CO_CHANNEL -> (liveSinr - 9f).coerceIn(-6f, 12f)
            SpectrumScenario.ADJACENT_CHANNEL -> (liveSinr - 6f).coerceIn(-4f, 15f)
            SpectrumScenario.BROADBAND_NOISE -> (liveSinr - 11f).coerceIn(-8f, 10f)
        }

        val interferenceScore = when (scenario) {
            SpectrumScenario.CO_CHANNEL -> (68 + (neighborCount.coerceAtMost(5) * 4)).coerceIn(55, 96)
            SpectrumScenario.ADJACENT_CHANNEL -> 62
            SpectrumScenario.BROADBAND_NOISE -> 78
            SpectrumScenario.LIVE_ADAPTIVE -> {
                val sinrStress = ((18f - estimatedSinr).coerceIn(0f, 24f) / 24f) * 65f
                val noiseStress = ((baseNoiseFloor - (-112f)).coerceIn(0f, 20f) / 20f) * 35f
                (sinrStress + noiseStress).toInt().coerceIn(8, 95)
            }
        }

        val severity = when {
            interferenceScore >= 60 -> InterferenceSeverity.HIGH
            interferenceScore >= 32 -> InterferenceSeverity.MODERATE
            else -> InterferenceSeverity.LOW
        }

        val interferenceLabel = when {
            scenario == SpectrumScenario.CO_CHANNEL -> when (lang) {
                "ar" -> "تداخل قوي بنفس القناة (Co-Channel / PCI)"
                "zh" -> "强同频/PCI 干扰 (Co-Channel)"
                "ru" -> "Сильная внутриканальная помеха (Co-Channel / PCI)"
                else -> "Strong Co-Channel / PCI Interference"
            }
            scenario == SpectrumScenario.ADJACENT_CHANNEL -> when (lang) {
                "ar" -> "انبعاث وتداخل من قناة مجاورة (ACI)"
                "zh" -> "邻道泄漏与干扰 (ACI)"
                "ru" -> "Помехи и утечка соседнего канала (ACI)"
                else -> "Adjacent Channel Emission Interference (ACI)"
            }
            scenario == SpectrumScenario.BROADBAND_NOISE -> when (lang) {
                "ar" -> "ارتفاع أرضية الضوضاء واسعة النطاق"
                "zh" -> "宽带本底噪声升高"
                "ru" -> "Повышенный широкополосный шумовой порог"
                else -> "Elevated Broadband Noise Floor"
            }
            severity == InterferenceSeverity.HIGH -> when (lang) {
                "ar" -> "تداخل طيفي مرتفع يؤثر على نقاء الإشارة"
                "zh" -> "高频谱干扰正在影响信号纯净度"
                "ru" -> "Высокие спектральные помехи ухудшают сигнал"
                else -> "High Spectral Interference Impacting Signal Clarity"
            }
            severity == InterferenceSeverity.MODERATE -> when (lang) {
                "ar" -> "تداخل متوسط ضمن الحامل الترددي"
                "zh" -> "载波信道内存在中等干扰"
                "ru" -> "Умеренные помехи внутри несущей частоты"
                else -> "Moderate In-Band Carrier Interference"
            }
            else -> when (lang) {
                "ar" -> "طيف نظيف واستقرار ممتاز للإشارة"
                "zh" -> "频谱纯净，信号稳定性极佳"
                "ru" -> "Чистый спектр и отличная стабильность сигнала"
                else -> "Clean Spectrum & Excellent Signal Stability"
            }
        }

        val recommendations = buildRecommendations(
            bandName = bandName,
            isWifi = snapshot.activeTransport == TransportType.WIFI,
            scenario = scenario,
            severity = severity,
            estimatedSinrDb = estimatedSinr,
            noiseFloorDbm = baseNoiseFloor,
            neighborCount = neighborCount,
            lang = lang
        )

        return SpectrumSweepSnapshot(
            bandDisplayName = bandName,
            centerFreqMhz = centerFreqMhz,
            spanMhz = spanMhz,
            channelBandwidthMhz = channelBwMhz,
            binFrequenciesMhz = binFreqs,
            binPowersDbm = binPowers,
            noiseFloorDbm = baseNoiseFloor,
            carrierPeakDbm = carrierPeakTarget,
            estimatedSinrDb = estimatedSinr,
            interferenceScorePercent = interferenceScore,
            severity = severity,
            interferenceLabel = interferenceLabel,
            spurs = spurs,
            recommendations = recommendations
        )
    }

    private fun buildRecommendations(
        bandName: String,
        isWifi: Boolean,
        scenario: SpectrumScenario,
        severity: InterferenceSeverity,
        estimatedSinrDb: Float,
        noiseFloorDbm: Float,
        neighborCount: Int,
        lang: String
    ): List<SpectrumRecommendation> {
        val list = mutableListOf<SpectrumRecommendation>()

        if (isWifi) {
            list.add(
                SpectrumRecommendation(
                    title = when (lang) {
                        "ar" -> if (severity == InterferenceSeverity.LOW) "قناة Wi-Fi مستقرة" else "تغيير قناة Wi-Fi لتفادي الازدحام"
                        "zh" -> if (severity == InterferenceSeverity.LOW) "Wi-Fi 信道稳定" else "切换 Wi-Fi 信道以避开拥堵"
                        "ru" -> if (severity == InterferenceSeverity.LOW) "Канал Wi-Fi стабилен" else "Смените канал Wi-Fi во избежание заторов"
                        else -> if (severity == InterferenceSeverity.LOW) "Stable Wi-Fi Channel" else "Switch Wi-Fi Channel to Avoid Congestion"
                    },
                    detail = when (lang) {
                        "ar" -> "في نطاق 2.4 GHz التثبيت على القنوات 1 أو 6 أو 11 أو الانتقال إلى 5 GHz يقلل التداخل."
                        "zh" -> "在 2.4 GHz 频段锁定信道 1/6/11 或切换至 5 GHz 可明显减少重叠干扰。"
                        "ru" -> "В диапазоне 2,4 ГГц используйте каналы 1, 6 или 11 либо перейдите на 5 ГГц для снижения помех."
                        else -> "On 2.4 GHz, stick to non-overlapping channels 1, 6, or 11, or move to 5 GHz to reduce congestion."
                    },
                    actionHint = when (lang) {
                        "ar" -> "افحص تداخل نقاط الوصول المجاورة أو انتقل لشبكة 5 GHz."
                        "zh" -> "检查周围热点干扰或切换至 5 GHz Wi-Fi。"
                        "ru" -> "Проверьте помехи соседних точек доступа или перейдите на 5 ГГц."
                        else -> "Scan nearby access point overlap or switch to 5 GHz."
                    },
                    priority = if (severity == InterferenceSeverity.HIGH) RecommendationPriority.CRITICAL else RecommendationPriority.IMPROVE
                )
            )
            return list
        }

        if (scenario == SpectrumScenario.CO_CHANNEL || estimatedSinrDb < 5f) {
            val suggestLowerBand = bandName.contains("B3") || bandName.contains("B1") || bandName.contains("B7") || bandName.contains("n78")
            list.add(
                SpectrumRecommendation(
                    title = when (lang) {
                        "ar" -> "تقليل تداخل نفس القناة (Co-Channel / PCI)"
                        "zh" -> "减少同频/PCI 干扰 (Co-Channel)"
                        "ru" -> "Снижение внутриканальных помех (Co-Channel / PCI)"
                        else -> "Reduce Co-Channel / PCI Interference"
                    },
                    detail = when (lang) {
                        "ar" -> "قيمة SINR المقدرة (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) تشير لتداخل من أبراج مجاورة (${neighborCount} خلية مجاورة) على نفس التردد."
                        "zh" -> "估算 SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) 显示来自 ${neighborCount} 个邻区的同频干扰。"
                        "ru" -> "Расчётный SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) указывает на помехи от $neighborCount соседних сот на той же частоте."
                        else -> "Estimated SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) indicates overlap from $neighborCount neighbor cells on the same frequency."
                    },
                    actionHint = if (suggestLowerBand) {
                        when (lang) {
                            "ar" -> "جرّب قفل النطاق على تردد أقل ازدحاماً مثل B20 (800 MHz) أو B28 (700 MHz)."
                            "zh" -> "尝试在频段锁定中选择 B20 (800 MHz) 或 B28 (700 MHz) 等低拥堵频段。"
                            "ru" -> "Попробуйте зафиксировать менее загруженный диапазон B20 (800 МГц) или B28 (700 МГц)."
                            else -> "Try locking to a less-congested band such as B20 (800 MHz) or B28 (700 MHz) in Band Locking."
                        }
                    } else {
                        when (lang) {
                            "ar" -> "انتقل لموقع يمنح خط رؤية أوضح للبرج الرئيسي أو فعّل LTE Only."
                            "zh" -> "移动到对主基站视线更开阔的位置，或启用 LTE Only。"
                            "ru" -> "Переместитесь в зону лучшей видимости базовой станции или включите LTE Only."
                            else -> "Move toward clearer line-of-sight to the primary tower or enable LTE Only mode."
                        }
                    },
                    priority = RecommendationPriority.CRITICAL
                )
            )
        }

        if (scenario == SpectrumScenario.ADJACENT_CHANNEL) {
            list.add(
                SpectrumRecommendation(
                    title = when (lang) {
                        "ar" -> "معالجة تداخل القناة المجاورة (ACI)"
                        "zh" -> "处理邻道干扰 (ACI)"
                        "ru" -> "Устранение помех соседнего канала (ACI)"
                        else -> "Mitigate Adjacent Channel Interference (ACI)"
                    },
                    detail = when (lang) {
                        "ar" -> "يظهر تسرب طاقة قوي على حواف النطاق ($bandName) قد يقلل QAM ويزيد التذبذب."
                        "zh" -> "频段 ($bandName) 边缘出现能量泄漏，可能降低调制阶数 (QAM) 并增加抖动。"
                        "ru" -> "Наблюдается утечка мощности на границах канала ($bandName), снижающая QAM."
                        else -> "Strong shoulder energy leakage at the edges of $bandName may reduce QAM modulation and raise jitter."
                    },
                    actionHint = when (lang) {
                        "ar" -> "استخدم تثبيت النطاق لاختيار حامل منفصل مثل B1 (2100 MHz) أو B20."
                        "zh" -> "使用频段锁定切换至独立载波如 B1 (2100 MHz) 或 B20。"
                        "ru" -> "Используйте фиксацию диапазона для перехода на B1 (2100 МГц) или B20."
                        else -> "Use Band Locking to switch to an isolated carrier such as B1 (2100 MHz) or B20."
                    },
                    priority = RecommendationPriority.IMPROVE
                )
            )
        }

        if (scenario == SpectrumScenario.BROADBAND_NOISE || noiseFloorDbm > -99f) {
            list.add(
                SpectrumRecommendation(
                    title = when (lang) {
                        "ar" -> "ارتفاع أرضية الضوضاء (${noiseFloorDbm.toInt()} dBm)"
                        "zh" -> "本底噪声升高 (${noiseFloorDbm.toInt()} dBm)"
                        "ru" -> "Повышенный шумовой порог (${noiseFloorDbm.toInt()} dBm)"
                        else -> "Elevated Noise Floor (${noiseFloorDbm.toInt()} dBm)"
                    },
                    detail = when (lang) {
                        "ar" -> "ارتفاع الضوضاء الخلفية يقلل هامش SINR ويبطئ الرفع (Uplink)."
                        "zh" -> "背景噪声过高会压缩信噪比余量并降低上行速率。"
                        "ru" -> "Высокий фоновый шум снижает запас SINR и замедляет выгрузку (Uplink)."
                        else -> "High background noise shrinks SNR margin and throttles uplink throughput."
                    },
                    actionHint = when (lang) {
                        "ar" -> "ابتعد عن مصادر التداخل الكهرومغناطيسي (شواحن، أجهزة راوتر) وأعد الاختبار."
                        "zh" -> "远离强电磁干扰源（快充器、路由器等）后重新测速。"
                        "ru" -> "Отойдите от источников ЭМ-помех (быстрые зарядки, роутеры) и повторите тест."
                        else -> "Step away from electromagnetic interference sources and re-run diagnostics."
                    },
                    priority = RecommendationPriority.CRITICAL
                )
            )
        }

        if (severity == InterferenceSeverity.LOW || list.isEmpty()) {
            list.add(
                SpectrumRecommendation(
                    title = when (lang) {
                        "ar" -> "نقاء طيفي ممتاز في $bandName"
                        "zh" -> "$bandName 频谱纯净度极佳"
                        "ru" -> "Отличная чистота спектра в $bandName"
                        else -> "Clean Spectral Profile on $bandName"
                    },
                    detail = when (lang) {
                        "ar" -> "هامش SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) وأرضية الضوضاء (${noiseFloorDbm.toInt()} dBm) ضمن النطاق المثالي."
                        "zh" -> "当前 SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) 与本底噪声 (${noiseFloorDbm.toInt()} dBm) 均处于理想区间。"
                        "ru" -> "Запас SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) и шумовой порог (${noiseFloorDbm.toInt()} dBm) в норме."
                        else -> "SINR (${String.format(Locale.US, "%.1f", estimatedSinrDb)} dB) and noise floor (${noiseFloorDbm.toInt()} dBm) are within optimal limits."
                    },
                    actionHint = when (lang) {
                        "ar" -> "يُوصى بالبقاء على النطاق الحالي دون تغيير إعدادات القفل."
                        "zh" -> "建议保持当前频段，无需调整锁定设置。"
                        "ru" -> "Рекомендуется оставаться на текущем диапазоне без изменений."
                        else -> "Recommended to stay on your current band without changes."
                    },
                    priority = RecommendationPriority.HEALTHY
                )
            )
        } else {
            list.add(
                SpectrumRecommendation(
                    title = when (lang) {
                        "ar" -> "التحقق من تأثير التداخل على الكمون"
                        "zh" -> "验证干扰对延迟的影响"
                        "ru" -> "Проверьте влияние помех на задержку"
                        else -> "Verify Interference Impact on Latency"
                    },
                    detail = when (lang) {
                        "ar" -> "شغّل فحص Ping ومراقب الدقيقة الأخيرة للتأكد من هبوط Jitter تحت 15 ms."
                        "zh" -> "运行 Ping 测试与 60 秒实时监控，确认 Jitter 低于 15 ms。"
                        "ru" -> "Запустите тест Ping и 60-секундный график, чтобы убедиться, что Jitter ниже 15 мс."
                        else -> "Run ping diagnostics and check the 60s monitor to confirm jitter remains below 15 ms."
                    },
                    actionHint = when (lang) {
                        "ar" -> "راجع تبويب المراقبة لمتابعة استقرار الإشارة لمدة 60 ثانية."
                        "zh" -> "前往“监控”标签页观察 60 秒信号稳定性。"
                        "ru" -> "Откройте вкладку «Мониторинг» для контроля стабильности за 60 секунд."
                        else -> "Check the Monitor tab to observe 60s signal stability."
                    },
                    priority = RecommendationPriority.IMPROVE
                )
            )
        }

        return list
    }

    fun findNearestBinIndex(touchX: Float, canvasWidth: Float): Int {
        if (canvasWidth <= 0f) return 0
        val fraction = (touchX / canvasWidth).coerceIn(0f, 1f)
        return (fraction * (BIN_COUNT - 1)).toInt().coerceIn(0, BIN_COUNT - 1)
    }
}

@Composable
fun SpectrumAnalyzerMockCard(
    telemetry: NetworkTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    var selectedScenario by rememberSaveable { mutableStateOf(SpectrumScenario.LIVE_ADAPTIVE) }
    var isSweeping by rememberSaveable { mutableStateOf(true) }
    var sweepTick by remember { mutableIntStateOf(0) }
    var selectedBinIndex by remember { mutableStateOf<Int?>(null) }

    val peakHoldPowers = remember(selectedScenario, telemetry.fieldTest.servingCell?.bandLabel) {
        mutableStateListOf<Float>()
    }
    val waterfallHistory = remember(selectedScenario, telemetry.fieldTest.servingCell?.bandLabel) {
        mutableStateListOf<List<Float>>()
    }

    LaunchedEffect(isSweeping) {
        while (isSweeping) {
            delay(450L)
            sweepTick++
        }
    }

    val sweep = remember(telemetry, selectedScenario, sweepTick, s.langCode) {
        SpectrumAnalyzerEngine.generateSweep(
            snapshot = telemetry,
            scenario = selectedScenario,
            tick = sweepTick,
            lang = s.langCode
        )
    }

    // Update Peak-Hold & Waterfall trace each sweep
    LaunchedEffect(sweep) {
        if (peakHoldPowers.size != sweep.binPowersDbm.size) {
            peakHoldPowers.clear()
            peakHoldPowers.addAll(sweep.binPowersDbm)
        } else {
            sweep.binPowersDbm.forEachIndexed { i, v ->
                if (v > peakHoldPowers[i]) {
                    peakHoldPowers[i] = v
                } else {
                    // Gentle peak decay so transient spikes gradually settle
                    peakHoldPowers[i] = (peakHoldPowers[i] - 0.15f).coerceAtLeast(v)
                }
            }
        }
        waterfallHistory.add(0, sweep.binPowersDbm)
        if (waterfallHistory.size > 16) {
            waterfallHistory.removeAt(waterfallHistory.lastIndex)
        }
    }

    val severityAccent = when (sweep.severity) {
        InterferenceSeverity.LOW -> telemetryColors.excellent
        InterferenceSeverity.MODERATE -> telemetryColors.fair
        InterferenceSeverity.HIGH -> telemetryColors.poor
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("spectrum_analyzer_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, severityAccent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header + Simulation Badge + Play/Pause/Reset Controls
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
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = severityAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.spectrum_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = stringResource(R.string.spectrum_mock_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${sweep.bandDisplayName} • ${sweep.channelBandwidthMhz.toInt()} MHz",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isSweeping = !isSweeping },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spectrum_toggle_sweep_btn")
                    ) {
                        Icon(
                            imageVector = if (isSweeping) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (isSweeping) R.string.spectrum_pause_cd else R.string.spectrum_resume_cd),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = {
                            peakHoldPowers.clear()
                            waterfallHistory.clear()
                            sweepTick++
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spectrum_reset_peak_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.spectrum_reset_peak_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Interference Status Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = severityAccent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, severityAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sweep.interferenceLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = severityAccent,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            R.string.spectrum_interference_badge,
                            sweep.interferenceScorePercent,
                            stringResource(sweep.severity.labelRes)
                        ),
                        style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = severityAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Scenario Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpectrumScenario.entries.forEach { scenario ->
                    FilterChip(
                        selected = selectedScenario == scenario,
                        onClick = {
                            selectedScenario = scenario
                            selectedBinIndex = null
                            sweepTick++
                        },
                        label = { Text(stringResource(scenario.labelRes), fontSize = 11.sp) },
                        modifier = Modifier.testTag("spectrum_scenario_${scenario.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // RF Telemetry KPI Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpectrumMetricPill(
                    label = stringResource(R.string.spectrum_center_freq),
                    value = String.format(Locale.US, "%.1f MHz", sweep.centerFreqMhz),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                SpectrumMetricPill(
                    label = stringResource(R.string.spectrum_noise_floor),
                    value = "${sweep.noiseFloorDbm.toInt()} dBm",
                    accent = if (sweep.noiseFloorDbm > -99f) telemetryColors.fair else telemetryColors.good,
                    modifier = Modifier.weight(1f)
                )
                SpectrumMetricPill(
                    label = stringResource(R.string.spectrum_est_sinr),
                    value = String.format(Locale.US, "%.1f dB", sweep.estimatedSinrDb),
                    accent = when {
                        sweep.estimatedSinrDb >= 13f -> telemetryColors.excellent
                        sweep.estimatedSinrDb >= 4f -> telemetryColors.fair
                        else -> telemetryColors.poor
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive Frequency Inspector
            val binIdx = selectedBinIndex?.coerceIn(0, sweep.binFrequenciesMhz.lastIndex)
            if (binIdx != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val f = sweep.binFrequenciesMhz[binIdx]
                val p = sweep.binPowersDbm[binIdx]
                val deltaFreq = f - sweep.centerFreqMhz
                val margin = p - sweep.noiseFloorDbm
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.2f MHz (%+.1f MHz)", f, deltaFreq),
                            style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f dBm • +%d dB", p, margin.toInt()),
                            style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // NOC Spectrum FFT + Waterfall Surface
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    NocSpectrumCanvas(
                        sweep = sweep,
                        peakHoldPowers = peakHoldPowers.toList(),
                        waterfallHistory = waterfallHistory.toList(),
                        selectedBinIndex = binIdx,
                        onSelectBin = { selectedBinIndex = it }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Legend Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SpectrumLegendDot(stringResource(R.string.spectrum_live_sweep), telemetryColors.download)
                        SpectrumLegendDot(stringResource(R.string.spectrum_peak_hold), telemetryColors.fair)
                        SpectrumLegendDot(stringResource(R.string.spectrum_est_sinr), telemetryColors.poor)
                        SpectrumLegendDot(stringResource(R.string.spectrum_center_freq), telemetryColors.upload)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            // Technical Recommendations Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.TipsAndUpdates,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.spectrum_recs_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sweep.recommendations.forEachIndexed { idx, rec ->
                    RecommendationRowCard(
                        recommendation = rec,
                        modifier = Modifier.testTag("spectrum_rec_$idx")
                    )
                }
            }
        }
    }
}

@Composable
private fun NocSpectrumCanvas(
    sweep: SpectrumSweepSnapshot,
    peakHoldPowers: List<Float>,
    waterfallHistory: List<List<Float>>,
    selectedBinIndex: Int?,
    onSelectBin: (Int?) -> Unit
) {
    val telemetryColors = LocalTelemetryColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    val cdSpectrum = stringResource(R.string.cd_spectrum_analyzer)

    val minDbm = -125f
    val maxDbm = -35f
    val yTicks = listOf(-40, -60, -80, -100, -120)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. FFT Power Spectrum Plot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(174.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(38.dp)
                        .height(164.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    yTicks.forEach { tick ->
                        Text(
                            text = "$tick",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .testTag("spectrum_fft_canvas")
                        .semantics { contentDescription = cdSpectrum }
                        .pointerInput(sweep.binPowersDbm.size) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val idx = SpectrumAnalyzerEngine.findNearestBinIndex(
                                        touchX = offset.x,
                                        canvasWidth = size.width.toFloat()
                                    )
                                    onSelectBin(if (idx == selectedBinIndex) null else idx)
                                }
                            )
                        }
                        .pointerInput(sweep.binPowersDbm.size) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    onSelectBin(
                                        SpectrumAnalyzerEngine.findNearestBinIndex(
                                            touchX = offset.x,
                                            canvasWidth = size.width.toFloat()
                                        )
                                    )
                                },
                                onDrag = { change, _ ->
                                    onSelectBin(
                                        SpectrumAnalyzerEngine.findNearestBinIndex(
                                            touchX = change.position.x,
                                            canvasWidth = size.width.toFloat()
                                        )
                                    )
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padV = 8.dp.toPx()
                    val usableH = (h - padV * 2).coerceAtLeast(1f)
                    val binCount = sweep.binPowersDbm.size.coerceAtLeast(2)

                    fun dbmToY(dbm: Float): Float {
                        val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
                        return padV + usableH * (1f - norm)
                    }

                    fun binToX(idx: Int): Float {
                        return (idx.toFloat() / (binCount - 1).toFloat()) * w
                    }

                    fun freqToX(freqMhz: Double): Float {
                        val startF = sweep.binFrequenciesMhz.firstOrNull() ?: return 0f
                        val endF = sweep.binFrequenciesMhz.lastOrNull() ?: return w
                        val span = (endF - startF).coerceAtLeast(1.0)
                        return (((freqMhz - startF) / span).toFloat().coerceIn(0f, 1f)) * w
                    }

                    val dashed = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    // Active Channel Bandwidth Mask Band
                    val maskLeftX = freqToX(sweep.centerFreqMhz - sweep.channelBandwidthMhz / 2.0)
                    val maskRightX = freqToX(sweep.centerFreqMhz + sweep.channelBandwidthMhz / 2.0)
                    drawRect(
                        color = telemetryColors.upload.copy(alpha = 0.08f),
                        topLeft = Offset(maskLeftX, padV),
                        size = Size((maskRightX - maskLeftX).coerceAtLeast(2f), usableH)
                    )
                    drawLine(
                        color = telemetryColors.upload.copy(alpha = 0.35f),
                        start = Offset(maskLeftX, padV),
                        end = Offset(maskLeftX, h - padV),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashed
                    )
                    drawLine(
                        color = telemetryColors.upload.copy(alpha = 0.35f),
                        start = Offset(maskRightX, padV),
                        end = Offset(maskRightX, h - padV),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashed
                    )

                    // Horizontal Gridlines (-40..-120 dBm)
                    yTicks.forEach { tick ->
                        val y = dbmToY(tick.toFloat())
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashed
                        )
                    }

                    // Noise Floor Reference Line
                    val noiseY = dbmToY(sweep.noiseFloorDbm)
                    drawLine(
                        color = telemetryColors.fair.copy(alpha = 0.45f),
                        start = Offset(0f, noiseY),
                        end = Offset(w, noiseY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 5f), 0f)
                    )

                    // Peak-Hold Trace
                    if (peakHoldPowers.size == binCount) {
                        val peakPath = Path()
                        peakHoldPowers.forEachIndexed { idx, p ->
                            val x = binToX(idx)
                            val y = dbmToY(p)
                            if (idx == 0) peakPath.moveTo(x, y) else peakPath.lineTo(x, y)
                        }
                        drawPath(
                            path = peakPath,
                            color = telemetryColors.fair.copy(alpha = 0.65f),
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                            )
                        )
                    }

                    // Live FFT Trace & Gradient Area Fill
                    val livePath = Path()
                    val fillPath = Path()
                    val baseY = h - padV
                    sweep.binPowersDbm.forEachIndexed { idx, p ->
                        val x = binToX(idx)
                        val y = dbmToY(p)
                        if (idx == 0) {
                            livePath.moveTo(x, y)
                            fillPath.moveTo(x, baseY)
                            fillPath.lineTo(x, y)
                        } else {
                            livePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, baseY)
                    fillPath.close()

                    val traceColor = when (sweep.severity) {
                        InterferenceSeverity.LOW -> telemetryColors.download
                        InterferenceSeverity.MODERATE -> telemetryColors.upload
                        InterferenceSeverity.HIGH -> telemetryColors.fair
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(traceColor.copy(alpha = 0.30f), Color.Transparent),
                            startY = padV,
                            endY = baseY
                        )
                    )
                    drawPath(
                        path = livePath,
                        color = traceColor,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Interference Spur Markers
                    sweep.spurs.forEach { spur ->
                        val sx = binToX(spur.binIndex)
                        val sy = dbmToY(spur.powerDbm)
                        drawCircle(
                            color = telemetryColors.poor.copy(alpha = 0.30f),
                            radius = 7.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                        drawCircle(
                            color = telemetryColors.poor,
                            radius = 3.5.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }

                    // Selected Crosshair Marker
                    if (selectedBinIndex != null) {
                        val sx = binToX(selectedBinIndex)
                        val sy = dbmToY(sweep.binPowersDbm[selectedBinIndex])
                        drawLine(
                            color = crosshairColor,
                            start = Offset(sx, padV),
                            end = Offset(sx, baseY),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                        )
                        drawCircle(
                            color = crosshairColor,
                            radius = 4.5.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. Mini NOC Waterfall Spectrogram Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.width(38.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = "WF",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    val rows = waterfallHistory.size.coerceAtLeast(1)
                    val rowH = size.height / rows.toFloat()
                    waterfallHistory.forEachIndexed { rIdx, rowBins ->
                        val cols = rowBins.size.coerceAtLeast(1)
                        val cellW = size.width / cols.toFloat()
                        rowBins.forEachIndexed { cIdx, pDbm ->
                            val norm = ((pDbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
                            val cellColor = when {
                                norm >= 0.72f -> telemetryColors.poor.copy(alpha = 0.85f)
                                norm >= 0.52f -> telemetryColors.fair.copy(alpha = 0.78f)
                                norm >= 0.34f -> telemetryColors.download.copy(alpha = 0.65f)
                                norm >= 0.18f -> telemetryColors.upload.copy(alpha = 0.35f)
                                else -> telemetryColors.upload.copy(alpha = 0.08f)
                            }
                            drawRect(
                                color = cellColor,
                                topLeft = Offset(cIdx * cellW, rIdx * rowH),
                                size = Size(cellW + 0.8f, rowH + 0.8f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // X-Axis Frequency Labels
            val halfSpan = sweep.spanMhz / 2.0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(-halfSpan, -halfSpan / 2.0, 0.0, halfSpan / 2.0, halfSpan).forEach { offsetMhz ->
                    val label = if (abs(offsetMhz) < 0.05) {
                        String.format(Locale.US, "%.0fM", sweep.centerFreqMhz)
                    } else {
                        String.format(Locale.US, "%+.0fM", offsetMhz)
                    }
                    Text(
                        text = label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SpectrumMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = TabularMonoStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SpectrumLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RecommendationRowCard(
    recommendation: SpectrumRecommendation,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val (accent, icon) = when (recommendation.priority) {
        RecommendationPriority.CRITICAL -> telemetryColors.poor to Icons.Rounded.WarningAmber
        RecommendationPriority.IMPROVE -> telemetryColors.fair to Icons.Rounded.AutoAwesome
        RecommendationPriority.HEALTHY -> telemetryColors.excellent to Icons.Rounded.CheckCircle
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recommendation.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = recommendation.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = recommendation.actionHint,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
