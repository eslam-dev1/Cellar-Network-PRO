package com.cellzing.networktools.data.network

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Represents the current ambient illuminance state and dynamic contrast decision.
 */
data class SunlightContrastStatus(
    val isSensorAvailable: Boolean = false,
    val currentLux: Float? = null,
    val isSunlightDetected: Boolean = false,
    val isHighContrastActive: Boolean = false,
    val mode: String = "auto", // "auto", "forced", "off"
    val thresholdLux: Float = 10000f,
    val hysteresisMarginLux: Float = 2000f
) {
    val outdoorGlareCategory: String
        get() {
            val lux = currentLux ?: return if (isHighContrastActive) "forced_high" else "normal"
            return when {
                lux >= 25000f -> "extreme_sunlight"
                lux >= 10000f -> "direct_sunlight"
                lux >= 3000f -> "outdoor_glare"
                lux >= 500f -> "bright_indoor"
                else -> "indoor_normal"
            }
        }
}

/**
 * Pure helper for evaluating dynamic contrast hysteresis without Android platform dependencies.
 */
object DynamicContrastEvaluator {

    /**
     * Calculates the next latched sunlight state and whether high contrast should be active.
     * Prevents rapid flapping around the boundary by requiring illuminance to drop below
     * (threshold - hysteresis) before deactivating.
     */
    fun evaluate(
        mode: String,
        currentLux: Float?,
        wasLatched: Boolean,
        thresholdLux: Float = 10000f,
        hysteresisMarginLux: Float = 2000f
    ): Pair<Boolean, Boolean> {
        val safeThreshold = thresholdLux.coerceIn(3000f, 50000f)
        val safeMargin = hysteresisMarginLux.coerceIn(500f, 5000f)
        val dropOffThreshold = (safeThreshold - safeMargin).coerceAtLeast(1000f)

        val nextLatched = when {
            currentLux == null -> false
            !wasLatched && currentLux >= safeThreshold -> true
            wasLatched && currentLux < dropOffThreshold -> false
            else -> wasLatched
        }

        val isHighContrastActive = when (mode) {
            "forced" -> true
            "off" -> false
            else -> nextLatched // "auto"
        }

        return Pair(nextLatched, isHighContrastActive)
    }
}

/**
 * Monitors the hardware ambient light sensor (Sensor.TYPE_LIGHT) and determines
 * when extreme ambient glare / direct sunlight necessitates boosting UI text and icon contrast.
 */
class AmbientLightSensorMonitor(
    context: Context,
    @Suppress("unused") private val scope: CoroutineScope
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val _status = MutableStateFlow(
        SunlightContrastStatus(
            isSensorAvailable = lightSensor != null
        )
    )
    val status: StateFlow<SunlightContrastStatus> = _status.asStateFlow()

    private var currentLuxValue: Float? = null
    private var isSunlightLatched: Boolean = false
    private var configuredMode: String = "auto"
    private var configuredThreshold: Float = 10000f
    private val hysteresisMargin: Float = 2000f
    private var isListening: Boolean = false

    fun start() {
        if (!isListening && lightSensor != null && sensorManager != null) {
            sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
            isListening = true
        }
        recomputeAndEmit()
    }

    fun stop() {
        if (isListening) {
            sensorManager?.unregisterListener(this)
            isListening = false
        }
    }

    fun updateConfig(mode: String, thresholdLux: Float) {
        configuredMode = mode
        configuredThreshold = thresholdLux.coerceIn(3000f, 50000f)
        recomputeAndEmit()
    }

    /**
     * Injects synthetic or test illuminance values (useful for UI simulations and unit tests).
     */
    fun simulateLux(lux: Float?) {
        currentLuxValue = lux
        recomputeAndEmit()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_LIGHT) return
        val lux = event.values.firstOrNull() ?: return
        currentLuxValue = lux
        recomputeAndEmit()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op for ambient light sensor
    }

    private fun recomputeAndEmit() {
        val (nextLatched, isHighContrast) = DynamicContrastEvaluator.evaluate(
            mode = configuredMode,
            currentLux = currentLuxValue,
            wasLatched = isSunlightLatched,
            thresholdLux = configuredThreshold,
            hysteresisMarginLux = hysteresisMargin
        )
        isSunlightLatched = nextLatched

        _status.value = SunlightContrastStatus(
            isSensorAvailable = lightSensor != null,
            currentLux = currentLuxValue,
            isSunlightDetected = isSunlightLatched,
            isHighContrastActive = isHighContrast,
            mode = configuredMode,
            thresholdLux = configuredThreshold,
            hysteresisMarginLux = hysteresisMargin
        )
    }
}
