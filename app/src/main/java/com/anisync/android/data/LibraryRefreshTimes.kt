package com.anisync.android.data

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * When single entries were last checked against AniList, for as long as the process lives.
 *
 * Kept in memory on purpose. A check that finds an entry unchanged writes nothing to its row, since
 * the row's `lastUpdated` orders the Watch Progress widget, so there is nothing on disk to say when
 * it was last asked. When whole lists last came down is a different question, answered across
 * restarts by [com.anisync.android.data.freshness.FreshnessStore].
 */
@Singleton
class LibraryRefreshTimes @Inject constructor() {

    private val entryChecks = ConcurrentHashMap<Pair<Int, Int>, Long>()

    fun markEntryChecked(ownerId: Int, mediaId: Int, at: Long = System.currentTimeMillis()) {
        entryChecks[ownerId to mediaId] = at
    }

    fun entryCheckedAt(ownerId: Int, mediaId: Int): Long? = entryChecks[ownerId to mediaId]
}
