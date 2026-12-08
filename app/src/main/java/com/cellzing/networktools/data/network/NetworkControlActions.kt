package com.cellzing.networktools.data.network

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager

import android.telephony.TelephonyManager
import androidx.core.os.ConfigurationCompat
import com.cellzing.networktools.ui.i18n.AppStrings
import java.util.Locale

enum class PreferredNetworkTarget(
    val id: String,
    val shortLabel: String,
    val fullLabel: String,
    val description: String,
    val radioSettingHint: String,
    val radioInfoOptionLabel: String,
    val allowedNetworkTypesBitmask: Long,
    val globalModeValue: Int
) {
    AUTO_5G(
        id = "AUTO_5G",
        shortLabel = "5G/4G",
        fullLabel = "5G / 4G تلقائي",
        description = "أقصى سرعة عبر الجيل الخامس مع التبديل التلقائي لـ 4G و 3G",
        radioSettingHint = "5G / LTE / Auto (NR/LTE/GSM/WCDMA)",
        radioInfoOptionLabel = "NR/LTE/GSM/WCDMA",
        allowedNetworkTypesBitmask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            TelephonyManager.NETWORK_TYPE_BITMASK_NR or
                TelephonyManager.NETWORK_TYPE_BITMASK_LTE or
                TelephonyManager.NETWORK_TYPE_BITMASK_UMTS or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSDPA or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSUPA or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSPA or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSPAP or
                TelephonyManager.NETWORK_TYPE_BITMASK_GSM or
                TelephonyManager.NETWORK_TYPE_BITMASK_GPRS or
                TelephonyManager.NETWORK_TYPE_BITMASK_EDGE
        } else 0L,
        globalModeValue = 26
    ),
    NR_ONLY_5G(
        id = "NR_ONLY_5G",
        shortLabel = "5G فقط",
        fullLabel = "5G فقط (NR Only)",
        description = "قفل الاتصال على أبراج الجيل الخامس 5G فقط ومنع الهبوط إلى 4G",
        radioSettingHint = "NR Only (5G Only)",
        radioInfoOptionLabel = "NR only",
        allowedNetworkTypesBitmask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            TelephonyManager.NETWORK_TYPE_BITMASK_NR
        } else 0L,
        globalModeValue = 23
    ),
    LTE_ONLY_4G(
        id = "LTE_ONLY_4G",
        shortLabel = "4G فقط",
        fullLabel = "4G فقط (LTE Only)",
        description = "قفل الاتصال على أبراج الجيل الرابع 4G LTE فقط لاستقرار البطارية والسرعة",
        radioSettingHint = "LTE Only (4G Only)",
        radioInfoOptionLabel = "LTE only",
        allowedNetworkTypesBitmask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            TelephonyManager.NETWORK_TYPE_BITMASK_LTE
        } else 0L,
        globalModeValue = 11
    ),
    WCDMA_3G(
        id = "WCDMA_3G",
        shortLabel = "3G فقط",
        fullLabel = "3G فقط (WCDMA)",
        description = "مفيد عند ضعف تغطية الجيل الرابع أو لتحسين ثبات المكالمات",
        radioSettingHint = "WCDMA only (3G Only)",
        radioInfoOptionLabel = "WCDMA only",
        allowedNetworkTypesBitmask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            TelephonyManager.NETWORK_TYPE_BITMASK_UMTS or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSDPA or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSUPA or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSPA or
                TelephonyManager.NETWORK_TYPE_BITMASK_HSPAP
        } else 0L,
        globalModeValue = 2
    ),
    GSM_2G(
        id = "GSM_2G",
        shortLabel = "2G فقط",
        fullLabel = "2G فقط (GSM)",
        description = "أقصى توفير للطاقة في مناطق التغطية الضعيفة",
        radioSettingHint = "GSM only (2G Only)",
        radioInfoOptionLabel = "GSM only",
        allowedNetworkTypesBitmask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            TelephonyManager.NETWORK_TYPE_BITMASK_GSM or
                TelephonyManager.NETWORK_TYPE_BITMASK_GPRS or
                TelephonyManager.NETWORK_TYPE_BITMASK_EDGE
        } else 0L,
        globalModeValue = 1
    );

    fun localizedShortLabel(strings: AppStrings): String = when (this) {
        AUTO_5G -> strings.modeAutoShort
        NR_ONLY_5G -> strings.mode5gShort
        LTE_ONLY_4G -> strings.mode4gShort
        WCDMA_3G -> strings.mode3gShort
        GSM_2G -> strings.mode2gShort
    }

    fun localizedFullLabel(strings: AppStrings): String = when (this) {
        AUTO_5G -> strings.modeAutoFull
        NR_ONLY_5G -> strings.mode5gFull
        LTE_ONLY_4G -> strings.mode4gFull
        WCDMA_3G -> strings.mode3gFull
        GSM_2G -> strings.mode2gFull
    }

    fun localizedDescription(strings: AppStrings): String = when (this) {
        AUTO_5G -> strings.modeAutoDesc
        NR_ONLY_5G -> strings.mode5gDesc
        LTE_ONLY_4G -> strings.mode4gDesc
        WCDMA_3G -> strings.mode3gDesc
        GSM_2G -> strings.mode2gDesc
    }

    companion object {
        fun fromId(id: String): PreferredNetworkTarget {
            if (id == "LTE_4G") return LTE_ONLY_4G
            return entries.firstOrNull { it.id == id } ?: AUTO_5G
        }
    }
}

sealed class ControlLaunchOutcome {
    data class Opened(val message: String) : ControlLaunchOutcome()
    data class FallbackOpened(val message: String) : ControlLaunchOutcome()
    data class Failed(val message: String) : ControlLaunchOutcome()
}

object NetworkControlActions {

    private fun resolveLang(context: Context): String {
        val code = try {
            ConfigurationCompat.getLocales(context.resources.configuration).get(0)?.language
                ?: Locale.getDefault().language
        } catch (_: Exception) {
            Locale.getDefault().language
        }
        return AppStrings.resolveLanguage(code)
    }

    private fun loc(
        context: Context,
        ar: String,
        en: String,
        zh: String,
        ru: String,
        hi: String,
        es: String,
        tr: String,
        fr: String
    ): String {
        return when (resolveLang(context)) {
            "en" -> en
            "zh" -> zh
            "ru" -> ru
            "hi" -> hi
            "es" -> es
            "tr" -> tr
            "fr" -> fr
            else -> ar
        }
    }

    fun openInternetPanel(context: Context): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val panelIntent = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, panelIntent)) {
                return ControlLaunchOutcome.Opened(
                    loc(
                        context,
                        "تم فتح لوحة الاتصال السريعة",
                        "Opened quick internet connectivity panel",
                        "已打开快速互联网连接面板",
                        "Открыта панель быстрого подключения",
                        "त्वरित इंटरनेट कनेक्टिविटी पैनल खोला गया",
                        "Panel rápido de conectividad a Internet abierto",
                        "Hızlı internet bağlantısı paneli açıldı",
                        "Panneau rapide de connectivité Internet ouvert"
                    )
                )
            }
        }
        val fallback = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, fallback)) {
            ControlLaunchOutcome.FallbackOpened(
                loc(
                    context,
                    "تم فتح إعدادات الشبكة والإنترنت",
                    "Opened network and internet settings",
                    "已打开网络和互联网设置",
                    "Открыты настройки сети и интернета",
                    "नेटवर्क और इंटरनेट सेटिंग्स खोली गईं",
                    "Ajustes de red e Internet abiertos",
                    "Ağ ve internet ayarları açıldı",
                    "Paramètres réseau et Internet ouverts"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح لوحة الاتصال على هذا الجهاز",
                    "Unable to open connectivity panel on this device",
                    "无法在此设备上打开连接面板",
                    "Не удалось открыть панель подключения",
                    "इस डिवाइस पर कनेक्टिविटी पैनल खोलने में असमर्थ",
                    "No se pudo abrir el panel de conectividad en este dispositivo",
                    "Bu cihazda bağlantı paneli açılamadı",
                    "Impossible d'ouvrir le panneau de connectivité sur cet appareil"
                )
            )
        }
    }

    fun openRadioInfoMenu(context: Context): ControlLaunchOutcome {
        val candidates = listOf(
            ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.TestingSettingsActivity")
        )
        for (component in candidates) {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                this.component = component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) {
                return ControlLaunchOutcome.Opened(
                    loc(
                        context,
                        "تم فتح قائمة معلومات الراديو (4G/5G)",
                        "Opened Radio Info menu (4G/5G)",
                        "已打开射频信息菜单 (4G/5G)",
                        "Открыто меню информации о радиомодуле (4G/5G)",
                        "रेडियो जानकारी मेनू खोला गया (4G/5G)",
                        "Menú de información de radio abierto (4G/5G)",
                        "Radyo Bilgisi menüsü açıldı (4G/5G)",
                        "Menu Info Radio ouvert (4G/5G)"
                    )
                )
            }
        }
        val defaultSubId = try {
            SubscriptionManager.getDefaultDataSubscriptionId()
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        val mobileSettings = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
            ) {
                putExtra(Settings.EXTRA_SUB_ID, defaultSubId)
            }
        }
        if (tryStartActivity(context, mobileSettings)) {
            return ControlLaunchOutcome.FallbackOpened(
                loc(
                    context,
                    "الشركة المصنعة تقيد قائمة الراديو المخفية؛ تم فتح إعدادات مشغل الشبكة",
                    "Manufacturer restricts hidden Radio menu; opened operator settings",
                    "设备厂商限制隐藏射频菜单；已打开运营商设置",
                    "Производитель ограничивает скрытое меню; открыты настройки оператора",
                    "निर्माता ने छिपे हुए रेडियो मेनू को प्रतिबंधित किया है; ऑपरेटर सेटिंग्स खोली गईं",
                    "El fabricante restringe el menú oculto de radio; ajustes de operador abiertos",
                    "Üretici gizli Radyo menüsünü kısıtlıyor; operatör ayarları açıldı",
                    "Le fabricant restreint le menu Radio caché ; paramètres opérateur ouverts"
                )
            )
        }
        return ControlLaunchOutcome.Failed(
            loc(
                context,
                "تعذر فتح إعدادات الراديو على هذا الجهاز",
                "Unable to open radio settings on this device",
                "无法在此设备上打开射频设置",
                "Не удалось открыть настройки радиомодуля",
                "इस डिवाइस पर रेडियो सेटिंग्स खोलने में असमर्थ",
                "No se pudieron abrir los ajustes de radio en este dispositivo",
                "Bu cihazda radyo ayarları açılamadı",
                "Impossible d'ouvrir les paramètres radio sur cet appareil"
            )
        )
    }

    fun openTestingDialerCode(context: Context): ControlLaunchOutcome {
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:*%23*%234636%23*%23*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, dialIntent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم تجهيز كود فحص الهاتف *#*#4636#*#* في تطبيق الاتصال",
                    "Prepared testing dialer code *#*#4636#*#* in Phone app",
                    "已在拨号应用中填入测试代码 *#*#4636#*#*",
                    "Код проверки *#*#4636#*#* подготовлен в приложении «Телефон»",
                    "फ़ोन ऐप में परीक्षण डायलर कोड *#*#4636#*#* तैयार किया गया",
                    "Código de prueba *#*#4636#*#* preparado en la app Teléfono",
                    "Telefon uygulamasında test kodu *#*#4636#*#* hazırlandı",
                    "Code de test *#*#4636#*#* préparé dans l'application Téléphone"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح تطبيق الاتصال",
                    "Unable to open dialer app",
                    "无法打开拨号应用",
                    "Не удалось открыть приложение «Телефон»",
                    "डायलर ऐप खोलने में असमर्थ",
                    "No se pudo abrir la aplicación Teléfono",
                    "Telefon uygulaması açılamadı",
                    "Impossible d'ouvrir l'application Téléphone"
                )
            )
        }
    }

    fun openMobileNetworkSettings(context: Context): ControlLaunchOutcome {
        val intents = listOf(
            Intent(Settings.ACTION_DATA_ROAMING_SETTINGS),
            Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        )
        for ((index, intent) in intents.withIndex()) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStartActivity(context, intent)) {
                return if (index == 0) {
                    ControlLaunchOutcome.Opened(
                        loc(
                            context,
                            "تم فتح إعدادات شبكة الجوال",
                            "Opened mobile network settings",
                            "已打开移动网络设置",
                            "Открыты настройки мобильной сети",
                            "मोबाइल नेटवर्क सेटिंग्स खोली गईं",
                            "Ajustes de red móvil abiertos",
                            "Mobil ağ ayarları açıldı",
                            "Paramètres du réseau mobile ouverts"
                        )
                    )
                } else {
                    ControlLaunchOutcome.FallbackOpened(
                        loc(
                            context,
                            "تم فتح إعدادات الشبكة اللاسلكية",
                            "Opened wireless network settings",
                            "已打开无线网络设置",
                            "Открыты настройки беспроводных сетей",
                            "वायरलेस नेटवर्क सेटिंग्स खोली गईं",
                            "Ajustes de red inalámbrica abiertos",
                            "Kablosuz ağ ayarları açıldı",
                            "Paramètres des réseaux sans fil ouverts"
                        )
                    )
                }
            }
        }
        return ControlLaunchOutcome.Failed(
            loc(
                context,
                "تعذر فتح إعدادات شبكة الجوال",
                "Unable to open mobile network settings",
                "无法打开移动网络设置",
                "Не удалось открыть настройки мобильной сети",
                "मोबाइल नेटवर्क सेटिंग्स खोलने में असमर्थ",
                "No se pudieron abrir los ajustes de red móvil",
                "Mobil ağ ayarları açılamadı",
                "Impossible d'ouvrir les paramètres du réseau mobile"
            )
        )
    }

    fun openOperatorSelection(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح صفحة اختيار مشغل الشبكة",
                    "Opened network operator selection",
                    "已打开网络运营商选择页面",
                    "Открыта страница выбора оператора сети",
                    "नेटवर्क ऑपरेटर चयन पृष्ठ खोला गया",
                    "Selección de operador de red abierta",
                    "Ağ operatörü seçimi açıldı",
                    "Sélection de l'opérateur réseau ouverte"
                )
            )
        } else {
            openMobileNetworkSettings(context)
        }
    }

    fun openApnSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_APN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح إعدادات نقاط الوصول (APN)",
                    "Opened Access Point Names (APN) settings",
                    "已打开接入点名称 (APN) 设置",
                    "Открыты настройки точек доступа (APN)",
                    "एक्सेस पॉइंट नाम (APN) सेटिंग्स खोली गईं",
                    "Ajustes de Nombres de punto de acceso (APN) abiertos",
                    "Erişim Noktası Adları (APN) ayarları açıldı",
                    "Paramètres des points d'accès (APN) ouverts"
                )
            )
        } else {
            openMobileNetworkSettings(context)
        }
    }

    fun openDataUsageMonitoring(context: Context): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dataUsage = Intent(Settings.ACTION_DATA_USAGE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, dataUsage)) {
                return ControlLaunchOutcome.Opened(
                    loc(
                        context,
                        "تم فتح شاشة مراقبة استهلاك البيانات",
                        "Opened system data usage monitor",
                        "已打开系统流量使用监控界面",
                        "Открыт экран контроля расхода данных",
                        "सिस्टम डेटा उपयोग मॉनिटर खोला गया",
                        "Monitor de uso de datos del sistema abierto",
                        "Sistem veri kullanımı izleyicisi açıldı",
                        "Moniteur d'utilisation des données système ouvert"
                    )
                )
            }
        }
        val legacyDataUsage = Intent().apply {
            component = ComponentName(
                "com.android.settings",
                "com.android.settings.Settings\$DataUsageSummaryActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, legacyDataUsage)) {
            return ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح ملخص استهلاك البيانات",
                    "Opened data usage summary",
                    "已打开流量使用摘要",
                    "Открыта сводка использования трафика",
                    "डेटा उपयोग सारांश खोला गया",
                    "Resumen de uso de datos abierto",
                    "Veri kullanımı özeti açıldı",
                    "Résumé d'utilisation des données ouvert"
                )
            )
        }
        return openDataSaverSettings(context)
    }

    fun openRoamingSettings(context: Context): ControlLaunchOutcome {
        val roamingIntent = Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, roamingIntent)) {
            return ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح إعدادات التجوال وشبكة الجوال",
                    "Opened roaming and mobile network settings",
                    "已打开漫游与移动网络设置",
                    "Открыты настройки роуминга и мобильной сети",
                    "रोमिंग और मोबाइल नेटवर्क सेटिंग्स खोली गईं",
                    "Ajustes de itinerancia y red móvil abiertos",
                    "Dolaşım ve mobil ağ ayarları açıldı",
                    "Paramètres d'itinérance et de réseau mobile ouverts"
                )
            )
        }
        val operatorIntent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, operatorIntent)) {
            return ControlLaunchOutcome.FallbackOpened(
                loc(
                    context,
                    "تم فتح إعدادات مشغل الشبكة والتجوال",
                    "Opened operator & roaming settings",
                    "已打开运营商与漫游设置",
                    "Открыты настройки оператора и роуминга",
                    "ऑपरेटर और रोमिंग सेटिंग्स खोली गईं",
                    "Ajustes de operador e itinerancia abiertos",
                    "Operatör ve dolaşım ayarları açıldı",
                    "Paramètres d'opérateur et d'itinérance ouverts"
                )
            )
        }
        return openWirelessSettings(context)
    }

    fun openWirelessSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح إعدادات الشبكات والاتصالات اللاسلكية",
                    "Opened wireless & network settings",
                    "已打开无线与网络设置",
                    "Открыты настройки беспроводных сетей",
                    "वायरलेस और नेटवर्क सेटिंग्स खोली गईं",
                    "Ajustes inalámbricos y de red abiertos",
                    "Kablosuz ve ağ ayarları açıldı",
                    "Paramètres sans fil et réseau ouverts"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح إعدادات الشبكات اللاسلكية",
                    "Unable to open wireless settings",
                    "无法打开无线设置",
                    "Не удалось открыть настройки беспроводных сетей",
                    "वायरलेस सेटिंग्स खोलने में असमर्थ",
                    "No se pudieron abrir los ajustes inalámbricos",
                    "Kablosuz ayarlar açılamadı",
                    "Impossible d'ouvrir les paramètres sans fil"
                )
            )
        }
    }

    fun openDataSaverSettings(context: Context): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val intent = Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) {
                return ControlLaunchOutcome.Opened(
                    loc(
                        context,
                        "تم فتح إعدادات تقييد البيانات في الخلفية",
                        "Opened background data restriction settings",
                        "已打开后台数据限制设置",
                        "Открыты настройки ограничения фоновых данных",
                        "पृष्ठभूमि डेटा प्रतिबंध सेटिंग्स खोली गईं",
                        "Ajustes de restricción de datos en segundo plano abiertos",
                        "Arka plan veri kısıtlama ayarları açıldı",
                        "Paramètres de restriction des données en arrière-plan ouverts"
                    )
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dataUsage = Intent(Settings.ACTION_DATA_USAGE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, dataUsage)) {
                return ControlLaunchOutcome.FallbackOpened(
                    loc(
                        context,
                        "تم فتح إعدادات استهلاك البيانات",
                        "Opened data usage settings",
                        "已打开数据流量设置",
                        "Открыты настройки трафика",
                        "डेटा उपयोग सेटिंग्स खोली गईं",
                        "Ajustes de uso de datos abiertos",
                        "Veri kullanımı ayarları açıldı",
                        "Paramètres d'utilisation des données ouverts"
                    )
                )
            }
        }
        return openMobileNetworkSettings(context)
    }

    fun openAirplaneModeSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح وضع الطيران لإعادة تنشيط الإشارة",
                    "Opened Airplane Mode settings to refresh signal",
                    "已打开飞行模式设置以重置信号",
                    "Открыт режим «В самолёте» для сброса сигнала",
                    "सिग्नल रिफ़्रेश करने के लिए विमान मोड सेटिंग्स खोली गईं",
                    "Ajustes de Modo avión abiertos para actualizar la señal",
                    "Sinyali yenilemek için Uçak Modu ayarları açıldı",
                    "Paramètres du mode avion ouverts pour actualiser le signal"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح إعدادات وضع الطيران",
                    "Unable to open Airplane Mode settings",
                    "无法打开飞行模式设置",
                    "Не удалось открыть настройки режима «В самолёте»",
                    "विमान मोड सेटिंग्स खोलने में असमर्थ",
                    "No se pudieron abrir los ajustes de Modo avión",
                    "Uçak Modu ayarları açılamadı",
                    "Impossible d'ouvrir les paramètres du mode avion"
                )
            )
        }
    }

    fun openWifiSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح إعدادات الواي فاي",
                    "Opened Wi-Fi settings",
                    "已打开 Wi-Fi 设置",
                    "Открыты настройки Wi-Fi",
                    "Wi-Fi सेटिंग्स खोली गईं",
                    "Ajustes de Wi-Fi abiertos",
                    "Wi-Fi ayarları açıldı",
                    "Paramètres Wi-Fi ouverts"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح إعدادات الواي فاي",
                    "Unable to open Wi-Fi settings",
                    "无法打开 Wi-Fi 设置",
                    "Не удалось открыть настройки Wi-Fi",
                    "Wi-Fi सेटिंग्स खोलने में असमर्थ",
                    "No se pudieron abrir los ajustes de Wi-Fi",
                    "Wi-Fi ayarları açılamadı",
                    "Impossible d'ouvrir les paramètres Wi-Fi"
                )
            )
        }
    }

    fun openVpnSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح إعدادات الشبكة الخاصة (VPN)",
                    "Opened VPN settings",
                    "已打开 VPN 设置",
                    "Открыты настройки VPN",
                    "VPN सेटिंग्स खोली गईं",
                    "Ajustes de VPN abiertos",
                    "VPN ayarları açıldı",
                    "Paramètres VPN ouverts"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح إعدادات VPN",
                    "Unable to open VPN settings",
                    "无法打开 VPN 设置",
                    "Не удалось открыть настройки VPN",
                    "VPN सेटिंग्स खोलने में असमर्थ",
                    "No se pudieron abrir los ajustes de VPN",
                    "VPN ayarları açılamadı",
                    "Impossible d'ouvrir les paramètres VPN"
                )
            )
        }
    }

    fun openAppPermissionsSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح صفحة أذونات التطبيق",
                    "Opened app permissions page",
                    "已打开应用权限设置页面",
                    "Открыта страница разрешений приложения",
                    "ऐप अनुमति पृष्ठ खोला गया",
                    "Página de permisos de la aplicación abierta",
                    "Uygulama izinleri sayfası açıldı",
                    "Page des autorisations de l'application ouverte"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح صفحة تفاصيل التطبيق",
                    "Unable to open app details page",
                    "无法打开应用详情页面",
                    "Не удалось открыть страницу сведений о приложении",
                    "ऐप विवरण पृष्ठ खोलने में असमर्थ",
                    "No se pudo abrir la página de detalles de la aplicación",
                    "Uygulama ayrıntıları sayfası açılamadı",
                    "Impossible d'ouvrir la page de détails de l'application"
                )
            )
        }
    }

    fun openUsageAccessSettings(context: Context): ControlLaunchOutcome {
        val packageIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, packageIntent)) {
            return ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "اختر «تحكم الشبكة» وفعّل السماح بالوصول للاستخدام",
                    "Select NetControl and allow Usage Access",
                    "请选择「网络控制」并允许访问使用情况",
                    "Выберите NetControl и разрешите доступ к данным об использовании",
                    "NetControl चुनें और उपयोग पहुँच की अनुमति दें",
                    "Selecciona NetControl y permite el acceso de uso",
                    "NetControl'ü seçin ve Kullanım Erişimine izin verin",
                    "Sélectionnez NetControl et autorisez l'accès aux données d'utilisation"
                )
            )
        }
        val genericIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, genericIntent)) {
            ControlLaunchOutcome.FallbackOpened(
                loc(
                    context,
                    "تم فتح إعدادات الوصول لإحصائيات الاستخدام",
                    "Opened usage access settings",
                    "已打开使用情况访问权限设置",
                    "Открыты настройки доступа к статистике использования",
                    "उपयोग पहुँच सेटिंग्स खोली गईं",
                    "Ajustes de acceso de uso abiertos",
                    "Kullanım erişimi ayarları açıldı",
                    "Paramètres d'accès aux données d'utilisation ouverts"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح إعدادات الوصول للاستخدام على هذا الجهاز",
                    "Unable to open Usage Access settings on this device",
                    "无法在此设备上打开使用情况访问设置",
                    "Не удалось открыть настройки доступа к статистике",
                    "इस डिवाइस पर उपयोग पहुँच सेटिंग्स खोलने में असमर्थ",
                    "No se pudieron abrir los ajustes de acceso de uso en este dispositivo",
                    "Bu cihazda Kullanım Erişimi ayarları açılamadı",
                    "Impossible d'ouvrir les paramètres d'accès aux données sur cet appareil"
                )
            )
        }
    }

    fun openAppNetworkDetails(context: Context, packageName: String, appLabel: String): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val bgIntent = Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, bgIntent)) {
                return ControlLaunchOutcome.Opened(
                    loc(
                        context,
                        "تم فتح إعدادات بيانات الخلفية لتطبيق $appLabel",
                        "Opened background data settings for $appLabel",
                        "已打开 $appLabel 的后台流量设置",
                        "Открыты настройки фоновых данных для $appLabel",
                        "$appLabel के लिए पृष्ठभूमि डेटा सेटिंग्स खोली गईं",
                        "Ajustes de datos en segundo plano abiertos para $appLabel",
                        "$appLabel için arka plan veri ayarları açıldı",
                        "Paramètres de données en arrière-plan ouverts pour $appLabel"
                    )
                )
            }
        }
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, detailsIntent)) {
            ControlLaunchOutcome.FallbackOpened(
                loc(
                    context,
                    "تم فتح معلومات وإدارة بيانات $appLabel",
                    "Opened app info & data controls for $appLabel",
                    "已打开 $appLabel 的应用与数据控制",
                    "Открыты сведения и настройки данных $appLabel",
                    "$appLabel के लिए ऐप जानकारी और डेटा नियंत्रण खोला गया",
                    "Información y controles de datos abiertos para $appLabel",
                    "$appLabel için uygulama bilgisi ve veri kontrolleri açıldı",
                    "Infos et contrôles des données ouverts pour $appLabel"
                )
            )
        } else {
            ControlLaunchOutcome.Failed(
                loc(
                    context,
                    "تعذر فتح صفحة إعدادات $appLabel",
                    "Unable to open settings for $appLabel",
                    "无法打开 $appLabel 的设置页面",
                    "Не удалось открыть настройки $appLabel",
                    "$appLabel के लिए सेटिंग्स खोलने में असमर्थ",
                    "No se pudieron abrir los ajustes de $appLabel",
                    "$appLabel ayarları açılamadı",
                    "Impossible d'ouvrir les paramètres de $appLabel"
                )
            )
        }
    }

    fun openPreferredNetworkMode(
        context: Context,
        target: PreferredNetworkTarget
    ): ControlLaunchOutcome {
        val defaultSubId = try {
            SubscriptionManager.getDefaultDataSubscriptionId()
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        val strings = AppStrings.forLanguage(resolveLang(context))
        val targetShort = target.localizedShortLabel(strings)

        fun Intent.withSubId(): Intent = apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
            ) {
                putExtra(Settings.EXTRA_SUB_ID, defaultSubId)
            }
        }

        val mobileNetworkIntent = Intent().apply {
            component = ComponentName(
                "com.android.settings",
                "com.android.settings.network.telephony.MobileNetworkActivity"
            )
        }.withSubId()
        if (tryStartActivity(context, mobileNetworkIntent)) {
            return ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "تم فتح إعدادات الشريحة — اختر «نوع الشبكة المفضل»: ${target.radioSettingHint}",
                    "Opened SIM settings — select Preferred network type: ${target.radioSettingHint}",
                    "已打开 SIM 卡设置 — 请选择首选网络类型: ${target.radioSettingHint}",
                    "Открыты настройки SIM — выберите предпочтительный тип сети: ${target.radioSettingHint}",
                    "SIM सेटिंग्स खोली गईं — पसंदीदा नेटवर्क प्रकार चुनें: ${target.radioSettingHint}",
                    "Ajustes de SIM abiertos — selecciona Tipo de red preferido: ${target.radioSettingHint}",
                    "SIM ayarları açıldı — Tercih edilen ağ türünü seçin: ${target.radioSettingHint}",
                    "Paramètres SIM ouverts — sélectionnez Type de réseau préféré : ${target.radioSettingHint}"
                )
            )
        }

        val telephonyActions = listOf(
            Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).withSubId(),
            Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).withSubId(),
            Intent(Settings.ACTION_WIRELESS_SETTINGS).withSubId()
        )
        for ((index, intent) in telephonyActions.withIndex()) {
            if (tryStartActivity(context, intent)) {
                return if (index < 2) {
                    ControlLaunchOutcome.Opened(
                        loc(
                            context,
                            "تم فتح إعدادات الشبكة الخلوية — حدد «نوع الشبكة المفضل»: ${target.radioSettingHint}",
                            "Opened cellular settings — select Preferred network type: ${target.radioSettingHint}",
                            "已打开蜂窝网络设置 — 请选择首选网络类型: ${target.radioSettingHint}",
                            "Открыты настройки сотовой сети — выберите тип сети: ${target.radioSettingHint}",
                            "सेल्युलर सेटिंग्स खोली गईं — पसंदीदा नेटवर्क प्रकार चुनें: ${target.radioSettingHint}",
                            "Ajustes celulares abiertos — selecciona Tipo de red preferido: ${target.radioSettingHint}",
                            "Hücresel ağ ayarları açıldı — Tercih edilen ağ türünü seçin: ${target.radioSettingHint}",
                            "Paramètres cellulaires ouverts — sélectionnez Type de réseau préféré : ${target.radioSettingHint}"
                        )
                    )
                } else {
                    ControlLaunchOutcome.FallbackOpened(
                        loc(
                            context,
                            "تم فتح إعدادات الشبكة — انتقل لشبكة الجوال واختر $targetShort",
                            "Opened network settings — go to Mobile network and select $targetShort",
                            "已打开网络设置 — 请进入移动网络并选择 $targetShort",
                            "Открыты настройки сети — перейдите к мобильной сети и выберите $targetShort",
                            "नेटवर्क सेटिंग्स खोली गईं — मोबाइल नेटवर्क पर जाएं और $targetShort चुनें",
                            "Ajustes de red abiertos — ve a Red móvil y selecciona $targetShort",
                            "Ağ ayarları açıldı — Mobil ağ bölümüne gidip $targetShort seçin",
                            "Paramètres réseau ouverts — allez dans Réseau mobile et sélectionnez $targetShort"
                        )
                    )
                }
            }
        }

        return ControlLaunchOutcome.Failed(
            loc(
                context,
                "تعذر فتح إعدادات نوع الشبكة على هذا الجهاز",
                "Unable to open network mode settings on this device",
                "无法在此设备上打开网络模式设置",
                "Не удалось открыть настройки типа сети",
                "इस डिवाइस पर नेटवर्क मोड सेटिंग्स खोलने में असमर्थ",
                "No se pudieron abrir los ajustes de modo de red en este dispositivo",
                "Bu cihazda ağ modu ayarları açılamadı",
                "Impossible d'ouvrir les paramètres de mode réseau sur cet appareil"
            )
        )
    }

    /**
     * One-click built-in Android switcher requiring zero third-party tools or ADB.
     * For strict single-RAT modes (5G Only / 4G Only), tries Android's built-in RadioInfo
     * picker first (where NR only / LTE only reside on many devices), then seamlessly
     * cascades into the active SIM's native Mobile Network / Operator Settings screen.
     */
    fun openOneClickNetworkModeSwitcher(
        context: Context,
        target: PreferredNetworkTarget
    ): ControlLaunchOutcome {
        val defaultSubId = try {
            SubscriptionManager.getDefaultDataSubscriptionId()
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        val strings = AppStrings.forLanguage(resolveLang(context))
        val targetShort = target.localizedShortLabel(strings)

        fun Intent.withSubId(): Intent = apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
            ) {
                putExtra(Settings.EXTRA_SUB_ID, defaultSubId)
            }
        }

        if (target == PreferredNetworkTarget.NR_ONLY_5G || target == PreferredNetworkTarget.LTE_ONLY_4G) {
            val radioInfoCandidates = listOf(
                ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
                ComponentName("com.android.settings", "com.android.settings.RadioInfo"),
                ComponentName("com.android.settings", "com.android.settings.TestingSettingsActivity")
            )
            for (component in radioInfoCandidates) {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    this.component = component
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStartActivity(context, intent)) {
                    return ControlLaunchOutcome.Opened(
                        loc(
                            context,
                            "تم فتح مبدّل الشبكة المباشر — اختر «${target.radioInfoOptionLabel}»",
                            "Opened built-in network switcher — select \"${target.radioInfoOptionLabel}\"",
                            "已打开内置网络切换器 — 请选择「${target.radioInfoOptionLabel}」",
                            "Открыт системный переключатель сети — выберите «${target.radioInfoOptionLabel}»",
                            "बिल्ट-इन नेटवर्क स्विचर खोला गया — \"${target.radioInfoOptionLabel}\" चुनें",
                            "Selector de red integrado abierto — elige \"${target.radioInfoOptionLabel}\"",
                            "Yerleşik ağ değiştirici açıldı — \"${target.radioInfoOptionLabel}\" seçin",
                            "Sélecteur réseau intégré ouvert — choisissez « ${target.radioInfoOptionLabel} »"
                        )
                    )
                }
            }
        }

        val mobileNetworkIntent = Intent().apply {
            component = ComponentName(
                "com.android.settings",
                "com.android.settings.network.telephony.MobileNetworkActivity"
            )
        }.withSubId()
        if (tryStartActivity(context, mobileNetworkIntent)) {
            return ControlLaunchOutcome.Opened(
                loc(
                    context,
                    "لتحويل الشبكة إلى $targetShort: اختر «نوع الشبكة المفضل» ← ${target.radioSettingHint}",
                    "Select Preferred network type for $targetShort: ${target.radioSettingHint}",
                    "切换至 $targetShort：请选择首选网络类型 ${target.radioSettingHint}",
                    "Для перехода на $targetShort выберите тип сети: ${target.radioSettingHint}",
                    "$targetShort के लिए पसंदीदा नेटवर्क प्रकार चुनें: ${target.radioSettingHint}",
                    "Para cambiar a $targetShort, elige Tipo de red preferido: ${target.radioSettingHint}",
                    "$targetShort için Tercih edilen ağ türünü seçin: ${target.radioSettingHint}",
                    "Pour passer en $targetShort, choisissez Type de réseau préféré : ${target.radioSettingHint}"
                )
            )
        }

        val systemIntents = listOf(
            Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).withSubId(),
            Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).withSubId(),
            Intent(Settings.ACTION_WIRELESS_SETTINGS).withSubId()
        )
        for ((index, intent) in systemIntents.withIndex()) {
            if (tryStartActivity(context, intent)) {
                return if (index < 2) {
                    ControlLaunchOutcome.Opened(
                        loc(
                            context,
                            "تم فتح إعدادات الشريحة مباشرة — اختر $targetShort (${target.radioSettingHint})",
                            "Opened SIM network settings — choose $targetShort (${target.radioSettingHint})",
                            "已打开 SIM 网络设置 — 请选择 $targetShort (${target.radioSettingHint})",
                            "Открыты настройки SIM — выберите $targetShort (${target.radioSettingHint})",
                            "SIM नेटवर्क सेटिंग्स खोली गईं — $targetShort (${target.radioSettingHint}) चुनें",
                            "Ajustes de red SIM abiertos — elige $targetShort (${target.radioSettingHint})",
                            "SIM ağ ayarları açıldı — $targetShort (${target.radioSettingHint}) seçin",
                            "Paramètres réseau SIM ouverts — choisissez $targetShort (${target.radioSettingHint})"
                        )
                    )
                } else {
                    ControlLaunchOutcome.FallbackOpened(
                        loc(
                            context,
                            "تم فتح إعدادات الشبكة — انتقل إلى شبكة الجوال واختر $targetShort",
                            "Opened network settings — go to Mobile network and choose $targetShort",
                            "已打开网络设置 — 请进入移动网络并选择 $targetShort",
                            "Открыты настройки сети — перейдите в «Мобильная сеть» и выберите $targetShort",
                            "नेटवर्क सेटिंग्स खोली गईं — मोबाइल नेटवर्क पर जाएं और $targetShort चुनें",
                            "Ajustes de red abiertos — ve a Red móvil y elige $targetShort",
                            "Ağ ayarları açıldı — Mobil ağ bölümüne gidip $targetShort seçin",
                            "Paramètres réseau ouverts — allez dans Réseau mobile et choisissez $targetShort"
                        )
                    )
                }
            }
        }

        return openTestingDialerCode(context)
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
