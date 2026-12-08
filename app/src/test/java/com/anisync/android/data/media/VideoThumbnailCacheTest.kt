package com.anisync.android.data.media

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoThumbnailCacheTest {

    @Test
    fun `formatVideoDuration rounds short clips cleanly`() {
        assertEquals("0:01", formatVideoDuration(300L))
        assertEquals("0:14", formatVideoDuration(14_200L))
        assertEquals("0:15", formatVideoDuration(14_700L))
    }

    @Test
    fun `formatVideoDuration formats minutes and hours`() {
        assertEquals("1:05", formatVideoDuration(65_000L))
        assertEquals("1:02:09", formatVideoDuration((3600 + 120 + 9) * 1000L))
    }
}
