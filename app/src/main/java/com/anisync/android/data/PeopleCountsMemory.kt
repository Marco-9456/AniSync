package com.anisync.android.data

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.Result
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The follower and following totals of the people the viewer has looked at, kept for
 * [Lifetimes.PEOPLE_COUNTS] so a profile opened again inside it costs no request.
 *
 * One for the whole process. Every screen gets a repository of its own, so a memory kept inside one
 * would be gone by the next profile. The account is in the key. A follow, or a follow request that
 * was answered, moves a total on both profiles and calls [forget] for each.
 */
@Singleton
class PeopleCountsMemory(wallClock: () -> Long) {

    @Inject
    constructor() : this(System::currentTimeMillis)

    private data class Key(val owner: Int, val userId: Int)

    private val totals = ResultMemory<Key, Pair<Int?, Int?>>(
        lifetime = { Lifetimes.PEOPLE_COUNTS },
        capacity = REMEMBERED_PEOPLE,
        wallClock = wallClock,
    )

    /**
     * The totals of [userId] as (following, followers), from memory when young enough, else from
     * [load]. A pull passes [refresh] to ask again whatever is held, and keeps the answer.
     */
    suspend fun counts(
        owner: Int,
        userId: Int,
        refresh: Boolean = false,
        load: suspend () -> Result<Pair<Int?, Int?>>,
    ): Result<Pair<Int?, Int?>> = totals.load(Key(owner, userId), refresh = refresh, load = load)

    /** A total of [userId] moved, so no account's copy of it is what is remembered. */
    fun forget(userId: Int) {
        totals.forget { it.userId == userId }
    }

    private companion object {
        /** A pair of numbers each, so this only bounds how long a long session keeps growing. */
        const val REMEMBERED_PEOPLE = 24
    }
}
