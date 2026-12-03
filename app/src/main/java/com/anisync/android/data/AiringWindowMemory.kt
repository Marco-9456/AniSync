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
    private val lifetime: Duration,
    private val wallClock: () -> Long,
) {
    @Inject
    constructor() : this(Lifetimes.CALENDAR, System::currentTimeMillis)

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
    )

    private class Entry(val at: Long, val episodes: List<AiringEpisode>)

    private val entries = object : LinkedHashMap<Key, Entry>(MAX_WINDOWS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?) = size > MAX_WINDOWS
    }

    /** The window from memory when it is young enough, otherwise from [load], which is then remembered. */
    suspend fun load(
        key: Key,
        refresh: Boolean,
        load: suspend () -> Result<List<AiringEpisode>>,
    ): Result<List<AiringEpisode>> {
        if (!refresh) fresh(key)?.let { return Result.Success(it) }
        val result = load()
        if (result is Result.Success) remember(key, result.data)
        return result
    }

    @Synchronized
    private fun fresh(key: Key): List<AiringEpisode>? {
        val entry = entries[key] ?: return null
        val age = wallClock() - entry.at
        if (age in 0 until lifetime.inWholeMilliseconds) return entry.episodes
        entries.remove(key)
        return null
    }

    @Synchronized
    private fun remember(key: Key, episodes: List<AiringEpisode>) {
        entries[key] = Entry(wallClock(), episodes)
    }

    private companion object {
        /** A few weeks of both views, plus a month grid, and Discover's day. */
        const val MAX_WINDOWS = 12
    }
}
