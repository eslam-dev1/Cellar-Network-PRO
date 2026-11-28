package com.example

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    @Config(qualifiers = "ar")
    fun `read arabic strings from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val control = context.getString(R.string.nav_control)
        assertEquals("تحكم الشبكة", appName)
        assertEquals("التحكم", control)
    }

    @Test
    @Config(qualifiers = "en")
    fun `read english strings from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val control = context.getString(R.string.nav_control)
        val bandLock = context.getString(R.string.band_locking_title)
        val simComp = context.getString(R.string.sim_comparison_title)
        assertEquals("NetControl", appName)
        assertEquals("Control", control)
        assertEquals("Band Locking", bandLock)
        assertEquals("Dual-SIM Comparison", simComp)
    }

    @Test
    fun `launch MainActivity with Compose tree without missing ActivityResultRegistryOwner crash`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
                assertNotNull(activity.activityResultRegistry)
            }
        }
    }
}
