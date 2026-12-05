package com.anisync.android.presentation.components

import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.RichTextBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkPreviewMemoryTest {

    private fun key(id: Int) = LinkPreviewKey("anime", id)

    private fun link(id: Int) = RichTextBlock.AnilistLink("anime", id, "https://anilist.co/anime/$id")

    private fun preview(id: Int) = LinkPreview(title = "Title $id", imageUrl = null)

    @Test
    fun `an answer is kept and read back`() {
        val memory = LinkPreviewMemory()

        memory.putAll(mapOf(key(1) to preview(1)))

        assertEquals(preview(1), memory.get(key(1)))
        assertNull(memory.get(key(2)))
    }

    @Test
    fun `missing keeps the links nothing has resolved, in their order`() {
        val memory = LinkPreviewMemory()
        memory.putAll(mapOf(key(2) to preview(2)))

        assertEquals(listOf(1, 3), memory.missing(listOf(link(1), link(2), link(3))).map { it.id })
    }

    @Test
    fun `the answer used longest ago goes first once the memory is full`() {
        val memory = LinkPreviewMemory(capacity = 3)
        memory.putAll(mapOf(key(1) to preview(1), key(2) to preview(2), key(3) to preview(3)))
        memory.get(key(1))

        memory.putAll(mapOf(key(4) to preview(4)))

        assertEquals(preview(1), memory.get(key(1)))
        assertNull(memory.get(key(2)))
        assertEquals(preview(3), memory.get(key(3)))
        assertEquals(preview(4), memory.get(key(4)))
    }
}
