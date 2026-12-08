package com.cellzing.networktools.data.network

import com.cellzing.networktools.ui.i18n.AppStrings

enum class TransportType(val arabicLabel: String) {
    CELLULAR("بيانات الجوال"),
    WIFI("واي فاي"),
    VPN("شبكة خاصة (VPN)"),
    ETHERNET("إيثرنت"),
    NONE("غير متصل");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        CELLULAR -> strings.transportCellular
        WIFI -> strings.transportWifi
        VPN -> strings.transportVpn
        ETHERNET -> strings.transportEthernet
        NONE -> strings.transportNone
    }
}

enum class SignalQuality(val arabicLabel: String) {
    EXCELLENT("ممتازة"),
    GOOD("جيدة"),
    FAIR("متوسطة"),
    POOR("ضعيفة"),
    NONE("لا توجد إشارة");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        EXCELLENT -> strings.qualityExcellent
        GOOD -> strings.qualityGood
        FAIR -> strings.qualityFair
        POOR -> strings.qualityPoor
        NONE -> strings.qualityNone
    }
}

enum class DataSaverState(val arabicLabel: String) {
    ENABLED("مفعّل (تقييد الخلفية)"),
    WHITELISTED("مستثنى"),
    DISABLED("معطّل"),
    UNAVAILABLE("غير متاح");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        ENABLED -> strings.dataSaverEnabled
        WHITELISTED -> strings.dataSaverWhitelisted
        DISABLED -> strings.dataSaverDisabled
        UNAVAILABLE -> strings.dataSaverUnavailable
    }
}

data class SimSubscriptionSummary(
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val countryIso: String,
    val isDefaultData: Boolean,
    val subscriptionId: Int = -1,
    val signalDbm: Int? = null,
    val rsrpDbm: Int? = null,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null,
    val networkTypeLabel: String = "--",
    val bandLabel: String = "--",
    val signalQuality: SignalQuality = SignalQuality.NONE
)

data class CellTowerSummary(
    val technology: String,
    val cellIdentity: String,
    val trackingArea: String,
    val bandOrChannel: String,
    val strengthDbm: Int?,
    val isRegistered: Boolean
)

data class SignalSample(
    val timestampMillis: Long,
    val dbm: Int,
    val rsrpDbm: Int? = null,
    val sinrDb: Int? = null,
    val rsrqDb: Int? = null
)

data class FieldTestCellDetail(
    val technology: String,
    val isRegistered: Boolean,
    val plmn: String,
    val cellId: String,
    val enbOrGnbId: String,
    val sectorId: String,
    val pciOrPsc: String,
    val tacOrLac: String,
    val arfcnLabel: String,
    val arfcnNumber: Int?,
    val bandLabel: String,
    val bandwidthLabel: String,
    val dbm: Int?,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Int?,
    val rssiDbm: Int?,
    val cqi: Int?,
    val timingAdvance: Int?,
    val estimatedDistanceMeters: Int?
)

data class FieldTestTelemetry(
    val serviceStateLabel: String = "--",
    val duplexModeLabel: String = "--",
    val isCarrierAggregation: Boolean = false,
    val caComponentCount: Int = 0,
    val channelBandwidthsMhz: List<Int> = emptyList(),
    val totalAggregateBandwidthMhz: Int? = null,
    val servingChannelNumber: Int? = null,
    val overrideDisplayMode: String = "--",
    val voiceNetworkTypeLabel: String = "--",
    val dataNetworkTypeLabel: String = "--",
    val dataStateLabel: String = "--",
    val dataActivityLabel: String = "--",
    val simStateLabel: String = "--",
    val simCarrierId: Int? = null,
    val simCarrierIdName: String = "--",
    val networkMcc: String = "--",
    val networkMnc: String = "--",
    val simMccMnc: String = "--",
    val simCountryIso: String = "--",
    val servingCell: FieldTestCellDetail? = null,
    val neighborCells: List<FieldTestCellDetail> = emptyList()
)

data class NetworkTelemetrySnapshot(
    val isConnected: Boolean = false,
    val isValidated: Boolean = false,
    val isMetered: Boolean = false,
    val isRoaming: Boolean = false,
    val isVpnActive: Boolean = false,
    val activeTransport: TransportType = TransportType.NONE,
    val cellularTechLabel: String = "--",
    val carrierName: String = "--",
    val simOperatorName: String = "--",
    val mccMnc: String = "--",
    val countryIso: String = "--",
    val signalDbm: Int? = null,
    val signalMinDbm: Int? = null,
    val signalMaxDbm: Int? = null,
    val signalAvgDbm: Int? = null,
    val signalQualityPercent: Int = 0,
    val signalAsu: Int? = null,
    val signalLevel: Int = 0,
    val signalQuality: SignalQuality = SignalQuality.NONE,
    val rsrpDbm: Int? = null,
    val rsrqDb: Int? = null,
    val snrDb: Int? = null,
    val cqi: Int? = null,
    val signalSourceLabel: String = "TelephonyManager",
    val lastSignalEventMillis: Long? = null,
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val sessionMobileRxBytes: Long = 0L,
    val sessionMobileTxBytes: Long = 0L,
    val linkDownKbps: Int = 0,
    val linkUpKbps: Int = 0,
    val interfaceName: String = "--",
    val ipv4Addresses: List<String> = emptyList(),
    val ipv6Addresses: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val privateDnsHost: String? = null,
    val isPrivateDnsActive: Boolean = false,
    val mtu: Int? = null,
    val dataSaverState: DataSaverState = DataSaverState.UNAVAILABLE,
    val isMobileDataEnabled: Boolean? = null,
    val hasPhonePermission: Boolean = false,
    val hasCoarseLocationPermission: Boolean = false,
    val hasFineLocationPermission: Boolean = false,
    val subscriptions: List<SimSubscriptionSummary> = emptyList(),
    val cellTowers: List<CellTowerSummary> = emptyList(),
    val fieldTest: FieldTestTelemetry = FieldTestTelemetry(),
    val signalHistoryDbm: List<Int> = emptyList(),
    val signalSamplesLastMinute: List<SignalSample> = emptyList(),
    val signalStabilityPercent: Int = 100,
    val signalSwingDbm: Int = 0,
    val downloadHistoryKbps: List<Float> = emptyList(),
    val uploadHistoryKbps: List<Float> = emptyList(),
    val lastUpdatedMillis: Long = System.currentTimeMillis()
)

data class DiagnosticProbeResult(
    val targetHost: String,
    val pathType: String,
    val resolvedIps: List<String>,
    val dnsLookupMs: Double?,
    val tcpLatencyAvgMs: Double?,
    val tcpLatencyMinMs: Double?,
    val tcpLatencyMaxMs: Double?,
    val jitterMs: Double?,
    val packetLossPercent: Int,
    val httpLatencyMs: Double?,
    val isSuccess: Boolean,
    val statusMessage: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class SpeedTestPhase(val arabicLabel: String) {
    IDLE("جاهز للاختبار"),
    PING("قياس الكمون (Ping)..."),
    DOWNLOAD("جارٍ قياس سرعة التنزيل..."),
    UPLOAD("جارٍ قياس سرعة الرفع..."),
    COMPLETED("اكتمل اختبار السرعة"),
    FAILED("فشل اختبار السرعة");

    fun localizedLabel(strings: AppStrings): String = when (this) {
        IDLE -> strings.speedTestPhaseIdle
        PING -> strings.speedTestPhasePing
        DOWNLOAD -> strings.speedTestPhaseDownload
        UPLOAD -> strings.speedTestPhaseUpload
        COMPLETED -> strings.speedTestPhaseCompleted
        FAILED -> strings.speedTestPhaseFailed
    }
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val progressFraction: Float = 0f,
    val currentLiveMbps: Double = 0.0,
    val pingMs: Double? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val downloadedBytes: Long = 0L,
    val uploadedBytes: Long = 0L,
    val serverLabel: String = "Cloudflare Edge",
    val statusMessage: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

