package com.anisync.android.presentation.components.richtext

import org.junit.Assert.assertEquals
import org.junit.Test

class PastedUrlsTest {

    @Test
    fun `a native title in a link reads as itself`() {
        // The example in AniList's changelog of 29/11/2026.
        assertEquals(
            "https://anilist.co/anime/440/少女革命ウテナ/",
            PastedUrls.decode("https://anilist.co/anime/440/%E5%B0%91%E5%A5%B3%E9%9D%A9%E5%91%BD%E3%82%A6%E3%83%86%E3%83%8A/"),
        )
    }

    @Test
    fun `ascii escapes and broken sequences stay as they are`() {
        assertEquals("https://example.com/a%20b", PastedUrls.decode("https://example.com/a%20b"))
        assertEquals("https://example.com/%E5%B0", PastedUrls.decode("https://example.com/%E5%B0"))
    }

    @Test
    fun `an invisible character stays encoded`() {
        assertEquals("https://example.com/a%E2%80%8Bb", PastedUrls.decode("https://example.com/a%E2%80%8Bb"))
    }

    @Test
    fun `code and videos are left alone`() {
        val code = "`https://anilist.co/anime/440/%E5%B0%91`"
        assertEquals(code, PastedUrls.decode(code))
        assertEquals(
            "https://files.catbox.moe/%E5%B0%91.webm",
            PastedUrls.decodePaste("webm(", "https://files.catbox.moe/%E5%B0%91.webm"),
        )
        assertEquals(
            "https://anilist.co/anime/440/%E5%B0%91",
            PastedUrls.decodePaste("```\n", "https://anilist.co/anime/440/%E5%B0%91"),
        )
    }

    @Test
    fun `only the link inside the pasted text changes`() {
        assertEquals(
            "see https://anilist.co/anime/440/少女 now",
            PastedUrls.decodePaste("", "see https://anilist.co/anime/440/%E5%B0%91%E5%A5%B3 now"),
        )
    }
}
