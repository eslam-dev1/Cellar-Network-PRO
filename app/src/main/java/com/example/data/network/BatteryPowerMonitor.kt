package com.example.data.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BatteryPowerSnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isSystemPowerSaveMode: Boolean = false
)

class BatteryPowerMonitor(private val context: Context) {

    private val powerManager =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val batteryManager =
        context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    private val _batteryState = MutableStateFlow(readCurrentState(stickyBatteryIntent = null))
    val batteryState: StateFlow<BatteryPowerSnapshot> = _batteryState.asStateFlow()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val batteryIntent = if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                intent
            } else {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }
            _batteryState.value = readCurrentState(batteryIntent)
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        val sticky = context.registerReceiver(receiver, filter)
        _batteryState.value = readCurrentState(sticky)
        registered = true
    }

    fun stop() {
        if (!registered) return
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
        registered = false
    }

    private fun readCurrentState(stickyBatteryIntent: Intent?): BatteryPowerSnapshot {
        val intent = stickyBatteryIntent
            ?: try {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            } catch (_: Exception) {
                null
            }

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percentFromIntent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else null

        val percent = percentFromIntent
            ?: batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 }
            ?: 100

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged > 0

        val systemPowerSave = powerManager?.isPowerSaveMode == true

        return BatteryPowerSnapshot(
            batteryPercent = percent,
            isCharging = isCharging,
            isSystemPowerSaveMode = systemPowerSave
        )
    }
}
