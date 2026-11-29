package com.anisync.android.presentation.util

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowSizeTest {

    @Test
    fun `widthClassFor maps all five Material 3 width breakpoints`() {
        assertEquals(WidthSizeClass.COMPACT, widthClassFor(360.dp))
        assertEquals(WidthSizeClass.COMPACT, widthClassFor(599.dp))
        assertEquals(WidthSizeClass.MEDIUM, widthClassFor(600.dp))
        assertEquals(WidthSizeClass.MEDIUM, widthClassFor(839.dp))
        assertEquals(WidthSizeClass.EXPANDED, widthClassFor(840.dp))
        assertEquals(WidthSizeClass.EXPANDED, widthClassFor(1199.dp))
        assertEquals(WidthSizeClass.LARGE, widthClassFor(1200.dp))
        assertEquals(WidthSizeClass.LARGE, widthClassFor(1599.dp))
        assertEquals(WidthSizeClass.EXTRA_LARGE, widthClassFor(1600.dp))
        assertEquals(WidthSizeClass.EXTRA_LARGE, widthClassFor(1707.dp))
    }

    @Test
    fun `paneCountFor enables two panes from expanded and three on extra-large unless height is compact`() {
        assertEquals(1, paneCountFor(WidthSizeClass.COMPACT, isCompactHeight = false))
        assertEquals(1, paneCountFor(WidthSizeClass.MEDIUM, isCompactHeight = false))
        assertEquals(2, paneCountFor(WidthSizeClass.EXPANDED, isCompactHeight = false))
        assertEquals(2, paneCountFor(WidthSizeClass.LARGE, isCompactHeight = false))
        assertEquals(3, paneCountFor(WidthSizeClass.EXTRA_LARGE, isCompactHeight = false))

        assertEquals(1, paneCountFor(WidthSizeClass.EXPANDED, isCompactHeight = true))
        assertEquals(1, paneCountFor(WidthSizeClass.LARGE, isCompactHeight = true))
        assertEquals(1, paneCountFor(WidthSizeClass.EXTRA_LARGE, isCompactHeight = true))
    }

    @Test
    fun `forContainerWidth marks container pane-scoped and never splits into nested panes`() {
        val window = AdaptiveInfo(
            widthClass = WidthSizeClass.EXTRA_LARGE,
            paneCount = 3,
            contentMaxWidth = 1040.dp,
            pagePadding = 24.dp,
            isTabletDevice = true,
        )
        assertTrue(window.supportsTwoPane)
        assertTrue(window.supportsThreePane)
        assertTrue(window.isExtraLarge)

        val scoped = window.forContainerWidth(900.dp)
        assertEquals(WidthSizeClass.EXPANDED, scoped.widthClass)
        assertEquals(1, scoped.paneCount)
        assertTrue(scoped.isPaneScoped)
        assertFalse(scoped.supportsTwoPane)
        assertFalse(scoped.supportsThreePane)
    }
}
