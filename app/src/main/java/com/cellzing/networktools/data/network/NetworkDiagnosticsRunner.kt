package com.cellzing.networktools.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.cellzing.networktools.data.network.http.NetworkHttpClients
import com.cellzing.networktools.ui.i18n.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.resume
import kotlin.math.abs

class NetworkDiagnosticsRunner(private val context: Context) {

    private val okHttpClient get() = NetworkHttpClients.diagnosticsClient

    suspend fun runStandardDiagnostics(
        rawTarget: String,
        languageCode: String = "ar",
        onStepProgress: (String) -> Unit
    ): DiagnosticProbeResult = withContext(Dispatchers.IO) {
        val lang = AppStrings.resolveLanguage(languageCode)
        val cleanHost = sanitizeHost(rawTarget)
        val probePort = if (cleanHost == "8.8.8.8") 53 else 443

        onStepProgress(
            when (lang) {
                "en" -> "Checking DNS resolution..."
                "zh" -> "正在检测 DNS 域名解析..."
                "ru" -> "Проверка разрешения DNS..."
                "hi" -> "DNS रिज़ॉल्यूशन की जाँच हो रही है..."
                "es" -> "Comprobando resolución DNS..."
                "tr" -> "DNS çözümlemesi kontrol ediliyor..."
                "fr" -> "Vérification de la résolution DNS..."
                else -> "جارٍ فحص تحليل أسماء النطاقات (DNS)..."
            }
        )
        val (resolvedIps, dnsMs) = measureDnsLookup(cleanHost)

        onStepProgress(
            when (lang) {
                "en" -> "Measuring latency (TCP Ping x5)..."
                "zh" -> "正在测量延迟 (TCP Ping x5)..."
                "ru" -> "Измерение задержки (TCP Ping x5)..."
                "hi" -> "लेटेंसी मापी जा रही है (TCP Ping x5)..."
                "es" -> "Midiendo latencia (TCP Ping x5)..."
                "tr" -> "Gecikme ölçülüyor (TCP Ping x5)..."
                "fr" -> "Mesure de la latence (TCP Ping x5)..."
                else -> "جارٍ قياس زمن الاستجابة (TCP Ping x5)..."
            }
        )
        val targetIpOrHost = resolvedIps.firstOrNull() ?: cleanHost
        val rtts = mutableListOf<Double>()
        var failures = 0

        repeat(5) {
            val rtt = measureTcpConnectRtt(targetIpOrHost, probePort, timeoutMs = 2500)
            if (rtt != null) {
                rtts.add(rtt)
            } else {
                failures++
            }
        }

        onStepProgress(
            when (lang) {
                "en" -> "Measuring HTTP response latency..."
                "zh" -> "正在测量 HTTP 响应延迟..."
                "ru" -> "Измерение времени отклика HTTP..."
                "hi" -> "HTTP प्रतिक्रिया लेटेंसी मापी जा रही है..."
                "es" -> "Midiendo latencia de respuesta HTTP..."
                "tr" -> "HTTP yanıt gecikmesi ölçülüyor..."
                "fr" -> "Mesure de la latence de réponse HTTP..."
                else -> "جارٍ قياس استجابة بروتوكول HTTP..."
            }
        )
        val httpMs = measureHttp204Latency()

        val avgRtt = if (rtts.isNotEmpty()) rtts.average() else null
        val minRtt = rtts.minOrNull()
        val maxRtt = rtts.maxOrNull()
        val jitter = if (rtts.size >= 2) {
            rtts.zipWithNext { a, b -> abs(b - a) }.average()
        } else if (rtts.size == 1) 0.0 else null
        val lossPercent = (failures * 100) / 5
        val isSuccess = rtts.isNotEmpty() || httpMs != null

        val statusMsg = when {
            rtts.isNotEmpty() && lossPercent == 0 -> when (lang) {
                "en" -> "Stable connection with 0% packet loss"
                "zh" -> "连接稳定，无丢包"
                "ru" -> "Стабильное соединение без потерь пакетов"
                "hi" -> "0% पैकेट हानि के साथ स्थिर कनेक्शन"
                "es" -> "Conexión estable con 0% de pérdida de paquetes"
                "tr" -> "%0 paket kaybıyla kararlı bağlantı"
                "fr" -> "Connexion stable avec 0 % de perte de paquets"
                else -> "اتصال مستقر بدون فقدان حزم"
            }
            rtts.isNotEmpty() -> when (lang) {
                "en" -> "Connected with $lossPercent% packet loss"
                "zh" -> "连接可用，丢包率 $lossPercent%"
                "ru" -> "Соединение доступно, потеря пакетов $lossPercent%"
                "hi" -> "$lossPercent% पैकेट हानि के साथ कनेक्टेड"
                "es" -> "Conectado con $lossPercent% de pérdida de paquetes"
                "tr" -> "%$lossPercent paket kaybıyla bağlandı"
                "fr" -> "Connecté avec $lossPercent % de perte de paquets"
                else -> "اتصال متاح مع فقدان $lossPercent% من الحزم"
            }
            httpMs != null -> when (lang) {
                "en" -> "Reached via HTTP although direct port probe failed"
                "zh" -> "直连端口探测失败，但 HTTP 可达"
                "ru" -> "Доступ по HTTP работает, хотя прямой порт недоступен"
                "hi" -> "सीधी पोर्ट जांच विफल होने के बावजूद HTTP के माध्यम से पहुँचा गया"
                "es" -> "Alcanzado por HTTP aunque falló la sonda directa de puerto"
                "tr" -> "Doğrudan port yoklaması başarısız olsa da HTTP üzerinden ulaşıldı"
                "fr" -> "Atteint via HTTP bien que la sonde de port directe ait échoué"
                else -> "تم الوصول عبر HTTP رغم تعذر فحص المنفذ المباشر"
            }
            else -> when (lang) {
                "en" -> "Failed to reach $cleanHost — check connection or host address"
                "zh" -> "无法连接到 $cleanHost — 请检查网络或服务器地址"
                "ru" -> "Не удалось подключиться к $cleanHost — проверьте сеть или адрес"
                "hi" -> "$cleanHost तक पहुँचने में विफल — कनेक्शन या होस्ट पता जांचें"
                "es" -> "No se pudo alcanzar $cleanHost — comprueba la conexión o la dirección"
                "tr" -> "$cleanHost adresine ulaşılamadı — bağlantıyı veya sunucu adresini kontrol edin"
                "fr" -> "Impossible de joindre $cleanHost — vérifiez la connexion ou l'adresse"
                else -> "فشل الوصول إلى $cleanHost — تحقق من الاتصال أو عنوان الخادم"
            }
        }

        val defaultPath = when (lang) {
            "en" -> "Default Route"
            "zh" -> "默认路径"
            "ru" -> "Маршрут по умолчанию"
            "hi" -> "डिफ़ॉल्ट मार्ग"
            "es" -> "Ruta predeterminada"
            "tr" -> "Varsayılan Yol"
            "fr" -> "Itinéraire par défaut"
            else -> "المسار الافتراضي"
        }

        DiagnosticProbeResult(
            targetHost = cleanHost,
            pathType = defaultPath,
            resolvedIps = resolvedIps,
            dnsLookupMs = dnsMs,
            tcpLatencyAvgMs = avgRtt,
            tcpLatencyMinMs = minRtt,
            tcpLatencyMaxMs = maxRtt,
            jitterMs = jitter,
            packetLossPercent = lossPercent,
            httpLatencyMs = httpMs,
            isSuccess = isSuccess,
            statusMessage = statusMsg
        )
    }

    suspend fun runCellularPathDiagnostics(
        rawTarget: String,
        languageCode: String = "ar",
        onStepProgress: (String) -> Unit
    ): DiagnosticProbeResult = withContext(Dispatchers.IO) {
        val lang = AppStrings.resolveLanguage(languageCode)
        val cleanHost = sanitizeHost(rawTarget)
        val probePort = if (cleanHost == "8.8.8.8") 53 else 443
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cellularPathLabel = AppStrings.forLanguage(lang).transportCellular

        onStepProgress(
            when (lang) {
                "en" -> "Requesting dedicated Cellular Interface route..."
                "zh" -> "正在请求专用蜂窝移动数据通道..."
                "ru" -> "Запрос выделенного канала сотовой связи..."
                "hi" -> "समर्पित सेल्युलर इंटरफ़ेस मार्ग का अनुरोध किया जा रहा है..."
                "es" -> "Solicitando ruta dedicada de interfaz celular..."
                "tr" -> "Özel Hücresel Arayüz yolu isteniyor..."
                "fr" -> "Demande de route d'interface cellulaire dédiée..."
                else -> "جارٍ حجز مسار بيانات المحمول (Cellular Interface)..."
            }
        )
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        var registeredCallback: ConnectivityManager.NetworkCallback? = null
        val cellularNetwork: Network? = withTimeoutOrNull(6500L) {
            suspendCancellableCoroutine { cont ->
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (cont.isActive) cont.resume(network)
                    }

                    override fun onUnavailable() {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                registeredCallback = callback
                try {
                    cm.requestNetwork(request, callback)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
                cont.invokeOnCancellation {
                    try {
                        cm.unregisterNetworkCallback(callback)
                    } catch (_: Exception) {
                    }
                }
            }
        }

        try {
            if (cellularNetwork == null) {
                return@withContext DiagnosticProbeResult(
                    targetHost = cleanHost,
                    pathType = cellularPathLabel,
                    resolvedIps = emptyList(),
                    dnsLookupMs = null,
                    tcpLatencyAvgMs = null,
                    tcpLatencyMinMs = null,
                    tcpLatencyMaxMs = null,
                    jitterMs = null,
                    packetLossPercent = 100,
                    httpLatencyMs = null,
                    isSuccess = false,
                    statusMessage = when (lang) {
                        "en" -> "Could not isolate cellular route — make sure mobile data and SIM are enabled"
                        "zh" -> "无法隔离蜂窝移动通道 — 请确认已启用移动数据与 SIM 卡"
                        "ru" -> "Не удалось выделить сотовый канал — проверьте мобильные данные и SIM"
                        "hi" -> "सेल्युलर मार्ग अलग नहीं किया जा सका — सुनिश्चित करें कि मोबाइल डेटा और SIM सक्षम हैं"
                        "es" -> "No se pudo aislar la ruta celular — asegúrate de que los datos móviles y la SIM estén activos"
                        "tr" -> "Hücresel yol izole edilemedi — mobil verinin ve SIM'in etkin olduğundan emin olun"
                        "fr" -> "Impossible d'isoler la route cellulaire — vérifiez que les données mobiles et la SIM sont activées"
                        else -> "تعذر عزل مسار بيانات المحمول — تأكد من تفعيل بيانات الجوال والشريحة"
                    }
                )
            }

            onStepProgress(
                when (lang) {
                    "en" -> "Measuring latency directly over cellular..."
                    "zh" -> "正在直接通过蜂窝网络测量延迟..."
                    "ru" -> "Измерение задержки напрямую через сотовую сеть..."
                    "hi" -> "सीधे सेल्युलर पर लेटेंसी मापी जा रही है..."
                    "es" -> "Midiendo latencia directamente por red celular..."
                    "tr" -> "Gecikme doğrudan hücresel ağ üzerinden ölçülüyor..."
                    "fr" -> "Mesure directe de la latence via le réseau cellulaire..."
                    else -> "جارٍ قياس الكمون عبر شبكة المحمول مباشرة..."
                }
            )
            val dnsStart = System.nanoTime()
            val resolved = try {
                cellularNetwork.getAllByName(cleanHost).mapNotNull { it.hostAddress }.take(3)
            } catch (_: Exception) {
                emptyList()
            }
            val dnsMs = (System.nanoTime() - dnsStart) / 1_000_000.0

            val target = resolved.firstOrNull() ?: cleanHost
            val rtts = mutableListOf<Double>()
            var failures = 0
            repeat(4) {
                val start = System.nanoTime()
                val ok = try {
                    cellularNetwork.socketFactory.createSocket().use { sock ->
                        sock.connect(InetSocketAddress(target, probePort), 3000)
                    }
                    true
                } catch (_: Exception) {
                    false
                }
                if (ok) {
                    rtts.add((System.nanoTime() - start) / 1_000_000.0)
                } else {
                    failures++
                }
            }

            val avgRtt = if (rtts.isNotEmpty()) rtts.average() else null
            val jitter = if (rtts.size >= 2) {
                rtts.zipWithNext { a, b -> abs(b - a) }.average()
            } else if (rtts.size == 1) 0.0 else null
            val loss = (failures * 100) / 4

            return@withContext DiagnosticProbeResult(
                targetHost = cleanHost,
                pathType = cellularPathLabel,
                resolvedIps = resolved,
                dnsLookupMs = if (resolved.isNotEmpty()) dnsMs else null,
                tcpLatencyAvgMs = avgRtt,
                tcpLatencyMinMs = rtts.minOrNull(),
                tcpLatencyMaxMs = rtts.maxOrNull(),
                jitterMs = jitter,
                packetLossPercent = loss,
                httpLatencyMs = null,
                isSuccess = rtts.isNotEmpty(),
                statusMessage = if (rtts.isNotEmpty()) {
                    when (lang) {
                        "en" -> "Cellular route check passed (loss $loss%)"
                        "zh" -> "蜂窝移动路径测试成功 (丢包率 $loss%)"
                        "ru" -> "Проверка сотового маршрута успешна (потери $loss%)"
                        "hi" -> "सेल्युलर मार्ग जांच सफल (हानि $loss%)"
                        "es" -> "Comprobación de ruta celular superada (pérdida $loss%)"
                        "tr" -> "Hücresel yol kontrolü başarılı (%$loss kayıp)"
                        "fr" -> "Vérification de la route cellulaire réussie ($loss % de perte)"
                        else -> "تم فحص مسار بيانات المحمول بنجاح (فقدان $loss%)"
                    }
                } else {
                    when (lang) {
                        "en" -> "Connection timed out over cellular route"
                        "zh" -> "蜂窝移动路径连接超时"
                        "ru" -> "Тайм-аут подключения по сотовому маршруту"
                        "hi" -> "सेल्युलर मार्ग पर कनेक्शन समय समाप्त हो गया"
                        "es" -> "Tiempo de espera agotado en la ruta celular"
                        "tr" -> "Hücresel yolda bağlantı zaman aşımına uğradı"
                        "fr" -> "Délai de connexion dépassé sur la route cellulaire"
                        else -> "انتهت مهلة الاتصال عبر مسار المحمول"
                    }
                }
            )
        } finally {
            registeredCallback?.let { cb ->
                try {
                    cm.unregisterNetworkCallback(cb)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun measureDnsLookup(host: String): Pair<List<String>, Double?> {
        val start = System.nanoTime()
        return try {
            val addrs = InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.take(4)
            val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
            addrs to elapsedMs
        } catch (_: Exception) {
            emptyList<String>() to null
        }
    }

    private fun measureTcpConnectRtt(host: String, port: Int, timeoutMs: Int): Double? {
        val start = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            (System.nanoTime() - start) / 1_000_000.0
        } catch (_: Exception) {
            null
        }
    }

    private fun measureHttp204Latency(): Double? {
        val start = System.nanoTime()
        return try {
            val req = Request.Builder()
                .url("https://www.gstatic.com/generate_204")
                .head()
                .build()
            okHttpClient.newCall(req).execute().use { response ->
                if (response.code in 200..399) {
                    (System.nanoTime() - start) / 1_000_000.0
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun sanitizeHost(raw: String): String {
        val withoutScheme = raw.trim()
            .replaceFirst(Regex("^(?i)https?://"), "")
        val authority = withoutScheme
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
        val hostPart = authority
            .substringAfter("@")
            .substringBefore(":")
            .filter { ch ->
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '.' || ch == '-'
            }
            .trim('.')
        return if (hostPart.isBlank() || hostPart.length > 253 || hostPart.contains("..")) {
            "1.1.1.1"
        } else {
            hostPart
        }
    }
}
