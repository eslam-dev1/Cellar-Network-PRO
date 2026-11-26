package com.example.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.ui.i18n.AppStrings
import java.util.Locale

data class ModemNetworkLockStatus(
    val activeLockSummary: String = "Auto",
    val detectedTargetId: String? = null,
    val hasCarrierPrivilege: Boolean = false,
    val hasWriteSecureSettings: Boolean = false,
    val canApplyDirectlyInApp: Boolean = false
)

sealed class InAppLockOutcome {
    data class AppliedDirectly(
        val target: PreferredNetworkTarget,
        val methodLabel: String,
        val message: String,
        val status: ModemNetworkLockStatus
    ) : InAppLockOutcome()

    data class RequiresPrivilegedBridge(
        val target: PreferredNetworkTarget,
        val status: ModemNetworkLockStatus,
        val adbCommand: String,
        val reasonMessage: String
    ) : InAppLockOutcome()
}

data class InAppRadioLockDialogState(
    val isVisible: Boolean = false,
    val target: PreferredNetworkTarget = PreferredNetworkTarget.NR_ONLY_5G,
    val modemStatus: ModemNetworkLockStatus = ModemNetworkLockStatus(),
    val adbCommand: String = "",
    val statusMessage: String = ""
)

class InAppNetworkLockManager(private val context: Context) {

    private val baseTelephony =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    @SuppressLint("MissingPermission")
    fun readCurrentLockStatus(languageCode: String = Locale.getDefault().language): ModemNetworkLockStatus {
        val lang = AppStrings.resolveLanguage(languageCode)
        val tm = resolveActiveDataTelephonyManager()
        val hasCarrierPriv = try {
            tm.hasCarrierPrivileges()
        } catch (_: Exception) {
            false
        }
        val hasWriteSecure = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

        var lockSummary = when (lang) {
            "en" -> "Unread (System Auto)"
            "zh" -> "未读取 (系统默认自动)"
            "ru" -> "Не прочитано (Авто)"
            "hi" -> "अपठित (सिस्टम ऑटो)"
            "es" -> "No leído (Automático del sistema)"
            "tr" -> "Okunmadı (Sistem Otomatik)"
            "fr" -> "Non lu (Auto système)"
            else -> "غير مقروء (تلقائي افتراضي)"
        }
        var detectedId: String? = null
        var canApplyDirect = hasCarrierPriv || hasWriteSecure

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasPhonePerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPhonePerm) {
                try {
                    val mask = tm.getAllowedNetworkTypesForReason(
                        TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER
                    )
                    val (label, matchedTarget) = interpretBitmask(mask, lang)
                    lockSummary = label
                    detectedId = matchedTarget?.id
                } catch (_: SecurityException) {
                } catch (_: Exception) {
                }
            }
        }

        if (detectedId == null) {
            val subId = resolveDefaultDataSubId()
            val globalKey = if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                "preferred_network_mode$subId"
            } else {
                "preferred_network_mode"
            }
            val rawMode = try {
                Settings.Global.getInt(context.contentResolver, globalKey, -1)
                    .takeIf { it >= 0 }
                    ?: Settings.Global.getInt(context.contentResolver, "preferred_network_mode", -1)
            } catch (_: Exception) {
                -1
            }
            if (rawMode >= 0) {
                val (label, matchedTarget) = interpretGlobalMode(rawMode, lang)
                lockSummary = label
                detectedId = matchedTarget?.id
            }
        }

        if (hasCarrierPriv) {
            canApplyDirect = true
        }

        return ModemNetworkLockStatus(
            activeLockSummary = lockSummary,
            detectedTargetId = detectedId,
            hasCarrierPrivilege = hasCarrierPriv,
            hasWriteSecureSettings = hasWriteSecure,
            canApplyDirectlyInApp = canApplyDirect
        )
    }

    @SuppressLint("MissingPermission")
    fun applyNetworkModeInApp(
        target: PreferredNetworkTarget,
        languageCode: String = Locale.getDefault().language
    ): InAppLockOutcome {
        val lang = AppStrings.resolveLanguage(languageCode)
        val strings = AppStrings.forLanguage(lang)
        val targetLabel = target.localizedFullLabel(strings)
        val tm = resolveActiveDataTelephonyManager()
        val subId = resolveDefaultDataSubId()

        // 1. Official Android 12+ (API 31+) direct modem lock via TelephonyManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && target.allowedNetworkTypesBitmask != 0L) {
            try {
                tm.setAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER,
                    target.allowedNetworkTypesBitmask
                )
                val updatedStatus = readCurrentLockStatus(lang)
                return InAppLockOutcome.AppliedDirectly(
                    target = target,
                    methodLabel = "TelephonyManager (API 31+)",
                    message = when (lang) {
                        "en" -> "Applied \"$targetLabel\" directly to modem in-app"
                        "zh" -> "已在应用内将调制解调器直接设置为「$targetLabel」"
                        "ru" -> "Режим «$targetLabel» применён напрямую к модему"
                        "hi" -> "ऐप के भीतर सीधे मॉडेम पर \"$targetLabel\" लागू किया गया"
                        "es" -> "Se aplicó \"$targetLabel\" directamente al módem desde la aplicación"
                        "tr" -> "\"$targetLabel\" uygulama içinden doğrudan modeme uygulandı"
                        "fr" -> "\"$targetLabel\" appliqué directement au modem dans l'application"
                        else -> "تم تطبيق وضع «$targetLabel» مباشرة على المودم من داخل التطبيق"
                    },
                    status = updatedStatus
                )
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }

        // 2. Direct Settings.Global update if user granted WRITE_SECURE_SETTINGS via ADB
        val hasWriteSecure = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasWriteSecure) {
            try {
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    Settings.Global.putInt(
                        context.contentResolver,
                        "preferred_network_mode$subId",
                        target.globalModeValue
                    )
                }
                Settings.Global.putInt(
                    context.contentResolver,
                    "preferred_network_mode",
                    target.globalModeValue
                )
                val updatedStatus = readCurrentLockStatus(lang)
                return InAppLockOutcome.AppliedDirectly(
                    target = target,
                    methodLabel = "WRITE_SECURE_SETTINGS",
                    message = when (lang) {
                        "en" -> "Locked modem to \"$targetLabel\" directly in-app"
                        "zh" -> "已在应用内锁定调制解调器为「$targetLabel」"
                        "ru" -> "Модем зафиксирован в режиме «$targetLabel»"
                        "hi" -> "ऐप के भीतर मॉडेम को सीधे \"$targetLabel\" पर लॉक किया गया"
                        "es" -> "Módem bloqueado en \"$targetLabel\" directamente desde la aplicación"
                        "tr" -> "Modem uygulama içinden doğrudan \"$targetLabel\" moduna kilitlendi"
                        "fr" -> "Modem verrouillé sur \"$targetLabel\" directement dans l'application"
                        else -> "تم قفل المودم على «$targetLabel» مباشرة من التطبيق"
                    },
                    status = updatedStatus
                )
            } catch (_: Exception) {
            }
        }

        // 3. Standard Android security restriction: inform cleanly in-app without forcing Phone Settings
        val status = readCurrentLockStatus(lang)
        val adbCmd = buildAdbEnableAndLockCommand(target, subId)
        val reasonMsg = when (lang) {
            "en" -> "Android blocks silent modem locking (${target.radioInfoOptionLabel}) without system or carrier privileges; use the direct Radio Info menu or ADB command inside this dialog."
            "zh" -> "Android 禁止无系统或运营商权限的应用静默锁定调制解调器 (${target.radioInfoOptionLabel})；请使用此窗口内的射频菜单或 ADB 命令。"
            "ru" -> "Android блокирует скрытую фиксацию модема (${target.radioInfoOptionLabel}) без системных прав; используйте меню Radio Info или команду ADB в этом окне."
            "hi" -> "Android सिस्टम या कैरियर विशेषाधिकारों के बिना मॉडेम को साइलेंट लॉक करने (${target.radioInfoOptionLabel}) से रोकता है; इस डायलॉग के भीतर डायरेक्ट रेडियो जानकारी मेनू या ADB कमांड का उपयोग करें।"
            "es" -> "Android bloquea el bloqueo silencioso del módem (${target.radioInfoOptionLabel}) sin privilegios de sistema o operador; usa el menú directo Radio Info o el comando ADB en este diálogo."
            "tr" -> "Android, sistem veya operatör ayrıcalıkları olmadan sessiz modem kilitlemeyi (${target.radioInfoOptionLabel}) engeller; bu penceredeki doğrudan Radyo Bilgisi menüsünü veya ADB komutunu kullanın."
            "fr" -> "Android bloque le verrouillage silencieux du modem (${target.radioInfoOptionLabel}) sans privilèges système ou opérateur ; utilisez le menu direct Radio Info ou la commande ADB dans cette fenêtre."
            else -> "يحظر نظام أندرويد تعديل قفل المودم الصامت (${target.radioInfoOptionLabel}) للتطبيقات دون صلاحية النظام أو المشغل؛ استخدم التثبيت الفوري عبر قائمة الراديو المباشرة أو أمر ADB من داخل هذه النافذة."
        }
        return InAppLockOutcome.RequiresPrivilegedBridge(
            target = target,
            status = status,
            adbCommand = adbCmd,
            reasonMessage = reasonMsg
        )
    }

    private fun resolveDefaultDataSubId(): Int {
        return try {
            SubscriptionManager.getDefaultDataSubscriptionId()
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
    }

    private fun resolveActiveDataTelephonyManager(): TelephonyManager {
        val subId = resolveDefaultDataSubId()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        ) {
            try {
                baseTelephony.createForSubscriptionId(subId)
            } catch (_: Exception) {
                baseTelephony
            }
        } else {
            baseTelephony
        }
    }

    private fun buildAdbEnableAndLockCommand(
        target: PreferredNetworkTarget,
        subId: Int
    ): String {
        val subFlag = if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) "-s $subId " else ""
        val grantCmd = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
        val phoneCmd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val maskName = when (target) {
                PreferredNetworkTarget.NR_ONLY_5G -> "NR"
                PreferredNetworkTarget.LTE_ONLY_4G -> "LTE"
                PreferredNetworkTarget.WCDMA_3G -> "WCDMA"
                PreferredNetworkTarget.GSM_2G -> "GSM"
                PreferredNetworkTarget.AUTO_5G -> "NR,LTE,WCDMA,GSM"
            }
            "adb shell cmd phone set-allowed-network-types-for-users $subFlag$maskName"
        } else {
            "adb shell settings put global preferred_network_mode ${target.globalModeValue}"
        }
        return "$grantCmd && $phoneCmd"
    }

    private fun interpretBitmask(mask: Long, lang: String): Pair<String, PreferredNetworkTarget?> {
        val strings = AppStrings.forLanguage(lang)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return strings.dataSaverUnavailable to null
        }
        val hasNr = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_NR) != 0L
        val hasLte = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_LTE) != 0L
        val hasWcdma = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_UMTS) != 0L
        val hasGsm = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_GSM) != 0L

        return when {
            hasNr && !hasLte && !hasWcdma && !hasGsm ->
                strings.mode5gFull to PreferredNetworkTarget.NR_ONLY_5G
            !hasNr && hasLte && !hasWcdma && !hasGsm ->
                strings.mode4gFull to PreferredNetworkTarget.LTE_ONLY_4G
            !hasNr && !hasLte && hasWcdma && !hasGsm ->
                strings.mode3gFull to PreferredNetworkTarget.WCDMA_3G
            !hasNr && !hasLte && !hasWcdma && hasGsm ->
                strings.mode2gFull to PreferredNetworkTarget.GSM_2G
            hasNr && hasLte ->
                strings.modeAutoFull to PreferredNetworkTarget.AUTO_5G
            !hasNr && hasLte ->
                "4G / 3G" to null
            else ->
                "0x${mask.toString(16).uppercase()}" to null
        }
    }

    private fun interpretGlobalMode(mode: Int, lang: String): Pair<String, PreferredNetworkTarget?> {
        val strings = AppStrings.forLanguage(lang)
        return when (mode) {
            23 -> strings.mode5gFull to PreferredNetworkTarget.NR_ONLY_5G
            11 -> strings.mode4gFull to PreferredNetworkTarget.LTE_ONLY_4G
            2 -> strings.mode3gFull to PreferredNetworkTarget.WCDMA_3G
            1 -> strings.mode2gFull to PreferredNetworkTarget.GSM_2G
            26, 27, 33 -> strings.modeAutoFull to PreferredNetworkTarget.AUTO_5G
            else -> "Mode #$mode" to null
        }
    }
}
