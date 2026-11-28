package com.anisync.android.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Needs the device's ICU, which the JVM tests do not have. */
class PerLineHeightTest {

    @Test
    fun shippedLocalesInTallScriptsMeasureLineByLine() {
        // Persian names no script in its tag, so the likely subtags have to supply Arabic.
        for (tag in listOf("ar", "fa", "ta")) {
            assertTrue(tag, needsPerLineHeight(Locale.forLanguageTag(tag)))
        }
    }

    @Test
    fun otherShippedLocalesKeepTheAppFontsLineBox() {
        for (tag in listOf("en", "de", "es", "fr", "in", "it", "ja", "pl", "pt-BR", "ru", "zh-CN", "zh-TW")) {
            assertFalse(tag, needsPerLineHeight(Locale.forLanguageTag(tag)))
        }
    }

    @Test
    fun anExplicitScriptWins() {
        assertTrue(needsPerLineHeight(Locale.forLanguageTag("pa-Guru")))
        assertFalse(needsPerLineHeight(Locale.forLanguageTag("sr-Latn")))
    }
}
