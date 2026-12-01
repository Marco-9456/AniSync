package com.anisync.android.domain.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The HTML AniList sends for `htmlVersion: 2`, taken from live responses. */
class RichTextVersion2Test {

    private fun parse(html: String): List<RichTextBlock> = runBlocking { RichTextParser.parse(html).blocks }

    @Test
    fun `an inline spoiler keeps its label and drops the default one`() {
        val blocks = parse(
            "<p>Inline <span class=\"markdown-spoiler\" data-label=\"Spoiler\"><span>hidden text</span></span> " +
                "and <span class=\"markdown-spoiler\" data-label=\"Ending\"><span>Bobby dies</span></span> here.</p>",
        )

        val spoilers = (blocks.single() as RichTextBlock.Text).inlines.filterIsInstance<RichTextInline.Spoiler>()
        assertEquals(2, spoilers.size)
        assertNull(spoilers[0].label)
        assertEquals("Ending", spoilers[1].label)
    }

    @Test
    fun `a block spoiler wraps its paragraphs`() {
        val blocks = parse(
            "<div class=\"markdown-spoiler\" data-label=\"Big Label\"><div><p>Block spoiler line one</p>\n" +
                "<p>Block paragraph two with <strong>bold</strong></p></div></div>",
        )

        val spoiler = blocks.single() as RichTextBlock.Spoiler
        assertEquals("Big Label", spoiler.label)
        assertEquals(2, spoiler.children.size)
    }

    @Test
    fun `a youtube embed carries only the video id`() {
        val blocks = parse("<div class=\"youtube\" id=\"dQw4w9WgXcQ\"></div>")

        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", (blocks.single() as RichTextBlock.YouTube).videoIdOrUrl)
    }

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
