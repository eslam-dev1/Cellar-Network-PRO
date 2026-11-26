package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs

class NetworkDiagnosticsRunner(private val context: Context) {

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun runStandardDiagnostics(
        rawTarget: String,
        onStepProgress: (String) -> Unit
    ): DiagnosticProbeResult = withContext(Dispatchers.IO) {
        val cleanHost = sanitizeHost(rawTarget)
        val probePort = if (cleanHost == "8.8.8.8") 53 else 443

        onStepProgress("جارٍ فحص تحليل أسماء النطاقات (DNS)...")
        val (resolvedIps, dnsMs) = measureDnsLookup(cleanHost)

        onStepProgress("جارٍ قياس زمن الاستجابة (TCP Ping x5)...")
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

        onStepProgress("جارٍ قياس استجابة بروتوكول HTTP...")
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
            rtts.isNotEmpty() && lossPercent == 0 ->
                "اتصال مستقر بدون فقدان حزم"
            rtts.isNotEmpty() ->
                "اتصال متاح مع فقدان $lossPercent% من الحزم"
            httpMs != null ->
                "تم الوصول عبر HTTP رغم تعذر فحص المنفذ المباشر"
            else ->
                "فشل الوصول إلى $cleanHost — تحقق من الاتصال أو عنوان الخادم"
        }

        DiagnosticProbeResult(
            targetHost = cleanHost,
            pathType = "المسار الافتراضي",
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
        onStepProgress: (String) -> Unit
    ): DiagnosticProbeResult = withContext(Dispatchers.IO) {
        val cleanHost = sanitizeHost(rawTarget)
        val probePort = if (cleanHost == "8.8.8.8") 53 else 443
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        onStepProgress("جارٍ حجز مسار بيانات المحمول (Cellular Interface)...")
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
                    pathType = "بيانات المحمول",
                    resolvedIps = emptyList(),
                    dnsLookupMs = null,
                    tcpLatencyAvgMs = null,
                    tcpLatencyMinMs = null,
                    tcpLatencyMaxMs = null,
                    jitterMs = null,
                    packetLossPercent = 100,
                    httpLatencyMs = null,
                    isSuccess = false,
                    statusMessage = "تعذر عزل مسار بيانات المحمول — تأكد من تفعيل بيانات الجوال والشريحة"
                )
            }

            onStepProgress("جارٍ قياس الكمون عبر شبكة المحمول مباشرة...")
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
                pathType = "بيانات المحمول",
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
                    "تم فحص مسار بيانات المحمول بنجاح (فقدان $loss%)"
                } else {
                    "انتهت مهلة الاتصال عبر مسار المحمول"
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

    private fun sanitizeHost(raw: String): String {
        return raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .ifBlank { "1.1.1.1" }
    }
}
