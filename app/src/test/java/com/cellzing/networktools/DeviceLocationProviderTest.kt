package com.cellzing.networktools

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.cellzing.networktools.data.network.DeviceLocationProvider
import com.google.android.gms.location.Priority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceLocationProviderTest {

    @Test
    fun `resolveFusedPriority chooses high accuracy only with fine permission and normal power`() {
        assertEquals(
            Priority.PRIORITY_HIGH_ACCURACY,
            DeviceLocationProvider.resolveFusedPriority(hasFine = true, lowPower = false)
        )
        assertEquals(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            DeviceLocationProvider.resolveFusedPriority(hasFine = true, lowPower = true)
        )
        assertEquals(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            DeviceLocationProvider.resolveFusedPriority(hasFine = false, lowPower = false)
        )
        assertEquals(
            Priority.PRIORITY_LOW_POWER,
            DeviceLocationProvider.resolveFusedPriority(hasFine = false, lowPower = true)
        )
    }

    @Test
    fun `permission checks reflect granted coarse and fine permissions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)
        val provider = DeviceLocationProvider(app)

        assertFalse(provider.hasFineLocationPermission())
        assertFalse(provider.hasCoarseLocationPermission())
        assertFalse(provider.hasAnyLocationPermission())

        provider.startOrRefresh()
        assertNull(provider.location.value)

        shadowApp.grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(provider.hasCoarseLocationPermission())
        assertFalse(provider.hasFineLocationPermission())
        assertTrue(provider.hasAnyLocationPermission())

        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(provider.hasFineLocationPermission())
        assertTrue(provider.hasAnyLocationPermission())

        provider.startOrRefresh()
        provider.setLowPowerMode(true)
        provider.stop()
    }
}
