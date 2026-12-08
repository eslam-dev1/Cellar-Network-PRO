package com.cellzing.networktools.data.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkResetPhase {
    IDLE,
    AWAITING_AIRPLANE_ON,
    COUNTDOWN_IN_AIRPLANE,
    REACQUIRING_TOWER,
    COMPLETED
}

data class QuickResetState(
    val isDialogVisible: Boolean = false,
    val phase: NetworkResetPhase = NetworkResetPhase.IDLE,
    val holdDurationSec: Int = 5,
    val countdownRemainingSec: Int = 5,
    val isAirplaneModeOn: Boolean = false,
    val beforeDbm: Int? = null,
    val beforeTech: String = "--",
    val beforeTower: String = "--",
    val afterDbm: Int? = null,
    val afterTech: String = "--",
    val afterTower: String = "--",
    val statusMessage: String = ""
)

class NetworkResetManager(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isAirplaneModeOn = MutableStateFlow(readAirplaneModeState())
    val isAirplaneModeOn: StateFlow<Boolean> = _isAirplaneModeOn.asStateFlow()

    private var receiverRegistered = false

    private val airplaneReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) {
                val extraState = if (intent.hasExtra("state")) {
                    intent.getBooleanExtra("state", false)
                } else {
                    readAirplaneModeState()
                }
                _isAirplaneModeOn.value = extraState
            }
        }
    }

    fun start() {
        _isAirplaneModeOn.value = readAirplaneModeState()
        if (!receiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            try {
                ContextCompat.registerReceiver(
                    context,
                    airplaneReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiverRegistered = true
            } catch (_: Exception) {
            }
        }
    }

    fun refreshState(): Boolean {
        val current = readAirplaneModeState()
        _isAirplaneModeOn.value = current
        return current
    }

    fun readAirplaneModeState(): Boolean {
        return try {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) != 0
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Requests Android ConnectivityService to re-evaluate the currently active network.
     * Returns true if an active network was reported for re-validation.
     */
    fun triggerConnectivityRevalidation(): Boolean {
        return try {
            val active = connectivityManager.activeNetwork ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                connectivityManager.reportNetworkConnectivity(active, false)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stop() {
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(airplaneReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
    }
}
