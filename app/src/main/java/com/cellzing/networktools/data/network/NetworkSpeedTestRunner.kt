package com.cellzing.networktools.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TelephonyNetworkSpecifier
import android.os.Build
import com.cellzing.networktools.data.network.http.NetworkHttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import com.cellzing.networktools.ui.i18n.AppStrings
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

data class SimNetworkBindResult(
    val network: Network?,
    val callback: ConnectivityManager.NetworkCallback?,
    val isBoundToSubscription: Boolean,
    val usedDefaultCellularFallback: Boolean,
    val failureReason: String? = null
)

class NetworkSpeedTestRunner {

    private fun clientFor(targetNetwork: Network?): OkHttpClient {
        return NetworkHttpClients.speedTestClient(targetNetwork)
    }

    suspend fun bindCellularNetworkForSubscription(
        context: Context,
        subscriptionId: Int,
        isDefaultData: Boolean,
        languageCode: String = Locale.getDefault().language
    ): SimNetworkBindResult = withContext(Dispatchers.IO) {
        val lang = AppStrings.resolveLanguage(languageCode)
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@withContext SimNetworkBindResult(
                network = null,
                callback = null,
                isBoundToSubscription = false,
                usedDefaultCellularFallback = false,
                failureReason = when (lang) {
                    "ar" -> "خدمة إدارة الاتصال غير متاحة على هذا الجهاز"
                    "zh" -> "此设备上的连接管理服务不可用"
                    "ru" -> "Служба управления подключением недоступна на этом устройстве"
                    else -> "Connectivity service is unavailable on this device"
                }
            )

        if (subscriptionId >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val specRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(
                    TelephonyNetworkSpecifier.Builder()
                        .setSubscriptionId(subscriptionId)
                        .build()
                )
                .build()
            val (boundNet, boundCb) = awaitRequestedNetwork(cm, specRequest, timeoutMs = 5500L)
            if (boundNet != null) {
                return@withContext SimNetworkBindResult(
                    network = boundNet,
                    callback = boundCb,
                    isBoundToSubscription = true,
                    usedDefaultCellularFallback = false
                )
            }
        }

        if (isDefaultData) {
            val cellularRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val (cellNet, cellCb) = awaitRequestedNetwork(cm, cellularRequest, timeoutMs = 4500L)
            if (cellNet != null) {
                return@withContext SimNetworkBindResult(
                    network = cellNet,
                    callback = cellCb,
                    isBoundToSubscription = false,
                    usedDefaultCellularFallback = true
                )
            }
            return@withContext SimNetworkBindResult(
                network = null,
                callback = null,
                isBoundToSubscription = false,
                usedDefaultCellularFallback = false,
                failureReason = when (lang) {
                    "ar" -> "تعذر ربط مسار بيانات الجوال — تأكد من تفعيل بيانات الهاتف لهذه الشريحة"
                    "zh" -> "无法绑定移动数据通道 — 请确认已为此 SIM 卡启用移动数据"
                    "ru" -> "Не удалось привязать мобильные данные — убедитесь, что они включены для этой SIM"
                    else -> "Could not bind cellular data route — ensure mobile data is enabled for this SIM"
                }
            )
        }

        SimNetworkBindResult(
            network = null,
            callback = null,
            isBoundToSubscription = false,
            usedDefaultCellularFallback = false,
            failureReason = when (lang) {
                "ar" -> "وضع الشريحتين (DSDS) يشغّل بيانات شريحة واحدة فقط في نفس الوقت — بدّل بيانات الجوال لهذه الشريحة من الإعدادات لإتمام قياس سرعتها"
                "zh" -> "双卡双待 (DSDS) 同时仅支持一张卡的移动数据 — 请在设置中切换至此 SIM 卡后再测速"
                "ru" -> "Режим Dual-SIM (DSDS) передаёт данные только с одной SIM за раз — переключите мобильные данные на эту SIM в настройках"
                else -> "Dual-SIM (DSDS) enables mobile data on one SIM at a time — switch mobile data to this SIM in Settings to test its speed"
            }
        )
    }

    fun releaseBoundNetwork(context: Context, callback: ConnectivityManager.NetworkCallback?) {
        if (callback == null) return
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        }
    }

    private suspend fun awaitRequestedNetwork(
        cm: ConnectivityManager,
        request: NetworkRequest,
        timeoutMs: Long
    ): Pair<Network?, ConnectivityManager.NetworkCallback?> {
        var registeredCallback: ConnectivityManager.NetworkCallback? = null
        val net = withTimeoutOrNull(timeoutMs) {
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
        val cb = registeredCallback
        if (net == null && cb != null) {
            try {
                cm.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
            return null to null
        }
        return net to registeredCallback
    }

    suspend fun runSpeedTest(
        downloadSizeMb: Int = 2,
        targetNetwork: Network? = null,
        languageCode: String = Locale.getDefault().language,
        onProgress: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        val lang = AppStrings.resolveLanguage(languageCode)
        val activeClient = clientFor(targetNetwork)
        val downloadBytesTarget = (downloadSizeMb.coerceIn(1, 5) * 1_048_576L)
        val uploadBytesTarget = when (downloadSizeMb) {
            1 -> 262_144L // 256 KB
            5 -> 1_048_576L // 1 MB
            else -> 524_288L // 512 KB
        }

        var current = SpeedTestProgress(
            phase = SpeedTestPhase.PING,
            progressFraction = 0.05f,
            serverLabel = "Cloudflare Edge",
            statusMessage = when (lang) {
                "ar" -> "جارٍ قياس زمن الاستجابة الأولي..."
                "zh" -> "正在测量初始延迟..."
                "ru" -> "Измерение начальной задержки..."
                else -> "Measuring initial latency..."
            }
        )
        onProgress(current)

        val pingMs = measurePingMs(activeClient)
        coroutineContext.ensureActive()

        // 1. Download phase (fetch a small test file and stream chunks)
        current = current.copy(
            phase = SpeedTestPhase.DOWNLOAD,
            progressFraction = 0f,
            pingMs = pingMs,
            currentLiveMbps = 0.0,
            statusMessage = when (lang) {
                "ar" -> "جارٍ تنزيل ملف اختبار (${downloadSizeMb} MB)..."
                "zh" -> "正在下载测试文件 (${downloadSizeMb} MB)..."
                "ru" -> "Загрузка тестового файла (${downloadSizeMb} MB)..."
                else -> "Downloading test file (${downloadSizeMb} MB)..."
            }
        )
        onProgress(current)

        val downloadResult = measureDownloadSpeed(activeClient, downloadBytesTarget) { fraction, liveMbps, bytes ->
            onProgress(
                current.copy(
                    progressFraction = fraction,
                    currentLiveMbps = liveMbps,
                    downloadMbps = liveMbps,
                    downloadedBytes = bytes
                )
            )
        }
        coroutineContext.ensureActive()

        if (downloadResult == null) {
            val failed = current.copy(
                phase = SpeedTestPhase.FAILED,
                progressFraction = 0f,
                currentLiveMbps = 0.0,
                statusMessage = when (lang) {
                    "ar" -> "تعذر الاتصال بخادم اختبار السرعة — تحقق من اتصال الإنترنت"
                    "zh" -> "无法连接测速服务器 — 请检查网络连接"
                    "ru" -> "Не удалось подключиться к серверу скорости — проверьте интернет"
                    else -> "Could not reach speed test server — check your internet connection"
                }
            )
            onProgress(failed)
            return@withContext failed
        }

        val (finalDownloadMbps, downloadedBytes, usedServer) = downloadResult

        // 2. Upload phase (POST small chunked payload)
        current = current.copy(
            phase = SpeedTestPhase.UPLOAD,
            progressFraction = 0f,
            currentLiveMbps = 0.0,
            downloadMbps = finalDownloadMbps,
            downloadedBytes = downloadedBytes,
            serverLabel = usedServer,
            statusMessage = when (lang) {
                "ar" -> "جارٍ رفع بيانات الاختبار (${uploadBytesTarget / 1024} KB)..."
                "zh" -> "正在上传测试数据 (${uploadBytesTarget / 1024} KB)..."
                "ru" -> "Выгрузка тестовых данных (${uploadBytesTarget / 1024} KB)..."
                else -> "Uploading test payload (${uploadBytesTarget / 1024} KB)..."
            }
        )
        onProgress(current)

        val uploadResult = measureUploadSpeed(
            activeClient = activeClient,
            totalBytes = uploadBytesTarget,
            preferFallbackServer = usedServer != "Cloudflare Edge"
        ) { fraction, liveMbps, bytes ->
            onProgress(
                current.copy(
                    progressFraction = fraction,
                    currentLiveMbps = liveMbps,
                    uploadMbps = liveMbps,
                    uploadedBytes = bytes
                )
            )
        }
        coroutineContext.ensureActive()

        val finalUploadMbps = uploadResult?.first
        val uploadedBytes = uploadResult?.second ?: 0L

        val completed = current.copy(
            phase = SpeedTestPhase.COMPLETED,
            progressFraction = 1f,
            currentLiveMbps = 0.0,
            pingMs = pingMs,
            downloadMbps = finalDownloadMbps,
            uploadMbps = finalUploadMbps,
            downloadedBytes = downloadedBytes,
            uploadedBytes = uploadedBytes,
            serverLabel = usedServer,
            statusMessage = if (finalUploadMbps != null) {
                when (lang) {
                    "ar" -> "اكتمل اختبار التنزيل والرفع بنجاح عبر $usedServer"
                    "zh" -> "通过 $usedServer 完成下载与上传测速"
                    "ru" -> "Тест скачивания и выгрузки завершён через $usedServer"
                    else -> "Download & upload test completed via $usedServer"
                }
            } else {
                when (lang) {
                    "ar" -> "اكتمل اختبار التنزيل بنجاح (تعذر قياس الرفع على هذا الخادم)"
                    "zh" -> "下载测速完成（此服务器无法测量上传）"
                    "ru" -> "Тест скачивания завершён (выгрузка недоступна на этом сервере)"
                    else -> "Download test completed (upload unavailable on this server)"
                }
            },
            timestampMillis = System.currentTimeMillis()
        )
        onProgress(completed)
        completed
    }

    private fun measurePingMs(activeClient: OkHttpClient): Double? {
        val urls = listOf(
            "https://speed.cloudflare.com/__down?bytes=0",
            "https://www.gstatic.com/generate_204"
        )
        for (url in urls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .head()
                    .build()
                val startNs = System.nanoTime()
                activeClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful || resp.code in 200..399) {
                        return (System.nanoTime() - startNs) / 1_000_000.0
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private suspend fun measureDownloadSpeed(
        activeClient: OkHttpClient,
        targetBytes: Long,
        onChunk: (fraction: Float, liveMbps: Double, bytesRead: Long) -> Unit
    ): Triple<Double, Long, String>? {
        val endpoints = listOf(
            "Cloudflare Edge" to "https://speed.cloudflare.com/__down?bytes=$targetBytes",
            "HTTPBin Test Server" to "https://httpbin.org/bytes/${targetBytes.coerceAtMost(2_097_152L)}"
        )

        for ((serverName, url) in endpoints) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("Accept-Encoding", "identity")
                    .get()
                    .build()

                activeClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body ?: return@use
                    val expectedTotal = body.contentLength().takeIf { it > 0 } ?: targetBytes
                    val buffer = ByteArray(16_384)
                    var totalRead = 0L
                    val startNs = System.nanoTime()
                    var lastEmitNs = startNs

                    body.byteStream().use { stream ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = stream.read(buffer)
                            if (read == -1) break
                            totalRead += read
                            val nowNs = System.nanoTime()
                            if (nowNs - lastEmitNs >= 100_000_000L) {
                                val elapsedSec = ((nowNs - startNs) / 1_000_000_000.0).coerceAtLeast(0.01)
                                val mbps = (totalRead * 8.0) / (elapsedSec * 1_000_000.0)
                                val frac = (totalRead.toFloat() / expectedTotal.toFloat()).coerceIn(0f, 0.99f)
                                onChunk(frac, mbps, totalRead)
                                lastEmitNs = nowNs
                            }
                        }
                    }

                    if (totalRead > 0L) {
                        val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.01)
                        val finalMbps = (totalRead * 8.0) / (totalSec * 1_000_000.0)
                        onChunk(1f, finalMbps, totalRead)
                        return Triple(finalMbps, totalRead, serverName)
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
        }
        return null
    }

    private suspend fun measureUploadSpeed(
        activeClient: OkHttpClient,
        totalBytes: Long,
        preferFallbackServer: Boolean,
        onChunk: (fraction: Float, liveMbps: Double, bytesSent: Long) -> Unit
    ): Pair<Double, Long>? {
        val endpoints = if (preferFallbackServer) {
            listOf("https://httpbin.org/post", "https://speed.cloudflare.com/__up")
        } else {
            listOf("https://speed.cloudflare.com/__up", "https://httpbin.org/post")
        }

        for (url in endpoints) {
            try {
                var finalSent = 0L
                val startNs = System.nanoTime()
                val streamingBody = object : RequestBody() {
                    override fun contentType() = "application/octet-stream".toMediaType()
                    override fun contentLength(): Long = totalBytes

                    override fun writeTo(sink: BufferedSink) {
                        val chunk = ByteArray(16_384) { 0x5A }
                        var sent = 0L
                        var lastEmitNs = System.nanoTime()
                        while (sent < totalBytes) {
                            val toWrite = minOf(chunk.size.toLong(), totalBytes - sent).toInt()
                            sink.write(chunk, 0, toWrite)
                            sink.flush()
                            sent += toWrite
                            finalSent = sent
                            val nowNs = System.nanoTime()
                            if (nowNs - lastEmitNs >= 100_000_000L || sent >= totalBytes) {
                                val elapsedSec = ((nowNs - startNs) / 1_000_000_000.0).coerceAtLeast(0.01)
                                val mbps = (sent * 8.0) / (elapsedSec * 1_000_000.0)
                                val frac = (sent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                onChunk(frac, mbps, sent)
                                lastEmitNs = nowNs
                            }
                        }
                    }
                }

                val request = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .post(streamingBody)
                    .build()

                activeClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful && finalSent > 0L) {
                        val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.01)
                        val finalMbps = (finalSent * 8.0) / (totalSec * 1_000_000.0)
                        return finalMbps to finalSent
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
        }
        return null
    }
}
