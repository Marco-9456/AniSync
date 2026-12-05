package com.anisync.android.domain

import kotlin.time.Duration

/**
 * When a screen says how old the data it shows is.
 *
 * Data inside its lifetime is as fresh as the app means it to be, so it gets no line. Data past its
 * lifetime is on screen because a refresh did not come, held back by a block, a missing connection
 * or a failed request, and the line tells the reader how old it is. Manual shows the line always,
 * since nothing refreshes by itself there and the reader has to judge when to pull.
 */
object DataAge {
    fun shows(fetchedAtMs: Long?, nowMs: Long, lifetime: Duration, mode: RefreshMode): Boolean {
        val fetchedAt = fetchedAtMs ?: return false
        val age = nowMs - fetchedAt
        // A clock set back cannot say how old anything is.
        if (age < 0) return false
        return mode == RefreshMode.Manual || age >= lifetime.inWholeMilliseconds
    }
}
