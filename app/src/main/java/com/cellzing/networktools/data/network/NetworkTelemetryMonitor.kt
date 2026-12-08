package com.cellzing.networktools.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrength
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.cellzing.networktools.ui.i18n.AppStrings
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.Inet6Address

class NetworkTelemetryMonitor(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val subscriptionManager =
        context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager

    private val _snapshot = MutableStateFlow(NetworkTelemetrySnapshot())
    val snapshot: StateFlow<NetworkTelemetrySnapshot> = _snapshot.asStateFlow()

    private val signalHistory = ArrayDeque<Int>(60)
    private val signalSamples60s = ArrayDeque<SignalSample>(120)
    private val downloadHistory = ArrayDeque<Float>(60)
    private val uploadHistory = ArrayDeque<Float>(60)

    private var latestSignalStrength: SignalStrength? = null
    private var latestDisplayInfo: TelephonyDisplayInfo? = null
    private var lastSignalEventMillis: Long? = null
    private var signalSourceLabel: String = "TelephonyManager"
    private var lastRxBytes: Long = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
    private var lastTxBytes: Long = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
    private var lastSampleTimeMs: Long = System.currentTimeMillis()
    private val initialMobileRx: Long = TrafficStats.getMobileRxBytes().coerceAtLeast(0L)
    private val initialMobileTx: Long = TrafficStats.getMobileTxBytes().coerceAtLeast(0L)

    private var pollingJob: Job? = null
    private var refreshIntervalSec: Int = 1
    private var pollingOverrideIntervalSec: Int? = null
    private var batterySaverActive: Boolean = false
    private var pollingCycleCounter: Int = 0
    private var cachedCellTowers: List<CellTowerSummary> = emptyList()
    private var cachedFieldTestCells: List<FieldTestCellDetail> = emptyList()
    private var networkCallbackRegistered = false
    private var telephonyCallbackRegistered = false
    @Volatile
    private var languageCode: String = AppStrings.resolveLanguage("system")

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
        }

        override fun onLost(network: Network) {
            scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
        }
    }

    private var api31Callback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneStateListener: PhoneStateListener? = null

    fun start(intervalSec: Int = 1) {
        refreshIntervalSec = intervalSec.coerceIn(1, 5)
        registerCallbacks()
        restartPolling()
    }

    fun updateInterval(intervalSec: Int) {
        val clamped = intervalSec.coerceIn(1, 5)
        if (clamped != refreshIntervalSec) {
            refreshIntervalSec = clamped
            restartPolling()
        }
    }

    fun setBatterySaverMode(enabled: Boolean) {
        if (batterySaverActive != enabled) {
            batterySaverActive = enabled
            restartPolling()
        }
    }

    fun setCustomPollingIntervalSec(seconds: Int?) {
        val clamped = seconds?.coerceIn(5, 120)
        if (pollingOverrideIntervalSec != clamped) {
            pollingOverrideIntervalSec = clamped
            restartPolling()
        }
    }

    fun setLanguage(lang: String) {
        val resolved = AppStrings.resolveLanguage(lang)
        if (languageCode != resolved) {
            languageCode = resolved
            refreshNow()
        }
    }

    fun refreshNow() {
        registerTelephonyCallbackIfPermitted()
        scope.launch(Dispatchers.IO) {
            collectSnapshot(appendHistory = false)
        }
    }

    fun stop() {
        pollingJob?.cancel()
        pollingJob = null
        if (networkCallbackRegistered) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
            }
            networkCallbackRegistered = false
        }
        if (telephonyCallbackRegistered) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    (api31Callback as? TelephonyCallback)?.let {
                        telephonyManager.unregisterTelephonyCallback(it)
                    }
                } catch (_: Exception) {
                }
            } else {
                @Suppress("DEPRECATION")
                legacyPhoneStateListener?.let { listener ->
                    try {
                        telephonyManager.listen(listener, PhoneStateListener.LISTEN_NONE)
                    } catch (_: Exception) {
                    }
                }
            }
            telephonyCallbackRegistered = false
        }
    }

    private fun restartPolling() {
        pollingJob?.cancel()
        val effectiveIntervalSec = pollingOverrideIntervalSec ?: if (batterySaverActive) {
            maxOf(refreshIntervalSec * 5, 10)
        } else {
            refreshIntervalSec
        }
        pollingJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                pollingCycleCounter++
                collectSnapshot(appendHistory = true)
                delay(effectiveIntervalSec * 1000L)
            }
        }
    }

    private fun registerCallbacks() {
        if (!networkCallbackRegistered) {
            try {
                connectivityManager.registerDefaultNetworkCallback(networkCallback)
                networkCallbackRegistered = true
            } catch (_: Exception) {
            }
        }
        registerTelephonyCallbackIfPermitted()
    }

    private fun registerTelephonyCallbackIfPermitted() {
        if (telephonyCallbackRegistered) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = object : TelephonyCallback(),
                TelephonyCallback.SignalStrengthsListener,
                TelephonyCallback.DisplayInfoListener {
                override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                    latestSignalStrength = signalStrength
                    lastSignalEventMillis = System.currentTimeMillis()
                    signalSourceLabel = "TelephonyCallback (API 31+)"
                    scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
                }

                override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                    latestDisplayInfo = telephonyDisplayInfo
                    scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
                }
            }
            try {
                telephonyManager.registerTelephonyCallback(context.mainExecutor, callback)
                api31Callback = callback
                telephonyCallbackRegistered = true
            } catch (_: SecurityException) {
                val signalOnly = object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
                    override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                        latestSignalStrength = signalStrength
                        lastSignalEventMillis = System.currentTimeMillis()
                        signalSourceLabel = "TelephonyCallback (Signal)"
                        scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
                    }
                }
                try {
                    telephonyManager.registerTelephonyCallback(context.mainExecutor, signalOnly)
                    api31Callback = signalOnly
                    telephonyCallbackRegistered = true
                } catch (_: Exception) {
                }
            } catch (_: Exception) {
            }
        } else {
            Handler(Looper.getMainLooper()).post {
                if (telephonyCallbackRegistered) return@post
                try {
                    @Suppress("DEPRECATION")
                    val listener = object : PhoneStateListener() {
                        @Deprecated("Deprecated in Java")
                        override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                            if (signalStrength != null) {
                                latestSignalStrength = signalStrength
                                lastSignalEventMillis = System.currentTimeMillis()
                                signalSourceLabel = "PhoneStateListener"
                                scope.launch(Dispatchers.IO) { collectSnapshot(appendHistory = false) }
                            }
                        }
                    }
                    @Suppress("DEPRECATION")
                    telephonyManager.listen(listener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS)
                    legacyPhoneStateListener = listener
                    telephonyCallbackRegistered = true
                } catch (_: Exception) {
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun collectSnapshot(appendHistory: Boolean) {
        val lang = AppStrings.resolveLanguage(languageCode)
        val strings = AppStrings.forLanguage(lang)
        val hasPhonePerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val hasFineLocationPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val hasLocationPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || hasFineLocationPerm

        // 1. ConnectivityManager Active Network
        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { connectivityManager.getLinkProperties(it) }

        val isConnected = activeNetwork != null && caps != null &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val isMetered = caps?.let {
            !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } ?: false
        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        val activeTransport = when {
            caps == null -> TransportType.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> TransportType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> TransportType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> TransportType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> TransportType.VPN
            else -> TransportType.NONE
        }

        val linkDownKbps = caps?.linkDownstreamBandwidthKbps ?: 0
        val linkUpKbps = caps?.linkUpstreamBandwidthKbps ?: 0

        val ipv4List = mutableListOf<String>()
        val ipv6List = mutableListOf<String>()
        linkProps?.linkAddresses?.forEach { linkAddr ->
            val addr = linkAddr.address
            val host = addr.hostAddress ?: return@forEach
            if (addr is Inet4Address) {
                ipv4List.add("$host/${linkAddr.prefixLength}")
            } else if (addr is Inet6Address && !addr.isLinkLocalAddress) {
                ipv6List.add(host)
            }
        }
        val dnsList = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val interfaceName = linkProps?.interfaceName ?: "--"
        val isPrivateDnsActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProps?.isPrivateDnsActive == true
        } else false
        val privateDnsHost = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProps?.privateDnsServerName
        } else null
        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu?.takeIf { it > 0 }
        } else null

        val dataSaverState = when (connectivityManager.restrictBackgroundStatus) {
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> DataSaverState.ENABLED
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> DataSaverState.WHITELISTED
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> DataSaverState.DISABLED
            else -> DataSaverState.UNAVAILABLE
        }

        // 2. TrafficStats real-time throughput
        val nowMs = System.currentTimeMillis()
        val currentRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val currentTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        val elapsedMs = (nowMs - lastSampleTimeMs).coerceAtLeast(1L)

        val rxSpeedBps = if (currentRx >= lastRxBytes) {
            ((currentRx - lastRxBytes) * 1000L) / elapsedMs
        } else 0L
        val txSpeedBps = if (currentTx >= lastTxBytes) {
            ((currentTx - lastTxBytes) * 1000L) / elapsedMs
        } else 0L

        if (appendHistory) {
            lastRxBytes = currentRx
            lastTxBytes = currentTx
            lastSampleTimeMs = nowMs
        }

        val mobileRxSession = (TrafficStats.getMobileRxBytes().coerceAtLeast(0L) - initialMobileRx)
            .coerceAtLeast(0L)
        val mobileTxSession = (TrafficStats.getMobileTxBytes().coerceAtLeast(0L) - initialMobileTx)
            .coerceAtLeast(0L)

        // 3. Telephony & Cellular Radio Metrics
        val unknownText = when (lang) {
            "en" -> "Unknown"
            "zh" -> "未知"
            "ru" -> "Неизвестно"
            else -> "غير معروف"
        }
        val carrierName = telephonyManager.networkOperatorName?.takeIf { it.isNotBlank() } ?: unknownText
        val simOperatorName = telephonyManager.simOperatorName?.takeIf { it.isNotBlank() } ?: unknownText
        val mccMnc = telephonyManager.networkOperator?.takeIf { it.isNotBlank() } ?: "--"
        val countryIso = telephonyManager.networkCountryIso?.uppercase()?.takeIf { it.isNotBlank() } ?: "--"
        val isRoaming = telephonyManager.isNetworkRoaming

        val isMobileDataEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasPhonePerm) {
            try {
                telephonyManager.isDataEnabled
            } catch (_: Exception) {
                null
            }
        } else null

        val networkTypeInt = if (hasPhonePerm) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    telephonyManager.dataNetworkType
                } else {
                    @Suppress("DEPRECATION")
                    telephonyManager.networkType
                }
            } catch (_: Exception) {
                TelephonyManager.NETWORK_TYPE_UNKNOWN
            }
        } else TelephonyManager.NETWORK_TYPE_UNKNOWN

        val cellularTechLabel = resolveCellularTechLabel(networkTypeInt, latestDisplayInfo, strings.unspecified)

        // Extract SignalStrength (API 28+ getSignalStrength())
        val sig = latestSignalStrength ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                telephonyManager.signalStrength
            } catch (_: Exception) {
                null
            }
        } else null

        val extracted = extractSignalMetrics(sig)
        var signalDbm: Int? = extracted.signalDbm
        val signalAsu: Int? = extracted.signalAsu
        var signalLevel = extracted.signalLevel
        val rsrpDbm: Int? = extracted.rsrpDbm
        val rsrqDb: Int? = extracted.rsrqDb
        val snrDb: Int? = extracted.snrDb
        val cqiVal: Int? = extracted.cqiVal

        // Cell Towers (throttle expensive modem cell scans in battery-saving mode)
        val shouldScanTowers = !batterySaverActive ||
            cachedCellTowers.isEmpty() ||
            (pollingCycleCounter % 3 == 0)
        val rawCellInfos = if (hasLocationPerm && shouldScanTowers) {
            try {
                telephonyManager.allCellInfo.orEmpty().take(12)
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        val cellTowers = if (hasLocationPerm && shouldScanTowers) {
            rawCellInfos.take(6).mapNotNull { info ->
                mapCellInfo(info)
            }.also { cachedCellTowers = it }
        } else if (hasLocationPerm) {
            cachedCellTowers
        } else emptyList()

        // ServiceState & Carrier Aggregation Bandwidth (API 26+/28+)
        val sysServiceState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasPhonePerm && hasLocationPerm) {
            try {
                telephonyManager.serviceState
            } catch (_: Exception) {
                null
            }
        } else null

        val bandwidthsMhz: List<Int> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && sysServiceState != null) {
            try {
                sysServiceState.cellBandwidths
                    .filter { it in 1000..400_000 }
                    .map { (it / 1000.0).roundToInt().coerceAtLeast(1) }
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()

        val fieldTestCells = if (hasLocationPerm && shouldScanTowers) {
            rawCellInfos.mapNotNull { info ->
                mapFieldTestCellDetail(info, mccMnc)
            }.sortedByDescending { it.isRegistered }
                .also { cachedFieldTestCells = it }
        } else if (hasLocationPerm) {
            cachedFieldTestCells
        } else emptyList()

        val fieldTestTelemetry = buildFieldTestTelemetry(
            networkTypeInt = networkTypeInt,
            hasPhonePerm = hasPhonePerm,
            mccMnc = mccMnc,
            sysServiceState = sysServiceState,
            bandwidthsMhz = bandwidthsMhz,
            displayInfo = latestDisplayInfo,
            cells = fieldTestCells,
            lang = lang,
            strings = strings
        )

        // Fallback signal dBm from registered cell tower if SignalStrength was null
        if (signalDbm == null) {
            signalDbm = cellTowers.firstOrNull { it.isRegistered }?.strengthDbm
            if (signalDbm != null && signalLevel == 0) {
                signalLevel = when {
                    signalDbm >= -85 -> 4
                    signalDbm >= -95 -> 3
                    signalDbm >= -105 -> 2
                    signalDbm >= -115 -> 1
                    else -> 0
                }
            }
        }

        val signalQuality = resolveSignalQuality(signalDbm, signalLevel)

        // Subscriptions (Dual-SIM with per-SIM RF coverage metrics)
        val subscriptions = if (hasPhonePerm && subscriptionManager != null) {
            try {
                val defaultDataSubId = SubscriptionManager.getDefaultDataSubscriptionId()
                subscriptionManager.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }.map { sub ->
                    val isDefault = sub.subscriptionId == defaultDataSubId
                    val subTm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        try {
                            telephonyManager.createForSubscriptionId(sub.subscriptionId)
                        } catch (_: Exception) {
                            null
                        }
                    } else null

                    val subSig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && subTm != null) {
                        try {
                            subTm.signalStrength
                        } catch (_: Exception) {
                            null
                        }
                    } else null
                    val subExtracted = extractSignalMetrics(subSig)

                    val subPlmn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        listOfNotNull(sub.mccString, sub.mncString).joinToString("-")
                    } else ""
                    val matchingCell = if (subPlmn.isNotBlank()) {
                        fieldTestCells.firstOrNull { it.isRegistered && it.plmn == subPlmn }
                            ?: fieldTestCells.firstOrNull { it.plmn == subPlmn }
                    } else null

                    val subNetTypeInt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && subTm != null) {
                        try {
                            subTm.dataNetworkType
                        } catch (_: Exception) {
                            TelephonyManager.NETWORK_TYPE_UNKNOWN
                        }
                    } else TelephonyManager.NETWORK_TYPE_UNKNOWN

                    val subTech = resolveCellularTechLabel(
                        subNetTypeInt,
                        if (isDefault) latestDisplayInfo else null
                    ).let { label ->
                        when {
                            label != "غير محدد" -> label
                            matchingCell != null -> matchingCell.technology
                            isDefault -> cellularTechLabel
                            else -> "--"
                        }
                    }

                    val subDbm = subExtracted.signalDbm
                        ?: matchingCell?.dbm
                        ?: if (isDefault) signalDbm else null
                    val subRsrp = subExtracted.rsrpDbm
                        ?: matchingCell?.rsrpDbm
                        ?: if (isDefault) rsrpDbm else null
                    val subRsrq = subExtracted.rsrqDb
                        ?: matchingCell?.rsrqDb
                        ?: if (isDefault) rsrqDb else null
                    val subSinr = subExtracted.snrDb
                        ?: matchingCell?.sinrDb
                        ?: if (isDefault) snrDb else null
                    val subLevel = if (subExtracted.signalLevel > 0) {
                        subExtracted.signalLevel
                    } else if (isDefault) {
                        signalLevel
                    } else 0
                    val subBand = matchingCell?.bandLabel
                        ?: if (isDefault) (fieldTestTelemetry.servingCell?.bandLabel ?: "--") else "--"
                    val subCarrier = sub.carrierName?.toString().orEmpty()
                        .ifBlank {
                            try {
                                subTm?.networkOperatorName?.takeIf { it.isNotBlank() }
                            } catch (_: Exception) {
                                null
                            } ?: if (isDefault) carrierName else "SIM ${sub.simSlotIndex + 1}"
                        }

                    SimSubscriptionSummary(
                        slotIndex = sub.simSlotIndex + 1,
                        displayName = sub.displayName?.toString().orEmpty().ifBlank { "SIM ${sub.simSlotIndex + 1}" },
                        carrierName = subCarrier,
                        countryIso = sub.countryIso?.uppercase().orEmpty().ifBlank { "--" },
                        isDefaultData = isDefault,
                        subscriptionId = sub.subscriptionId,
                        signalDbm = subDbm,
                        rsrpDbm = subRsrp,
                        rsrqDb = subRsrq,
                        sinrDb = subSinr,
                        networkTypeLabel = subTech,
                        bandLabel = subBand,
                        signalQuality = resolveSignalQuality(subDbm, subLevel)
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()

        val signalPercent = when {
            signalDbm != null -> (((signalDbm + 125f) / 60f) * 100f).toInt().coerceIn(0, 100)
            signalLevel > 0 -> (signalLevel * 25).coerceIn(0, 100)
            else -> 0
        }

        val sampleRsrp = rsrpDbm ?: fieldTestTelemetry.servingCell?.rsrpDbm ?: signalDbm
        val sampleSinr = snrDb ?: fieldTestTelemetry.servingCell?.sinrDb
        val sampleRsrq = rsrqDb ?: fieldTestTelemetry.servingCell?.rsrqDb
        val effectiveSampleDbm = signalDbm ?: sampleRsrp

        effectiveSampleDbm?.let { dbm ->
            val last = signalSamples60s.lastOrNull()
            if (last == null ||
                last.dbm != dbm ||
                last.rsrpDbm != sampleRsrp ||
                last.sinrDb != sampleSinr ||
                (nowMs - last.timestampMillis) >= 900L
            ) {
                signalSamples60s.addLast(
                    SignalSample(
                        timestampMillis = nowMs,
                        dbm = dbm,
                        rsrpDbm = sampleRsrp,
                        sinrDb = sampleSinr,
                        rsrqDb = sampleRsrq
                    )
                )
            }
        }
        val cutoffMs = nowMs - 60_000L
        while (signalSamples60s.isNotEmpty() && signalSamples60s.first().timestampMillis < cutoffMs) {
            signalSamples60s.removeFirst()
        }

        if (appendHistory) {
            signalDbm?.let { dbm ->
                if (signalHistory.size >= 60) signalHistory.removeFirst()
                signalHistory.addLast(dbm)
            }
            val rxKbps = (rxSpeedBps * 8f) / 1000f
            val txKbps = (txSpeedBps * 8f) / 1000f
            if (downloadHistory.size >= 60) downloadHistory.removeFirst()
            downloadHistory.addLast(rxKbps)
            if (uploadHistory.size >= 60) uploadHistory.removeFirst()
            uploadHistory.addLast(txKbps)
        }

        val lastMinuteSamples = signalSamples60s.toList()
        val historySnapshot = if (lastMinuteSamples.isNotEmpty()) {
            lastMinuteSamples.map { it.dbm }
        } else {
            signalHistory.toList()
        }
        val minDbm = historySnapshot.minOrNull() ?: signalDbm
        val maxDbm = historySnapshot.maxOrNull() ?: signalDbm
        val avgDbm = if (historySnapshot.isNotEmpty()) historySnapshot.average().toInt() else signalDbm
        val swingDbm = if (minDbm != null && maxDbm != null) (maxDbm - minDbm).coerceAtLeast(0) else 0
        val avgStepDelta = if (lastMinuteSamples.size >= 2) {
            lastMinuteSamples.zipWithNext { a, b -> kotlin.math.abs(b.dbm - a.dbm) }.average()
        } else 0.0
        val stabilityPercent = (100.0 - (avgStepDelta * 6.0) - (swingDbm * 1.1)).toInt().coerceIn(0, 100)

        _snapshot.value = NetworkTelemetrySnapshot(
            isConnected = isConnected,
            isValidated = isValidated,
            isMetered = isMetered,
            isRoaming = isRoaming,
            isVpnActive = isVpn,
            activeTransport = activeTransport,
            cellularTechLabel = cellularTechLabel,
            carrierName = carrierName,
            simOperatorName = simOperatorName,
            mccMnc = mccMnc,
            countryIso = countryIso,
            signalDbm = signalDbm,
            signalMinDbm = minDbm,
            signalMaxDbm = maxDbm,
            signalAvgDbm = avgDbm,
            signalQualityPercent = signalPercent,
            signalAsu = signalAsu,
            signalLevel = signalLevel,
            signalQuality = signalQuality,
            rsrpDbm = rsrpDbm,
            rsrqDb = rsrqDb,
            snrDb = snrDb,
            cqi = cqiVal,
            signalSourceLabel = signalSourceLabel,
            lastSignalEventMillis = lastSignalEventMillis,
            downloadSpeedBps = rxSpeedBps,
            uploadSpeedBps = txSpeedBps,
            sessionMobileRxBytes = mobileRxSession,
            sessionMobileTxBytes = mobileTxSession,
            linkDownKbps = linkDownKbps,
            linkUpKbps = linkUpKbps,
            interfaceName = interfaceName,
            ipv4Addresses = ipv4List,
            ipv6Addresses = ipv6List,
            dnsServers = dnsList,
            privateDnsHost = privateDnsHost,
            isPrivateDnsActive = isPrivateDnsActive,
            mtu = mtu,
            dataSaverState = dataSaverState,
            isMobileDataEnabled = isMobileDataEnabled,
            hasPhonePermission = hasPhonePerm,
            hasCoarseLocationPermission = hasLocationPerm,
            hasFineLocationPermission = hasFineLocationPerm,
            subscriptions = subscriptions,
            cellTowers = cellTowers,
            fieldTest = fieldTestTelemetry,
            signalHistoryDbm = historySnapshot,
            signalSamplesLastMinute = lastMinuteSamples,
            signalStabilityPercent = stabilityPercent,
            signalSwingDbm = swingDbm,
            downloadHistoryKbps = downloadHistory.toList(),
            uploadHistoryKbps = uploadHistory.toList(),
            lastUpdatedMillis = nowMs
        )
    }

    private data class ExtractedSignalMetrics(
        val signalDbm: Int? = null,
        val signalAsu: Int? = null,
        val signalLevel: Int = 0,
        val rsrpDbm: Int? = null,
        val rsrqDb: Int? = null,
        val snrDb: Int? = null,
        val cqiVal: Int? = null
    )

    private fun extractSignalMetrics(sig: SignalStrength?): ExtractedSignalMetrics {
        if (sig == null) return ExtractedSignalMetrics()
        var signalDbm: Int? = null
        var signalAsu: Int? = null
        var signalLevel = sig.level
        var rsrpDbm: Int? = null
        var rsrqDb: Int? = null
        var snrDb: Int? = null
        var cqiVal: Int? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val strengths: List<CellSignalStrength> = sig.cellSignalStrengths
            val primary = strengths.firstOrNull {
                it is CellSignalStrengthNr && it.dbm != CellInfo.UNAVAILABLE && it.dbm in -150..-20
            } ?: strengths.firstOrNull {
                it is CellSignalStrengthLte && it.dbm != CellInfo.UNAVAILABLE && it.dbm in -150..-20
            } ?: strengths.firstOrNull {
                it.dbm != CellInfo.UNAVAILABLE && it.dbm in -150..-20
            } ?: strengths.firstOrNull()

            if (primary != null) {
                signalDbm = primary.dbm.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-20 }
                signalAsu = primary.asuLevel.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                signalLevel = primary.level.coerceIn(0, 4)

                if (primary is CellSignalStrengthLte) {
                    rsrpDbm = primary.rsrp.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-30 }
                    rsrqDb = primary.rsrq.takeIf { it != CellInfo.UNAVAILABLE && it in -35..0 }
                    snrDb = primary.rssnr.takeIf { it != CellInfo.UNAVAILABLE && it in -25..40 }
                    cqiVal = primary.cqi.takeIf { it != CellInfo.UNAVAILABLE && it in 0..15 }
                } else if (primary is CellSignalStrengthNr) {
                    rsrpDbm = primary.ssRsrp.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-30 }
                    rsrqDb = primary.ssRsrq.takeIf { it != CellInfo.UNAVAILABLE && it in -35..0 }
                    snrDb = primary.ssSinr.takeIf { it != CellInfo.UNAVAILABLE && it in -25..40 }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val gsmAsu = sig.gsmSignalStrength
            if (gsmAsu in 0..31) {
                signalAsu = gsmAsu
                signalDbm = -113 + 2 * gsmAsu
            } else {
                @Suppress("DEPRECATION")
                val cdmaDbm = sig.cdmaDbm
                if (cdmaDbm in -140..-20) {
                    signalDbm = cdmaDbm
                }
            }
        }
        return ExtractedSignalMetrics(
            signalDbm = signalDbm,
            signalAsu = signalAsu,
            signalLevel = signalLevel.coerceIn(0, 4),
            rsrpDbm = rsrpDbm,
            rsrqDb = rsrqDb,
            snrDb = snrDb,
            cqiVal = cqiVal
        )
    }

    private fun resolveSignalQuality(signalDbm: Int?, signalLevel: Int): SignalQuality = when {
        signalDbm == null -> when (signalLevel) {
            4 -> SignalQuality.EXCELLENT
            3 -> SignalQuality.GOOD
            2 -> SignalQuality.FAIR
            1 -> SignalQuality.POOR
            else -> SignalQuality.NONE
        }
        signalDbm >= -85 -> SignalQuality.EXCELLENT
        signalDbm >= -98 -> SignalQuality.GOOD
        signalDbm >= -110 -> SignalQuality.FAIR
        else -> SignalQuality.POOR
    }

    private fun resolveCellularTechLabel(
        networkType: Int,
        displayInfo: TelephonyDisplayInfo?,
        unspecifiedLabel: String = "--"
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && displayInfo != null) {
            when (displayInfo.overrideNetworkType) {
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> return "5G NSA"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> return "5G+"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> return "4G+ (LTE-A)"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> return "4.5G Pro"
            }
        }
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP -> "3G H+"
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA -> "3G HSPA"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
            TelephonyManager.NETWORK_TYPE_EDGE -> "2G EDGE"
            TelephonyManager.NETWORK_TYPE_GPRS -> "2G GPRS"
            else -> unspecifiedLabel
        }
    }

    private fun mapCellInfo(info: CellInfo): CellTowerSummary? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr -> {
                val id = info.cellIdentity as? android.telephony.CellIdentityNr
                val sig = info.cellSignalStrength as? CellSignalStrengthNr
                CellTowerSummary(
                    technology = "5G NR",
                    cellIdentity = "PCI ${id?.pci ?: "--"}",
                    trackingArea = "TAC ${id?.tac ?: "--"}",
                    bandOrChannel = "ARFCN ${id?.nrarfcn ?: "--"}",
                    strengthDbm = sig?.dbm?.takeIf { it != CellInfo.UNAVAILABLE },
                    isRegistered = info.isRegistered
                )
            }
            info is CellInfoLte -> {
                val id = info.cellIdentity
                val sig = info.cellSignalStrength
                CellTowerSummary(
                    technology = "4G LTE",
                    cellIdentity = "PCI ${id.pci} • CI ${id.ci}",
                    trackingArea = "TAC ${id.tac}",
                    bandOrChannel = "EARFCN ${id.earfcn}",
                    strengthDbm = sig.dbm.takeIf { it != CellInfo.UNAVAILABLE },
                    isRegistered = info.isRegistered
                )
            }
            info is CellInfoWcdma -> {
                val id = info.cellIdentity
                val sig = info.cellSignalStrength
                CellTowerSummary(
                    technology = "3G WCDMA",
                    cellIdentity = "PSC ${id.psc} • CID ${id.cid}",
                    trackingArea = "LAC ${id.lac}",
                    bandOrChannel = "UARFCN ${id.uarfcn}",
                    strengthDbm = sig.dbm.takeIf { it != CellInfo.UNAVAILABLE },
                    isRegistered = info.isRegistered
                )
            }
            info is CellInfoGsm -> {
                val id = info.cellIdentity
                val sig = info.cellSignalStrength
                CellTowerSummary(
                    technology = "2G GSM",
                    cellIdentity = "CID ${id.cid}",
                    trackingArea = "LAC ${id.lac}",
                    bandOrChannel = "ARFCN ${id.arfcn}",
                    strengthDbm = sig.dbm.takeIf { it != CellInfo.UNAVAILABLE },
                    isRegistered = info.isRegistered
                )
            }
            else -> null
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildFieldTestTelemetry(
        networkTypeInt: Int,
        hasPhonePerm: Boolean,
        mccMnc: String,
        sysServiceState: ServiceState?,
        bandwidthsMhz: List<Int>,
        displayInfo: TelephonyDisplayInfo?,
        cells: List<FieldTestCellDetail>,
        lang: String,
        strings: AppStrings
    ): FieldTestTelemetry {
        val serviceStateLabel = when (sysServiceState?.state) {
            ServiceState.STATE_IN_SERVICE -> when (lang) {
                "en" -> "In Service"
                "zh" -> "服务正常"
                "ru" -> "В сети"
                "hi" -> "सेवा में"
                "es" -> "En servicio"
                "tr" -> "Hizmette"
                "fr" -> "En service"
                else -> "قيد الخدمة"
            }
            ServiceState.STATE_OUT_OF_SERVICE -> when (lang) {
                "en" -> "Out of Service"
                "zh" -> "无服务"
                "ru" -> "Вне зоны"
                "hi" -> "सेवा से बाहर"
                "es" -> "Sin servicio"
                "tr" -> "Hizmet Dışı"
                "fr" -> "Hors service"
                else -> "خارج التغطية"
            }
            ServiceState.STATE_EMERGENCY_ONLY -> when (lang) {
                "en" -> "Emergency Only"
                "zh" -> "仅限紧急呼叫"
                "ru" -> "Только экстр. вызовы"
                "hi" -> "केवल आपातकालीन"
                "es" -> "Solo emergencias"
                "tr" -> "Yalnızca Acil Durum"
                "fr" -> "Urgences uniquement"
                else -> "طوارئ فقط"
            }
            ServiceState.STATE_POWER_OFF -> when (lang) {
                "en" -> "Radio Off (Airplane Mode)"
                "zh" -> "射频关闭 (飞行模式)"
                "ru" -> "Радио выкл. (Авиарежим)"
                "hi" -> "रेडियो बंद (विमान मोड)"
                "es" -> "Radio apagada (Modo avión)"
                "tr" -> "Radyo Kapalı (Uçak Modu)"
                "fr" -> "Radio coupée (Mode avion)"
                else -> "الراديو مغلق (وضع الطيران)"
            }
            else -> if (hasPhonePerm) {
                strings.unspecified
            } else {
                when (lang) {
                    "en" -> "Requires Phone Permission"
                    "zh" -> "需要电话权限"
                    "ru" -> "Требуется разрешение"
                    "hi" -> "फ़ोन अनुमति आवश्यक"
                    "es" -> "Requiere permiso de teléfono"
                    "tr" -> "Telefon İzni Gerekli"
                    "fr" -> "Autorisation téléphone requise"
                    else -> "يتطلب إذن الهاتف"
                }
            }
        }

        val duplexModeLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && sysServiceState != null) {
            when (sysServiceState.duplexMode) {
                ServiceState.DUPLEX_MODE_FDD -> "FDD"
                ServiceState.DUPLEX_MODE_TDD -> "TDD"
                else -> "--"
            }
        } else "--"

        val servingChannel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && sysServiceState != null) {
            sysServiceState.channelNumber.takeIf { it > 0 && it != Int.MAX_VALUE }
        } else null

        val overrideDisplayMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && displayInfo != null) {
            when (displayInfo.overrideNetworkType) {
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "5G NSA (EN-DC)"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G+ / mmWave"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "4G+ LTE-CA"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> "4.5G LTE-A Pro"
                else -> strings.standard
            }
        } else strings.standard

        val hasOverrideCa = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && displayInfo != null &&
            displayInfo.overrideNetworkType in setOf(
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA,
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO,
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA,
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED
            )

        val isCa = bandwidthsMhz.size > 1 || hasOverrideCa
        val totalBwMhz = if (bandwidthsMhz.isNotEmpty()) bandwidthsMhz.sum() else null

        val voiceTypeInt = if (hasPhonePerm) {
            try {
                @Suppress("DEPRECATION")
                telephonyManager.voiceNetworkType
            } catch (_: Exception) {
                TelephonyManager.NETWORK_TYPE_UNKNOWN
            }
        } else TelephonyManager.NETWORK_TYPE_UNKNOWN

        val dataStateLabel = when (telephonyManager.dataState) {
            TelephonyManager.DATA_CONNECTED -> strings.connected
            TelephonyManager.DATA_CONNECTING -> when (lang) {
                "en" -> "Connecting"
                "zh" -> "正在连接"
                "ru" -> "Подключение"
                "hi" -> "कनेक्ट हो रहा है"
                "es" -> "Conectando"
                "tr" -> "Bağlanıyor"
                "fr" -> "Connexion"
                else -> "جارٍ الاتصال"
            }
            TelephonyManager.DATA_DISCONNECTED -> strings.disconnected
            TelephonyManager.DATA_SUSPENDED -> when (lang) {
                "en" -> "Suspended"
                "zh" -> "已挂起"
                "ru" -> "Приостановлено"
                "hi" -> "निलंबित"
                "es" -> "Suspendido"
                "tr" -> "Askıya Alındı"
                "fr" -> "Suspendu"
                else -> "معلّق"
            }
            else -> "--"
        }

        val dataActivityLabel = when (telephonyManager.dataActivity) {
            TelephonyManager.DATA_ACTIVITY_IN -> when (lang) {
                "en" -> "Receiving (DL)"
                "zh" -> "正在接收 (DL)"
                "ru" -> "Приём (DL)"
                "hi" -> "प्राप्त कर रहा है (DL)"
                "es" -> "Recibiendo (DL)"
                "tr" -> "Alınıyor (DL)"
                "fr" -> "Réception (DL)"
                else -> "استقبال (DL)"
            }
            TelephonyManager.DATA_ACTIVITY_OUT -> when (lang) {
                "en" -> "Sending (UL)"
                "zh" -> "正在发送 (UL)"
                "ru" -> "Передача (UL)"
                "hi" -> "भेज रहा है (UL)"
                "es" -> "Enviando (UL)"
                "tr" -> "Gönderiliyor (UL)"
                "fr" -> "Émission (UL)"
                else -> "إرسال (UL)"
            }
            TelephonyManager.DATA_ACTIVITY_INOUT -> when (lang) {
                "en" -> "Active (DL/UL)"
                "zh" -> "收发中 (DL/UL)"
                "ru" -> "Обмен (DL/UL)"
                "hi" -> "सक्रिय (DL/UL)"
                "es" -> "Activo (DL/UL)"
                "tr" -> "Aktif (DL/UL)"
                "fr" -> "Actif (DL/UL)"
                else -> "إرسال واستقبال (DL/UL)"
            }
            TelephonyManager.DATA_ACTIVITY_DORMANT -> when (lang) {
                "en" -> "Dormant"
                "zh" -> "休眠 (Dormant)"
                "ru" -> "Режим ожидания"
                "hi" -> "निष्क्रिय (Dormant)"
                "es" -> "Latente"
                "tr" -> "Uyku Modu"
                "fr" -> "En veille"
                else -> "خامل (Dormant)"
            }
            TelephonyManager.DATA_ACTIVITY_NONE -> when (lang) {
                "en" -> "Idle"
                "zh" -> "无活动"
                "ru" -> "Нет активности"
                "hi" -> "कोई गतिविधि नहीं"
                "es" -> "Inactivo"
                "tr" -> "Boşta"
                "fr" -> "Inactif"
                else -> "لا يوجد نشاط"
            }
            else -> "--"
        }

        val simStateLabel = when (telephonyManager.simState) {
            TelephonyManager.SIM_STATE_READY -> when (lang) {
                "en" -> "Ready & Active"
                "zh" -> "就绪并激活"
                "ru" -> "Готова и активна"
                "hi" -> "तैयार और सक्रिय"
                "es" -> "Lista y activa"
                "tr" -> "Hazır ve Etkin"
                "fr" -> "Prête et active"
                else -> "جاهزة ونشطة"
            }
            TelephonyManager.SIM_STATE_ABSENT -> when (lang) {
                "en" -> "Absent"
                "zh" -> "未插入"
                "ru" -> "Отсутствует"
                "hi" -> "अनुपस्थित"
                "es" -> "Ausente"
                "tr" -> "Yok"
                "fr" -> "Absente"
                else -> "غير موجودة"
            }
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> when (lang) {
                "en" -> "PIN Required"
                "zh" -> "需要 PIN 码"
                "ru" -> "Требуется PIN"
                "hi" -> "PIN आवश्यक"
                "es" -> "PIN requerido"
                "tr" -> "PIN Gerekli"
                "fr" -> "PIN requis"
                else -> "تتطلب PIN"
            }
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> when (lang) {
                "en" -> "PUK Required"
                "zh" -> "需要 PUK 码"
                "ru" -> "Требуется PUK"
                "hi" -> "PUK आवश्यक"
                "es" -> "PUK requerido"
                "tr" -> "PUK Gerekli"
                "fr" -> "PUK requis"
                else -> "تتطلب PUK"
            }
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> when (lang) {
                "en" -> "Network Locked"
                "zh" -> "网络锁定"
                "ru" -> "Блокировка сети"
                "hi" -> "नेटवर्क लॉक"
                "es" -> "Bloqueada por red"
                "tr" -> "Ağ Kilitli"
                "fr" -> "Verrouillée réseau"
                else -> "مقفلة على شبكة"
            }
            TelephonyManager.SIM_STATE_NOT_READY -> when (lang) {
                "en" -> "Not Ready"
                "zh" -> "未就绪"
                "ru" -> "Не готова"
                "hi" -> "तैयार नहीं"
                "es" -> "No lista"
                "tr" -> "Hazır Değil"
                "fr" -> "Non prête"
                else -> "غير جاهزة"
            }
            TelephonyManager.SIM_STATE_PERM_DISABLED -> when (lang) {
                "en" -> "Permanently Disabled"
                "zh" -> "永久禁用"
                "ru" -> "Отключена навсегда"
                "hi" -> "स्थायी रूप से अक्षम"
                "es" -> "Deshabilitada permanentemente"
                "tr" -> "Kalıcı Olarak Devre Dışı"
                "fr" -> "Désactivée définitivement"
                else -> "معطلة دائماً"
            }
            TelephonyManager.SIM_STATE_CARD_IO_ERROR -> when (lang) {
                "en" -> "SIM I/O Error"
                "zh" -> "SIM 读取错误"
                "ru" -> "Ошибка чтения SIM"
                "hi" -> "SIM I/O त्रुटि"
                "es" -> "Error de E/S de SIM"
                "tr" -> "SIM G/Ç Hatası"
                "fr" -> "Erreur E/S SIM"
                else -> "خطأ قراءة الشريحة"
            }
            TelephonyManager.SIM_STATE_CARD_RESTRICTED -> when (lang) {
                "en" -> "Carrier Restricted"
                "zh" -> "运营商限制"
                "ru" -> "Ограничена оператором"
                "hi" -> "कैरियर प्रतिबंधित"
                "es" -> "Restringida por operador"
                "tr" -> "Operatör Kısıtlı"
                "fr" -> "Restreinte par l'opérateur"
                else -> "مقيدة من المشغل"
            }
            else -> when (lang) {
                "en" -> "Unknown"
                "zh" -> "未知"
                "ru" -> "Неизвестно"
                "hi" -> "अज्ञात"
                "es" -> "Desconocido"
                "tr" -> "Bilinmiyor"
                "fr" -> "Inconnu"
                else -> "غير معروف"
            }
        }

        val simCarrierId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                telephonyManager.simCarrierId.takeIf { it != TelephonyManager.UNKNOWN_CARRIER_ID }
            } catch (_: Exception) {
                null
            }
        } else null

        val simCarrierIdName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                telephonyManager.simCarrierIdName?.toString()?.takeIf { it.isNotBlank() } ?: "--"
            } catch (_: Exception) {
                "--"
            }
        } else "--"

        val networkMcc = if (mccMnc.length >= 5) mccMnc.take(3) else "--"
        val networkMnc = if (mccMnc.length >= 5) mccMnc.drop(3) else "--"
        val simMccMnc = telephonyManager.simOperator?.takeIf { it.isNotBlank() } ?: "--"
        val simCountryIso = telephonyManager.simCountryIso?.uppercase()?.takeIf { it.isNotBlank() } ?: "--"

        val servingCellRaw = cells.firstOrNull { it.isRegistered } ?: cells.firstOrNull()
        val servingCell = if (servingCellRaw != null && servingCellRaw.bandwidthLabel == "--" && bandwidthsMhz.isNotEmpty()) {
            servingCellRaw.copy(bandwidthLabel = "${bandwidthsMhz.first()} MHz")
        } else {
            servingCellRaw
        }
        val neighborCells = if (servingCellRaw != null) {
            cells.filter { it !== servingCellRaw }
        } else {
            emptyList()
        }

        return FieldTestTelemetry(
            serviceStateLabel = serviceStateLabel,
            duplexModeLabel = duplexModeLabel,
            isCarrierAggregation = isCa,
            caComponentCount = maxOf(bandwidthsMhz.size, if (servingCell != null) 1 else 0),
            channelBandwidthsMhz = bandwidthsMhz,
            totalAggregateBandwidthMhz = totalBwMhz,
            servingChannelNumber = servingChannel,
            overrideDisplayMode = overrideDisplayMode,
            voiceNetworkTypeLabel = resolveCellularTechLabel(voiceTypeInt, null, strings.unspecified),
            dataNetworkTypeLabel = resolveCellularTechLabel(networkTypeInt, displayInfo, strings.unspecified),
            dataStateLabel = dataStateLabel,
            dataActivityLabel = dataActivityLabel,
            simStateLabel = simStateLabel,
            simCarrierId = simCarrierId,
            simCarrierIdName = simCarrierIdName,
            networkMcc = networkMcc,
            networkMnc = networkMnc,
            simMccMnc = simMccMnc,
            simCountryIso = simCountryIso,
            servingCell = servingCell,
            neighborCells = neighborCells
        )
    }

    private fun mapFieldTestCellDetail(info: CellInfo, fallbackPlmn: String): FieldTestCellDetail? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr -> {
                val id = info.cellIdentity as? android.telephony.CellIdentityNr ?: return null
                val sig = info.cellSignalStrength as? CellSignalStrengthNr
                val nci = id.nci.takeIf { it != CellInfo.UNAVAILABLE_LONG && it > 0L }
                val pci = id.pci.takeIf { it != CellInfo.UNAVAILABLE && it in 0..1007 }
                val tac = id.tac.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val arfcn = id.nrarfcn.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val plmn = listOfNotNull(id.mccString, id.mncString).joinToString("-").ifBlank { fallbackPlmn }
                val band = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && id.bands.isNotEmpty()) {
                    "n${id.bands.first()}" + (arfcn?.let { resolveNrBandFreqSuffix(it) } ?: "")
                } else {
                    arfcn?.let { resolveNrBandLabel(it) } ?: "--"
                }

                FieldTestCellDetail(
                    technology = "5G NR",
                    isRegistered = info.isRegistered,
                    plmn = plmn,
                    cellId = nci?.toString() ?: "--",
                    enbOrGnbId = nci?.let { "0x${it.toString(16).uppercase()}" } ?: "--",
                    sectorId = "--",
                    pciOrPsc = pci?.toString() ?: "--",
                    tacOrLac = tac?.toString() ?: "--",
                    arfcnLabel = "NR-ARFCN",
                    arfcnNumber = arfcn,
                    bandLabel = band,
                    bandwidthLabel = "--",
                    dbm = sig?.dbm?.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-20 },
                    rsrpDbm = sig?.ssRsrp?.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-30 },
                    rsrqDb = sig?.ssRsrq?.takeIf { it != CellInfo.UNAVAILABLE && it in -35..0 },
                    sinrDb = sig?.ssSinr?.takeIf { it != CellInfo.UNAVAILABLE && it in -25..40 },
                    rssiDbm = null,
                    cqi = null,
                    timingAdvance = null,
                    estimatedDistanceMeters = null
                )
            }

            info is CellInfoLte -> {
                val id = info.cellIdentity
                val sig = info.cellSignalStrength
                val ci = id.ci.takeIf { it != CellInfo.UNAVAILABLE && it > 0 }
                val enbId = ci?.let { (it ushr 8).toString() } ?: "--"
                val sector = ci?.let { (it and 0xFF).toString() } ?: "--"
                val pci = id.pci.takeIf { it != CellInfo.UNAVAILABLE && it in 0..503 }
                val tac = id.tac.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val earfcn = id.earfcn.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }

                val plmn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    listOfNotNull(id.mccString, id.mncString).joinToString("-").ifBlank { fallbackPlmn }
                } else fallbackPlmn

                val bwLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val bwKhz = id.bandwidth
                    if (bwKhz != CellInfo.UNAVAILABLE && bwKhz > 0) {
                        val mhz = (bwKhz / 1000.0)
                        if (mhz >= 1.0) "${mhz.roundToInt()} MHz" else "$bwKhz kHz"
                    } else "--"
                } else "--"

                val band = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && id.bands.isNotEmpty()) {
                    "Band ${id.bands.first()}" + (earfcn?.let { resolveLteBandFreqSuffix(it) } ?: "")
                } else {
                    earfcn?.let { resolveLteBandLabel(it) } ?: "--"
                }

                val rsrp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    sig.rsrp.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-30 }
                } else null
                val rsrq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    sig.rsrq.takeIf { it != CellInfo.UNAVAILABLE && it in -35..0 }
                } else null
                val sinr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    sig.rssnr.takeIf { it != CellInfo.UNAVAILABLE && it in -25..40 }
                } else null
                val rssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    sig.rssi.takeIf { it != CellInfo.UNAVAILABLE && it in -120..-20 }
                } else null
                val cqi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    sig.cqi.takeIf { it != CellInfo.UNAVAILABLE && it in 0..15 }
                } else null
                val ta = sig.timingAdvance.takeIf { it != CellInfo.UNAVAILABLE && it in 0..1282 }
                val estMeters = ta?.let { (it * 78.125).roundToInt() }

                FieldTestCellDetail(
                    technology = "4G LTE",
                    isRegistered = info.isRegistered,
                    plmn = plmn,
                    cellId = ci?.toString() ?: "--",
                    enbOrGnbId = enbId,
                    sectorId = sector,
                    pciOrPsc = pci?.toString() ?: "--",
                    tacOrLac = tac?.toString() ?: "--",
                    arfcnLabel = "EARFCN",
                    arfcnNumber = earfcn,
                    bandLabel = band,
                    bandwidthLabel = bwLabel,
                    dbm = sig.dbm.takeIf { it != CellInfo.UNAVAILABLE && it in -150..-20 },
                    rsrpDbm = rsrp,
                    rsrqDb = rsrq,
                    sinrDb = sinr,
                    rssiDbm = rssi,
                    cqi = cqi,
                    timingAdvance = ta,
                    estimatedDistanceMeters = estMeters
                )
            }

            info is CellInfoWcdma -> {
                val id = info.cellIdentity
                val sig = info.cellSignalStrength
                val cid = id.cid.takeIf { it != CellInfo.UNAVAILABLE && it > 0 }
                val rncId = cid?.let { (it ushr 16).toString() } ?: "--"
                val localCid = cid?.let { (it and 0xFFFF).toString() } ?: "--"
                val psc = id.psc.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val lac = id.lac.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val uarfcn = id.uarfcn.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val plmn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    listOfNotNull(id.mccString, id.mncString).joinToString("-").ifBlank { fallbackPlmn }
                } else fallbackPlmn

                FieldTestCellDetail(
                    technology = "3G WCDMA",
                    isRegistered = info.isRegistered,
                    plmn = plmn,
                    cellId = cid?.toString() ?: "--",
                    enbOrGnbId = rncId,
                    sectorId = localCid,
                    pciOrPsc = psc?.toString() ?: "--",
                    tacOrLac = lac?.toString() ?: "--",
                    arfcnLabel = "UARFCN",
                    arfcnNumber = uarfcn,
                    bandLabel = "UMTS",
                    bandwidthLabel = "5 MHz",
                    dbm = sig.dbm.takeIf { it != CellInfo.UNAVAILABLE && it in -140..-20 },
                    rsrpDbm = null,
                    rsrqDb = null,
                    sinrDb = null,
                    rssiDbm = null,
                    cqi = null,
                    timingAdvance = null,
                    estimatedDistanceMeters = null
                )
            }

            info is CellInfoGsm -> {
                val id = info.cellIdentity
                val sig = info.cellSignalStrength
                val cid = id.cid.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val lac = id.lac.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val bsic = id.bsic.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val arfcn = id.arfcn.takeIf { it != CellInfo.UNAVAILABLE && it >= 0 }
                val plmn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    listOfNotNull(id.mccString, id.mncString).joinToString("-").ifBlank { fallbackPlmn }
                } else fallbackPlmn
                val ta = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    sig.timingAdvance.takeIf { it != CellInfo.UNAVAILABLE && it in 0..63 }
                } else null

                FieldTestCellDetail(
                    technology = "2G GSM",
                    isRegistered = info.isRegistered,
                    plmn = plmn,
                    cellId = cid?.toString() ?: "--",
                    enbOrGnbId = "--",
                    sectorId = cid?.toString() ?: "--",
                    pciOrPsc = bsic?.let { "BSIC $it" } ?: "--",
                    tacOrLac = lac?.toString() ?: "--",
                    arfcnLabel = "ARFCN",
                    arfcnNumber = arfcn,
                    bandLabel = "GSM",
                    bandwidthLabel = "0.2 MHz",
                    dbm = sig.dbm.takeIf { it != CellInfo.UNAVAILABLE && it in -130..-20 },
                    rsrpDbm = null,
                    rsrqDb = null,
                    sinrDb = null,
                    rssiDbm = null,
                    cqi = null,
                    timingAdvance = ta,
                    estimatedDistanceMeters = ta?.let { (it * 554.0).roundToInt() }
                )
            }

            else -> null
        }
    }

    private fun resolveLteBandLabel(earfcn: Int): String = when (earfcn) {
        in 0..599 -> "Band 1 (2100 MHz)"
        in 600..1199 -> "Band 2 (1900 MHz)"
        in 1200..1949 -> "Band 3 (1800 MHz)"
        in 1950..2399 -> "Band 4 (1700 MHz)"
        in 2400..2649 -> "Band 5 (850 MHz)"
        in 2750..3449 -> "Band 7 (2600 MHz)"
        in 3450..3799 -> "Band 8 (900 MHz)"
        in 6150..6449 -> "Band 20 (800 MHz)"
        in 9210..9659 -> "Band 28 (700 MHz)"
        in 37750..38249 -> "Band 38 (TDD 2600)"
        in 38650..39649 -> "Band 40 (TDD 2300)"
        in 39650..41589 -> "Band 41 (TDD 2500)"
        in 41590..43589 -> "Band 42 (TDD 3500)"
        else -> "LTE Ch $earfcn"
    }

    private fun resolveLteBandFreqSuffix(earfcn: Int): String = when (earfcn) {
        in 0..599 -> " (2100 MHz)"
        in 600..1199 -> " (1900 MHz)"
        in 1200..1949 -> " (1800 MHz)"
        in 1950..2399 -> " (1700 MHz)"
        in 2400..2649 -> " (850 MHz)"
        in 2750..3449 -> " (2600 MHz)"
        in 3450..3799 -> " (900 MHz)"
        in 6150..6449 -> " (800 MHz)"
        in 9210..9659 -> " (700 MHz)"
        in 37750..38249 -> " (2600 TDD)"
        in 38650..39649 -> " (2300 TDD)"
        in 39650..41589 -> " (2500 TDD)"
        else -> ""
    }

    private fun resolveNrBandLabel(nrarfcn: Int): String = when (nrarfcn) {
        in 422000..434000 -> "n1 (2100 MHz)"
        in 361000..376000 -> "n3 (1800 MHz)"
        in 151600..160600 -> "n28 (700 MHz)"
        in 499200..537999 -> "n41 (2500 MHz)"
        in 620000..680000 -> "n77 / n78 (3.5 GHz)"
        in 2054166..2104165 -> "n258 (26 GHz)"
        in 2070833..2084999 -> "n257 (28 GHz)"
        else -> "NR Ch $nrarfcn"
    }

    private fun resolveNrBandFreqSuffix(nrarfcn: Int): String = when (nrarfcn) {
        in 422000..434000 -> " (2100 MHz)"
        in 361000..376000 -> " (1800 MHz)"
        in 151600..160600 -> " (700 MHz)"
        in 499200..537999 -> " (2500 MHz)"
        in 620000..680000 -> " (3.5 GHz)"
        else -> ""
    }
}
