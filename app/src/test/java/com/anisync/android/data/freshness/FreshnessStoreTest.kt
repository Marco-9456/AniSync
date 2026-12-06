package com.anisync.android.data.freshness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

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
    fun `an answer from the network marks the resource`() {
        val w = FreshnessWorld()

        w.store.recordAnswer("people.7", fromCache = false)

        assertTrue(w.store.isFresh("people.7", 60.minutes))
    }

    @Test
    fun `an answer from the cache leaves the resource as it was`() {
        val w = FreshnessWorld()
        w.store.markFetched("people.7")
        w.now += 30.minutes.inWholeMilliseconds

        w.store.recordAnswer("people.7", fromCache = true)

        assertEquals(30.minutes.inWholeMilliseconds, w.store.ageMs("people.7"))
    }

    @Test
    fun `a cache answer never makes a resource that was never fetched look fresh`() {
        val w = FreshnessWorld()

        w.store.recordAnswer("stats.7", fromCache = true)

        assertNull(w.store.ageMs("stats.7"))
    }

    @Test
    fun `an answer that lands after a switch marks the account it was asked under`() {
        val w = FreshnessWorld(owner = 1)
        val askedUnder = w.store.owner()
        w.owner = 2

        w.store.recordAnswer("profile.7", fromCache = false, owner = askedUnder)

        assertFalse(w.store.isFresh("profile.7", 10.minutes))
        w.owner = 1
        assertTrue(w.store.isFresh("profile.7", 10.minutes))
    }

    @Test
    fun `the time a resource was fetched is reported per account`() {
        val w = FreshnessWorld(owner = 1)
        w.store.markFetched("library.ANIME")
        val fetched = w.now
        w.now += 5.minutes.inWholeMilliseconds

        assertEquals(fetched, w.store.fetchedAt("library.ANIME"))
        assertNull(w.store.fetchedAt("library.MANGA"))
        assertNull(w.store.fetchedAt("library.ANIME", owner = 2))
    }

    @Test
    fun `every write and every drop moves the version`() {
        val w = FreshnessWorld()
        val start = w.store.version.value

        w.store.markFetched("library.ANIME")
        val afterWrite = w.store.version.value
        w.store.forget("library.ANIME")
        val afterForget = w.store.version.value
        w.store.forgetOwner(1)
        w.store.forgetAll()

        assertTrue(afterWrite > start)
        assertTrue(afterForget > afterWrite)
        assertEquals(start + 4, w.store.version.value)
    }

    @Test
    fun `reading leaves the version alone`() {
        val w = FreshnessWorld()
        w.store.markFetched("airing")
        val before = w.store.version.value

        w.store.fetchedAt("airing")
        w.store.ageMs("airing")
        w.store.isFresh("airing", 3.minutes)

        assertEquals(before, w.store.version.value)
    }

    @Test
    fun `a clock set back hides the time a resource was fetched`() {
        val w = FreshnessWorld()
        w.store.markFetched("airing")

        w.now -= 60_000

        assertNull(w.store.fetchedAt("airing"))
    }

    @Test
    fun `an account 1 prefix does not swallow account 10`() {
        val w = FreshnessWorld(owner = 10)
        w.store.markFetched("airing")

        w.store.forgetOwner(1)

        assertTrue(w.store.isFresh("airing", 3.minutes))
    }

    @Test
    fun `forgetting a prefix makes every key under it stale and leaves the others`() {
        val w = FreshnessWorld()
        w.store.markFetched("character.1")
        w.store.markFetched("character.2")
        w.store.markFetched("staff.1")

        w.store.forgetPrefix("character.")

        assertFalse(w.store.isFresh("character.1", 15.minutes))
        assertFalse(w.store.isFresh("character.2", 15.minutes))
        assertTrue(w.store.isFresh("staff.1", 15.minutes))
    }

    @Test
    fun `forgetting a prefix touches only the account it names`() {
        val w = FreshnessWorld(owner = 1)
        w.store.markFetched("character.1")
        w.owner = 2
        w.store.markFetched("character.1")

        w.store.forgetPrefix("character.", owner = 1)

        assertTrue("the other account keeps its page", w.store.isFresh("character.1", 15.minutes))
        w.owner = 1
        assertFalse(w.store.isFresh("character.1", 15.minutes))
    }

    @Test
    fun `forgetting a prefix moves the version so a screen showing the age notices`() {
        val w = FreshnessWorld()
        val before = w.store.version.value

        w.store.forgetPrefix("character.")

        assertEquals(before + 1, w.store.version.value)
    }

    @Test
    fun `a list change drops the character, staff and studio pages of that account only`() {
        val w = FreshnessWorld(owner = 1)
        w.store.markFetched(FreshnessKey.character(5))
        w.store.markFetched(FreshnessKey.staff(6))
        w.store.markFetched(FreshnessKey.studio(7))
        w.store.markFetched(FreshnessKey.library(com.anisync.android.type.MediaType.ANIME))
        w.store.markFetched(FreshnessKey.profile(1))
        w.owner = 2
        w.store.markFetched(FreshnessKey.character(5))

        w.store.forgetEntityPages(owner = 1)

        w.owner = 1
        assertFalse(w.store.isFresh(FreshnessKey.character(5), 15.minutes))
        assertFalse(w.store.isFresh(FreshnessKey.staff(6), 15.minutes))
        assertFalse(w.store.isFresh(FreshnessKey.studio(7), 15.minutes))
        assertTrue(w.store.isFresh(FreshnessKey.library(com.anisync.android.type.MediaType.ANIME), 15.minutes))
        assertTrue(w.store.isFresh(FreshnessKey.profile(1), 15.minutes))
        w.owner = 2
        assertTrue("the other account keeps its page", w.store.isFresh(FreshnessKey.character(5), 15.minutes))
    }
}
