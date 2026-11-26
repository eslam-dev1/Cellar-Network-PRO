package com.example.data.network

import com.example.ui.i18n.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class NetworkSpeedTestRunner {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun runSpeedTest(
        downloadSizeMb: Int = 2,
        languageCode: String = "ar",
        onProgress: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        val lang = AppStrings.resolveLanguage(languageCode)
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
                "en" -> "Measuring initial ping latency..."
                "zh" -> "正在测量初始延迟..."
                "ru" -> "Измерение начальной задержки..."
                "hi" -> "प्रारंभिक पिंग लेटेंसी मापी जा रही है..."
                "es" -> "Midiendo la latencia de ping inicial..."
                "tr" -> "İlk ping gecikmesi ölçülüyor..."
                "fr" -> "Mesure de la latence ping initiale..."
                else -> "جارٍ قياس زمن الاستجابة الأولي..."
            }
        )
        onProgress(current)

        val pingMs = measurePingMs()
        coroutineContext.ensureActive()

        // 1. Download phase (fetch a small test file and stream chunks)
        current = current.copy(
            phase = SpeedTestPhase.DOWNLOAD,
            progressFraction = 0f,
            pingMs = pingMs,
            currentLiveMbps = 0.0,
            statusMessage = when (lang) {
                "en" -> "Downloading test payload (${downloadSizeMb} MB)..."
                "zh" -> "正在下载测试数据包 (${downloadSizeMb} MB)..."
                "ru" -> "Загрузка тестового файла (${downloadSizeMb} MB)..."
                "hi" -> "परीक्षण डेटा डाउनलोड हो रहा है (${downloadSizeMb} MB)..."
                "es" -> "Descargando carga de prueba (${downloadSizeMb} MB)..."
                "tr" -> "Test verisi indiriliyor (${downloadSizeMb} MB)..."
                "fr" -> "Téléchargement de la charge de test (${downloadSizeMb} Mo)..."
                else -> "جارٍ تنزيل ملف اختبار (${downloadSizeMb} MB)..."
            }
        )
        onProgress(current)

        val downloadResult = measureDownloadSpeed(downloadBytesTarget) { fraction, liveMbps, bytes ->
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
                    "en" -> "Could not reach speed test server — check internet connection"
                    "zh" -> "无法连接测速服务器 — 请检查网络连接"
                    "ru" -> "Не удалось подключиться к серверу теста скорости — проверьте интернет"
                    "hi" -> "स्पीड टेस्ट सर्वर तक नहीं पहुँच सके — इंटरनेट कनेक्शन जांचें"
                    "es" -> "No se pudo conectar al servidor de prueba — comprueba tu conexión"
                    "tr" -> "Hız testi sunucusuna ulaşılamadı — internet bağlantısını kontrol edin"
                    "fr" -> "Impossible de joindre le serveur de test — vérifiez votre connexion"
                    else -> "تعذر الاتصال بخادم اختبار السرعة — تحقق من اتصال الإنترنت"
                }
            )
            onProgress(failed)
            return@withContext failed
        }

        val (finalDownloadMbps, downloadedBytes, usedServer) = downloadResult

        // 2. Upload phase (POST small chunked payload)
        val uploadKb = uploadBytesTarget / 1024
        current = current.copy(
            phase = SpeedTestPhase.UPLOAD,
            progressFraction = 0f,
            currentLiveMbps = 0.0,
            downloadMbps = finalDownloadMbps,
            downloadedBytes = downloadedBytes,
            serverLabel = usedServer,
            statusMessage = when (lang) {
                "en" -> "Uploading test payload ($uploadKb KB)..."
                "zh" -> "正在上传测试数据 ($uploadKb KB)..."
                "ru" -> "Отправка тестовых данных ($uploadKb KB)..."
                "hi" -> "परीक्षण डेटा अपलोड हो रहा है ($uploadKb KB)..."
                "es" -> "Subiendo carga de prueba ($uploadKb KB)..."
                "tr" -> "Test verisi yükleniyor ($uploadKb KB)..."
                "fr" -> "Envoi de la charge de test ($uploadKb Ko)..."
                else -> "جارٍ رفع بيانات الاختبار ($uploadKb KB)..."
            }
        )
        onProgress(current)

        val uploadResult = measureUploadSpeed(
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
                    "en" -> "Download and upload test completed via $usedServer"
                    "zh" -> "已通过 $usedServer 完成下载与上传测速"
                    "ru" -> "Тест загрузки и отдачи завершён через $usedServer"
                    "hi" -> "$usedServer के माध्यम से डाउनलोड और अपलोड परीक्षण पूर्ण हुआ"
                    "es" -> "Prueba de descarga y subida completada mediante $usedServer"
                    "tr" -> "İndirme ve yükleme testi $usedServer üzerinden tamamlandı"
                    "fr" -> "Test de téléchargement et d'envoi terminé via $usedServer"
                    else -> "اكتمل اختبار التنزيل والرفع بنجاح عبر $usedServer"
                }
            } else {
                when (lang) {
                    "en" -> "Download test completed (upload check unavailable on this server)"
                    "zh" -> "下载测速已完成 (当前服务器无法测算上传速度)"
                    "ru" -> "Тест загрузки завершён (измерение отдачи недоступно)"
                    "hi" -> "डाउनलोड परीक्षण पूर्ण (इस सर्वर पर अपलोड जांच उपलब्ध नहीं है)"
                    "es" -> "Prueba de descarga completada (comprobación de subida no disponible)"
                    "tr" -> "İndirme testi tamamlandı (bu sunucuda yükleme testi kullanılamıyor)"
                    "fr" -> "Test de téléchargement terminé (mesure d'envoi indisponible)"
                    else -> "اكتمل اختبار التنزيل بنجاح (تعذر قياس الرفع على هذا الخادم)"
                }
            },
            timestampMillis = System.currentTimeMillis()
        )
        onProgress(completed)
        completed
    }

    private fun measurePingMs(): Double? {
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
                client.newCall(req).execute().use { resp ->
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

                client.newCall(request).execute().use { response ->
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

                client.newCall(request).execute().use { response ->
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
