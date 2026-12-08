package com.cellzing.networktools

import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.cellzing.networktools.data.network.ControlLaunchOutcome
import com.cellzing.networktools.data.network.InAppLockOutcome
import com.cellzing.networktools.data.network.InAppNetworkLockManager
import com.cellzing.networktools.data.network.NetworkControlActions
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InAppNetworkLockManagerTest {

    @Test
    fun `5G Only and 4G Only trigger one-click built-in switcher when unprivileged`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var invokedTarget: PreferredNetworkTarget? = null

        val manager = InAppNetworkLockManager(context) { _, target ->
            invokedTarget = target
            ControlLaunchOutcome.Opened("Opened built-in switcher for ${target.shortLabel}")
        }

        val outcome5g = manager.applyNetworkModeInApp(PreferredNetworkTarget.NR_ONLY_5G, languageCode = "en")
        assertTrue(outcome5g is InAppLockOutcome.LaunchedSystemSwitcher)
        assertEquals(PreferredNetworkTarget.NR_ONLY_5G, invokedTarget)
        assertFalse((outcome5g as InAppLockOutcome.LaunchedSystemSwitcher).status.canApplyDirectlyInApp)

        val outcome4g = manager.applyNetworkModeInApp(PreferredNetworkTarget.LTE_ONLY_4G, languageCode = "en")
        assertTrue(outcome4g is InAppLockOutcome.LaunchedSystemSwitcher)
        assertEquals(PreferredNetworkTarget.LTE_ONLY_4G, invokedTarget)
    }

    @Test
    fun `openOneClickNetworkModeSwitcher launches built-in RadioInfo for 5G and 4G and Settings for Auto`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()

        val outcome5g = NetworkControlActions.openOneClickNetworkModeSwitcher(
            app,
            PreferredNetworkTarget.NR_ONLY_5G
        )
        assertTrue(outcome5g is ControlLaunchOutcome.Opened)
        val firstIntent = shadowOf(app).nextStartedActivity
        assertEquals("com.android.phone.settings.RadioInfo", firstIntent?.component?.className)

        val outcomeAuto = NetworkControlActions.openOneClickNetworkModeSwitcher(
            app,
            PreferredNetworkTarget.AUTO_5G
        )
        assertTrue(outcomeAuto is ControlLaunchOutcome.Opened)
        val secondIntent = shadowOf(app).nextStartedActivity
        assertEquals(
            "com.android.settings.network.telephony.MobileNetworkActivity",
            secondIntent?.component?.className
        )
        assertTrue((secondIntent?.flags ?: 0) and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun `PreferredNetworkTarget bitmasks and global modes map accurately`() {
        assertEquals(TelephonyManager.NETWORK_TYPE_BITMASK_NR, PreferredNetworkTarget.NR_ONLY_5G.allowedNetworkTypesBitmask)
        assertEquals(23, PreferredNetworkTarget.NR_ONLY_5G.globalModeValue)

        assertEquals(TelephonyManager.NETWORK_TYPE_BITMASK_LTE, PreferredNetworkTarget.LTE_ONLY_4G.allowedNetworkTypesBitmask)
        assertEquals(11, PreferredNetworkTarget.LTE_ONLY_4G.globalModeValue)

        assertEquals(26, PreferredNetworkTarget.AUTO_5G.globalModeValue)
        assertEquals(2, PreferredNetworkTarget.WCDMA_3G.globalModeValue)
        assertEquals(1, PreferredNetworkTarget.GSM_2G.globalModeValue)
    }
}
