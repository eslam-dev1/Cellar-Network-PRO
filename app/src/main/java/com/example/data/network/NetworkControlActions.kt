package com.example.data.network

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager

import android.telephony.TelephonyManager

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

    fun openInternetPanel(context: Context): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val panelIntent = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, panelIntent)) {
                return ControlLaunchOutcome.Opened("تم فتح لوحة الاتصال السريعة")
            }
        }
        val fallback = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, fallback)) {
            ControlLaunchOutcome.FallbackOpened("تم فتح إعدادات الشبكة والإنترنت")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح لوحة الاتصال على هذا الجهاز")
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
                return ControlLaunchOutcome.Opened("تم فتح قائمة معلومات الراديو (4G/5G)")
            }
        }
        // Fallback: open mobile network operator / preferred network settings
        val mobileSettings = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, mobileSettings)) {
            return ControlLaunchOutcome.FallbackOpened(
                "الشركة المصنعة تقيد قائمة الراديو المخفية؛ تم فتح إعدادات مشغل الشبكة"
            )
        }
        return ControlLaunchOutcome.Failed("تعذر فتح إعدادات الراديو على هذا الجهاز")
    }

    fun openTestingDialerCode(context: Context): ControlLaunchOutcome {
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:*%23*%234636%23*%23*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, dialIntent)) {
            ControlLaunchOutcome.Opened("تم تجهيز كود فحص الهاتف *#*#4636#*#* في تطبيق الاتصال")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح تطبيق الاتصال")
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
                    ControlLaunchOutcome.Opened("تم فتح إعدادات شبكة الجوال")
                } else {
                    ControlLaunchOutcome.FallbackOpened("تم فتح إعدادات الشبكة اللاسلكية")
                }
            }
        }
        return ControlLaunchOutcome.Failed("تعذر فتح إعدادات شبكة الجوال")
    }

    fun openOperatorSelection(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح صفحة اختيار مشغل الشبكة")
        } else {
            openMobileNetworkSettings(context)
        }
    }

    fun openApnSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_APN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح إعدادات نقاط الوصول (APN)")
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
                return ControlLaunchOutcome.Opened("تم فتح شاشة مراقبة استهلاك البيانات")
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
            return ControlLaunchOutcome.Opened("تم فتح ملخص استهلاك البيانات")
        }
        return openDataSaverSettings(context)
    }

    fun openRoamingSettings(context: Context): ControlLaunchOutcome {
        val roamingIntent = Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, roamingIntent)) {
            return ControlLaunchOutcome.Opened("تم فتح إعدادات التجوال وشبكة الجوال")
        }
        val operatorIntent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, operatorIntent)) {
            return ControlLaunchOutcome.FallbackOpened("تم فتح إعدادات مشغل الشبكة والتجوال")
        }
        return openWirelessSettings(context)
    }

    fun openWirelessSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح إعدادات الشبكات والاتصالات اللاسلكية")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح إعدادات الشبكات اللاسلكية")
        }
    }

    fun openDataSaverSettings(context: Context): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val intent = Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) {
                return ControlLaunchOutcome.Opened("تم فتح إعدادات تقييد البيانات في الخلفية")
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dataUsage = Intent(Settings.ACTION_DATA_USAGE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, dataUsage)) {
                return ControlLaunchOutcome.FallbackOpened("تم فتح إعدادات استهلاك البيانات")
            }
        }
        return openMobileNetworkSettings(context)
    }

    fun openAirplaneModeSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح وضع الطيران لإعادة تنشيط الإشارة")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح إعدادات وضع الطيران")
        }
    }

    fun openWifiSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح إعدادات الواي فاي")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح إعدادات الواي فاي")
        }
    }

    fun openVpnSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح إعدادات الشبكة الخاصة (VPN)")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح إعدادات VPN")
        }
    }

    fun openAppPermissionsSettings(context: Context): ControlLaunchOutcome {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, intent)) {
            ControlLaunchOutcome.Opened("تم فتح صفحة أذونات التطبيق")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح صفحة تفاصيل التطبيق")
        }
    }

    fun openUsageAccessSettings(context: Context): ControlLaunchOutcome {
        val packageIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, packageIntent)) {
            return ControlLaunchOutcome.Opened("اختر «تحكم الشبكة» وفعّل السماح بالوصول للاستخدام")
        }
        val genericIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, genericIntent)) {
            ControlLaunchOutcome.FallbackOpened("تم فتح إعدادات الوصول لإحصائيات الاستخدام")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح إعدادات الوصول للاستخدام على هذا الجهاز")
        }
    }

    fun openAppNetworkDetails(context: Context, packageName: String, appLabel: String): ControlLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val bgIntent = Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, bgIntent)) {
                return ControlLaunchOutcome.Opened("تم فتح إعدادات بيانات الخلفية لتطبيق $appLabel")
            }
        }
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStartActivity(context, detailsIntent)) {
            ControlLaunchOutcome.FallbackOpened("تم فتح معلومات وإدارة بيانات $appLabel")
        } else {
            ControlLaunchOutcome.Failed("تعذر فتح صفحة إعدادات $appLabel")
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

        fun Intent.withSubId(): Intent = apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
            ) {
                putExtra(Settings.EXTRA_SUB_ID, defaultSubId)
            }
        }

        // 1. Standard Android Telephony Mobile Network Settings with active data SIM EXTRA_SUB_ID
        val mobileNetworkIntent = Intent().apply {
            component = ComponentName(
                "com.android.settings",
                "com.android.settings.network.telephony.MobileNetworkActivity"
            )
        }.withSubId()
        if (tryStartActivity(context, mobileNetworkIntent)) {
            return ControlLaunchOutcome.Opened(
                "تم فتح إعدادات الشريحة — اختر «نوع الشبكة المفضل»: ${target.radioSettingHint}"
            )
        }

        // 2. Standard Android ACTION_NETWORK_OPERATOR_SETTINGS / ACTION_DATA_ROAMING_SETTINGS
        val telephonyActions = listOf(
            Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).withSubId(),
            Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).withSubId(),
            Intent(Settings.ACTION_WIRELESS_SETTINGS).withSubId()
        )
        for ((index, intent) in telephonyActions.withIndex()) {
            if (tryStartActivity(context, intent)) {
                return if (index < 2) {
                    ControlLaunchOutcome.Opened(
                        "تم فتح إعدادات الشبكة الخلوية — حدد «نوع الشبكة المفضل»: ${target.radioSettingHint}"
                    )
                } else {
                    ControlLaunchOutcome.FallbackOpened(
                        "تم فتح إعدادات الشبكة — انتقل لشبكة الجوال واختر ${target.shortLabel}"
                    )
                }
            }
        }

        return ControlLaunchOutcome.Failed("تعذر فتح إعدادات نوع الشبكة على هذا الجهاز")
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
