package com.anisync.android.data

import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.forgetEntityPages
import com.anisync.android.domain.ListMembership
import com.anisync.android.data.freshness.Lifetimes
import com.apollographql.cache.normalized.FetchPolicy
import javax.inject.Inject

/**
 * How the character, staff and studio pages are read. A page read lately comes from the cache, and
 * the favourite on it is the one thing that can be wrong there. The toggle does not patch the cache,
 * and AniList answers with the old value for a few seconds after it. Both are settled here, the same
 * for the three kinds.
 *
 * A page counts as fetched only when what the server said agrees with everything the app knows about
 * it. A toggle AniList has not caught up with leaves the page stale, so the next open asks again.
 */
class EntityPageReads @Inject constructor(
    private val freshness: FreshnessStore,
    private val overrides: FavouriteOverrideStore,
    private val membership: ListMembership,
) {
    /** The account a read started now belongs to. Capture it before awaiting the network. */
    fun owner(): Int = freshness.owner()

    /**
     * Where a read comes from. Only a first page the caller allows from the cache, inside its
     * lifetime, skips the network. Later pages and a retry always ask.
     */
    fun policy(
        entity: FavouriteEntity,
        id: Int,
        firstPage: Boolean,
        allowCached: Boolean,
        owner: Int,
    ): FetchPolicy =
        if (allowCached && firstPage && freshness.isFresh(key(entity, id), Lifetimes.ENTITY_PAGE, owner)) {
            FetchPolicy.CacheFirst
        } else {
            FetchPolicy.NetworkOnly
        }

    /**
     * The favourite to show for the [serverValue] an answer carried. What the viewer set here wins
     * until the server says the same. A network answer that agrees clears it, and one that does not
     * is the server not having caught up yet. A cache hit says nothing about the server now, so it
     * neither clears the toggle nor counts as a fetch.
     */
    fun settle(
        entity: FavouriteEntity,
        id: Int,
        serverValue: Boolean,
        fromCache: Boolean,
        firstPage: Boolean,
        owner: Int,
    ): Boolean {
        val set = overrides.get(owner, entity, id)
        if (!fromCache) overrides.clearIfMatches(owner, entity, id, serverValue)
        if (firstPage && (set == null || set == serverValue)) {
            freshness.recordAnswer(key(entity, id), fromCache, owner)
        }
        return set ?: serverValue
    }

    /**
     * A toggle AniList accepted for [owner], the account that sent it. The cached page still holds
     * the old flag, so it is not served until fetched again.
     */
    fun toggled(entity: FavouriteEntity, id: Int, newState: Boolean, owner: Int) {
        overrides.set(owner, entity, id, newState)
        freshness.forget(key(entity, id), owner)
    }

    /**
     * A title joined or left the list of [owner], the account that saved. The cached pages still mark
     * it the old way, so none of them is served until fetched again, and the views built from the
     * list's titles are told to ask again.
     */
    fun listMembershipChanged(owner: Int) {
        freshness.forgetEntityPages(owner)
        membership.changed()
    }

    private fun key(entity: FavouriteEntity, id: Int) = when (entity) {
        FavouriteEntity.CHARACTER -> FreshnessKey.character(id)
        FavouriteEntity.STAFF -> FreshnessKey.staff(id)
        FavouriteEntity.STUDIO -> FreshnessKey.studio(id)
    }
}
