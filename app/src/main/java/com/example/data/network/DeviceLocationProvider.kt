package com.example.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GeoCoordinate(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float? = null,
    val provider: String = "Network",
    val updatedMillis: Long = System.currentTimeMillis()
)

class DeviceLocationProvider(private val context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _location = MutableStateFlow<GeoCoordinate?>(null)
    val location: StateFlow<GeoCoordinate?> = _location.asStateFlow()

    private var isListening = false
    private var isLowPowerMode = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            _location.value = GeoCoordinate(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                provider = loc.provider ?: "Location",
                updatedMillis = System.currentTimeMillis()
            )
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun setLowPowerMode(lowPower: Boolean) {
        if (isLowPowerMode == lowPower) return
        isLowPowerMode = lowPower
        if (isListening) {
            stop()
            startOrRefresh()
        }
    }

    @SuppressLint("MissingPermission")
    fun startOrRefresh() {
        val lm = locationManager ?: return
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCoarse && !hasFine) return

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            if (hasFine && !isLowPowerMode) {
                add(LocationManager.GPS_PROVIDER)
            }
        }

        var bestLocation: Location? = null
        for (p in providers) {
            try {
                if (lm.isProviderEnabled(p)) {
                    val last = lm.getLastKnownLocation(p)
                    if (last != null && (bestLocation == null || last.time > bestLocation.time)) {
                        bestLocation = last
                    }
                }
            } catch (_: Exception) {
            }
        }
        bestLocation?.let { loc ->
            _location.value = GeoCoordinate(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                provider = loc.provider ?: "LastKnown",
                updatedMillis = loc.time
            )
        }

        if (isListening) return
        val minTimeMs = if (isLowPowerMode) 30_000L else 4_000L
        val minDistanceM = if (isLowPowerMode) 50f else 5f

        for (p in providers) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(
                        p,
                        minTimeMs,
                        minDistanceM,
                        listener,
                        Looper.getMainLooper()
                    )
                    isListening = true
                }
            } catch (_: Exception) {
            }
        }
    }

    fun stop() {
        if (!isListening) return
        try {
            locationManager?.removeUpdates(listener)
        } catch (_: Exception) {
        }
        isListening = false
    }
}
