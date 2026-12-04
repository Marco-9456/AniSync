package com.anisync.android.data

import com.anisync.android.domain.Result
import kotlin.time.Duration

/**
 * Answers kept in memory for a lifetime, so asking again for the same thing inside it costs no
 * request. Failures are never kept, and a pull to refresh passes `refresh = true` to skip the memory
 * and replace what it holds. A change that outdates answers calls [forget] for them.
 *
 * Memory only, and bounded: the oldest unused answer goes first once [capacity] is reached. The
 * clock is wall time, and one set back reads as an answer too old to use.
 */
class ResultMemory<K : Any, V>(
    private val lifetime: () -> Duration,
    private val capacity: Int,
    private val wallClock: () -> Long,
) {
    /** For a lifetime that never changes. One that follows the refresh mode passes a function. */
    constructor(lifetime: Duration, capacity: Int, wallClock: () -> Long) : this({ lifetime }, capacity, wallClock)

    private class Entry<V>(val at: Long, val value: V)

    private val entries = object : LinkedHashMap<K, Entry<V>>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?) = size > capacity
    }

    /** The answer from memory when it is young enough, otherwise from [load], which is then kept. */
    suspend fun load(
        key: K,
        refresh: Boolean = false,
        load: suspend () -> Result<V>,
    ): Result<V> {
        if (!refresh) fresh(key)?.let { return Result.Success(it) }
        val result = load()
        if (result is Result.Success) remember(key, result.data)
        return result
    }

    /** Drops every answer whose key matches, for a change that has made them out of date. */
    @Synchronized
    fun forget(matching: (K) -> Boolean) {
        entries.keys.removeAll { matching(it) }
    }

    @Synchronized
    private fun fresh(key: K): V? {
        val entry = entries[key] ?: return null
        val age = wallClock() - entry.at
        if (age in 0 until lifetime().inWholeMilliseconds) return entry.value
        entries.remove(key)
        return null
    }

    @Synchronized
    private fun remember(key: K, value: V) {
        entries[key] = Entry(wallClock(), value)
    }
}
