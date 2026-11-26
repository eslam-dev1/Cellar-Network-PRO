package com.example

import android.content.Context
import android.content.res.Configuration
import android.view.View
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.mapSpeedToGaugeFraction
import com.example.ui.i18n.AppStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ar")
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("تحكم الشبكة", appName)
  }

  @Test
  fun `switching locale updates configuration strings and layout direction`() {
    val baseContext = ApplicationProvider.getApplicationContext<Context>()

    fun localizedContext(lang: String): Context {
      val locale = Locale.forLanguageTag(lang)
      val config = Configuration(baseContext.resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
      }
      return baseContext.createConfigurationContext(config)
    }

    val arCtx = localizedContext("ar")
    val enCtx = localizedContext("en")
    val zhCtx = localizedContext("zh")
    val ruCtx = localizedContext("ru")
    val hiCtx = localizedContext("hi")
    val esCtx = localizedContext("es")
    val trCtx = localizedContext("tr")
    val frCtx = localizedContext("fr")

    assertEquals("التحكم", arCtx.getString(R.string.nav_control))
    assertEquals("Control", enCtx.getString(R.string.nav_control))
    assertEquals("控制", zhCtx.getString(R.string.nav_control))
    assertEquals("Пульт", ruCtx.getString(R.string.nav_control))
    assertEquals("नियंत्रण", hiCtx.getString(R.string.nav_control))
    assertEquals("Control", esCtx.getString(R.string.nav_control))
    assertEquals("Kontrol", trCtx.getString(R.string.nav_control))
    assertEquals("Contrôle", frCtx.getString(R.string.nav_control))

    assertEquals("تفضيلات الأداة والأذونات", arCtx.getString(R.string.settings_title))
    assertEquals("App Preferences & Permissions", enCtx.getString(R.string.settings_title))
    assertEquals("应用偏好与权限", zhCtx.getString(R.string.settings_title))
    assertEquals("Настройки и разрешения", ruCtx.getString(R.string.settings_title))
    assertEquals("ऐप प्राथमिकताएँ और अनुमतियाँ", hiCtx.getString(R.string.settings_title))
    assertEquals("Preferencias y permisos", esCtx.getString(R.string.settings_title))
    assertEquals("Uygulama Tercihleri ve İzinler", trCtx.getString(R.string.settings_title))
    assertEquals("Préférences et autorisations", frCtx.getString(R.string.settings_title))

    assertEquals(View.LAYOUT_DIRECTION_RTL, arCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, enCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, zhCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, ruCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, hiCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, esCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, trCtx.resources.configuration.layoutDirection)
    assertEquals(View.LAYOUT_DIRECTION_LTR, frCtx.resources.configuration.layoutDirection)
  }

  @Test
  fun `app strings provide distinct translations across all supported languages`() {
    val ar = AppStrings.forLanguage("ar")
    val en = AppStrings.forLanguage("en")
    val zh = AppStrings.forLanguage("zh")
    val ru = AppStrings.forLanguage("ru")
    val hi = AppStrings.forLanguage("hi")
    val es = AppStrings.forLanguage("es")
    val tr = AppStrings.forLanguage("tr")
    val fr = AppStrings.forLanguage("fr")
    val all = listOf(ar, en, zh, ru, hi, es, tr, fr)

    assertEquals("hi", AppStrings.resolveLanguage("hi"))
    assertEquals("es", AppStrings.resolveLanguage("es"))
    assertEquals("tr", AppStrings.resolveLanguage("tr"))
    assertEquals("fr", AppStrings.resolveLanguage("fr"))

    assertEquals(8, all.map { it.langCode }.toSet().size)
    assertEquals(8, all.map { it.rechartsTitle }.toSet().size)
    assertEquals(8, all.map { it.aiCardTitle }.toSet().size)
    assertEquals(8, all.map { it.prefNetTitle }.toSet().size)
    assertEquals(8, all.map { it.settingsLanguageTitle }.toSet().size)
    assertEquals(8, all.map { it.liveDownloadGaugeTitle }.toSet().size)

    assertNotEquals(ar.disconnected, en.disconnected)
    assertNotEquals(ar.scanAction, en.scanAction)
    assertNotEquals(hi.disconnected, en.disconnected)
    assertNotEquals(es.disconnected, en.disconnected)
    assertNotEquals(tr.disconnected, en.disconnected)
    assertNotEquals(fr.disconnected, en.disconnected)

    val layoutDirFor: (String) -> LayoutDirection = { lang ->
      if (AppStrings.resolveLanguage(lang) == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    }
    assertEquals(LayoutDirection.Rtl, layoutDirFor("ar"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("en"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("zh"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("ru"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("hi"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("es"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("tr"))
    assertEquals(LayoutDirection.Ltr, layoutDirFor("fr"))
  }

  @Test
  fun `download gauge scale mapping maps anchor knots accurately`() {
    val knots = listOf(0.0, 1.0, 5.0, 15.0, 50.0, 150.0, 500.0)
    assertEquals(0f, mapSpeedToGaugeFraction(0.0, knots), 0.001f)
    assertEquals(1f / 6f, mapSpeedToGaugeFraction(1.0, knots), 0.001f)
    assertEquals(2f / 6f, mapSpeedToGaugeFraction(5.0, knots), 0.001f)
    assertEquals(3f / 6f, mapSpeedToGaugeFraction(15.0, knots), 0.001f)
    assertEquals(4f / 6f, mapSpeedToGaugeFraction(50.0, knots), 0.001f)
    assertEquals(5f / 6f, mapSpeedToGaugeFraction(150.0, knots), 0.001f)
    assertEquals(1f, mapSpeedToGaugeFraction(500.0, knots), 0.001f)
    assertEquals(1f, mapSpeedToGaugeFraction(1200.0, knots), 0.001f)
  }
}
