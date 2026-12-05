package com.anisync.android.presentation.settings

import com.anisync.android.data.network.DayTotals
import com.anisync.android.data.network.LedgerState
import com.anisync.android.data.network.RateLimitStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestBudgetTest {

    private fun stats(
        used: Int = 12,
        resetsIn: Long = 40_000,
        blockedFor: Long = 0,
        apiPausedFor: Long = 0,
        at: Long = 100_000,
        limit: Int = 30,
    ) = RateLimitStats(
        limit = limit,
        remaining = limit - used,
        windowResetsInMs = resetsIn,
        blockedForMs = blockedFor,
        apiPausedForMs = apiPausedFor,
        usedUnits = used,
        atMs = at,
    )

    @Test
    fun `a fresh reading reports what the gate published`() {
        val budget = budgetOf(stats(), LedgerState(), nowMs = 100_000)

        assertEquals(12, budget.used)
        assertEquals(30, budget.limit)
        assertEquals(40_000, budget.resetsInMs)
        assertFalse(budget.blocked)
    }

    @Test
    fun `the times count down from the moment they were published`() {
        val budget = budgetOf(stats(blockedFor = 20_000), LedgerState(), nowMs = 108_000)

        assertEquals(32_000, budget.resetsInMs)
        assertEquals(12_000, budget.blockedForMs)
        assertTrue(budget.blocked)
    }

    @Test
    fun `a window that ran out holds nothing and a block that ended is over`() {
        val budget = budgetOf(stats(blockedFor = 5_000), LedgerState(), nowMs = 160_000)

        assertEquals(0, budget.resetsInMs)
        assertEquals(0, budget.used)
        assertFalse(budget.blocked)
    }

    @Test
    fun `nothing published yet reads as an empty window at the default limit`() {
        val budget = budgetOf(RateLimitStats(), LedgerState(), nowMs = 5_000)

        assertEquals(RequestBudget(), budget)
    }

    @Test
    fun `used never goes past the limit`() {
        assertEquals(30, budgetOf(stats(used = 41), LedgerState(), nowMs = 100_000).used)
    }

    @Test
    fun `today's totals and the neighbours come from the ledger`() {
        val ledger = LedgerState(
            today = DayTotals(day = "2026-12-03", requests = 90, units = 140, rateLimited = 2),
            unexplainedUnits = 7,
        )

        val budget = budgetOf(stats(), ledger, nowMs = 100_000)

        assertEquals(140, budget.unitsToday)
        assertEquals(2, budget.blockedToday)
        assertEquals(7, budget.sharedUnits)
        assertTrue(budget.sharedShown)
    }

    @Test
    fun `a few unexplained units are noise and are not shown as neighbours`() {
        val budget = budgetOf(stats(), LedgerState(unexplainedUnits = RequestBudget.SHARED_SHOWN_FROM - 1), nowMs = 100_000)

        assertFalse(budget.sharedShown)
    }

    @Test
    fun `a neighbour figure ends with the window it was taken in`() {
        val ledger = LedgerState(unexplainedUnits = 9)

        assertTrue(budgetOf(stats(), ledger, nowMs = 100_000).sharedShown)
        assertFalse(budgetOf(stats(), ledger, nowMs = 160_000).sharedShown)
    }

    @Test
    fun `the 403 pause counts down and ends`() {
        assertTrue(budgetOf(stats(apiPausedFor = 60_000), LedgerState(), nowMs = 130_000).apiPaused)
        assertFalse(budgetOf(stats(apiPausedFor = 60_000), LedgerState(), nowMs = 170_000).apiPaused)
    }
}
