package com.anisync.android.domain.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The HTML AniList sends for `htmlVersion: 2`, taken from live responses. */
class RichTextVersion2Test {

    private fun parse(html: String): List<RichTextBlock> = runBlocking { RichTextParser.parse(html).blocks }

    @Test
    fun `a heading whose text starts with a dash stays a heading`() {
        val blocks = parse("<center>\n<h1>- Anime Genre Tier List -</h1>\n</center>")

        val heading = blocks.single() as RichTextBlock.Text
        assertEquals(RichTextTextKind.Heading1, heading.kind)
        assertEquals("- Anime Genre Tier List -", (heading.inlines.single() as RichTextInline.Text).value)
    }
}
