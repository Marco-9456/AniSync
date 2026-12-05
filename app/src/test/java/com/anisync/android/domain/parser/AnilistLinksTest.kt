package com.anisync.android.domain.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnilistLinksTest {

    private fun link(type: String, id: Int, slug: String? = null) =
        RichTextBlock.AnilistLink(type, id, "https://anilist.co/$type/$id", slug)

    private fun text(value: String) = RichTextBlock.Text(listOf(RichTextInline.Text(value)))

    @Test
    fun `a body with no link has nothing to look up`() {
        assertTrue(collectAnilistLinks(listOf(text("Just a thought"))).isEmpty())
    }

    @Test
    fun `links come back in reading order`() {
        val blocks = listOf(link("anime", 1), text("then"), link("character", 7), link("staff", 3))

        assertEquals(
            listOf(LinkPreviewKey("anime", 1), LinkPreviewKey("character", 7), LinkPreviewKey("staff", 3)),
            collectAnilistLinks(blocks).map { it.previewKey }
        )
    }

    @Test
    fun `links inside spoilers, quotes, lists and tables are found`() {
        val blocks = listOf(
            RichTextBlock.Spoiler(children = listOf(link("anime", 1))),
            RichTextBlock.Blockquote(children = listOf(link("manga", 2))),
            RichTextBlock.ListBlock(items = listOf(ListItem(children = listOf(link("anime", 3)), bullet = null))),
            RichTextBlock.Table(
                rows = listOf(
                    TableRow(listOf(TableCell(children = listOf(link("staff", 4)), isHeader = false)))
                )
            )
        )

        assertEquals(
            listOf(1, 2, 3, 4),
            collectAnilistLinks(blocks).map { it.id }
        )
    }

    @Test
    fun `links in an inline group are found and the other blocks in it are not`() {
        val blocks = listOf(
            RichTextBlock.InlineGroup(children = listOf(link("anime", 5), text("between"), link("anime", 6)))
        )

        assertEquals(listOf(5, 6), collectAnilistLinks(blocks).map { it.id })
    }

    @Test
    fun `a pasted address in a sentence is a link the parser hands back`() = runBlocking {
        val parsed = RichTextParser.parse("Watching https://anilist.co/anime/16498/attack-on-titan tonight")

        assertEquals(
            listOf(LinkPreviewKey("anime", 16498)),
            collectAnilistLinks(parsed.blocks).map { it.previewKey }
        )
    }
}
