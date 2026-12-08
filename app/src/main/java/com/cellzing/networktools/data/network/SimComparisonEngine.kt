package com.cellzing.networktools.data.network

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class SimWinnerSlot {
    SIM_1,
    SIM_2,
    TIE
}

data class SimSlotMeasurement(
    val slotIndex: Int,
    val subscriptionId: Int = -1,
    val displayName: String = "SIM $slotIndex",
    val carrierName: String = "--",
    val isDefaultData: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distanceFromAnchorMeters: Float? = null,
    val signalDbm: Int? = null,
    val rsrpDbm: Int? = null,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null,
    val networkTypeLabel: String = "--",
    val bandLabel: String = "--",
    val signalQuality: SignalQuality = SignalQuality.NONE,
    val pingMs: Double? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val serverLabel: String? = null,
    val progressFraction: Float = 0f,
    val liveSpeedMbps: Double = 0.0,
    val isMeasuring: Boolean = false,
    val isCompleted: Boolean = false,
    val requiresDataSwitchHint: Boolean = false,
    val statusMessage: String = ""
)

data class SimComparisonVerdict(
    val overallWinner: SimWinnerSlot,
    val sim1Score: Double,
    val sim2Score: Double,
    val downloadWinner: SimWinnerSlot,
    val uploadWinner: SimWinnerSlot,
    val latencyWinner: SimWinnerSlot,
    val coverageWinner: SimWinnerSlot,
    val comparedMetricCount: Int,
    val sameLocationConfirmed: Boolean?,
    val locationDeltaMeters: Float?,
    val timeDeltaSeconds: Long,
    val headline: String,
    val recommendation: String
)

data class SimComparisonUiState(
    val sim1Result: SimSlotMeasurement? = null,
    val sim2Result: SimSlotMeasurement? = null,
    val activeTestingSlot: Int? = null,
    val isSequentialRunning: Boolean = false,
    val testSizeMb: Int = 1,
    val anchorLocation: GeoCoordinate? = null,
    val verdict: SimComparisonVerdict? = null
)

object SimComparisonEvaluator {

    private const val SAME_LOCATION_THRESHOLD_METERS = 35f

    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return (earthRadiusMeters * c).toFloat()
    }

    fun evaluate(
        sim1: SimSlotMeasurement?,
        sim2: SimSlotMeasurement?,
        languageCode: String = java.util.Locale.getDefault().language
    ): SimComparisonVerdict? {
        if (sim1 == null || sim2 == null) return null
        if (sim1.isMeasuring || sim2.isMeasuring) return null

        val lang = com.cellzing.networktools.ui.i18n.AppStrings.resolveLanguage(languageCode)

        val dlWinner = compareHigherBetter(sim1.downloadMbps, sim2.downloadMbps, toleranceRatio = 0.05)
        val ulWinner = compareHigherBetter(sim1.uploadMbps, sim2.uploadMbps, toleranceRatio = 0.05)
        val latencyWinner = compareLowerBetter(sim1.pingMs, sim2.pingMs, toleranceRatio = 0.06)

        val cov1 = computeCoverageScore(sim1)
        val cov2 = computeCoverageScore(sim2)
        val coverageWinner = compareHigherBetter(cov1, cov2, toleranceRatio = 0.04)

        var sim1Weighted = 0.0
        var sim2Weighted = 0.0
        var totalWeight = 0.0
        var comparedMetrics = 0

        if (sim1.downloadMbps != null && sim2.downloadMbps != null) {
            val maxDl = maxOf(sim1.downloadMbps, sim2.downloadMbps, 0.1)
            sim1Weighted += 0.38 * (sim1.downloadMbps / maxDl)
            sim2Weighted += 0.38 * (sim2.downloadMbps / maxDl)
            totalWeight += 0.38
            comparedMetrics++
        }
        if (sim1.uploadMbps != null && sim2.uploadMbps != null) {
            val maxUl = maxOf(sim1.uploadMbps, sim2.uploadMbps, 0.1)
            sim1Weighted += 0.18 * (sim1.uploadMbps / maxUl)
            sim2Weighted += 0.18 * (sim2.uploadMbps / maxUl)
            totalWeight += 0.18
            comparedMetrics++
        }
        if (sim1.pingMs != null && sim2.pingMs != null) {
            val minPing = minOf(sim1.pingMs, sim2.pingMs).coerceAtLeast(1.0)
            sim1Weighted += 0.19 * (minPing / sim1.pingMs.coerceAtLeast(1.0))
            sim2Weighted += 0.19 * (minPing / sim2.pingMs.coerceAtLeast(1.0))
            totalWeight += 0.19
            comparedMetrics++
        }
        if (cov1 != null && cov2 != null) {
            sim1Weighted += 0.25 * cov1
            sim2Weighted += 0.25 * cov2
            totalWeight += 0.25
            comparedMetrics++
        }

        val sim1NormScore = if (totalWeight > 0.0) ((sim1Weighted / totalWeight) * 100.0) else 0.0
        val sim2NormScore = if (totalWeight > 0.0) ((sim2Weighted / totalWeight) * 100.0) else 0.0

        val overallWinner = when {
            comparedMetrics == 0 -> SimWinnerSlot.TIE
            kotlin.math.abs(sim1NormScore - sim2NormScore) < 2.5 -> SimWinnerSlot.TIE
            sim1NormScore > sim2NormScore -> SimWinnerSlot.SIM_1
            else -> SimWinnerSlot.SIM_2
        }

        val locationDeltaMeters = if (
            sim1.latitude != null && sim1.longitude != null &&
            sim2.latitude != null && sim2.longitude != null
        ) {
            haversineDistanceMeters(sim1.latitude, sim1.longitude, sim2.latitude, sim2.longitude)
        } else {
            null
        }
        val sameLocationConfirmed = locationDeltaMeters?.let { it <= SAME_LOCATION_THRESHOLD_METERS }
        val timeDeltaSeconds = kotlin.math.abs(sim1.timestampMillis - sim2.timestampMillis) / 1000L

        val needsSpeedCompletion = (sim1.downloadMbps == null || sim2.downloadMbps == null)
        val sim1Name = "SIM 1 (${sim1.carrierName})"
        val sim2Name = "SIM 2 (${sim2.carrierName})"

        val headline = when {
            needsSpeedCompletion && overallWinner == SimWinnerSlot.SIM_1 -> when (lang) {
                "ar" -> "تغطية $sim1Name متفوقة مبدئياً (أكمل سرعة الشريحة الأخرى)"
                "zh" -> "$sim1Name 覆盖暂优（请完成另一张 SIM 卡测速）"
                "ru" -> "Покрытие $sim1Name лучше (проверьте скорость 2-й SIM)"
                else -> "$sim1Name leads on coverage (complete other SIM speed test)"
            }
            needsSpeedCompletion && overallWinner == SimWinnerSlot.SIM_2 -> when (lang) {
                "ar" -> "تغطية $sim2Name متفوقة مبدئياً (أكمل سرعة الشريحة الأخرى)"
                "zh" -> "$sim2Name 覆盖暂优（请完成另一张 SIM 卡测速）"
                "ru" -> "Покрытие $sim2Name лучше (проверьте скорость 1-й SIM)"
                else -> "$sim2Name leads on coverage (complete other SIM speed test)"
            }
            overallWinner == SimWinnerSlot.SIM_1 -> when (lang) {
                "ar" -> "الشبكة الأفضل أداءً: $sim1Name"
                "zh" -> "综合表现最佳：$sim1Name"
                "ru" -> "Лучшая сеть: $sim1Name"
                else -> "Best overall network: $sim1Name"
            }
            overallWinner == SimWinnerSlot.SIM_2 -> when (lang) {
                "ar" -> "الشبكة الأفضل أداءً: $sim2Name"
                "zh" -> "综合表现最佳：$sim2Name"
                "ru" -> "Лучшая сеть: $sim2Name"
                else -> "Best overall network: $sim2Name"
            }
            else -> when (lang) {
                "ar" -> "أداء متقارب بين $sim1Name و $sim2Name"
                "zh" -> "$sim1Name 与 $sim2Name 表现相近"
                "ru" -> "Близкие результаты: $sim1Name и $sim2Name"
                else -> "Close performance between $sim1Name and $sim2Name"
            }
        }

        val s1 = sim1NormScore.roundToInt()
        val s2 = sim2NormScore.roundToInt()
        val recommendation = buildString {
            when (overallWinner) {
                SimWinnerSlot.SIM_1 -> append(
                    when (lang) {
                        "ar" -> "حققت $sim1Name نتيجة $s1/100 مقابل $s2/100 لشريحة SIM 2."
                        "zh" -> "$sim1Name 得分 $s1/100，SIM 2 得分 $s2/100。"
                        "ru" -> "$sim1Name набрала $s1/100 против $s2/100 у SIM 2."
                        else -> "$sim1Name scored $s1/100 vs $s2/100 for SIM 2."
                    }
                )
                SimWinnerSlot.SIM_2 -> append(
                    when (lang) {
                        "ar" -> "حققت $sim2Name نتيجة $s2/100 مقابل $s1/100 لشريحة SIM 1."
                        "zh" -> "$sim2Name 得分 $s2/100，SIM 1 得分 $s1/100。"
                        "ru" -> "$sim2Name набрала $s2/100 против $s1/100 у SIM 1."
                        else -> "$sim2Name scored $s2/100 vs $s1/100 for SIM 1."
                    }
                )
                SimWinnerSlot.TIE -> append(
                    when (lang) {
                        "ar" -> "تقاربت نتائج الشريحتين ($s1 مقابل $s2 من 100)."
                        "zh" -> "两张 SIM 卡得分相近 ($s1 对 $s2，满分 100)。"
                        "ru" -> "Результаты обеих SIM близки ($s1 и $s2 из 100)."
                        else -> "Both SIMs scored similarly ($s1 vs $s2 out of 100)."
                    }
                )
            }
            if (needsSpeedCompletion) {
                append(
                    when (lang) {
                        "ar" -> " تم رصد الإشارة لكلتا الشريحتين؛ بدّل بيانات الجوال للشريحة غير النشطة وأعد قياسها هنا لمقارنة السرعة الكاملة."
                        "zh" -> " 已采集两张卡的信号；请切换默认移动数据卡并在此重新测速以完成对比。"
                        "ru" -> " Сигнал снят для обеих SIM; переключите мобильные данные на неактивную SIM и повторите замер."
                        else -> " Signal was captured for both SIMs; switch mobile data to the inactive SIM and re-measure here for a full speed comparison."
                    }
                )
            } else {
                val dlDesc = when (dlWinner) {
                    SimWinnerSlot.SIM_1 -> when (lang) {
                        "ar" -> "التنزيل أسرع على SIM 1"
                        "zh" -> "SIM 1 下载更快"
                        "ru" -> "Скачивание быстрее на SIM 1"
                        else -> "Download is faster on SIM 1"
                    }
                    SimWinnerSlot.SIM_2 -> when (lang) {
                        "ar" -> "التنزيل أسرع على SIM 2"
                        "zh" -> "SIM 2 下载更快"
                        "ru" -> "Скачивание быстрее на SIM 2"
                        else -> "Download is faster on SIM 2"
                    }
                    SimWinnerSlot.TIE -> when (lang) {
                        "ar" -> "سرعة التنزيل متقاربة"
                        "zh" -> "下载速度相近"
                        "ru" -> "Скорость скачивания близкая"
                        else -> "Download speeds are close"
                    }
                }
                val latDesc = when (latencyWinner) {
                    SimWinnerSlot.SIM_1 -> when (lang) {
                        "ar" -> "واستجابة SIM 1 أقل تأخيراً"
                        "zh" -> "且 SIM 1 延迟更低"
                        "ru" -> "и задержка ниже на SIM 1"
                        else -> "with lower latency on SIM 1"
                    }
                    SimWinnerSlot.SIM_2 -> when (lang) {
                        "ar" -> "واستجابة SIM 2 أقل تأخيراً"
                        "zh" -> "且 SIM 2 延迟更低"
                        "ru" -> "и задержка ниже на SIM 2"
                        else -> "with lower latency on SIM 2"
                    }
                    SimWinnerSlot.TIE -> when (lang) {
                        "ar" -> "وزمن الاستجابة متقارب"
                        "zh" -> "且延迟相近"
                        "ru" -> "и пинг сопоставимый"
                        else -> "with similar latency"
                    }
                }
                val sep = if (lang == "zh") "，" else " "
                val end = if (lang == "zh") "。" else "."
                append(" $dlDesc$sep$latDesc$end")
            }
            if (sameLocationConfirmed == false && locationDeltaMeters != null) {
                val dist = locationDeltaMeters.roundToInt()
                append(
                    when (lang) {
                        "ar" -> " ملاحظة: تم القياس بفارق مسافة ${dist}م؛ يُفضل القياس في نفس النقطة للدقة."
                        "zh" -> " 注意：两次测量相距 ${dist}米；建议在同一位置测试以保证准确。"
                        "ru" -> " Примечание: замеры разделяют ${dist} м; для точности тестируйте в одной точке."
                        else -> " Note: measurements were ${dist}m apart; test at the same spot for accuracy."
                    }
                )
            }
        }

        return SimComparisonVerdict(
            overallWinner = overallWinner,
            sim1Score = sim1NormScore,
            sim2Score = sim2NormScore,
            downloadWinner = dlWinner,
            uploadWinner = ulWinner,
            latencyWinner = latencyWinner,
            coverageWinner = coverageWinner,
            comparedMetricCount = comparedMetrics,
            sameLocationConfirmed = sameLocationConfirmed,
            locationDeltaMeters = locationDeltaMeters,
            timeDeltaSeconds = timeDeltaSeconds,
            headline = headline,
            recommendation = recommendation
        )
    }

    fun computeCoverageScore(m: SimSlotMeasurement): Double? {
        val dbm = m.rsrpDbm ?: m.signalDbm ?: return null
        val rsrpNorm = ((dbm + 130.0) / 65.0).coerceIn(0.0, 1.0)
        val sinrNorm = m.sinrDb?.let { ((it + 10.0) / 35.0).coerceIn(0.0, 1.0) }
        return if (sinrNorm != null) {
            (0.70 * rsrpNorm) + (0.30 * sinrNorm)
        } else {
            rsrpNorm
        }
    }

    private fun compareHigherBetter(
        v1: Double?,
        v2: Double?,
        toleranceRatio: Double
    ): SimWinnerSlot {
        if (v1 == null || v2 == null) return SimWinnerSlot.TIE
        val scale = maxOf(kotlin.math.abs(v1), kotlin.math.abs(v2), 1.0)
        return when {
            kotlin.math.abs(v1 - v2) <= scale * toleranceRatio -> SimWinnerSlot.TIE
            v1 > v2 -> SimWinnerSlot.SIM_1
            else -> SimWinnerSlot.SIM_2
        }
    }

    private fun compareLowerBetter(
        v1: Double?,
        v2: Double?,
        toleranceRatio: Double
    ): SimWinnerSlot {
        if (v1 == null || v2 == null) return SimWinnerSlot.TIE
        val scale = maxOf(kotlin.math.abs(v1), kotlin.math.abs(v2), 1.0)
        return when {
            kotlin.math.abs(v1 - v2) <= scale * toleranceRatio -> SimWinnerSlot.TIE
            v1 < v2 -> SimWinnerSlot.SIM_1
            else -> SimWinnerSlot.SIM_2
        }
    }
}
