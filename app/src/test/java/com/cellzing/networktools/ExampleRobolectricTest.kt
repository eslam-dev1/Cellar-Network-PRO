package com.cellzing.networktools

import android.content.Context
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        assertEquals("CellZing", appName)
        assertEquals("التحكم", control)
        assertEquals(View.LAYOUT_DIRECTION_RTL, context.resources.configuration.layoutDirection)
    }

    @Test
    @Config(qualifiers = "en")
    fun `read english strings from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val control = context.getString(R.string.nav_control)
        val bandLock = context.getString(R.string.band_locking_title)
        val simComp = context.getString(R.string.sim_comparison_title)
        assertEquals("CellZing", appName)
        assertEquals("Control", control)
        assertEquals("Band Locking", bandLock)
        assertEquals("Dual-SIM Comparison", simComp)
        assertEquals(View.LAYOUT_DIRECTION_LTR, context.resources.configuration.layoutDirection)
    }

    @Test
    @Config(qualifiers = "zh")
    fun `read chinese strings from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CellZing", context.getString(R.string.app_name))
        assertEquals("控制", context.getString(R.string.nav_control))
    }

    @Test
    @Config(qualifiers = "ru")
    fun `read russian strings from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CellZing", context.getString(R.string.app_name))
        assertEquals("Пульт", context.getString(R.string.nav_control))
    }

    @Test
    fun `launch MainActivity and verify AppCompatDelegate locale switching for all 4 languages`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
                assertNotNull(activity.activityResultRegistry)
                assertTrue(activity is AppCompatActivity)

                for (lang in listOf("en", "ar", "zh", "ru")) {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
                    assertEquals(lang, AppCompatDelegate.getApplicationLocales().toLanguageTags())
                }
            }
        }
    }
}
