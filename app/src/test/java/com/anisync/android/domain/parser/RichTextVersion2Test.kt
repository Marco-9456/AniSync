package com.anisync.android.domain.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun `an anchor with no href is dead even with target and rel`() {
        val blocks = parse(
            "<center>***isekai <a target=\"_blank\" rel=\"noopener noreferrer\">♡</a> shoujosei***</center>",
        )

        val text = blocks.single() as RichTextBlock.Text
        assertTrue(text.inlines.single() is RichTextInline.BoldItalic)
    }

    @Test
    fun `an escaped quote marker inside an html block still quotes`() {
        val blocks = parse(
            "<center>Badges\n\n&gt; <img width=\"160\" src=\"https://imgur.com/a.png\">\nOfficial Art\n</center>",
        )

        assertTrue(blocks.any { it is RichTextBlock.Blockquote })
    }

    @Test
    fun `a webm AniList left as its placeholder still plays`() {
        val blocks = parse("<center>webmv(`ttps://files.catbox.moe/1sfnru.mp4`)</center>")

        assertEquals("https://files.catbox.moe/1sfnru.mp4", (blocks.single() as RichTextBlock.Video).url)
    }
}
