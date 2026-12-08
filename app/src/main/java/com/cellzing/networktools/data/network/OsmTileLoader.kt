package com.cellzing.networktools.data.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.cellzing.networktools.data.network.http.NetworkHttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

object SlippyMapMath {
    const val TILE_SIZE = 256.0

    fun latLonToWorldPixel(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val n = 2.0.pow(zoom.toDouble())
        val x = ((lon + 180.0) / 360.0) * n * TILE_SIZE
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n * TILE_SIZE
        return x to y
    }

    fun worldPixelToLatLon(worldX: Double, worldY: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom.toDouble())
        val totalPixels = n * TILE_SIZE
        val wrappedX = ((worldX % totalPixels) + totalPixels) % totalPixels
        val lon = (wrappedX / totalPixels) * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * (worldY / totalPixels))))
        val lat = Math.toDegrees(latRad).coerceIn(-85.0511, 85.0511)
        return lat to lon
    }
}

class OsmTileLoader(
    private val context: Context? = null,
    private val timeProviderMs: () -> Long = System::currentTimeMillis
) {
    private val client by lazy { NetworkHttpClients.tileClient(context?.cacheDir) }

    private val cache = LruCache<String, ImageBitmap>(64)
    private val failedRetryAtMs = ConcurrentHashMap<String, Long>()

    companion object {
        internal const val FAILURE_COOLDOWN_MS = 30_000L
        private const val MAX_FAILED_ENTRIES = 256
        private const val MAX_TILE_BYTES = 1_500_000
    }

    fun getCached(zoom: Int, x: Int, y: Int): ImageBitmap? {
        return cache.get("$zoom/$x/$y")
    }

    internal fun isInFailureCooldown(key: String, nowMs: Long = timeProviderMs()): Boolean {
        val retryAfter = failedRetryAtMs[key] ?: return false
        return if (nowMs < retryAfter) {
            true
        } else {
            failedRetryAtMs.remove(key)
            false
        }
    }

    internal fun recordFailure(key: String, nowMs: Long = timeProviderMs()) {
        if (failedRetryAtMs.size >= MAX_FAILED_ENTRIES) {
            failedRetryAtMs.entries.removeIf { it.value <= nowMs }
            if (failedRetryAtMs.size >= MAX_FAILED_ENTRIES) {
                failedRetryAtMs.clear()
            }
        }
        failedRetryAtMs[key] = nowMs + FAILURE_COOLDOWN_MS
    }

    suspend fun loadTile(zoom: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$zoom/$x/$y"
        cache.get(key)?.let { return it }
        if (isInFailureCooldown(key)) return null

        val maxIndex = 1 shl zoom
        if (y < 0 || y >= maxIndex) return null
        val wrappedX = ((x % maxIndex) + maxIndex) % maxIndex

        return withContext(Dispatchers.IO) {
            try {
                val url = "https://tile.openstreetmap.org/$zoom/$wrappedX/$y.png"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "CellZing/1.0 (+https://cellzing.app)")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        recordFailure(key)
                        return@withContext null
                    }
                    val bytes = response.body?.bytes() ?: return@withContext null
                    if (bytes.isEmpty() || bytes.size > MAX_TILE_BYTES) {
                        recordFailure(key)
                        return@withContext null
                    }
                    val decodeOptions = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                        ?: return@withContext null
                    val img = bitmap.asImageBitmap()
                    failedRetryAtMs.remove(key)
                    cache.put(key, img)
                    img
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                recordFailure(key)
                null
            }
        }
    }
}
