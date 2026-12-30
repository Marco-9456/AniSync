package com.anisync.android.domain.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** List entry notes reach the app as the markdown their owner typed, never as AniList HTML. */
class NoteMarkdownTest {

    private val review = "~~~\n\n\n<a> \n\n#**Parting Thoughts ** </a>\n\nNah, I'm out.\n\n" +
        "Sato-san is boring.\n\nyoutube(https://youtu.be/d2POvtP5sgA)\n\n\n\n~~~"

    private fun excerpt(note: String) = RichTextPlainText.markdownExcerpt(note)

    @Test
    fun `a formatted note previews as its words`() {
        assertEquals("Parting Thoughts Nah, I'm out. Sato-san is boring.", excerpt(review))
        assertEquals("Best girl and my review", excerpt("> *Best* __girl__ and [my review](https://anilist.co/review/1)"))
    }

    @Test
    fun `a plain note previews as it was written`() {
        val note = "Watched with Lena <3, 3 * 4 = 12, see my_old_list, #1 this year"
        assertEquals(note, excerpt(note))
        assertEquals("Ep 1 good Ep 2 better", excerpt("Ep 1 good\nEp 2 better"))
    }

    @Test
    fun `a spoiler or an image alone previews as nothing`() {
        assertEquals("", excerpt("~!he dies!~"))
        assertEquals("", excerpt("img220(https://example.com/a.webp)"))
    }

    @Test
    fun `a formatted note renders its heading and its video`() = runBlocking {
        val blocks = RichTextParser.parse(review).blocks
        assertEquals(RichTextTextKind.Heading1, (blocks.first() as RichTextBlock.Text).kind)
        assertTrue(blocks.last() is RichTextBlock.YouTube)
    }

    @Test
    fun `a plain note keeps its line breaks`() = runBlocking {
        val first = RichTextParser.parse("Ep 1 good\nEp 2 better\n\nEp 3 best").blocks.first() as RichTextBlock.Text
        assertEquals(listOf(RichTextInline.Text("Ep 1 good\nEp 2 better")), first.inlines)
    }
}
