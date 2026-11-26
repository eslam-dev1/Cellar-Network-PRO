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

data class ModemNetworkLockStatus(
    val activeLockSummary: String = "تلقائي (غير مقفل)",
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
    fun readCurrentLockStatus(): ModemNetworkLockStatus {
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

        var lockSummary = "غير مقروء (تلقائي افتراضي)"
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
                    val (label, matchedTarget) = interpretBitmask(mask)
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
                val (label, matchedTarget) = interpretGlobalMode(rawMode)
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
    fun applyNetworkModeInApp(target: PreferredNetworkTarget): InAppLockOutcome {
        val tm = resolveActiveDataTelephonyManager()
        val subId = resolveDefaultDataSubId()

        // 1. Official Android 12+ (API 31+) direct modem lock via TelephonyManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && target.allowedNetworkTypesBitmask != 0L) {
            try {
                tm.setAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER,
                    target.allowedNetworkTypesBitmask
                )
                val updatedStatus = readCurrentLockStatus()
                return InAppLockOutcome.AppliedDirectly(
                    target = target,
                    methodLabel = "TelephonyManager (API 31+)",
                    message = "تم تطبيق وضع «${target.fullLabel}» مباشرة على المودم من داخل التطبيق",
                    status = updatedStatus
                )
            } catch (_: SecurityException) {
                // Standard non-carrier/non-system apps hit SecurityException here; continue to next direct path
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
                val updatedStatus = readCurrentLockStatus()
                return InAppLockOutcome.AppliedDirectly(
                    target = target,
                    methodLabel = "WRITE_SECURE_SETTINGS",
                    message = "تم قفل المودم على «${target.fullLabel}» مباشرة من التطبيق",
                    status = updatedStatus
                )
            } catch (_: Exception) {
            }
        }

        // 3. Standard Android security restriction: inform cleanly in-app without forcing Phone Settings
        val status = readCurrentLockStatus()
        val adbCmd = buildAdbEnableAndLockCommand(target, subId)
        return InAppLockOutcome.RequiresPrivilegedBridge(
            target = target,
            status = status,
            adbCommand = adbCmd,
            reasonMessage = "يحظر نظام أندرويد تعديل قفل المودم الصامت (${target.radioInfoOptionLabel}) للتطبيقات دون صلاحية النظام أو المشغل؛ استخدم التثبيت الفوري عبر قائمة الراديو المباشرة أو أمر ADB من داخل هذه النافذة."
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

    private fun interpretBitmask(mask: Long): Pair<String, PreferredNetworkTarget?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "غير متاح" to null
        }
        val hasNr = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_NR) != 0L
        val hasLte = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_LTE) != 0L
        val hasWcdma = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_UMTS) != 0L
        val hasGsm = (mask and TelephonyManager.NETWORK_TYPE_BITMASK_GSM) != 0L

        return when {
            hasNr && !hasLte && !hasWcdma && !hasGsm ->
                "مقفل: 5G فقط (NR Only)" to PreferredNetworkTarget.NR_ONLY_5G
            !hasNr && hasLte && !hasWcdma && !hasGsm ->
                "مقفل: 4G فقط (LTE Only)" to PreferredNetworkTarget.LTE_ONLY_4G
            !hasNr && !hasLte && hasWcdma && !hasGsm ->
                "مقفل: 3G فقط (WCDMA)" to PreferredNetworkTarget.WCDMA_3G
            !hasNr && !hasLte && !hasWcdma && hasGsm ->
                "مقفل: 2G فقط (GSM)" to PreferredNetworkTarget.GSM_2G
            hasNr && hasLte ->
                "تلقائي: 5G / 4G" to PreferredNetworkTarget.AUTO_5G
            !hasNr && hasLte ->
                "تلقائي: 4G / 3G" to null
            else ->
                "مخصص (0x${mask.toString(16).uppercase()})" to null
        }
    }

    private fun interpretGlobalMode(mode: Int): Pair<String, PreferredNetworkTarget?> {
        return when (mode) {
            23 -> "مقفل: 5G فقط (NR Only)" to PreferredNetworkTarget.NR_ONLY_5G
            11 -> "مقفل: 4G فقط (LTE Only)" to PreferredNetworkTarget.LTE_ONLY_4G
            2 -> "مقفل: 3G فقط (WCDMA)" to PreferredNetworkTarget.WCDMA_3G
            1 -> "مقفل: 2G فقط (GSM)" to PreferredNetworkTarget.GSM_2G
            26, 27, 33 -> "تلقائي: 5G / 4G" to PreferredNetworkTarget.AUTO_5G
            else -> "وضع النظام #$mode" to null
        }
    }
}
