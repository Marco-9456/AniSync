package com.anisync.android.data

import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.InMemoryFreshness
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.ListMembership
import com.apollographql.cache.normalized.FetchPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityPageReadsTest {

    private var now = 1_000_000L
    private var account = 1
    private val freshness = FreshnessStore(InMemoryFreshness(), ownerId = { account }, wallClock = { now })
    private val overrides = FavouriteOverrideStore()
    private val membership = ListMembership()
    private val reads = EntityPageReads(freshness, overrides, membership)

    private val lifetimeMs = Lifetimes.ENTITY_PAGE.inWholeMilliseconds

    private fun policy(
        entity: FavouriteEntity = FavouriteEntity.CHARACTER,
        id: Int = 5,
        firstPage: Boolean = true,
        allowCached: Boolean = true,
    ) = reads.policy(entity, id, firstPage, allowCached, reads.owner())

    /** What the repository does with an answer, which says whether the page counts as fetched. */
    private fun answer(
        entity: FavouriteEntity = FavouriteEntity.CHARACTER,
        id: Int = 5,
        serverFavourite: Boolean = false,
        fromCache: Boolean = false,
        firstPage: Boolean = true,
    ) = reads.settle(entity, id, serverFavourite, fromCache, firstPage, reads.owner())

    @Test
    fun `a page nobody read asks the network`() {
        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `a first page read lately comes from the cache`() {
        answer()
        now += lifetimeMs - 1

        assertEquals(FetchPolicy.CacheFirst, policy())
    }

    @Test
    fun `a page older than its lifetime asks the network again`() {
        answer()
        now += lifetimeMs

        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `a caller that does not allow the cache asks the network`() {
        answer()

        assertEquals(FetchPolicy.NetworkOnly, policy(allowCached = false))
    }

    @Test
    fun `a later page asks the network`() {
        answer()

        assertEquals(FetchPolicy.NetworkOnly, policy(firstPage = false))
    }

    @Test
    fun `a later page does not count as a fetch`() {
        answer(firstPage = false)

        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `a cache hit does not make the page any fresher`() {
        answer()
        now += lifetimeMs - 1_000
        answer(fromCache = true)
        now += 2_000

        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `the three kinds and every id are fresh apart`() {
        answer(entity = FavouriteEntity.CHARACTER, id = 5)

        assertEquals(FetchPolicy.CacheFirst, policy(FavouriteEntity.CHARACTER, 5))
        assertEquals(FetchPolicy.NetworkOnly, policy(FavouriteEntity.STAFF, 5))
        assertEquals(FetchPolicy.NetworkOnly, policy(FavouriteEntity.STUDIO, 5))
        assertEquals(FetchPolicy.NetworkOnly, policy(FavouriteEntity.CHARACTER, 6))
    }

    @Test
    fun `a page read by one account is not fresh for another`() {
        answer()
        account = 2

        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `without a toggle the answer is what the server says`() {
        assertFalse(answer(serverFavourite = false))
        assertTrue(answer(serverFavourite = true))
    }

    @Test
    fun `a toggle makes the page stale at once`() {
        answer()
        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = account)

        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `what the viewer set wins over an answer that has not caught up and the page stays stale`() {
        answer()
        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = account)

        val shown = answer(serverFavourite = false)

        assertTrue(shown)
        assertEquals(true, overrides.get(account, FavouriteEntity.CHARACTER, 5))
        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `an answer that agrees clears the toggle and counts as a fetch`() {
        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = account)
        answer(serverFavourite = false)

        val shown = answer(serverFavourite = true)

        assertTrue(shown)
        assertNull(overrides.get(account, FavouriteEntity.CHARACTER, 5))
        assertEquals(FetchPolicy.CacheFirst, policy())
    }

    @Test
    fun `a cache hit neither clears the toggle nor counts as a fetch`() {
        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = account)

        val shown = answer(serverFavourite = true, fromCache = true)

        assertTrue(shown)
        assertEquals(true, overrides.get(account, FavouriteEntity.CHARACTER, 5))
        assertEquals(FetchPolicy.NetworkOnly, policy())
    }

    @Test
    fun `an un favourite is held the same way`() {
        reads.toggled(FavouriteEntity.STAFF, 9, newState = false, owner = account)

        assertFalse(answer(entity = FavouriteEntity.STAFF, id = 9, serverFavourite = true))
        assertEquals(FetchPolicy.NetworkOnly, policy(FavouriteEntity.STAFF, 9))

        assertFalse(answer(entity = FavouriteEntity.STAFF, id = 9, serverFavourite = false))
        assertNull(overrides.get(account, FavouriteEntity.STAFF, 9))
        assertEquals(FetchPolicy.CacheFirst, policy(FavouriteEntity.STAFF, 9))
    }

    @Test
    fun `a toggle made by one account is not shown to another`() {
        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = account)
        account = 2

        val shown = answer(serverFavourite = false)

        assertFalse(shown)
        assertNull(overrides.get(account, FavouriteEntity.CHARACTER, 5))
    }

    @Test
    fun `an answer for another account leaves the first account's toggle in place`() {
        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = 1)
        account = 2
        answer(serverFavourite = true)
        account = 1

        assertEquals(true, overrides.get(1, FavouriteEntity.CHARACTER, 5))
        assertTrue(answer(serverFavourite = false))
    }

    @Test
    fun `a toggle that lands after a switch is held for the account that sent it`() {
        account = 2

        reads.toggled(FavouriteEntity.CHARACTER, 5, newState = true, owner = 1)

        assertNull(overrides.get(2, FavouriteEntity.CHARACTER, 5))
        assertEquals(true, overrides.get(1, FavouriteEntity.CHARACTER, 5))
    }

    @Test
    fun `a title joining or leaving the list sends every kind of page back to the network`() {
        FavouriteEntity.entries.forEach { answer(entity = it, id = 9) }
        FavouriteEntity.entries.forEach { assertEquals(FetchPolicy.CacheFirst, policy(entity = it, id = 9)) }

        reads.listMembershipChanged(reads.owner())

        FavouriteEntity.entries.forEach { assertEquals(FetchPolicy.NetworkOnly, policy(entity = it, id = 9)) }
    }

    @Test
    fun `a page read again after a list change is served from the cache once more`() {
        answer()
        reads.listMembershipChanged(reads.owner())
        answer()

        assertEquals(FetchPolicy.CacheFirst, policy())
    }

    @Test
    fun `a list change is counted for the views built from the list`() {
        assertEquals(0L, membership.count.value)

        reads.listMembershipChanged(reads.owner())
        reads.listMembershipChanged(reads.owner())

        assertEquals(2L, membership.count.value)
    }

    @Test
    fun `a list change of one account leaves the pages of the other alone`() {
        answer()
        account = 2
        answer()

        reads.listMembershipChanged(owner = 1)

        assertEquals(FetchPolicy.CacheFirst, policy())
        account = 1
        assertEquals(FetchPolicy.NetworkOnly, policy())
    }
}
