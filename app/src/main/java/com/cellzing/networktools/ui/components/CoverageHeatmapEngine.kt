package com.cellzing.networktools.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.network.SlippyMapMath
import com.cellzing.networktools.ui.i18n.AppStrings
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val ZONE_DEAD = "DEAD_ZONE"
const val ZONE_GOOD = "GOOD_COVERAGE"
const val ZONE_ROUTE = "ROUTE_SAMPLE"

enum class MapLayerMode(val arabicLabel: String) {
    HEATMAP_AND_ROUTE("الخريطة الحرارية + المسار"),
    HEATMAP_ONLY("كثافة التغطية الحرارية (Heatmap)"),
    PINS_ONLY("النقاط فقط (Pins)");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        HEATMAP_AND_ROUTE -> strings.mapLayerHeatmapRoute
        HEATMAP_ONLY -> strings.mapLayerHeatmapOnly
        PINS_ONLY -> strings.mapLayerPinsOnly
    }
}

enum class VicinityRange(val arabicLabel: String, val maxMeters: Double?) {
    ALL("كامل البيانات", null),
    NEAR_1KM("محيط 1 كم", 1000.0),
    MID_3KM("محيط 3 كم", 3000.0),
    FAR_5KM("محيط 5 كم", 5000.0);

    fun localizedLabel(strings: AppStrings): String = when (this) {
        ALL -> strings.mapVicinityAll
        NEAR_1KM -> strings.mapVicinity1km
        MID_3KM -> strings.mapVicinity3km
        FAR_5KM -> strings.mapVicinity5km
    }
}

data class VicinitySignalStats(
    val totalCount: Int = 0,
    val strongCount: Int = 0,
    val goodCount: Int = 0,
    val fairCount: Int = 0,
    val weakCount: Int = 0,
    val averageDbm: Int? = null,
    val strongPercent: Int = 0,
    val goodPercent: Int = 0,
    val fairPercent: Int = 0,
    val weakPercent: Int = 0
)

data class AggregatedHeatCluster(
    val screenCenter: Offset,
    val latitude: Double,
    val longitude: Double,
    val avgIntensity: Float,
    val avgDbm: Int?,
    val minDbm: Int?,
    val maxDbm: Int?,
    val sampleCount: Int,
    val dominantTech: String,
    val latestTimestampMillis: Long
)

data class RouteSegmentRender(
    val start: Offset,
    val end: Offset,
    val startColor: Color,
    val endColor: Color
)

data class RouteNodeRender(
    val center: Offset,
    val color: Color,
    val spot: SignalSpotEntity
)

data class ViewportHeatmapRenderData(
    val clusters: List<AggregatedHeatCluster>,
    val routeSegments: List<RouteSegmentRender>,
    val routeNodes: List<RouteNodeRender>
)

data class CoverageAnalytics(
    val totalSamples: Int = 0,
    val routeSamples: Int = 0,
    val manualBookmarks: Int = 0,
    val averageDbm: Int? = null,
    val strongPercent: Int = 0,
    val weakPercent: Int = 0,
    val traveledDistanceMeters: Double = 0.0
)

object CoverageHeatmapEngine {

    // High-contrast NOC Dark / Low-Light thermal spectrum (avoids muddy midtones & low-light glare)
    private val DarkColorWeak = Color(0xFFFF4D6D)      // -120 dBm (Dead / Critical)
    private val DarkColorFair = Color(0xFFFFC83D)      // -100 dBm (Fair)
    private val DarkColorGood = Color(0xFF22D3EE)      // -83 dBm (Good)
    private val DarkColorStrong = Color(0xFF14F1B2)    // -65 dBm (Excellent)

    // Saturated daytime thermal spectrum for Light Mode readability
    private val LightColorWeak = Color(0xFFD91E43)
    private val LightColorFair = Color(0xFFD97706)
    private val LightColorGood = Color(0xFF0284C7)
    private val LightColorStrong = Color(0xFF059669)

    fun heatSpectrumColors(isDarkNoc: Boolean = true): List<Color> = if (isDarkNoc) {
        listOf(DarkColorWeak, DarkColorFair, DarkColorGood, DarkColorStrong)
    } else {
        listOf(LightColorWeak, LightColorFair, LightColorGood, LightColorStrong)
    }

    fun normalizeSignalIntensity(spot: SignalSpotEntity): Float {
        val dbm = spot.signalDbm
        if (dbm != null) {
            return ((dbm - (-120f)) / (-65f - (-120f))).coerceIn(0f, 1f)
        }
        return when (spot.zoneCategory) {
            ZONE_DEAD -> 0.12f
            ZONE_GOOD -> 0.85f
            else -> 0.50f
        }
    }

    fun intensityToHeatColor(intensity: Float, isDarkNoc: Boolean = true): Color {
        val t = intensity.coerceIn(0f, 1f)
        val weak = if (isDarkNoc) DarkColorWeak else LightColorWeak
        val fair = if (isDarkNoc) DarkColorFair else LightColorFair
        val good = if (isDarkNoc) DarkColorGood else LightColorGood
        val strong = if (isDarkNoc) DarkColorStrong else LightColorStrong
        return when {
            t < 0.35f -> lerp(weak, fair, t / 0.35f)
            t < 0.68f -> lerp(fair, good, (t - 0.35f) / 0.33f)
            else -> lerp(good, strong, (t - 0.68f) / 0.32f)
        }
    }

    fun formatDbmBandLabel(dbm: Int?, strings: AppStrings? = null): String = if (strings != null) {
        when {
            dbm == null -> strings.unspecified
            dbm >= -85 -> strings.mapBandExcellent
            dbm >= -96 -> strings.mapBandGood
            dbm >= -106 -> strings.mapBandFair
            else -> strings.mapBandWeak
        }
    } else {
        when {
            dbm == null -> "غير محدد"
            dbm >= -85 -> "تغطية ممتازة"
            dbm >= -96 -> "تغطية جيدة"
            dbm >= -106 -> "تغطية متوسطة"
            else -> "تغطية ضعيفة / ميتة"
        }
    }

    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val earthRadiusM = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusM * c
    }

    fun buildCoverageAnalytics(spots: List<SignalSpotEntity>): CoverageAnalytics {
        if (spots.isEmpty()) return CoverageAnalytics()

        val dbmList = spots.mapNotNull { it.signalDbm }
        val avgDbm = if (dbmList.isNotEmpty()) dbmList.average().roundToInt() else null

        val strongCount = spots.count { spot ->
            val dbm = spot.signalDbm
            if (dbm != null) dbm >= -92 else spot.zoneCategory == ZONE_GOOD
        }
        val weakCount = spots.count { spot ->
            val dbm = spot.signalDbm
            if (dbm != null) dbm <= -105 else spot.zoneCategory == ZONE_DEAD
        }

        val sortedChrono = spots.sortedBy { it.timestampMillis }
        var totalDistance = 0.0
        for (i in 1 until sortedChrono.size) {
            val prev = sortedChrono[i - 1]
            val curr = sortedChrono[i]
            val dist = haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            // Ignore big jumps (> 2.5 km) between separate trips/cities
            if (dist in 2.0..2500.0) {
                totalDistance += dist
            }
        }

        val routeCount = spots.count { it.zoneCategory == ZONE_ROUTE }
        return CoverageAnalytics(
            totalSamples = spots.size,
            routeSamples = routeCount,
            manualBookmarks = spots.size - routeCount,
            averageDbm = avgDbm,
            strongPercent = ((strongCount * 100f) / spots.size).roundToInt(),
            weakPercent = ((weakCount * 100f) / spots.size).roundToInt(),
            traveledDistanceMeters = totalDistance
        )
    }

    fun buildViewportHeatmap(
        spots: List<SignalSpotEntity>,
        centerWorldX: Double,
        centerWorldY: Double,
        canvasWidth: Float,
        canvasHeight: Float,
        zoom: Int,
        cellSizePx: Float,
        isDarkNoc: Boolean = true
    ): ViewportHeatmapRenderData {
        if (spots.isEmpty() || canvasWidth <= 0f || canvasHeight <= 0f) {
            return ViewportHeatmapRenderData(emptyList(), emptyList(), emptyList())
        }

        val halfW = canvasWidth / 2.0
        val halfH = canvasHeight / 2.0
        val marginPx = cellSizePx * 2.5f

        data class ProjectedPoint(
            val spot: SignalSpotEntity,
            val offset: Offset,
            val intensity: Float,
            val color: Color
        )

        val sorted = spots.sortedBy { it.timestampMillis }
        val projectedChrono = sorted.map { spot ->
            val (wx, wy) = SlippyMapMath.latLonToWorldPixel(spot.latitude, spot.longitude, zoom)
            val sx = (wx - centerWorldX + halfW).toFloat()
            val sy = (wy - centerWorldY + halfH).toFloat()
            val intensity = normalizeSignalIntensity(spot)
            ProjectedPoint(
                spot = spot,
                offset = Offset(sx, sy),
                intensity = intensity,
                color = intensityToHeatColor(intensity, isDarkNoc = isDarkNoc)
            )
        }

        // 1. Build chronological traveled route gradient segments (skip jumps > 2.5 km)
        val routeSegments = mutableListOf<RouteSegmentRender>()
        for (i in 1 until projectedChrono.size) {
            val a = projectedChrono[i - 1]
            val b = projectedChrono[i]
            val distM = haversineMeters(a.spot.latitude, a.spot.longitude, b.spot.latitude, b.spot.longitude)
            if (distM > 2500.0) continue
            val inBounds = (a.offset.x in -marginPx..(canvasWidth + marginPx) &&
                a.offset.y in -marginPx..(canvasHeight + marginPx)) ||
                (b.offset.x in -marginPx..(canvasWidth + marginPx) &&
                    b.offset.y in -marginPx..(canvasHeight + marginPx))
            if (inBounds) {
                routeSegments.add(
                    RouteSegmentRender(
                        start = a.offset,
                        end = b.offset,
                        startColor = a.color,
                        endColor = b.color
                    )
                )
            }
        }

        // 2. Spatial grid aggregation of all recorded points in visible viewport
        val safeCell = cellSizePx.coerceAtLeast(16f)
        val bucketMap = LinkedHashMap<Pair<Int, Int>, MutableList<ProjectedPoint>>()
        val visibleRouteNodes = mutableListOf<RouteNodeRender>()

        projectedChrono.forEach { pt ->
            if (pt.offset.x in -marginPx..(canvasWidth + marginPx) &&
                pt.offset.y in -marginPx..(canvasHeight + marginPx)
            ) {
                val cellKey = floor(pt.offset.x / safeCell).toInt() to floor(pt.offset.y / safeCell).toInt()
                bucketMap.getOrPut(cellKey) { mutableListOf() }.add(pt)

                if (pt.spot.zoneCategory == ZONE_ROUTE) {
                    visibleRouteNodes.add(
                        RouteNodeRender(
                            center = pt.offset,
                            color = pt.color,
                            spot = pt.spot
                        )
                    )
                }
            }
        }

        val clusters = bucketMap.values.map { group ->
            var sumX = 0f
            var sumY = 0f
            var sumLat = 0.0
            var sumLon = 0.0
            var sumIntensity = 0f
            var dbmSum = 0
            var dbmCount = 0
            var minDbm: Int? = null
            var maxDbm: Int? = null
            var latestTs = 0L
            var latestTech = ""

            group.forEach { pt ->
                sumX += pt.offset.x
                sumY += pt.offset.y
                sumLat += pt.spot.latitude
                sumLon += pt.spot.longitude
                sumIntensity += pt.intensity
                pt.spot.signalDbm?.let { dbm ->
                    dbmSum += dbm
                    dbmCount++
                    minDbm = minDbm?.let { minOf(it, dbm) } ?: dbm
                    maxDbm = maxDbm?.let { maxOf(it, dbm) } ?: dbm
                }
                if (pt.spot.timestampMillis >= latestTs) {
                    latestTs = pt.spot.timestampMillis
                    latestTech = pt.spot.networkType
                }
            }

            val count = group.size
            AggregatedHeatCluster(
                screenCenter = Offset(sumX / count, sumY / count),
                latitude = sumLat / count,
                longitude = sumLon / count,
                avgIntensity = (sumIntensity / count).coerceIn(0f, 1f),
                avgDbm = if (dbmCount > 0) (dbmSum.toFloat() / dbmCount).roundToInt() else null,
                minDbm = minDbm,
                maxDbm = maxDbm,
                sampleCount = count,
                dominantTech = latestTech.ifBlank { "Cellular" },
                latestTimestampMillis = latestTs
            )
        }

        return ViewportHeatmapRenderData(
            clusters = clusters,
            routeSegments = routeSegments,
            routeNodes = visibleRouteNodes
        )
    }

    fun formatDistance(meters: Double, strings: AppStrings): String {
        val kmUnit = when (strings.langCode) {
            "ar" -> "كم"
            "zh" -> "公里"
            "ru" -> "км"
            "hi" -> "किमी"
            else -> "km"
        }
        return when {
            meters < 10.0 -> "0 ${strings.metersUnit}"
            meters < 1000.0 -> "${meters.roundToInt()} ${strings.metersUnit}"
            else -> String.format(java.util.Locale.US, "%.2f %s", meters / 1000.0, kmUnit)
        }
    }

    fun formatDistanceArabic(meters: Double): String {
        return when {
            meters < 10.0 -> "0 م"
            meters < 1000.0 -> "${meters.roundToInt()} م"
            else -> String.format(java.util.Locale.US, "%.2f كم", meters / 1000.0)
        }
    }

    fun filterByVicinity(
        spots: List<SignalSpotEntity>,
        userLat: Double?,
        userLon: Double?,
        range: VicinityRange
    ): List<SignalSpotEntity> {
        val maxM = range.maxMeters ?: return spots
        if (userLat == null || userLon == null) return spots
        return spots.filter { spot ->
            haversineMeters(userLat, userLon, spot.latitude, spot.longitude) <= maxM
        }
    }

    fun calculateVicinityStats(
        spots: List<SignalSpotEntity>
    ): VicinitySignalStats {
        if (spots.isEmpty()) return VicinitySignalStats()
        val dbmValues = spots.mapNotNull { it.signalDbm }
        val avg = if (dbmValues.isNotEmpty()) dbmValues.average().roundToInt() else null
        val strong = spots.count { (it.signalDbm ?: -100) >= -85 || it.zoneCategory == ZONE_GOOD }
        val good = spots.count { val d = it.signalDbm ?: -100; d in -96..-86 }
        val fair = spots.count { val d = it.signalDbm ?: -100; d in -105..-97 }
        val weak = spots.count { (it.signalDbm ?: -100) <= -106 || it.zoneCategory == ZONE_DEAD }
        val size = spots.size.toFloat()
        return VicinitySignalStats(
            totalCount = spots.size,
            strongCount = strong,
            goodCount = good,
            fairCount = fair,
            weakCount = weak,
            averageDbm = avg,
            strongPercent = ((strong / size) * 100).roundToInt(),
            goodPercent = ((good / size) * 100).roundToInt(),
            fairPercent = ((fair / size) * 100).roundToInt(),
            weakPercent = ((weak / size) * 100).roundToInt()
        )
    }

    fun generateVicinitySurveySamples(
        baseLat: Double,
        baseLon: Double,
        carrierName: String,
        count: Int = 28,
        languageCode: String = "ar"
    ): List<SignalSpotEntity> {
        val lang = AppStrings.resolveLanguage(languageCode)
        val strings = AppStrings.forLanguage(lang)
        val result = mutableListOf<SignalSpotEntity>()
        val now = System.currentTimeMillis()
        val random = java.util.Random(1337)

        for (i in 0 until count) {
            val dLat = (random.nextDouble() - 0.5) * 0.022
            val dLon = (random.nextDouble() - 0.5) * 0.022
            val distFromCenter = sqrt(dLat * dLat + dLon * dLon)

            val isDeadSpot = i % 6 == 0
            val baseDbm = if (isDeadSpot) {
                -114 + random.nextInt(8)
            } else {
                val distFactor = (distFromCenter / 0.015).coerceIn(0.0, 1.0)
                (-76 - (distFactor * 26) + random.nextInt(7)).roundToInt()
            }

            val (tech, cat) = when {
                baseDbm >= -86 -> "5G NR" to if (random.nextBoolean()) ZONE_GOOD else ZONE_ROUTE
                baseDbm >= -102 -> "4G LTE" to ZONE_ROUTE
                else -> "3G HSPA" to ZONE_DEAD
            }

            val noteText = if (isDeadSpot) {
                when (lang) {
                    "en" -> "Weak reception point nearby"
                    "zh" -> "附近弱信号点"
                    "ru" -> "Точка слабого приёма рядом"
                    "hi" -> "निकट कमज़ोर सिग्नल बिंदु"
                    "es" -> "Punto de recepción débil cercano"
                    "tr" -> "Yakında zayıf sinyal noktası"
                    "fr" -> "Point de réception faible à proximité"
                    else -> "نقطة استقبال ضعيف في المحيط"
                }
            } else {
                when (lang) {
                    "en" -> "Historical coverage survey"
                    "zh" -> "历史覆盖范围采样"
                    "ru" -> "Исторический замер покрытия"
                    "hi" -> "ऐतिहासिक कवरेज सर्वेक्षण"
                    "es" -> "Estudio histórico de cobertura"
                    "tr" -> "Geçmiş kapsama taraması"
                    "fr" -> "Relevé historique de couverture"
                    else -> "مسح تاريخي للتغطية"
                }
            }

            result.add(
                SignalSpotEntity(
                    timestampMillis = now - (count - i) * 90_000L,
                    latitude = baseLat + dLat,
                    longitude = baseLon + dLon,
                    signalDbm = baseDbm,
                    signalQualityLabel = formatDbmBandLabel(baseDbm, strings),
                    zoneCategory = cat,
                    networkType = tech,
                    carrierName = carrierName.ifBlank { "Mobile Network" },
                    note = noteText
                )
            )
        }
        return result
    }
}
