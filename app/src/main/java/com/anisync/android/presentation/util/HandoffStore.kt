package com.anisync.android.presentation.util

import java.lang.ref.WeakReference

/**
 * What tapped cards knew, held for the pages their taps open. An offer is taken once, and only
 * within [lifetimeMillis] of the tap, so a page opened later from a link never starts from an old
 * card.
 *
 * Every store holds the viewer's own state, so each one signs itself up for [clearAll], which an
 * account change calls: a new store is cleared with the rest without being listed anywhere.
 */
class HandoffStore<K : Any, V : Any>(
    private val capacity: Int = 8,
    private val lifetimeMillis: Long = DefaultLifetimeMillis,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Offer<V>(val value: V, val atMillis: Long)

    private val offers = lruMap<K, Offer<V>>(capacity)

    init {
        synchronized(stores) { stores += WeakReference(this) }
    }

    fun offer(key: K, value: V) {
        synchronized(offers) { offers[key] = Offer(value, now()) }
    }

    fun take(key: K): V? = synchronized(offers) {
        offers.remove(key)?.takeIf { fresh(it) }?.value
    }

    /** Reads an offer without taking it, for a page that may be built again and read it twice. */
    fun peek(key: K): V? = synchronized(offers) {
        offers[key]?.takeIf { fresh(it) }?.value
    }

    fun clear() {
        synchronized(offers) { offers.clear() }
    }

    private fun fresh(offer: Offer<V>) = now() - offer.atMillis < lifetimeMillis

    companion object {
        /** A page takes its offer within a frame or two of the tap, even on a slow first open. */
        const val DefaultLifetimeMillis = 5_000L

        /** For what a page reads rather than takes, which is only dropped to make room or on [clearAll]. */
        const val NoExpiry = Long.MAX_VALUE

        private val stores = mutableListOf<WeakReference<HandoffStore<*, *>>>()

        /** Empties every store, for an account change. */
        fun clearAll() {
            val live = synchronized(stores) {
                stores.removeAll { it.get() == null }
                stores.mapNotNull { it.get() }
            }
            live.forEach { it.clear() }
        }
    }
}
