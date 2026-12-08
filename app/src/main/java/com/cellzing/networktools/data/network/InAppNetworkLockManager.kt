package com.cellzing.networktools.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.cellzing.networktools.ui.i18n.AppStrings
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

    data class LaunchedSystemSwitcher(
        val target: PreferredNetworkTarget,
        val status: ModemNetworkLockStatus,
        val launchOutcome: ControlLaunchOutcome
    ) : InAppLockOutcome()
}

class InAppNetworkLockManager(
    private val context: Context,
    private val systemSwitcherLauncher: (Context, PreferredNetworkTarget) -> ControlLaunchOutcome =
        NetworkControlActions::openOneClickNetworkModeSwitcher
) {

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

        // 1. Official Android 12+ (API 31+) direct modem lock via TelephonyManager (when carrier/system privileged)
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
                        "en" -> "Switched modem to \"$targetLabel\" in one click"
                        "zh" -> "已一键将调制解调器切换为「$targetLabel」"
                        "ru" -> "Режим «$targetLabel» применён в один клик"
                        "hi" -> "एक क्लिक में मॉडेम को \"$targetLabel\" पर स्विच किया गया"
                        "es" -> "Módem cambiado a \"$targetLabel\" en un toque"
                        "tr" -> "Modem tek dokunuşla \"$targetLabel\" moduna geçirildi"
                        "fr" -> "Modem basculé sur \"$targetLabel\" en un clic"
                        else -> "تم تحويل المودم إلى «$targetLabel» بنقرة واحدة"
                    },
                    status = updatedStatus
                )
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }

        // 2. Direct Settings.Global update if the device environment already grants WRITE_SECURE_SETTINGS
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
                        "en" -> "Switched modem to \"$targetLabel\" in one click"
                        "zh" -> "已一键锁定调制解调器为「$targetLabel」"
                        "ru" -> "Модем переключён на «$targetLabel» в один клик"
                        "hi" -> "एक क्लिक में मॉडेम को \"$targetLabel\" पर लॉक किया गया"
                        "es" -> "Módem bloqueado en \"$targetLabel\" en un toque"
                        "tr" -> "Modem tek dokunuşla \"$targetLabel\" moduna kilitlendi"
                        "fr" -> "Modem verrouillé sur \"$targetLabel\" en un clic"
                        else -> "تم قفل المودم على «$targetLabel» بنقرة واحدة"
                    },
                    status = updatedStatus
                )
            } catch (_: Exception) {
            }
        }

        // 3. Standard Android OS restriction: immediately open Android's built-in selector in 1 click (no third-party tools or popups)
        val status = readCurrentLockStatus(lang)
        val launchOutcome = systemSwitcherLauncher(context, target)
        return InAppLockOutcome.LaunchedSystemSwitcher(
            target = target,
            status = status,
            launchOutcome = launchOutcome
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
