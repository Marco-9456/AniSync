package com.anisync.android.worker

import com.anisync.android.data.freshness.FreshnessPersistence
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

/**
 * How far the last airing sync got, so one the request gate interrupted carries on from the page
 * it stopped at instead of asking for the first pages again.
 *
 * The worker used to keep its pages in memory and write them at the end. Background requests are
 * the first the gate refuses, so on a busy window a sync could spend the same early pages several
 * times without ever finishing. Each page is now written as it lands and recorded here.
 *
 * A saved position is only trusted for the same account, the same day window and a short while,
 * because the pages are sorted by time and a schedule that changed meanwhile would shift them. The
 * next full sync starts at page one and settles anything a resume got wrong.
 *
 * It shares the freshness preferences file, so a removed account or a wiped database forgets it too.
 */
@Singleton
class AiringSyncProgress(
    private val persistence: FreshnessPersistence,
    private val wallClock: () -> Long,
) {
    @Inject
    constructor(persistence: com.anisync.android.data.freshness.SharedPreferencesFreshnessPersistence) :
        this(persistence, System::currentTimeMillis)

    /** The page to ask for next: where the last interrupted sync stopped, or 1 for a fresh one. */
    fun resumePage(owner: Int, windowStart: Long): Int {
        val savedWindow = persistence.read(key(owner, WINDOW)) ?: return 1
        val savedPage = persistence.read(key(owner, PAGE)) ?: return 1
        val savedAt = persistence.read(key(owner, AT)) ?: return 1
        val age = wallClock() - savedAt
        val usable = savedWindow == windowStart && age in 0 until RESUME_WITHIN.inWholeMilliseconds
        return if (usable) savedPage.toInt().coerceAtLeast(1) else 1
    }

    /** Records that [page] is stored, so the next run starts after it. */
    fun pageStored(owner: Int, windowStart: Long, page: Int) {
        persistence.write(key(owner, WINDOW), windowStart)
        persistence.write(key(owner, PAGE), (page + 1).toLong())
        persistence.write(key(owner, AT), wallClock())
    }

    /** The last page was stored. The next sync starts from the first. */
    fun finished(owner: Int) {
        persistence.remove(key(owner, WINDOW))
        persistence.remove(key(owner, PAGE))
        persistence.remove(key(owner, AT))
    }

    private fun key(owner: Int, name: String) = "$owner/airing.progress.$name"

    private companion object {
        const val WINDOW = "window"
        const val PAGE = "page"
        const val AT = "at"
        val RESUME_WITHIN = 30.minutes
    }
}
