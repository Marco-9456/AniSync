package com.anisync.android.presentation.util

import com.anisync.android.presentation.details.blankMediaDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageMemoryTest {

    @Test
    fun `a page is only handed back to the account that kept it`() {
        val memory = PageMemory<Int, String>(capacity = 4)
        memory.put(ownerId = 1, key = 21, page = "one piece")

        assertEquals("one piece", memory.get(ownerId = 1, key = 21))
        assertNull(memory.get(ownerId = 2, key = 21))
    }

    @Test
    fun `another account's copy replaces the page under the same key`() {
        val memory = PageMemory<Int, String>(capacity = 4)
        memory.put(ownerId = 1, key = 21, page = "first")
        memory.put(ownerId = 2, key = 21, page = "second")

        assertNull(memory.get(ownerId = 1, key = 21))
        assertEquals("second", memory.get(ownerId = 2, key = 21))
    }

    @Test
    fun `an update only rewrites the page its own account kept`() {
        val memory = PageMemory<Int, String>(capacity = 4)
        memory.put(ownerId = 1, key = 21, page = "page")

        memory.update(ownerId = 2, key = 21) { "$it, favourite" }
        assertEquals("page", memory.get(ownerId = 1, key = 21))

        memory.update(ownerId = 1, key = 21) { "$it, favourite" }
        assertEquals("page, favourite", memory.get(ownerId = 1, key = 21))
    }

    @Test
    fun `an update of a page nobody kept keeps nothing`() {
        val memory = PageMemory<Int, String>(capacity = 4)

        memory.update(ownerId = 1, key = 21) { "made up" }

        assertNull(memory.get(ownerId = 1, key = 21))
    }

    @Test
    fun `forgetting an account leaves the others' pages`() {
        val memory = PageMemory<Int, String>(capacity = 4)
        memory.put(ownerId = 1, key = 21, page = "mine")
        memory.put(ownerId = 2, key = 22, page = "theirs")

        memory.forget(ownerId = 1)

        assertNull(memory.get(ownerId = 1, key = 21))
        assertEquals("theirs", memory.get(ownerId = 2, key = 22))
    }

    @Test
    fun `the page opened longest ago goes first`() {
        val memory = PageMemory<Int, String>(capacity = 2)
        memory.put(ownerId = 1, key = 1, page = "a")
        memory.put(ownerId = 1, key = 2, page = "b")
        // Opening a again makes b the oldest.
        memory.get(ownerId = 1, key = 1)

        memory.put(ownerId = 1, key = 3, page = "c")

        assertEquals("a", memory.get(ownerId = 1, key = 1))
        assertNull(memory.get(ownerId = 1, key = 2))
        assertEquals("c", memory.get(ownerId = 1, key = 3))
    }

    @Test
    fun `recent pages forget an account and keep the others' title pages`() {
        val pages = RecentPages()
        pages.media.put(ownerId = 1, key = 21, page = blankMediaDetails(21))
        pages.media.put(ownerId = 2, key = 22, page = blankMediaDetails(22))

        pages.forget(ownerId = 1)

        assertNull(pages.media.get(ownerId = 1, key = 21))
        assertEquals(blankMediaDetails(22), pages.media.get(ownerId = 2, key = 22))
    }
}
