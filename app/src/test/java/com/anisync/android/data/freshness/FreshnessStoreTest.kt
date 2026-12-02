package com.anisync.android.data.freshness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

internal class InMemoryFreshness : FreshnessPersistence {
    private val values = mutableMapOf<String, Long>()
    override fun read(key: String) = values[key]
    override fun write(key: String, atMs: Long) { values[key] = atMs }
    override fun remove(key: String) { values.remove(key) }
    override fun removeWithPrefix(prefix: String) { values.keys.removeAll { it.startsWith(prefix) } }
}

internal class FreshnessWorld(var owner: Int = 1, var now: Long = 1_000_000L) {
    val persistence = InMemoryFreshness()
    val store = FreshnessStore(persistence, ownerId = { owner }, wallClock = { now })
}

class FreshnessStoreTest {

    @Test
    fun `a resource never fetched is not fresh and has no age`() {
        val w = FreshnessWorld()

        assertFalse(w.store.isFresh("library.ANIME", 15.minutes))
        assertNull(w.store.ageMs("library.ANIME"))
    }

    @Test
    fun `a resource is fresh inside its lifetime and stale at it`() {
        val w = FreshnessWorld()
        w.store.markFetched("library.ANIME")

        w.now += 15.minutes.inWholeMilliseconds - 1
        assertTrue(w.store.isFresh("library.ANIME", 15.minutes))

        w.now += 1
        assertFalse(w.store.isFresh("library.ANIME", 15.minutes))
    }

    @Test
    fun `the same resource is tracked separately for each account`() {
        val w = FreshnessWorld(owner = 1)
        w.store.markFetched("library.ANIME")

        w.owner = 2
        assertFalse(w.store.isFresh("library.ANIME", 15.minutes))

        w.owner = 1
        assertTrue(w.store.isFresh("library.ANIME", 15.minutes))
    }

    @Test
    fun `a fetch that ends after a switch marks the account it started under`() {
        val w = FreshnessWorld(owner = 1)
        val startedUnder = w.store.owner()
        w.owner = 2

        w.store.markFetched("library.ANIME", owner = startedUnder)

        assertFalse("the new account must not look fresh", w.store.isFresh("library.ANIME", 15.minutes))
        w.owner = 1
        assertTrue(w.store.isFresh("library.ANIME", 15.minutes))
    }

    @Test
    fun `a clock set back reads as never fetched`() {
        val w = FreshnessWorld()
        w.store.markFetched("airing")

        w.now -= 60_000

        assertNull(w.store.ageMs("airing"))
        assertFalse(w.store.isFresh("airing", 3.minutes))
    }

    @Test
    fun `forget makes one resource stale and leaves the others`() {
        val w = FreshnessWorld()
        w.store.markFetched("library.ANIME")
        w.store.markFetched("library.MANGA")

        w.store.forget("library.ANIME")

        assertFalse(w.store.isFresh("library.ANIME", 15.minutes))
        assertTrue(w.store.isFresh("library.MANGA", 15.minutes))
    }

    @Test
    fun `forgetting an owner drops all of its resources and none of another's`() {
        val w = FreshnessWorld(owner = 1)
        w.store.markFetched("library.ANIME")
        w.store.markFetched("airing")
        w.owner = 2
        w.store.markFetched("library.ANIME")

        w.store.forgetOwner(1)

        assertNull(w.store.ageMs("library.ANIME", owner = 1))
        assertNull(w.store.ageMs("airing", owner = 1))
        assertEquals(0L, w.store.ageMs("library.ANIME", owner = 2))
    }

    @Test
    fun `an account 1 prefix does not swallow account 10`() {
        val w = FreshnessWorld(owner = 10)
        w.store.markFetched("airing")

        w.store.forgetOwner(1)

        assertTrue(w.store.isFresh("airing", 3.minutes))
    }
}
