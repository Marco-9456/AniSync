package com.anisync.android.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchShortcutTest {

    private val shortcut = SearchShortcut()
    private val opened = mutableListOf<String>()

    @Test
    fun `nothing opens when no screen has a search`() {
        assertFalse(shortcut.open())
    }

    @Test
    fun `the screen that registered last opens its search`() {
        shortcut.register { opened += "library" }
        shortcut.register { opened += "title page" }

        assertTrue(shortcut.open())
        assertEquals(listOf("title page"), opened)
    }

    @Test
    fun `the screen under it takes over once the top one leaves`() {
        shortcut.register { opened += "library" }
        val top: () -> Unit = { opened += "title page" }
        shortcut.register(top)

        shortcut.unregister(top)
        shortcut.open()

        assertEquals(listOf("library"), opened)
    }
}
