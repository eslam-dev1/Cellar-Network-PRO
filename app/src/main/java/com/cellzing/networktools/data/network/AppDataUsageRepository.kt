package com.cellzing.networktools.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.telephony.TelephonyManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.os.ConfigurationCompat
import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.util.DateTimeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class DataUsagePeriod(val arabicLabel: String) {
    TODAY("اليوم"),
    LAST_7_DAYS("آخر 7 أيام"),
    BILLING_CYCLE("الدورة الشهرية");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        TODAY -> strings.dataUsageTodayPeriod
        LAST_7_DAYS -> strings.usagePeriodLast7Days
        BILLING_CYCLE -> strings.dataUsageCyclePeriod
    }
}

enum class DataUsageNetworkFilter(val arabicLabel: String) {
    MOBILE("بيانات الجوال"),
    WIFI("واي فاي"),
    ALL("الكل");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        MOBILE -> strings.dataUsageMobileFilter
        WIFI -> strings.dataUsageWifiFilter
        ALL -> strings.dataUsageAllPeriod
    }
}

enum class AppDataSortOption(val arabicLabel: String) {
    TOTAL("الأكثر استهلاكاً"),
    DOWNLOAD("الأكثر تنزيلاً"),
    UPLOAD("الأكثر رفعاً"),
    BACKGROUND("استهلاك الخلفية");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        TOTAL -> strings.dataUsageTotalSort
        DOWNLOAD -> strings.dataUsageDownSort
        UPLOAD -> strings.dataUsageUpSort
        BACKGROUND -> strings.usageSortBackground
    }
}

data class AppDataUsageItem(
    val uid: Int,
    val packageName: String?,
    val appName: String,
    val rxBytes: Long,
    val txBytes: Long,
    val totalBytes: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val foregroundBytes: Long,
    val backgroundBytes: Long,
    val percentageOfTotal: Float,
    val appIcon: ImageBitmap? = null,
    val isSystemGroup: Boolean = false
)

data class DailyUsagePoint(
    val startMillis: Long,
    val label: String,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val rxBytes: Long,
    val txBytes: Long
) {
    val totalBytes: Long get() = mobileBytes + wifiBytes
}

data class DataUsageSnapshot(
    val hasUsageAccess: Boolean = false,
    val isLoading: Boolean = false,
    val period: DataUsagePeriod = DataUsagePeriod.BILLING_CYCLE,
    val networkFilter: DataUsageNetworkFilter = DataUsageNetworkFilter.MOBILE,
    val cycleStartMillis: Long = System.currentTimeMillis(),
    val cycleEndMillis: Long = System.currentTimeMillis(),
    val cycleDaysTotal: Int = 30,
    val cycleDaysElapsed: Int = 1,
    val totalMobileBytes: Long = 0L,
    val totalWifiBytes: Long = 0L,
    val totalCombinedBytes: Long = 0L,
    val cycleMobileBytes: Long = 0L,
    val apps: List<AppDataUsageItem> = emptyList(),
    val dailyPoints: List<DailyUsagePoint> = emptyList(),
    val errorMessage: String? = null,
    val lastRefreshedMillis: Long = System.currentTimeMillis()
)

private data class ResolvedAppMeta(
    val appName: String,
    val packageName: String?,
    val icon: ImageBitmap?,
    val isSystemGroup: Boolean
)

private data class MutableUidTotals(
    var mobileRx: Long = 0L,
    var mobileTx: Long = 0L,
    var wifiRx: Long = 0L,
    var wifiTx: Long = 0L,
    var mobileFg: Long = 0L,
    var mobileBg: Long = 0L,
    var wifiFg: Long = 0L,
    var wifiBg: Long = 0L
)

class AppDataUsageRepository(private val context: Context) {

    private val appMetaCache = LruCache<Int, ResolvedAppMeta>(120)

    fun hasUsageAccessPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED || (
            mode == AppOpsManager.MODE_DEFAULT &&
                context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
            )
    }

    suspend fun loadUsageSnapshot(
        period: DataUsagePeriod,
        networkFilter: DataUsageNetworkFilter,
        billingCycleStartDay: Int,
        languageCode: String? = null
    ): DataUsageSnapshot = withContext(Dispatchers.IO) {
        val lang = if (!languageCode.isNullOrBlank()) AppStrings.resolveLanguage(languageCode) else activeLanguage()
        val hasAccess = hasUsageAccessPermission()
        val now = System.currentTimeMillis()
        val cycleWindow = computeBillingCycleWindow(now, billingCycleStartDay)

        val (queryStart, queryEnd) = when (period) {
            DataUsagePeriod.TODAY -> startOfDayMillis(now) to now
            DataUsagePeriod.LAST_7_DAYS -> startOfDayMillis(now - TimeUnit.DAYS.toMillis(6)) to now
            DataUsagePeriod.BILLING_CYCLE -> cycleWindow.startMillis to now
        }

        val networkStatsManager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
        val subscriberId = resolveSubscriberIdSafely()

        if (networkStatsManager == null) {
            return@withContext DataUsageSnapshot(
                hasUsageAccess = hasAccess,
                isLoading = false,
                period = period,
                networkFilter = networkFilter,
                cycleStartMillis = cycleWindow.startMillis,
                cycleEndMillis = cycleWindow.endMillis,
                cycleDaysTotal = cycleWindow.totalDays,
                cycleDaysElapsed = cycleWindow.elapsedDays,
                errorMessage = currentErrorString("stats_unavailable", lang),
                lastRefreshedMillis = now
            )
        }

        // Always compute cycle mobile total so network limit gauge stays accurate across filters
        val cycleMobileDeviceTotals = queryDeviceSummarySafely(
            manager = networkStatsManager,
            networkType = NetworkCapabilities.TRANSPORT_CELLULAR,
            subscriberId = subscriberId,
            startMs = cycleWindow.startMillis,
            endMs = now
        )
        val fallbackSessionMobile = (
            TrafficStats.getMobileRxBytes().coerceAtLeast(0L) +
                TrafficStats.getMobileTxBytes().coerceAtLeast(0L)
            )
        val cycleMobileTotal = cycleMobileDeviceTotals?.let { it.first + it.second }
            ?: if (!hasAccess) fallbackSessionMobile else 0L

        if (!hasAccess) {
            val totalBootRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            val totalBootTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            val mobileBootRx = TrafficStats.getMobileRxBytes().coerceAtLeast(0L)
            val mobileBootTx = TrafficStats.getMobileTxBytes().coerceAtLeast(0L)
            val wifiEstimate = ((totalBootRx + totalBootTx) - (mobileBootRx + mobileBootTx)).coerceAtLeast(0L)

            return@withContext DataUsageSnapshot(
                hasUsageAccess = false,
                isLoading = false,
                period = period,
                networkFilter = networkFilter,
                cycleStartMillis = cycleWindow.startMillis,
                cycleEndMillis = cycleWindow.endMillis,
                cycleDaysTotal = cycleWindow.totalDays,
                cycleDaysElapsed = cycleWindow.elapsedDays,
                totalMobileBytes = mobileBootRx + mobileBootTx,
                totalWifiBytes = wifiEstimate,
                totalCombinedBytes = totalBootRx + totalBootTx,
                cycleMobileBytes = cycleMobileTotal,
                apps = emptyList(),
                dailyPoints = emptyList(),
                lastRefreshedMillis = now
            )
        }

        val uidMap = HashMap<Int, MutableUidTotals>()
        var queryError: String? = null

        try {
            accumulateNetworkStats(
                manager = networkStatsManager,
                networkType = NetworkCapabilities.TRANSPORT_CELLULAR,
                subscriberId = subscriberId,
                startMs = queryStart,
                endMs = queryEnd,
                isMobile = true,
                target = uidMap
            )
            accumulateNetworkStats(
                manager = networkStatsManager,
                networkType = NetworkCapabilities.TRANSPORT_WIFI,
                subscriberId = null,
                startMs = queryStart,
                endMs = queryEnd,
                isMobile = false,
                target = uidMap
            )
        } catch (se: SecurityException) {
            queryError = currentErrorString("usage_access_needed", lang)
        } catch (e: Exception) {
            queryError = e.localizedMessage ?: currentErrorString("read_failed", lang)
        }

        val mobileDeviceSummary = queryDeviceSummarySafely(
            manager = networkStatsManager,
            networkType = NetworkCapabilities.TRANSPORT_CELLULAR,
            subscriberId = subscriberId,
            startMs = queryStart,
            endMs = queryEnd
        )
        val wifiDeviceSummary = queryDeviceSummarySafely(
            manager = networkStatsManager,
            networkType = NetworkCapabilities.TRANSPORT_WIFI,
            subscriberId = null,
            startMs = queryStart,
            endMs = queryEnd
        )

        val sumAppMobile = uidMap.values.sumOf { it.mobileRx + it.mobileTx }
        val sumAppWifi = uidMap.values.sumOf { it.wifiRx + it.wifiTx }
        val totalMobile = maxOf(mobileDeviceSummary?.let { it.first + it.second } ?: 0L, sumAppMobile)
        val totalWifi = maxOf(wifiDeviceSummary?.let { it.first + it.second } ?: 0L, sumAppWifi)
        val totalCombined = totalMobile + totalWifi

        val activeDenominator = when (networkFilter) {
            DataUsageNetworkFilter.MOBILE -> totalMobile
            DataUsageNetworkFilter.WIFI -> totalWifi
            DataUsageNetworkFilter.ALL -> totalCombined
        }.coerceAtLeast(1L)

        val resolvedItems = uidMap.entries.mapNotNull { (uid, totals) ->
            val mobileTotal = totals.mobileRx + totals.mobileTx
            val wifiTotal = totals.wifiRx + totals.wifiTx
            val (rx, tx, fg, bg) = when (networkFilter) {
                DataUsageNetworkFilter.MOBILE -> listOf(
                    totals.mobileRx,
                    totals.mobileTx,
                    totals.mobileFg,
                    totals.mobileBg
                )
                DataUsageNetworkFilter.WIFI -> listOf(
                    totals.wifiRx,
                    totals.wifiTx,
                    totals.wifiFg,
                    totals.wifiBg
                )
                DataUsageNetworkFilter.ALL -> listOf(
                    totals.mobileRx + totals.wifiRx,
                    totals.mobileTx + totals.wifiTx,
                    totals.mobileFg + totals.wifiFg,
                    totals.mobileBg + totals.wifiBg
                )
            }
            val totalForFilter = rx + tx
            if (totalForFilter <= 0L) return@mapNotNull null

            val meta = resolveAppMetadata(uid, lang)
            AppDataUsageItem(
                uid = uid,
                packageName = meta.packageName,
                appName = meta.appName,
                rxBytes = rx,
                txBytes = tx,
                totalBytes = totalForFilter,
                mobileBytes = mobileTotal,
                wifiBytes = wifiTotal,
                foregroundBytes = fg,
                backgroundBytes = bg,
                percentageOfTotal = ((totalForFilter.toDouble() / activeDenominator.toDouble()) * 100.0)
                    .toFloat()
                    .coerceIn(0f, 100f),
                appIcon = meta.icon,
                isSystemGroup = meta.isSystemGroup
            )
        }.sortedByDescending { it.totalBytes }

        val dailyPoints = buildDailyTrendPoints(
            manager = networkStatsManager,
            subscriberId = subscriberId,
            period = period,
            cycleStartMs = cycleWindow.startMillis,
            nowMs = now
        )

        DataUsageSnapshot(
            hasUsageAccess = hasAccess,
            isLoading = false,
            period = period,
            networkFilter = networkFilter,
            cycleStartMillis = cycleWindow.startMillis,
            cycleEndMillis = cycleWindow.endMillis,
            cycleDaysTotal = cycleWindow.totalDays,
            cycleDaysElapsed = cycleWindow.elapsedDays,
            totalMobileBytes = totalMobile,
            totalWifiBytes = totalWifi,
            totalCombinedBytes = totalCombined,
            cycleMobileBytes = maxOf(cycleMobileTotal, if (period == DataUsagePeriod.BILLING_CYCLE) totalMobile else 0L),
            apps = resolvedItems,
            dailyPoints = dailyPoints,
            errorMessage = queryError,
            lastRefreshedMillis = now
        )
    }

    @SuppressLint("MissingPermission", "HardwareIds")
    private fun resolveSubscriberIdSafely(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return null
        }
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.subscriberId
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun accumulateNetworkStats(
        manager: NetworkStatsManager,
        networkType: Int,
        subscriberId: String?,
        startMs: Long,
        endMs: Long,
        isMobile: Boolean,
        target: HashMap<Int, MutableUidTotals>
    ) {
        val stats = manager.querySummary(networkType, subscriberId, startMs, endMs) ?: return
        try {
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                val entry = target.getOrPut(uid) { MutableUidTotals() }
                val rx = bucket.rxBytes.coerceAtLeast(0L)
                val tx = bucket.txBytes.coerceAtLeast(0L)
                val combined = rx + tx
                val isForeground = bucket.state == NetworkStats.Bucket.STATE_FOREGROUND

                if (isMobile) {
                    entry.mobileRx += rx
                    entry.mobileTx += tx
                    if (isForeground) entry.mobileFg += combined else entry.mobileBg += combined
                } else {
                    entry.wifiRx += rx
                    entry.wifiTx += tx
                    if (isForeground) entry.wifiFg += combined else entry.wifiBg += combined
                }
            }
        } finally {
            stats.close()
        }
    }

    private fun queryDeviceSummarySafely(
        manager: NetworkStatsManager,
        networkType: Int,
        subscriberId: String?,
        startMs: Long,
        endMs: Long
    ): Pair<Long, Long>? {
        return try {
            val bucket = manager.querySummaryForDevice(networkType, subscriberId, startMs, endMs)
            bucket.rxBytes.coerceAtLeast(0L) to bucket.txBytes.coerceAtLeast(0L)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun buildDailyTrendPoints(
        manager: NetworkStatsManager,
        subscriberId: String?,
        period: DataUsagePeriod,
        cycleStartMs: Long,
        nowMs: Long
    ): List<DailyUsagePoint> {
        val points = mutableListOf<DailyUsagePoint>()

        if (period == DataUsagePeriod.TODAY) {
            val dayStart = startOfDayMillis(nowMs)
            val blockHours = 4L
            val blockMs = TimeUnit.HOURS.toMillis(blockHours)

            for (slot in 0 until 6) {
                val slotStart = dayStart + slot * blockMs
                if (slotStart > nowMs) break
                val slotEnd = minOf(slotStart + blockMs, nowMs)
                val mob = queryDeviceSummarySafely(
                    manager,
                    NetworkCapabilities.TRANSPORT_CELLULAR,
                    subscriberId,
                    slotStart,
                    slotEnd
                )
                val wifi = queryDeviceSummarySafely(
                    manager,
                    NetworkCapabilities.TRANSPORT_WIFI,
                    null,
                    slotStart,
                    slotEnd
                )
                points += DailyUsagePoint(
                    startMillis = slotStart,
                    label = DateTimeFormatters.formatClockTime(slotStart),
                    mobileBytes = (mob?.first ?: 0L) + (mob?.second ?: 0L),
                    wifiBytes = (wifi?.first ?: 0L) + (wifi?.second ?: 0L),
                    rxBytes = (mob?.first ?: 0L) + (wifi?.first ?: 0L),
                    txBytes = (mob?.second ?: 0L) + (wifi?.second ?: 0L)
                )
            }
            return points
        }

        val windowStart = when (period) {
            DataUsagePeriod.LAST_7_DAYS -> startOfDayMillis(nowMs - TimeUnit.DAYS.toMillis(6))
            DataUsagePeriod.BILLING_CYCLE -> {
                val maxDaysStart = startOfDayMillis(nowMs - TimeUnit.DAYS.toMillis(29))
                maxOf(cycleStartMs, maxDaysStart)
            }
            DataUsagePeriod.TODAY -> startOfDayMillis(nowMs)
        }

        var cursor = windowStart
        while (cursor <= nowMs) {
            val nextDay = cursor + TimeUnit.DAYS.toMillis(1)
            val bucketEnd = minOf(nextDay, nowMs)
            val mob = queryDeviceSummarySafely(
                manager,
                NetworkCapabilities.TRANSPORT_CELLULAR,
                subscriberId,
                cursor,
                bucketEnd
            )
            val wifi = queryDeviceSummarySafely(
                manager,
                NetworkCapabilities.TRANSPORT_WIFI,
                null,
                cursor,
                bucketEnd
            )
            points += DailyUsagePoint(
                startMillis = cursor,
                label = DateTimeFormatters.formatShortDate(cursor),
                mobileBytes = (mob?.first ?: 0L) + (mob?.second ?: 0L),
                wifiBytes = (wifi?.first ?: 0L) + (wifi?.second ?: 0L),
                rxBytes = (mob?.first ?: 0L) + (wifi?.first ?: 0L),
                txBytes = (mob?.second ?: 0L) + (wifi?.second ?: 0L)
            )
            cursor = nextDay
        }
        return points
    }

    private fun activeLanguage(): String {
        val locale = try {
            ConfigurationCompat.getLocales(context.resources.configuration).get(0) ?: Locale.getDefault()
        } catch (_: Exception) {
            Locale.getDefault()
        }
        return when (locale.language.lowercase()) {
            "ar", "zh", "ru", "hi", "es", "tr", "fr" -> locale.language.lowercase()
            else -> "en"
        }
    }

    private fun currentErrorString(key: String, lang: String): String = when (lang) {
        "ar" -> when (key) {
            "stats_unavailable" -> "خدمة إحصائيات الشبكة غير متاحة على هذا الجهاز"
            "usage_access_needed" -> "يرجى تفعيل صلاحية الوصول للاستخدام لعرض تفاصيل التطبيقات"
            else -> "تعذر قراءة إحصائيات البيانات"
        }
        "zh" -> when (key) {
            "stats_unavailable" -> "此设备不支持网络统计服务"
            "usage_access_needed" -> "请授予使用情况访问权限以查看应用明细"
            else -> "无法读取数据使用统计"
        }
        "ru" -> when (key) {
            "stats_unavailable" -> "Служба статистики сети недоступна на этом устройстве"
            "usage_access_needed" -> "Предоставьте доступ к статистике использования"
            else -> "Не удалось прочитать статистику трафика"
        }
        "hi" -> when (key) {
            "stats_unavailable" -> "इस डिवाइस पर NetworkStatsManager उपलब्ध नहीं है"
            "usage_access_needed" -> "ऐप-वार विवरण देखने के लिए उपयोग पहुँच अनुमति दें"
            else -> "डेटा उपयोग आँकड़े पढ़ने में असमर्थ"
        }
        "es" -> when (key) {
            "stats_unavailable" -> "NetworkStatsManager no está disponible en este dispositivo"
            "usage_access_needed" -> "Concede el permiso de acceso de uso para ver los detalles por aplicación"
            else -> "No se pudieron leer las estadísticas de uso de datos"
        }
        "tr" -> when (key) {
            "stats_unavailable" -> "Bu cihazda NetworkStatsManager kullanılamıyor"
            "usage_access_needed" -> "Uygulama bazlı ayrıntıları görmek için Kullanım Erişimi izni verin"
            else -> "Veri kullanımı istatistikleri okunamadı"
        }
        "fr" -> when (key) {
            "stats_unavailable" -> "NetworkStatsManager est indisponible sur cet appareil"
            "usage_access_needed" -> "Veuillez accorder l'accès aux données d'utilisation pour voir le détail par application"
            else -> "Impossible de lire les statistiques d'utilisation des données"
        }
        else -> when (key) {
            "stats_unavailable" -> "NetworkStatsManager is unavailable on this device"
            "usage_access_needed" -> "Please grant Usage Access permission to view per-app details"
            else -> "Unable to read data usage statistics"
        }
    }

    private fun resolveAppMetadata(uid: Int, lang: String): ResolvedAppMeta {
        synchronized(appMetaCache) {
            appMetaCache.get(uid)
        }?.let {
            if (!it.isSystemGroup) return it
        }

        val special = when (uid) {
            NetworkStats.Bucket.UID_REMOVED -> ResolvedAppMeta(
                when (lang) {
                    "ar" -> "تطبيقات محذوفة"
                    "zh" -> "已卸载的应用"
                    "ru" -> "Удалённые приложения"
                    "hi" -> "हटाए गए ऐप्स"
                    "es" -> "Aplicaciones desinstaladas"
                    "tr" -> "Kaldırılan Uygulamalar"
                    "fr" -> "Applications désinstallées"
                    else -> "Uninstalled Apps"
                }, null, null, true
            )
            NetworkStats.Bucket.UID_TETHERING -> ResolvedAppMeta(
                when (lang) {
                    "ar" -> "نقطة الاتصال والربط"
                    "zh" -> "热点与网络共享"
                    "ru" -> "Точка доступа и модем"
                    "hi" -> "हॉटस्पॉट और टेथरिंग"
                    "es" -> "Punto de acceso y anclaje"
                    "tr" -> "Erişim Noktası ve Bağlantı Paylaşımı"
                    "fr" -> "Point d'accès et partage de connexion"
                    else -> "Hotspot & Tethering"
                }, null, null, true
            )
            0 -> ResolvedAppMeta(
                when (lang) {
                    "ar" -> "نواة النظام (Root)"
                    "zh" -> "系统内核 (Root)"
                    "ru" -> "Ядро системы (Root)"
                    "hi" -> "OS कर्नेल (Root)"
                    "es" -> "Núcleo del sistema (Root)"
                    "tr" -> "İşletim Sistemi Çekirdeği (Root)"
                    "fr" -> "Noyau système (Root)"
                    else -> "OS Kernel (Root)"
                }, null, null, true
            )
            Process.SYSTEM_UID -> ResolvedAppMeta(
                when (lang) {
                    "ar" -> "نظام أندرويد"
                    "zh" -> "Android 系统"
                    "ru" -> "Система Android"
                    "hi" -> "Android सिस्टम"
                    "es" -> "Sistema Android"
                    "tr" -> "Android Sistemi"
                    "fr" -> "Système Android"
                    else -> "Android OS"
                }, "android", null, true
            )
            else -> null
        }
        if (special != null) {
            return special
        }

        val pm = context.packageManager
        val packages = pm.getPackagesForUid(uid)
        val resolved = if (!packages.isNullOrEmpty()) {
            // Prefer a package with a launchable activity if shared UID
            val bestPkg = packages.firstOrNull { pkg ->
                pm.getLaunchIntentForPackage(pkg) != null
            } ?: packages.first()

            try {
                val appInfo = pm.getApplicationInfo(bestPkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() } ?: bestPkg
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 &&
                    pm.getLaunchIntentForPackage(bestPkg) == null
                val iconBitmap = drawableToBitmap(pm.getApplicationIcon(appInfo))
                ResolvedAppMeta(
                    appName = if (packages.size > 1) "$label (+${packages.size - 1})" else label,
                    packageName = bestPkg,
                    icon = iconBitmap,
                    isSystemGroup = isSystem
                )
            } catch (_: Exception) {
                ResolvedAppMeta(bestPkg, bestPkg, null, false)
            }
        } else {
            val uidName = pm.getNameForUid(uid)?.substringBefore(':')
            val sysFallback = when (lang) {
                "ar" -> "خدمات النظام ($uid)"
                "zh" -> "系统服务 ($uid)"
                "ru" -> "Системные службы ($uid)"
                "hi" -> "सिस्टम सेवाएँ ($uid)"
                "es" -> "Servicios del sistema ($uid)"
                "tr" -> "Sistem Hizmetleri ($uid)"
                "fr" -> "Services système ($uid)"
                else -> "System Services ($uid)"
            }
            ResolvedAppMeta(
                appName = uidName?.takeIf { it.isNotBlank() } ?: sysFallback,
                packageName = null,
                icon = null,
                isSystemGroup = true
            )
        }

        synchronized(appMetaCache) {
            appMetaCache.put(uid, resolved)
        }
        return resolved
    }

    private fun drawableToBitmap(drawable: android.graphics.drawable.Drawable): ImageBitmap? {
        return try {
            val sizePx = 96
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private data class CycleWindow(
        val startMillis: Long,
        val endMillis: Long,
        val totalDays: Int,
        val elapsedDays: Int
    )

    private fun computeBillingCycleWindow(nowMs: Long, startDay: Int): CycleWindow {
        val safeDay = startDay.coerceIn(1, 28)
        val startCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            val currentDay = get(Calendar.DAY_OF_MONTH)
            if (currentDay < safeDay) {
                add(Calendar.MONTH, -1)
            }
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, minOf(safeDay, maxDay))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }
        val totalDays = TimeUnit.MILLISECONDS.toDays(endCal.timeInMillis - startCal.timeInMillis)
            .toInt()
            .coerceIn(28, 31)
        val elapsedDays = (TimeUnit.MILLISECONDS.toDays(nowMs - startCal.timeInMillis).toInt() + 1)
            .coerceIn(1, totalDays)

        return CycleWindow(
            startMillis = startCal.timeInMillis,
            endMillis = endCal.timeInMillis,
            totalDays = totalDays,
            elapsedDays = elapsedDays
        )
    }

    private fun startOfDayMillis(timeMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
