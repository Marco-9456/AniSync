package com.anisync.android.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class UnexplainedConsumptionTest {

    private val estimate = UnexplainedConsumption()

    private fun respond(
        at: Long,
        remaining: Int?,
        cost: Int = 1,
        othersInFlight: Int = 0,
        rateLimited: Boolean = false,
    ) = estimate.onResponse(at, cost, remaining, othersInFlight, rateLimited)

    @Test
    fun `an app alone on the address leaves nothing unexplained`() {
        respond(at = 0, remaining = 29)
        respond(at = 1_000, remaining = 28)
        respond(at = 2_000, remaining = 27)

        assertEquals(0, estimate.unitsSince(nowMs = 2_000, sinceMs = 0))
    }

    @Test
    fun `units the server counted beyond our own are a neighbour's`() {
        respond(at = 0, remaining = 29)
        val extra = respond(at = 1_000, remaining = 25)

        assertEquals(3, extra)
        assertEquals(3, estimate.unitsSince(nowMs = 1_000, sinceMs = 0))
    }

    @Test
    fun `a dearer request is explained by its own cost`() {
        respond(at = 0, remaining = 29)
        val extra = respond(at = 1_000, remaining = 25, cost = 4)

        assertEquals(0, extra)
    }

    @Test
    fun `a response with other requests in flight is not measured`() {
        respond(at = 0, remaining = 29)
        val extra = respond(at = 1_000, remaining = 20, othersInFlight = 2)

        assertEquals(0, extra)
        assertEquals(0, estimate.unitsSince(nowMs = 1_000, sinceMs = 0))
    }

    @Test
    fun `the first quiet response after an overlap is measured against the last quiet one`() {
        respond(at = 0, remaining = 29)
        respond(at = 500, remaining = 28, othersInFlight = 1)
        val extra = respond(at = 1_000, remaining = 27)

        // Two of our requests completed since the baseline and the server dropped two.
        assertEquals(0, extra)
    }

    @Test
    fun `a count that went up is a new window and is not compared`() {
        respond(at = 0, remaining = 3)
        val extra = respond(at = 60_000, remaining = 29)

        assertEquals(0, extra)
        respond(at = 61_000, remaining = 28)
        assertEquals(0, estimate.unitsSince(nowMs = 61_000, sinceMs = 0))
    }

    @Test
    fun `a 429 restarts the comparison`() {
        respond(at = 0, remaining = 29)
        respond(at = 1_000, remaining = 0, rateLimited = true)
        val extra = respond(at = 61_000, remaining = 29)

        assertEquals(0, extra)
    }

    @Test
    fun `a response without a count is not measured`() {
        respond(at = 0, remaining = 29)
        val extra = respond(at = 1_000, remaining = null)

        assertEquals(0, extra)
    }

    @Test
    fun `responses that arrive out of order cancel instead of piling up`() {
        respond(at = 0, remaining = 30)
        // Two requests overlap. The server counted A then B, the answers came back B then A.
        respond(at = 1_000, remaining = 28, othersInFlight = 1)
        val lateA = respond(at = 1_100, remaining = 29)
        val next = respond(at = 2_000, remaining = 27)

        assertEquals(-1, lateA)
        assertEquals(1, next)
        assertEquals(0, estimate.unitsSince(nowMs = 2_000, sinceMs = 0))
    }

    @Test
    fun `only the window asked for is summed`() {
        respond(at = 0, remaining = 29)
        respond(at = 1_000, remaining = 25)
        respond(at = 100_000, remaining = 24)
        respond(at = 101_000, remaining = 20)

        assertEquals(3, estimate.unitsSince(nowMs = 101_000, sinceMs = 90_000))
        assertEquals(6, estimate.unitsSince(nowMs = 101_000, sinceMs = 0))
    }

    @Test
    fun `old events are forgotten`() {
        respond(at = 0, remaining = 29)
        respond(at = 1_000, remaining = 25)
        respond(at = 10 * 60_000L, remaining = 24)

        assertEquals(0, estimate.unitsSince(nowMs = 10 * 60_000L, sinceMs = 0))
    }
}
