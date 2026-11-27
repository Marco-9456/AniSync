package com.anisync.android.presentation.util

/** A map that keeps the [capacity] entries used last, dropping the one used longest ago. */
internal fun <K, V> lruMap(capacity: Int): MutableMap<K, V> =
    object : LinkedHashMap<K, V>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>) = size > capacity
    }
