package com.anisync.android.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** A sync that only widgets read, listed in the order a run takes them: the schedule first, the trending list after. */
enum class WidgetSyncJob(val period: Duration) {
    Airing(6.hours),
    Trending(12.hours),
}

/** One placed job with how old what it keeps is and how long that stays fresh in the mode in force. */
data class WidgetSyncState(val job: WidgetSyncJob, val ageMs: Long?, val lifetime: Duration)

/**
 * When the one periodic job that runs the widget syncs ticks and what it does on a tick.
 *
 * It ticks at the shortest period among the jobs that are placed, so the airing schedule gets its six
 * hours and the trending list waits for every second tick. A tick runs the jobs that are due, in
 * order, and a job that is not due costs nothing.
 *
 * With both widgets placed, a tick that lands just short of the slack leaves the trending list for
 * the tick after, so in Automatic it can reach about 17.5 hours old instead of 12.
 */
object BackgroundSyncPlan {
    /** How early a tick may come and still count as a job's turn, since periodic work drifts. */
    val SLACK = 30.minutes

    /** The tick of the periodic job, or null when no job is placed and none should be scheduled. */
    fun period(placed: List<WidgetSyncState>): Duration? = placed.minOfOrNull { it.job.period }

    /**
     * The jobs a tick runs now. A job never fetched is due. Data saver waits out the longer lifetime,
     * which is how it halves the cadence. Automatic and Manual take the shorter of the lifetime and
     * the period, and Manual's lifetime never ends, so its jobs follow their period alone and the
     * switch for widget updates stays the only control over them.
     */
    fun due(placed: List<WidgetSyncState>, mode: RefreshMode): List<WidgetSyncJob> =
        placed.filter { isDue(it, mode) }.map { it.job }.sortedBy { it.ordinal }

    /**
     * When a periodic job created now should first tick. A job already stale is covered by the sync
     * asked for at once, so it waits a whole period. A fresh one is waited on until it goes stale.
     * The earliest of them sets the tick, and never later than one period.
     */
    fun firstRunIn(placed: List<WidgetSyncState>): Duration? {
        val period = period(placed) ?: return null
        val earliest = placed.minOf { WidgetSyncPlan.firstRunIn(it.ageMs, it.lifetime, it.job.period) }
        return minOf(earliest, period)
    }

    private fun isDue(state: WidgetSyncState, mode: RefreshMode): Boolean {
        val age = state.ageMs?.milliseconds ?: return true
        val threshold = if (mode == RefreshMode.DataSaver) state.lifetime else minOf(state.lifetime, state.job.period)
        return age + SLACK >= threshold
    }
}
