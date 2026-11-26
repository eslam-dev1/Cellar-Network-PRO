package com.example.data.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager
import androidx.core.os.ConfigurationCompat
import com.example.ui.i18n.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class NetworkScanResult(
    val timestampMillis: Long = System.currentTimeMillis(),
    val isConnected: Boolean = false,
    val networkType: String = "--",
    val transportType: TransportType = TransportType.NONE,
    val signalStrengthDbm: Int? = null,
    val signalLevel: Int = 0,
    val carrierName: String = "--",
    val linkDownstreamKbps: Int = 0,
    val linkUpstreamKbps: Int = 0,
    val isMetered: Boolean = false,
    val isRoaming: Boolean = false,
    val dnsServers: List<String> = emptyList(),
    val summaryMessage: String = ""
)

class NetworkScanService(private val context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    @SuppressLint("MissingPermission")
    suspend fun performScan(languageCode: String? = null): NetworkScanResult = withContext(Dispatchers.IO) {
        val lang = languageCode ?: (ConfigurationCompat.getLocales(context.resources.configuration).get(0)?.language
            ?: Locale.getDefault().language)
        val s = AppStrings.forLanguage(AppStrings.resolveLanguage(lang))

        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { connectivityManager.getLinkProperties(it) }

        val isConnected = activeNetwork != null && caps != null &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        val transportType = when {
            caps == null -> TransportType.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> TransportType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> TransportType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> TransportType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> TransportType.VPN
            else -> TransportType.NONE
        }

        val linkDown = caps?.linkDownstreamBandwidthKbps ?: 0
        val linkUp = caps?.linkUpstreamBandwidthKbps ?: 0
        val isMetered = caps?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) } ?: false
        val isRoaming = telephonyManager.isNetworkRoaming

        val carrierName = telephonyManager.networkOperatorName?.takeIf { it.isNotBlank() } ?: s.unspecified

        val networkTypeInt = try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                telephonyManager.dataNetworkType
            } else {
                @Suppress("DEPRECATION")
                telephonyManager.networkType
            }
        } catch (_: Exception) {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }

        val techLabel = when (transportType) {
            TransportType.WIFI -> "Wi-Fi"
            TransportType.CELLULAR -> when (networkTypeInt) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP -> "3G H+"
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
                else -> s.transportCellular
            }
            TransportType.ETHERNET -> s.transportEthernet
            TransportType.VPN -> "VPN"
            else -> s.disconnected
        }

        var signalDbm: Int? = null
        var signalLevel = 0
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            try {
                val sig = telephonyManager.signalStrength
                if (sig != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    val strengths = sig.cellSignalStrengths
                    val primary = strengths.firstOrNull { it.dbm != android.telephony.CellInfo.UNAVAILABLE }
                    signalDbm = primary?.dbm?.takeIf { it in -150..-20 }
                    signalLevel = primary?.level?.coerceIn(0, 4) ?: 0
                }
            } catch (_: Exception) {
            }
        }

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()

        val summary = if (isConnected) {
            when (s.langCode) {
                "en" -> "Network scan succeeded via ConnectivityManager: active via $techLabel ($carrierName) at ${signalDbm ?: "--"} dBm."
                "zh" -> "通过 ConnectivityManager 扫描成功：当前经由 $techLabel ($carrierName) 连接，信号强度 ${signalDbm ?: "--"} dBm。"
                "ru" -> "Сканирование ConnectivityManager успешно: активно $techLabel ($carrierName), сигнал ${signalDbm ?: "--"} dBm."
                "hi" -> "ConnectivityManager द्वारा नेटवर्क स्कैन सफल: $techLabel ($carrierName) पर सक्रिय, सिग्नल ${signalDbm ?: "--"} dBm।"
                "es" -> "Escaneo exitoso vía ConnectivityManager: activo en $techLabel ($carrierName) a ${signalDbm ?: "--"} dBm."
                "tr" -> "ConnectivityManager taraması başarılı: $techLabel ($carrierName) aktif, sinyal ${signalDbm ?: "--"} dBm."
                "fr" -> "Analyse ConnectivityManager réussie : actif via $techLabel ($carrierName) à ${signalDbm ?: "--"} dBm."
                else -> "تم فحص الشبكة بنجاح عبر ConnectivityManager: الاتصال نشط عبر $techLabel ($carrierName) بقوة إشارة ${signalDbm ?: "--"} dBm."
            }
        } else {
            when (s.langCode) {
                "en" -> "No active internet connection detected via ConnectivityManager."
                "zh" -> "未通过 ConnectivityManager 检测到有效互联网连接。"
                "ru" -> "Активное подключение к интернету через ConnectivityManager не найдено."
                "hi" -> "ConnectivityManager द्वारा कोई सक्रिय इंटरनेट कनेक्शन नहीं मिला।"
                "es" -> "No se detectó conexión a Internet activa vía ConnectivityManager."
                "tr" -> "ConnectivityManager üzerinden etkin internet bağlantısı bulunamadı."
                "fr" -> "Aucune connexion Internet active détectée via ConnectivityManager."
                else -> "تعذر العثور على اتصال نشط بالإنترنت عبر ConnectivityManager."
            }
        }

        NetworkScanResult(
            timestampMillis = System.currentTimeMillis(),
            isConnected = isConnected,
            networkType = techLabel,
            transportType = transportType,
            signalStrengthDbm = signalDbm,
            signalLevel = signalLevel,
            carrierName = carrierName,
            linkDownstreamKbps = linkDown,
            linkUpstreamKbps = linkUp,
            isMetered = isMetered,
            isRoaming = isRoaming,
            dnsServers = dnsServers,
            summaryMessage = summary
        )
    }
}
