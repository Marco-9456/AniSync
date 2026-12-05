package com.anisync.android.presentation.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The quiet gap that ends a run of +/- taps on a progress count. The library card and the title
 * page tracker share it, so a run costs the same from either.
 */
const val PROGRESS_BURST_MS = 600L

/**
 * Turns a run of +/- taps on one entry's count into a single save of the count it settled on.
 *
 * Each tap moves [shown] at once, so the screen can draw the running count over the row it reads.
 * After [quietMs] without a tap, [commit] gets the count the run started from and the one it
 * settled on. A run that ends where it began sends nothing.
 *
 * A save is never cancelled by a later tap, which would cut a request that already wrote the row.
 * A tap that arrives while one is out waits for it and carries on from what it wrote, or is
 * dropped when the save did not take, since it counted from a number that is no longer the row's.
 *
 * A run belongs to the account that is active at its first tap. The scope can outlive the page,
 * and so a switch, and a save sent then would go out under the other account's token. A run whose
 * account is no longer active when it settles is dropped, and [commit] never sees it.
 *
 * Not thread safe. Call it from the dispatcher of [scope], which is the main thread in the app.
 *
 * @param activeOwner the id of the account that is active now.
 * @param commit sends [settled] for [owner], the account the run started under, and returns the
 *   count the row holds afterwards: [settled] when it saved, AniList's count when the entry turned
 *   out to have changed elsewhere, the old count when the save failed, or null when that is unknown.
 */
class ProgressBurst(
    private val scope: CoroutineScope,
    private val quietMs: Long = PROGRESS_BURST_MS,
    private val activeOwner: () -> Int = { 0 },
    private val commit: suspend (startedFrom: Int, settled: Int, owner: Int) -> Int?
) {
    private val _shown = MutableStateFlow<Int?>(null)

    /** The count the running taps have reached, or null while none are running. */
    val shown: StateFlow<Int?> = _shown.asStateFlow()

    private var startedFrom: Int? = null
    private var owner: Int? = null
    private var target: Int? = null
    private var timer: Job? = null
    private var committing = false

    /**
     * A tap that takes the count to [target]. [rowProgress] is what the row holds now, which only
     * matters for the first tap of a run.
     */
    fun tap(rowProgress: Int, target: Int) {
        if (startedFrom == null) {
            startedFrom = rowProgress
            owner = activeOwner()
        }
        this.target = target
        _shown.value = target
        if (!committing) restart()
    }

    private fun restart() {
        timer?.cancel()
        timer = scope.launch {
            delay(quietMs)
            flush()
        }
    }

    private suspend fun flush() {
        val from = startedFrom ?: return
        val settled = target ?: return
        val runOwner = owner ?: return
        if (settled == from || activeOwner() != runOwner) {
            end()
            return
        }
        committing = true
        val held = try {
            commit(from, settled, runOwner)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            committing = false
        }
        timer = null
        if (target != settled && held == settled) {
            startedFrom = settled
            restart()
        } else {
            end()
        }
    }

    private fun end() {
        startedFrom = null
        owner = null
        target = null
        _shown.value = null
    }
}
