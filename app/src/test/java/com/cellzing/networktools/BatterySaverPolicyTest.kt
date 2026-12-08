package com.cellzing.networktools

import com.cellzing.networktools.data.network.BatteryPowerSnapshot
import com.cellzing.networktools.data.network.BatterySaverPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySaverPolicyTest {

    @Test
    fun `activates automatically below 20 percent and throttles background intervals`() {
        val lowBattery = BatteryPowerSnapshot(
            batteryPercent = 19,
            isCharging = false,
            isSystemPowerSaveMode = false
        )

        val active = BatterySaverPolicy.isBatterySaverActive(
            battery = lowBattery,
            autoEnabled = true,
            lowBatteryThresholdPercent = BatterySaverPolicy.DEFAULT_LOW_BATTERY_THRESHOLD_PERCENT
        )

        assertTrue(active)
        assertEquals(45, BatterySaverPolicy.effectiveBackgroundSyncIntervalSec(1, active))
        assertEquals(10, BatterySaverPolicy.effectiveForegroundScanIntervalSec(1, active))
        assertEquals(30, BatterySaverPolicy.effectiveLocationIntervalSec(active))
        assertEquals(25_000L, BatterySaverPolicy.effectiveWidgetPushPolicy(active).minCooldownMs)
    }

    @Test
    fun `remains in standard mode above 20 percent when not forced`() {
        val healthyBattery = BatteryPowerSnapshot(
            batteryPercent = 55,
            isCharging = false,
            isSystemPowerSaveMode = false
        )

        val active = BatterySaverPolicy.isBatterySaverActive(
            battery = healthyBattery,
            autoEnabled = true
        )

        assertFalse(active)
        assertEquals(10, BatterySaverPolicy.effectiveBackgroundSyncIntervalSec(1, active))
        assertEquals(1, BatterySaverPolicy.effectiveForegroundScanIntervalSec(1, active))
        assertEquals(4, BatterySaverPolicy.effectiveLocationIntervalSec(active))
    }

    @Test
    fun `does not auto activate while charging unless forced or system power save is on`() {
        val chargingLow = BatteryPowerSnapshot(
            batteryPercent = 12,
            isCharging = true,
            isSystemPowerSaveMode = false
        )

        assertFalse(BatterySaverPolicy.isBatterySaverActive(chargingLow, autoEnabled = true))
        assertTrue(BatterySaverPolicy.isBatterySaverActive(chargingLow, autoEnabled = true, forceMode = true))
    }
}
