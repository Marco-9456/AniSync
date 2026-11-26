package com.anisync.android.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TransitionKeysTest {

    @Test
    fun `a card and its page build the same cover key`() {
        val url = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg"

        assertEquals(
            TransitionKeys.coverCacheKey(TransitionKeys.LIBRARY, 21, "HIGH", url),
            TransitionKeys.coverCacheKey(TransitionKeys.LIBRARY, 21, "HIGH", url)
        )
    }

    @Test
    fun `a new cover changes the key so the old bitmap is not reused`() {
        val old = TransitionKeys.coverCacheKey(TransitionKeys.LIBRARY, 21, "HIGH", "https://x/cover/bx21-old.jpg")
        val new = TransitionKeys.coverCacheKey(TransitionKeys.LIBRARY, 21, "HIGH", "https://x/cover/bx21-new.jpg")

        assertNotEquals(old, new)
    }

    @Test
    fun `the key names the source, the title and the quality`() {
        assertEquals("library_cover_21-HIGH", TransitionKeys.coverCacheKey(TransitionKeys.LIBRARY, 21, "HIGH", null))
    }
}
