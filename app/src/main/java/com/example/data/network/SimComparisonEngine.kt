package com.example.data.network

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
        sim2: SimSlotMeasurement?
    ): SimComparisonVerdict? {
        if (sim1 == null || sim2 == null) return null
        if (sim1.isMeasuring || sim2.isMeasuring) return null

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
            needsSpeedCompletion && overallWinner == SimWinnerSlot.SIM_1 ->
                "تغطية $sim1Name متفوقة مبدئياً (أكمل سرعة الشريحة الأخرى)"
            needsSpeedCompletion && overallWinner == SimWinnerSlot.SIM_2 ->
                "تغطية $sim2Name متفوقة مبدئياً (أكمل سرعة الشريحة الأخرى)"
            overallWinner == SimWinnerSlot.SIM_1 ->
                "الشبكة الأفضل أداءً: $sim1Name"
            overallWinner == SimWinnerSlot.SIM_2 ->
                "الشبكة الأفضل أداءً: $sim2Name"
            else ->
                "أداء متقارب بين $sim1Name و $sim2Name"
        }

        val recommendation = buildString {
            when (overallWinner) {
                SimWinnerSlot.SIM_1 -> append("حققت $sim1Name نتيجة ${sim1NormScore.roundToInt()}/100 مقابل ${sim2NormScore.roundToInt()}/100 لشريحة SIM 2.")
                SimWinnerSlot.SIM_2 -> append("حققت $sim2Name نتيجة ${sim2NormScore.roundToInt()}/100 مقابل ${sim1NormScore.roundToInt()}/100 لشريحة SIM 1.")
                SimWinnerSlot.TIE -> append("تقاربت نتائج الشريحتين (${sim1NormScore.roundToInt()} مقابل ${sim2NormScore.roundToInt()} من 100).")
            }
            if (needsSpeedCompletion) {
                append(" تم رصد الإشارة لكلتا الشريحتين؛ بدّل بيانات الجوال للشريحة غير النشطة وأعد قياسها هنا لمقارنة السرعة الكاملة.")
            } else {
                val dlDesc = when (dlWinner) {
                    SimWinnerSlot.SIM_1 -> "التنزيل أسرع على SIM 1"
                    SimWinnerSlot.SIM_2 -> "التنزيل أسرع على SIM 2"
                    SimWinnerSlot.TIE -> "سرعة التنزيل متقاربة"
                }
                val latDesc = when (latencyWinner) {
                    SimWinnerSlot.SIM_1 -> "واستجابة SIM 1 أقل تأخيراً"
                    SimWinnerSlot.SIM_2 -> "واستجابة SIM 2 أقل تأخيراً"
                    SimWinnerSlot.TIE -> "وزمن الاستجابة متقارب"
                }
                append(" $dlDesc $latDesc.")
            }
            if (sameLocationConfirmed == false && locationDeltaMeters != null) {
                append(" ملاحظة: تم القياس بفارق مسافة ${locationDeltaMeters.roundToInt()}م؛ يُفضل القياس في نفس النقطة للدقة.")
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
