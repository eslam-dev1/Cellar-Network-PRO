package com.cellzing.networktools.data.network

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
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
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

    private val fusedLocationClient: FusedLocationProviderClient? = try {
        LocationServices.getFusedLocationProviderClient(context.applicationContext)
    } catch (_: Exception) {
        null
    }

    private val _location = MutableStateFlow<GeoCoordinate?>(null)
    val location: StateFlow<GeoCoordinate?> = _location.asStateFlow()

    private var isListening = false
    private var isListeningWithFinePermission = false
    private var isFusedRegistered = false
    private var isLocationManagerRegistered = false
    private var isLowPowerMode = false

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { publishLocation(it, defaultProvider = "Fused") }
        }
    }

    private val legacyListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            publishLocation(loc, defaultProvider = loc.provider ?: "Location")
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasCoarseLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasAnyLocationPermission(): Boolean =
        hasFineLocationPermission() || hasCoarseLocationPermission()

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
        val hasFine = hasFineLocationPermission()
        val hasCoarse = hasCoarseLocationPermission()

        if (!hasCoarse && !hasFine) {
            stop()
            return
        }

        // If precision upgraded/changed while active (e.g., user just granted ACCESS_FINE_LOCATION),
        // restart listeners with the new LocationRequest priority.
        if (isListening && isListeningWithFinePermission != hasFine) {
            stop()
        }

        val fusedStarted = queryAndSubscribeFused(hasFine = hasFine)
        val lm = locationManager
        if (lm != null) {
            queryLastKnownLegacy(lm, hasFine = hasFine)
            if (!fusedStarted) {
                subscribeLegacy(lm, hasFine = hasFine)
            }
        }

        isListeningWithFinePermission = hasFine
    }

    @SuppressLint("MissingPermission")
    private fun queryAndSubscribeFused(hasFine: Boolean): Boolean {
        val client = fusedLocationClient ?: return false
        val priority = resolveFusedPriority(hasFine = hasFine, lowPower = isLowPowerMode)
        val intervalMs = when {
            isLowPowerMode -> 25_000L
            hasFine -> 3_000L
            else -> 6_000L
        }
        val minUpdateMs = when {
            isLowPowerMode -> 12_000L
            hasFine -> 1_500L
            else -> 3_000L
        }
        val minDistanceMeters = when {
            isLowPowerMode -> 40f
            hasFine -> 3f
            else -> 15f
        }

        try {
            client.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    publishLocation(loc, defaultProvider = "FusedLast")
                }
            }
            val currentRequest = CurrentLocationRequest.Builder()
                .setPriority(priority)
                .setMaxUpdateAgeMillis(10_000L)
                .build()
            client.getCurrentLocation(currentRequest, null).addOnSuccessListener { loc ->
                if (loc != null) {
                    publishLocation(loc, defaultProvider = "Fused")
                }
            }
        } catch (_: SecurityException) {
            return false
        } catch (_: Exception) {
            return false
        }

        if (isListening && isFusedRegistered) return true

        return try {
            val locationRequest = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis(minUpdateMs)
                .setMinUpdateDistanceMeters(minDistanceMeters)
                .setWaitForAccurateLocation(false)
                .build()
            client.requestLocationUpdates(
                locationRequest,
                fusedCallback,
                Looper.getMainLooper()
            )
            isFusedRegistered = true
            isListening = true
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun queryLastKnownLegacy(lm: LocationManager, hasFine: Boolean) {
        val providers = buildLegacyProviders(hasFine)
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
        bestLocation?.let { publishLocation(it, defaultProvider = it.provider ?: "LastKnown") }
    }

    @SuppressLint("MissingPermission")
    private fun subscribeLegacy(lm: LocationManager, hasFine: Boolean) {
        if (isListening && isLocationManagerRegistered) return
        val providers = buildLegacyProviders(hasFine)
        val minTimeMs = if (isLowPowerMode) 30_000L else 4_000L
        val minDistanceM = if (isLowPowerMode) 50f else 5f

        for (p in providers) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(
                        p,
                        minTimeMs,
                        minDistanceM,
                        legacyListener,
                        Looper.getMainLooper()
                    )
                    isLocationManagerRegistered = true
                    isListening = true
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun buildLegacyProviders(hasFine: Boolean): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.NETWORK_PROVIDER)
        if (hasFine && !isLowPowerMode) {
            add(LocationManager.GPS_PROVIDER)
        }
    }

    private fun publishLocation(loc: Location, defaultProvider: String) {
        val incomingTime = if (loc.time > 0L) loc.time else System.currentTimeMillis()
        val incomingAcc = if (loc.hasAccuracy()) loc.accuracy else null
        val current = _location.value
        if (current != null) {
            val currentAcc = current.accuracyMeters
            val significantlyOlder = incomingTime + 15_000L < current.updatedMillis
            val significantlyWorse =
                incomingTime <= current.updatedMillis + 5_000L &&
                    currentAcc != null &&
                    incomingAcc != null &&
                    incomingAcc > currentAcc * 2f &&
                    currentAcc <= 50f
            if (significantlyOlder || significantlyWorse) return
        }
        _location.value = GeoCoordinate(
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = incomingAcc,
            provider = loc.provider ?: defaultProvider,
            updatedMillis = incomingTime
        )
    }

    fun stop() {
        if (!isListening && !isFusedRegistered && !isLocationManagerRegistered) return
        if (isFusedRegistered) {
            try {
                fusedLocationClient?.removeLocationUpdates(fusedCallback)
            } catch (_: Exception) {
            }
            isFusedRegistered = false
        }
        if (isLocationManagerRegistered) {
            try {
                locationManager?.removeUpdates(legacyListener)
            } catch (_: Exception) {
            }
            isLocationManagerRegistered = false
        }
        isListening = false
        isListeningWithFinePermission = false
    }

    companion object {
        fun resolveFusedPriority(hasFine: Boolean, lowPower: Boolean): Int = when {
            hasFine && !lowPower -> Priority.PRIORITY_HIGH_ACCURACY
            hasFine -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            !lowPower -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            else -> Priority.PRIORITY_LOW_POWER
        }
    }
}
