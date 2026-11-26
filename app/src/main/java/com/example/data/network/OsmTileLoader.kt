package com.example.data.network

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.asinh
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

class OsmTileLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val cache = LruCache<String, ImageBitmap>(64)
    private val failedKeys = mutableSetOf<String>()

    fun getCached(zoom: Int, x: Int, y: Int): ImageBitmap? {
        return cache.get("$zoom/$x/$y")
    }

    suspend fun loadTile(zoom: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$zoom/$x/$y"
        cache.get(key)?.let { return it }
        synchronized(failedKeys) {
            if (failedKeys.contains(key)) return null
        }

        val maxIndex = 1 shl zoom
        if (y < 0 || y >= maxIndex) return null
        val wrappedX = ((x % maxIndex) + maxIndex) % maxIndex

        return withContext(Dispatchers.IO) {
            try {
                val url = "https://tile.openstreetmap.org/$zoom/$wrappedX/$y.png"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "NetControlAndroid/1.0")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        synchronized(failedKeys) { failedKeys.add(key) }
                        return@withContext null
                    }
                    val bytes = response.body?.bytes() ?: return@withContext null
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: return@withContext null
                    val img = bitmap.asImageBitmap()
                    cache.put(key, img)
                    img
                }
            } catch (_: Exception) {
                synchronized(failedKeys) { failedKeys.add(key) }
                null
            }
        }
    }
}
