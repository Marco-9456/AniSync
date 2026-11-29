package com.anisync.android.presentation.navigation

import com.anisync.android.presentation.util.TransitionKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MorphsTest {

    private var clock = 10_000L

    @Before
    fun useFakeClock() {
        Morphs.now = { clock }
        Morphs.clear()
    }

    @After
    fun restoreClock() {
        Morphs.now = { System.nanoTime() / 1_000_000 }
        Morphs.clear()
    }

    @Test
    fun `the page a card offered takes its source once`() {
        Morphs.offer(Morphs.CHARACTER, 40, Morphs.SEARCH)

        assertEquals(Morphs.SEARCH, Morphs.take(Morphs.CHARACTER, 40))
        assertNull(Morphs.take(Morphs.CHARACTER, 40))
    }

    @Test
    fun `another page takes nothing and drops the offer`() {
        Morphs.offer(Morphs.CHARACTER, 40, Morphs.SEARCH)

        assertNull(Morphs.take(Morphs.STAFF, 40))
        assertNull(Morphs.take(Morphs.CHARACTER, 40))
    }

    @Test
    fun `an offer a navigation did not take in time is not used later`() {
        Morphs.offer(Morphs.USER, "Marco9455", Morphs.SEARCH)
        clock += 1_000L

        assertNull(Morphs.take(Morphs.USER, "Marco9455"))
    }

    @Test
    fun `a claimed route carries the source its own card offered`() {
        Morphs.offer(Morphs.CHARACTER, 40, Morphs.SEARCH)

        assertEquals(CharacterDetails(40, from = Morphs.SEARCH), Morphs.claim(CharacterDetails(40)))
    }

    @Test
    fun `a claimed route for another page stays without a source`() {
        Morphs.offer(Morphs.STAFF, 40, Morphs.SEARCH)

        assertEquals(CharacterDetails(40), Morphs.claim(CharacterDetails(40)))
    }

    @Test
    fun `a claimed title keeps its own source when no card offered one`() {
        assertEquals(MediaDetails(21, "staff"), Morphs.claim(MediaDetails(21, "staff")))

        Morphs.offer(Morphs.TITLE, 21, Morphs.STAFF_CREDITS)
        assertEquals(MediaDetails(21, Morphs.STAFF_CREDITS), Morphs.claim(MediaDetails(21, "staff")))
    }

    @Test
    fun `clear drops a pending offer`() {
        Morphs.offer(Morphs.THREAD, 5, "forum")

        Morphs.clear()

        assertNull(Morphs.take(Morphs.THREAD, 5))
    }

    @Test
    fun `only title sources whose cards carry the container key morph a title`() {
        assertNotNull(Morphs.titleKey(TransitionKeys.LIBRARY, 21))
        assertNotNull(Morphs.titleKey(TransitionKeys.DISCOVER_SPOTLIGHT, 21))
        assertNull(Morphs.titleKey("link", 21))
        assertNull(Morphs.titleKey(Morphs.INLINE_LINK, 21))
        assertNull(Morphs.titleKey(null, 21))
    }

    @Test
    fun `inline link card sources are unique and morph title routes when offered`() {
        val first = Morphs.nextInlineSource()
        val second = Morphs.nextInlineSource()

        assertNotNull(Morphs.titleKey(first, 21))
        assertNotNull(Morphs.titleKey(second, 21))
        assert(first != second)

        Morphs.offer(Morphs.TITLE, 21, first)
        assertEquals(MediaDetails(21, first), Morphs.claim(MediaDetails(21, "link")))
        assertEquals(MediaDetails(21, "link"), Morphs.claim(MediaDetails(21, "link")))
    }

    @Test
    fun `a page opened without a source has no key`() {
        assertNull(Morphs.pageKey(null, Morphs.REVIEW, 7))
        assertEquals("discover_review_container_7", Morphs.pageKey("discover", Morphs.REVIEW, 7))
    }
}

class EntryMorphKeysTest {

    @Test
    fun `an entry's key is decoded once`() {
        val keys = EntryMorphKeys()
        var decoded = 0

        repeat(3) { keys.keyFor("entry") { decoded++; "library_container_21" } }

        assertEquals(1, decoded)
        assertEquals("library_container_21", keys.keyFor("entry") { "other" })
    }

    @Test
    fun `an entry without a key is remembered too`() {
        val keys = EntryMorphKeys()
        var decoded = 0

        repeat(2) { keys.keyFor("link") { decoded++; null } }

        assertEquals(1, decoded)
    }

    @Test
    fun `old entries make room for new ones`() {
        val keys = EntryMorphKeys(capacity = 2)
        keys.keyFor("a") { "a" }
        keys.keyFor("b") { "b" }
        keys.keyFor("c") { "c" }

        assertEquals("again", keys.keyFor("a") { "again" })
    }
}
