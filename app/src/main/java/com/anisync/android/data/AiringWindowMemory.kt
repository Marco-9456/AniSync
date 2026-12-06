package com.anisync.android.data

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.Result
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

/**
 * The airing windows the calendar and Discover already fetched, kept while the process lives.
 *
 * Opening the calendar on a week it showed a minute ago used to ask AniList for its three pages
 * again, and so did a toggle between the viewer's list and everything. A window is now asked for
 * once per [lifetime], and a pull to refresh bypasses it.
 *
 * Memory only, and short: the rows carry the viewer's list status and a schedule can move, so a
 * long life would show a stale chip or a delayed episode at its old time. The Room table the
 * schedule widgets read is a separate store with its own sync.
 */
@Singleton
class AiringWindowMemory(
    lifetime: () -> Duration,
    wallClock: () -> Long,
) {
    @Inject
    constructor() : this({ Lifetimes.CALENDAR }, System::currentTimeMillis)

    constructor(lifetime: Duration, wallClock: () -> Long) : this({ lifetime }, wallClock)

    /**
     * Which window of which account's view. The adult setting is part of the key because it filters
     * rows while they are mapped, so a change must not be answered from rows mapped under the old one.
     */
    data class Key(
        val owner: Int,
        val mine: Boolean,
        val showAdult: Boolean,
        val startSec: Long,
        val endSec: Long,
        /**
         * [ListMembership] when the window was asked for. The viewer's own window is built from the
         * titles on their list, so one that joined or left makes the remembered window wrong. The
         * window of everything does not depend on the list and keeps 0.
         */
        val listChanges: Long = 0,
    )

    private val windows = ResultMemory<Key, List<AiringEpisode>>(lifetime, MAX_WINDOWS, wallClock)

    /** The window from memory when it is young enough, otherwise from [load], which is then remembered. */
    suspend fun load(
        key: Key,
        refresh: Boolean,
        load: suspend () -> Result<List<AiringEpisode>>,
    ): Result<List<AiringEpisode>> = windows.load(key, refresh, load)

    private companion object {
        /** A few weeks of both views, plus a month grid, and Discover's day. */
        const val MAX_WINDOWS = 12
    }
}
