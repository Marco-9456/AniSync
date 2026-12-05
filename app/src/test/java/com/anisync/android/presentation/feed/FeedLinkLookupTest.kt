package com.anisync.android.presentation.feed

import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.LinkPreviewProvider
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.RichTextBlock
import com.anisync.android.domain.parser.RichTextParser
import com.anisync.android.presentation.components.LinkPreviewMemory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedLinkLookupTest {

    private class Provider(private val fail: Boolean = false) : LinkPreviewProvider {
        val asked = mutableListOf<List<LinkPreviewKey>>()

        override suspend fun getPreviews(links: List<RichTextBlock.AnilistLink>): Map<LinkPreviewKey, LinkPreview> {
            asked += links.map { it.previewKey }
            if (fail) error("offline")
            return links.associate { it.previewKey to LinkPreview(title = "Title ${it.id}", imageUrl = null) }
        }
    }

    private fun post(id: Int, text: String?, type: ActivityType = ActivityType.TEXT) =
        UserActivity(id = id, type = type, text = text, timestamp = 1_000L + id)

    private fun anime(id: Int) = "https://anilist.co/anime/$id/title-$id"

    private fun lookup(provider: LinkPreviewProvider, memory: LinkPreviewMemory) =
        FeedLinkLookup(provider, memory, parse = { RichTextParser.parse(it) })

    @Test
    fun `a page asks for the links of all its posts in one call`() = runBlocking {
        val provider = Provider()
        val memory = LinkPreviewMemory()

        lookup(provider, memory).lookUp(
            listOf(
                post(1, "Watching ${anime(10)}"),
                post(2, "No link here"),
                post(3, "Both ${anime(11)} and https://anilist.co/character/5/someone")
            )
        )

        assertEquals(
            listOf(listOf(LinkPreviewKey("anime", 10), LinkPreviewKey("anime", 11), LinkPreviewKey("character", 5))),
            provider.asked
        )
        assertEquals("Title 10", memory.get(LinkPreviewKey("anime", 10))?.title)
        assertEquals("Title 5", memory.get(LinkPreviewKey("character", 5))?.title)
    }

    @Test
    fun `a link two posts share is asked for once`() = runBlocking {
        val provider = Provider()

        lookup(provider, LinkPreviewMemory()).lookUp(
            listOf(post(1, "First ${anime(10)}"), post(2, "Second ${anime(10)}"))
        )

        assertEquals(listOf(listOf(LinkPreviewKey("anime", 10))), provider.asked)
    }

    @Test
    fun `links that are already in memory are left out`() = runBlocking {
        val provider = Provider()
        val memory = LinkPreviewMemory()
        memory.putAll(mapOf(LinkPreviewKey("anime", 10) to LinkPreview(title = "Known", imageUrl = null)))

        lookup(provider, memory).lookUp(listOf(post(1, "${anime(10)} and ${anime(11)}")))

        assertEquals(listOf(listOf(LinkPreviewKey("anime", 11))), provider.asked)
        assertEquals("Known", memory.get(LinkPreviewKey("anime", 10))?.title)
    }

    @Test
    fun `a page with nothing to look up sends nothing`() = runBlocking {
        val provider = Provider()

        lookup(provider, LinkPreviewMemory()).lookUp(
            listOf(
                post(1, "Plain words"),
                post(2, null),
                post(3, "   "),
                post(4, null, ActivityType.MEDIA_LIST)
            )
        )

        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `a list update is not read for links even when it carries text`() = runBlocking {
        val provider = Provider()

        lookup(provider, LinkPreviewMemory()).lookUp(listOf(post(1, anime(10), ActivityType.MEDIA_LIST)))

        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `a message counts as a post`() = runBlocking {
        val provider = Provider()

        lookup(provider, LinkPreviewMemory()).lookUp(listOf(post(1, anime(10), ActivityType.MESSAGE)))

        assertEquals(listOf(listOf(LinkPreviewKey("anime", 10))), provider.asked)
    }

    @Test
    fun `a lookup that fails leaves the posts to ask for themselves`() = runBlocking {
        val provider = Provider(fail = true)
        val memory = LinkPreviewMemory()

        lookup(provider, memory).lookUp(listOf(post(1, anime(10))))

        assertEquals(1, provider.asked.size)
        assertNull(memory.get(LinkPreviewKey("anime", 10)))
    }
}
