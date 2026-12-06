package com.anisync.android.presentation.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Coalesces rapid, idempotent mutations (likes, favourites, ratings, progress)
 * keyed by entity id, so a burst of taps collapses into at most one network call.
 *
 * Each [submit] restarts the quiet time of the pending flush for that key. Only the
 * value that survives [debounceMs] of quiet is committed. If the settled value
 * equals the last server-committed value — e.g. like → unlike → like, or +1 then
 * −1 on progress — **nothing** is sent. Optimistic UI updates happen at the call
 * site, immediately; this class only governs when (and whether) the network fires.
 *
 * A commit that is already out is never cancelled. A [submit] that arrives meanwhile is
 * kept, and once the commit ends it is weighed against what the commit left as the
 * committed value, after its own quiet time. Cutting the request instead would leave the
 * server ahead of the baseline, so a return to the old value would be skipped as a no-op.
 *
 * The ViewModel owns optimistic state and error rollback. This is deliberately the
 * single throttle primitive shared across like/favourite/rating/progress sites
 * (see P5) instead of each ViewModel hand-rolling its own debounce.
 *
 * @param V the desired settled value. For toggle endpoints (ToggleLike,
 *   ToggleFavourite) use [Boolean] and have [commit] issue a single toggle when the
 *   target differs from committed. For absolute endpoints (SaveMediaListEntry) use
 *   the absolute value (e.g. progress as [Int]).
 */
class MutationCoalescer<K : Any, V>(
    private val scope: CoroutineScope,
    private val debounceMs: Long = 500L,
    /**
     * Sends the settled [value] for [key]; returns true if it reached the server.
     * Returning false (e.g. the call errored and the site rolled back) leaves the
     * committed baseline unchanged so the next [submit] re-evaluates and retries.
     */
    private val commit: suspend (key: K, value: V) -> Boolean
) {
    private class Slot<V> {
        var target: V? = null
        var pending = false
        var sending = false
        var job: Job? = null
    }

    private val slots = ConcurrentHashMap<K, Slot<V>>()
    private val committed = ConcurrentHashMap<K, V>()

    /**
     * Record the value currently in sync with the server for [key] so a coalesced
     * no-op (return-to-original) can be detected. Call when the entity first loads.
     * Does not overwrite a value already being tracked.
     */
    fun seed(key: K, value: V) {
        committed.putIfAbsent(key, value)
    }

    /**
     * Force [key]'s committed baseline to [value] (e.g. after an external refresh). A value
     * waiting to be sent counted from the old baseline, so it is dropped.
     */
    fun reset(key: K, value: V) {
        committed[key] = value
        slots[key]?.let { slot -> synchronized(slot) { slot.pending = false } }
    }

    /**
     * Schedule [target] as the new desired value for [key], replacing any pending
     * flush. After [debounceMs] of quiet it is committed via [commit] — unless it
     * already matches the committed value, in which case the burst was a no-op.
     */
    fun submit(key: K, target: V) {
        val slot = slots.computeIfAbsent(key) { Slot() }
        synchronized(slot) {
            slot.target = target
            slot.pending = true
            // The commit that is out looks again when it ends.
            if (slot.sending) return
            slot.job?.cancel()
            slot.job = scope.launch { flush(key, slot) }
        }
    }

    private suspend fun flush(key: K, slot: Slot<V>) {
        delay(debounceMs)
        while (true) {
            val target = synchronized(slot) {
                if (!slot.pending) {
                    slot.job = null
                    return
                }
                slot.pending = false
                @Suppress("UNCHECKED_CAST")
                val settled = slot.target as V
                if (committed[key] == settled) {
                    slot.job = null
                    return
                }
                slot.sending = true
                settled
            }
            val sent = try {
                commit(key, target)
            } finally {
                synchronized(slot) { slot.sending = false }
            }
            if (sent) committed[key] = target
            synchronized(slot) {
                if (!slot.pending) {
                    slot.job = null
                    return
                }
            }
            delay(debounceMs)
        }
    }

    /**
     * Drop any value waiting for [key] without committing (e.g. on entity removal). A commit
     * that is already out is left to finish.
     */
    fun cancel(key: K) {
        val slot = slots[key] ?: return
        synchronized(slot) {
            slot.pending = false
            if (!slot.sending) {
                slot.job?.cancel()
                slot.job = null
            }
        }
    }
}
