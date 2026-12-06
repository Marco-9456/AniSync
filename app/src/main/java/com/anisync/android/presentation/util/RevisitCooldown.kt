package com.anisync.android.presentation.util

import kotlin.time.Duration

/**
 * Whether a screen shown again should refresh underneath what the reader already sees.
 *
 * One per screen instance. The first visit is always due, a visit inside [lifetime] of the last
 * completed fetch is not, and a clock set back reads as due. [forget] makes the next visit due,
 * for a change the screen knows has outdated what it holds.
 *
 * A caller with a shorter question passes its own window to [due]. A pull to refresh asks whether
 * the last answer is older than `Lifetimes.PULL_COOLDOWN`, not whether it has outlived [lifetime].
 */
class RevisitCooldown(
    private val lifetime: () -> Duration,
    private val wallClock: () -> Long = System::currentTimeMillis,
) {
    /** For a lifetime that never changes. One that follows the refresh mode passes a function. */
    constructor(lifetime: Duration, wallClock: () -> Long = System::currentTimeMillis) : this({ lifetime }, wallClock)

    @Volatile
    private var fetchedAt: Long? = null

    fun due(within: Duration = lifetime()): Boolean {
        val at = fetchedAt ?: return true
        val age = wallClock() - at
        return age !in 0 until within.inWholeMilliseconds
    }

    /** A fetch for this screen came back. */
    fun fetched() {
        fetchedAt = wallClock()
    }

    fun forget() {
        fetchedAt = null
    }
}
