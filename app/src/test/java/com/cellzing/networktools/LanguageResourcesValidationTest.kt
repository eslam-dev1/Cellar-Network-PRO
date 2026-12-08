package com.cellzing.networktools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LanguageResourcesValidationTest {

    private val supportedLocales = listOf("values", "values-ar", "values-en", "values-ru", "values-zh")

    @Test
    fun `all language string files exist and have non-empty valid XML`() {
        val resDir = File("src/main/res").takeIf { it.exists() } ?: File("app/src/main/res")
        assertTrue("Resource directory must exist", resDir.exists())

        val keySets = mutableMapOf<String, Set<String>>()

        for (dirName in supportedLocales) {
            val stringsFile = File(resDir, "$dirName/strings.xml")
            assertTrue("strings.xml must exist in $dirName", stringsFile.exists())

            val db = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val doc = db.parse(stringsFile)
            val stringNodes = doc.getElementsByTagName("string")
            assertTrue("There must be string resources in $dirName", stringNodes.length > 0)

            val keys = mutableSetOf<String>()
            for (i in 0 until stringNodes.length) {
                val elem = stringNodes.item(i) as Element
                val key = elem.getAttribute("name")
                val text = elem.textContent
                assertFalse("String key cannot be empty in $dirName", key.isBlank())
                assertFalse("String value for key '$key' cannot be blank in $dirName", text.isBlank())
                keys.add(key)
            }
            keySets[dirName] = keys
        }

        val baseKeys = keySets["values"] ?: emptySet()
        assertTrue("Base values must have at least 35 keys", baseKeys.size >= 35)

        for (dirName in supportedLocales) {
            val currentKeys = keySets[dirName] ?: emptySet()
            val missing = baseKeys - currentKeys
            assertTrue("Language $dirName is missing keys: $missing", missing.isEmpty())
            val extra = currentKeys - baseKeys
            assertTrue("Language $dirName has unexpected extra keys: $extra", extra.isEmpty())
            assertEquals("Language $dirName key count must match base values", baseKeys.size, currentKeys.size)
        }
    }

    @Test
    fun `locales_config xml exists and declares all supported application locales`() {
        val resDir = File("src/main/res").takeIf { it.exists() } ?: File("app/src/main/res")
        val configFile = File(resDir, "xml/locales_config.xml")
        assertTrue("locales_config.xml must exist in res/xml", configFile.exists())

        val db = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val doc = db.parse(configFile)
        val localeNodes = doc.getElementsByTagName("locale")
        val declaredLocales = mutableSetOf<String>()
        for (i in 0 until localeNodes.length) {
            val elem = localeNodes.item(i) as Element
            declaredLocales.add(elem.getAttribute("android:name"))
        }

        assertTrue("Must declare Arabic", declaredLocales.contains("ar"))
        assertTrue("Must declare English", declaredLocales.contains("en"))
        assertTrue("Must declare Russian", declaredLocales.contains("ru"))
        assertTrue("Must declare Chinese", declaredLocales.contains("zh"))
    }
}
