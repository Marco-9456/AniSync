package com.anisync.android.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration

/**
 * Merges lookups that arrive within [window] of each other into one call of [fetch].
 *
 * The first key opens a batch, every key asked for until the window closes joins it, and [fetch]
 * runs once for all of them. A key that is already waiting or in flight is not asked for again, the
 * second caller shares the answer. Each caller gets back the answers for its own keys only, and a key
 * [fetch] had nothing for is simply missing.
 *
 * The batch runs in [scope], not in a caller. A caller that leaves while it waits does not take the
 * lookup with it, so the others still get their answers. A failure of [fetch] reads as no answers.
 */
class BatchWindow<K : Any, V : Any>(
    private val window: Duration,
    private val scope: CoroutineScope,
    private val fetch: suspend (Set<K>) -> Map<K, V>
) {
    private val lock = Any()

    /** Every key wanted and not yet answered, batch still open or already in flight. */
    private val waiting = HashMap<K, CompletableDeferred<V?>>()

    /** The keys of the batch still inside its window, null when none is open. */
    private var open: MutableSet<K>? = null

    suspend fun get(keys: Collection<K>): Map<K, V> {
        if (keys.isEmpty()) return emptyMap()
        val promises = LinkedHashMap<K, CompletableDeferred<V?>>()
        synchronized(lock) {
            for (key in keys) {
                promises[key] = waiting.getOrPut(key) {
                    val batch = open ?: LinkedHashSet<K>().also {
                        open = it
                        scope.launch { run(it) }
                    }
                    batch += key
                    CompletableDeferred()
                }
            }
        }
        val answers = LinkedHashMap<K, V>()
        for ((key, promise) in promises) {
            promise.await()?.let { answers[key] = it }
        }
        return answers
    }

    private suspend fun run(batch: MutableSet<K>) {
        var answers: Map<K, V> = emptyMap()
        try {
            delay(window)
            val keys = synchronized(lock) {
                if (open === batch) open = null
                batch.toSet()
            }
            answers = fetch(keys)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // No answers, so every caller falls back to what it shows without one.
        } finally {
            val done = synchronized(lock) {
                if (open === batch) open = null
                batch.mapNotNull { key -> waiting.remove(key)?.let { key to it } }
            }
            for ((key, promise) in done) promise.complete(answers[key])
        }
    }
}
