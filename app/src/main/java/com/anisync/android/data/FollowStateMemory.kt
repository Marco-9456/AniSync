package com.anisync.android.data

import com.anisync.android.data.util.Clock
import com.anisync.android.domain.FollowState
import java.util.concurrent.ConcurrentHashMap

/**
 * The follow state a profile response came with, kept for the follow check that opens right
 * behind it. Only a read that went over the network is remembered, so the figure is as fresh as
 * the profile itself, and it expires after [lifetimeMs] so a later visit asks again. Following,
 * unfollowing and removing a follower change it, so they forget it.
 */
class FollowStateMemory(
    private val clock: Clock = Clock.System,
    private val lifetimeMs: Long = LIFETIME_MS,
) {
    private val entries = ConcurrentHashMap<Int, Entry>()

    fun remember(userId: Int, state: FollowState) {
        entries[userId] = Entry(state, clock.nowMs())
    }

    fun recall(userId: Int): FollowState? {
        val entry = entries[userId] ?: return null
        if (clock.nowMs() - entry.at > lifetimeMs) {
            entries.remove(userId, entry)
            return null
        }
        return entry.state
    }

    fun forget(userId: Int) {
        entries.remove(userId)
    }

    private class Entry(val state: FollowState, val at: Long)

    companion object {
        const val LIFETIME_MS = 30_000L
    }
}
