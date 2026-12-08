package com.cellzing.networktools.data.network.http

import android.net.Network
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Centralized OkHttp client factory sharing a single ConnectionPool and Dispatcher
 * across networking modules to minimize thread proliferation, socket churn, and memory overhead.
 */
object NetworkHttpClients {

    private val sharedConnectionPool = ConnectionPool(5, 5, TimeUnit.MINUTES)

    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val openRouterClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val diagnosticsClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private val speedTestDefaultClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedTileClient: OkHttpClient? = null

    fun speedTestClient(targetNetwork: Network?): OkHttpClient {
        if (targetNetwork == null) return speedTestDefaultClient
        return baseClient.newBuilder()
            .socketFactory(targetNetwork.socketFactory)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    return targetNetwork.getAllByName(hostname).toList()
                }
            })
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun tileClient(cacheDir: File?): OkHttpClient {
        if (cacheDir == null) {
            return baseClient.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
        }
        cachedTileClient?.let { return it }
        return synchronized(this) {
            cachedTileClient ?: run {
                val httpCacheDir = File(cacheDir, "osm_tiles_http").apply {
                    if (!exists()) mkdirs()
                }
                baseClient.newBuilder()
                    .cache(Cache(httpCacheDir, 10L * 1024L * 1024L))
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build()
                    .also { cachedTileClient = it }
            }
        }
    }

    /**
     * Executes an HTTP request with bounded exponential backoff on transient failures
     * (429/502/503/504 or transient IOException).
     */
    suspend fun executeWithRetry(
        client: OkHttpClient,
        request: Request,
        maxRetries: Int = 2,
        initialBackoffMs: Long = 350L
    ): Response {
        var attempt = 0
        var backoffMs = initialBackoffMs
        var lastException: IOException? = null

        while (attempt <= maxRetries) {
            try {
                val response = client.newCall(request).execute()
                val isTransientHttp = response.code == 429 || response.code in 502..504
                if (isTransientHttp && attempt < maxRetries) {
                    response.close()
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(2500L)
                    attempt++
                    continue
                }
                return response
            } catch (ce: CancellationException) {
                throw ce
            } catch (ioe: IOException) {
                lastException = ioe
                if (attempt >= maxRetries) {
                    throw ioe
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(2500L)
                attempt++
            }
        }
        throw lastException ?: IOException("HTTP request failed after retries")
    }
}
