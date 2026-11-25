package com.anisync.android.presentation.util

/**
 * What tapped cards knew, held for the pages their taps open. An offer is taken once, and only
 * within [lifetimeMillis] of the tap, so a page opened later from a link never starts from an old
 * card.
 */
class HandoffStore<K : Any, V : Any>(
    private val capacity: Int = 8,
    private val lifetimeMillis: Long = DefaultLifetimeMillis,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Offer<V>(val value: V, val atMillis: Long)

    private val offers = object : LinkedHashMap<K, Offer<V>>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Offer<V>>) = size > capacity
    }

    fun offer(key: K, value: V) {
        synchronized(offers) { offers[key] = Offer(value, now()) }
    }

    fun take(key: K): V? = synchronized(offers) {
        offers.remove(key)?.takeIf { now() - it.atMillis < lifetimeMillis }?.value
    }

    fun clear() {
        synchronized(offers) { offers.clear() }
    }

    companion object {
        /** A page takes its offer within a frame or two of the tap, even on a slow first open. */
        const val DefaultLifetimeMillis = 5_000L
    }
}
