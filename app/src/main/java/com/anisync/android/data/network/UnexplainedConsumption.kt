package com.anisync.android.data.network

/**
 * Estimates what other devices and apps on the same address spent of the shared window.
 *
 * AniList counts requests per network address, not per account, so the server's count can fall by
 * more than this app asked for. Every response carries that count. Two responses with nothing else
 * in flight bracket a stretch where the server's drop is exactly the cost of this app's requests
 * that completed in between, and whatever is left over belongs to someone else.
 *
 * Requests that overlap break that exactness, because responses arrive in a different order than the
 * server counted them. So only a response with no other request in flight updates the baseline, and
 * the leftovers are kept signed: out of order noise comes in plus and minus pairs and cancels when
 * summed, where clamping each one would turn it into a steady positive bias.
 *
 * It is a heuristic and nothing may depend on it beyond a small safety margin and a line of text.
 * Not thread safe, [RequestLedger] calls it under its lock.
 */
internal class UnexplainedConsumption(private val keepMs: Long = KEEP_MS) {

    private class Baseline(val remaining: Int, val completedUnits: Long)

    private class Event(val atMs: Long, val units: Int)

    private var completedUnits = 0L
    private var baseline: Baseline? = null
    private val events = ArrayDeque<Event>()

    /**
     * Folds in a response from a request that left the gate.
     *
     * @return the signed difference this response exposed, zero when it could not be measured
     */
    fun onResponse(
        nowMs: Long,
        ownUnits: Int,
        remaining: Int?,
        othersInFlight: Int,
        rateLimited: Boolean,
    ): Int {
        completedUnits += ownUnits.coerceAtLeast(0)
        while (events.isNotEmpty() && nowMs - events.first().atMs > keepMs) events.removeFirst()

        // A 429 restarts the window from a count the server never reported.
        if (rateLimited) {
            baseline = null
            return 0
        }
        if (remaining == null || remaining < 0 || othersInFlight > 0) return 0

        val base = baseline
        var extra = 0
        // A count that went up is a new window, which starts over rather than being compared.
        if (base != null && remaining <= base.remaining) {
            val dropped = base.remaining - remaining
            val explained = (completedUnits - base.completedUnits).toInt()
            extra = dropped - explained
            if (extra != 0) events.addLast(Event(nowMs, extra))
        }
        baseline = Baseline(remaining, completedUnits)
        return extra
    }

    /** Net units nobody here can account for since [sinceMs], never below zero. */
    fun unitsSince(nowMs: Long, sinceMs: Long): Int {
        var sum = 0
        for (event in events) {
            if (event.atMs >= sinceMs && event.atMs <= nowMs) sum += event.units
        }
        return sum.coerceAtLeast(0)
    }

    fun reset() {
        baseline = null
        events.clear()
    }

    private companion object {
        const val KEEP_MS = 5 * 60_000L
    }
}
