package com.anisync.android.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ClockFormatTest {

    @Test
    fun `clip lengths round to the nearest second and never read 0 00`() {
        assertEquals("0:01", formatClipLength(300L, Locale.US))
        assertEquals("0:14", formatClipLength(14_200L, Locale.US))
        assertEquals("0:15", formatClipLength(14_700L, Locale.US))
    }

    @Test
    fun `clip lengths show minutes and hours`() {
        assertEquals("1:05", formatClipLength(65_000L, Locale.US))
        assertEquals("1:02:09", formatClipLength((3600 + 120 + 9) * 1000L, Locale.US))
    }

    @Test
    fun `a clock reading counts whole seconds and treats an unknown time as zero`() {
        assertEquals("0:59", formatClock(59L, Locale.US))
        assertEquals("10:00", formatClock(600L, Locale.US))
        assertEquals("1:00:00", formatClock(3600L, Locale.US))
        assertEquals("0:00", formatClock(-1L, Locale.US))
    }
}
