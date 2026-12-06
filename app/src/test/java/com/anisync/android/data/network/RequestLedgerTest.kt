package com.anisync.android.data.network

import com.anisync.android.data.util.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

class RequestLedgerTest {

    private val clock = FakeClock()
    private var wallMs = DAY_ONE_NOON_UTC

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private class MemoryPersistence : LedgerPersistence {
        val stored = LinkedHashMap<String, DayTotals>()
        override fun readDays(): List<DayTotals> = stored.values.toList()
        override fun writeDay(totals: DayTotals) {
            stored[totals.day] = totals
        }
        override fun keepOnly(days: Set<String>) {
            stored.keys.retainAll(days)
        }
    }

    private fun ledger(
        persistence: LedgerPersistence = LedgerPersistence.None,
        capacity: Int = RequestLedger.DEFAULT_CAPACITY,
    ) = RequestLedger(clock, { wallMs }, persistence, capacity, ZoneOffset.UTC)

    /** One request from the first sight of it to its end, with [waitMs] at the gate and [tookMs] on the wire. */
    private fun RequestLedger.send(
        operation: String = "GetThing",
        source: String = "test.source",
        priority: RequestPriority = RequestPriority.Interactive,
        cost: Int = 1,
        outcome: RequestOutcome = RequestOutcome.Ok,
        status: Int? = 200,
        remaining: Int? = null,
        waitMs: Long = 0,
        tookMs: Long = 0,
        fingerprint: String? = operation,
    ) {
        val ticket = begin(operation, source, priority, cost, fingerprint)
        clock.advanceBy(waitMs)
        if (outcome != RequestOutcome.Deferred && outcome != RequestOutcome.Refused) admitted(ticket)
        clock.advanceBy(tookMs)
        finish(ticket, outcome, status, remaining)
    }

    @Test
    fun `a finished request keeps its source, cost, wait and round trip`() {
        val ledger = ledger()

        ledger.send(
            operation = "GetUserLibrary",
            source = "library.sync",
            priority = RequestPriority.Background,
            cost = 2,
            remaining = 27,
            waitMs = 300,
            tookMs = 800,
        )

        val entry = ledger.state.value.recent.single()
        assertEquals("GetUserLibrary", entry.operation)
        assertEquals("library.sync", entry.source)
        assertEquals(RequestPriority.Background, entry.priority)
        assertEquals(2, entry.cost)
        assertEquals(2, entry.units)
        assertEquals(RequestOutcome.Ok, entry.outcome)
        assertEquals(200, entry.status)
        assertEquals(27, entry.remaining)
        assertEquals(300L, entry.waitedMs)
        assertEquals(800L, entry.tookMs)
        assertEquals(DAY_ONE_NOON_UTC, entry.atMs)
    }

    @Test
    fun `a request the gate bounced is not charged`() {
        val ledger = ledger()

        ledger.send(
            priority = RequestPriority.Background,
            cost = 3,
            outcome = RequestOutcome.Deferred,
            status = null,
        )

        val entry = ledger.state.value.recent.single()
        assertEquals(0, entry.units)
        assertEquals(3, entry.cost)
        val source = ledger.state.value.bySource.single()
        assertEquals("a bounced request is not a request", 0, source.requests)
        assertEquals(0, source.units)
        assertEquals(1, source.deferred)
    }

    @Test
    fun `an answer of 429 is charged and counted`() {
        val ledger = ledger()

        ledger.send(cost = 2, outcome = RequestOutcome.RateLimited, status = 429, remaining = 0)

        val source = ledger.state.value.bySource.single()
        assertEquals(1, source.requests)
        assertEquals(2, source.units)
        assertEquals(1, source.rateLimited)
    }

    @Test
    fun `a request cancelled before it left costs nothing and one cancelled after it left does`() {
        val ledger = ledger()

        val early = ledger.begin("GetThing", "s", RequestPriority.Interactive, 1, null)
        ledger.finish(early, RequestOutcome.Cancelled)
        val late = ledger.begin("GetThing", "s", RequestPriority.Interactive, 1, null)
        ledger.admitted(late)
        ledger.finish(late, RequestOutcome.Cancelled)

        val entries = ledger.state.value.recent
        assertEquals(1, entries.sumOf { it.units })
        assertEquals(0, entries.last().units)
    }

    @Test
    fun `the same operation and variables inside a minute count as a repeat`() {
        val ledger = ledger()

        ledger.send(fingerprint = "GetThing#a")
        clock.advanceBy(10_000)
        ledger.send(fingerprint = "GetThing#a")
        clock.advanceBy(10_000)
        ledger.send(fingerprint = "GetThing#b")
        clock.advanceBy(RequestLedger.REPEAT_WINDOW_MS + 1)
        ledger.send(fingerprint = "GetThing#a")

        val entries = ledger.state.value.recent.reversed()
        assertNull(entries[0].repeatGapMs)
        assertEquals(10_000L, entries[1].repeatGapMs)
        assertNull("another variable set is another request", entries[2].repeatGapMs)
        assertTrue(entries[3].repeatGapMs!! > RequestLedger.REPEAT_WINDOW_MS)
        assertEquals("only the second request was a repeat inside the window", 1, ledger.state.value.bySource.single().repeatUnits)
    }

    @Test
    fun `a request nobody fingerprinted is never a repeat`() {
        val ledger = ledger()

        ledger.send(fingerprint = null)
        ledger.send(fingerprint = null)

        assertEquals(0, ledger.state.value.bySource.single().repeatUnits)
    }

    @Test
    fun `the ring keeps the newest entries and drops the oldest`() {
        val ledger = ledger(capacity = 3)

        (1..5).forEach { ledger.send(operation = "Op$it") }

        assertEquals(listOf("Op5", "Op4", "Op3"), ledger.state.value.recent.map { it.operation })
        assertEquals("totals outlive the ring", 5, ledger.state.value.totalRequests)
    }

    @Test
    fun `finishing a ticket twice records it once`() {
        val ledger = ledger()

        val ticket = ledger.begin("GetThing", "s", RequestPriority.Interactive, 1, null)
        ledger.admitted(ticket)
        ledger.finish(ticket, RequestOutcome.Ok, 200, 29)
        ledger.finish(ticket, RequestOutcome.Failed, 500, 28)

        assertEquals(1, ledger.state.value.recent.size)
        assertEquals(RequestOutcome.Ok, ledger.state.value.recent.single().outcome)
        assertEquals(0, ledger.state.value.inFlight)
    }

    @Test
    fun `requests in flight are counted until they finish`() {
        val ledger = ledger()

        val a = ledger.begin("A", "s", RequestPriority.Interactive, 1, null)
        val b = ledger.begin("B", "s", RequestPriority.Interactive, 1, null)
        assertEquals(2, ledger.state.value.inFlight)

        ledger.finish(a, RequestOutcome.Cancelled)
        assertEquals(1, ledger.state.value.inFlight)
        ledger.finish(b, RequestOutcome.Cancelled)
        assertEquals(0, ledger.state.value.inFlight)
    }

    @Test
    fun `sources and operations are ordered by the units they spent`() {
        val ledger = ledger()

        ledger.send(operation = "Cheap", source = "a", cost = 1)
        ledger.send(operation = "Dear", source = "b", cost = 4)
        ledger.send(operation = "Dear", source = "b", cost = 4)
        ledger.send(operation = "Cheap", source = "a", cost = 1)

        val state = ledger.state.value
        assertEquals(listOf("b", "a"), state.bySource.map { it.source })
        assertEquals(listOf(8, 2), state.bySource.map { it.units })
        assertEquals(listOf("Dear", "Cheap"), state.byOperation.map { it.operation })
        assertEquals(10, state.totalUnits)
    }

    @Test
    fun `today's totals split by priority and survive a restart`() {
        val persistence = MemoryPersistence()
        val first = ledger(persistence)

        first.send(priority = RequestPriority.Interactive, cost = 3)
        first.send(priority = RequestPriority.Prefetch, cost = 1)
        first.send(priority = RequestPriority.Background, cost = 2)
        first.send(priority = RequestPriority.Background, cost = 2, outcome = RequestOutcome.Deferred, status = null)

        val today = first.state.value.today!!
        assertEquals("2026-12-02", today.day)
        assertEquals(3, today.requests)
        assertEquals(6, today.units)
        assertEquals(3, today.interactiveUnits)
        assertEquals(1, today.prefetchUnits)
        assertEquals(2, today.backgroundUnits)
        assertEquals(1, today.deferred)

        val second = ledger(persistence)
        assertEquals(today, second.state.value.today)
        second.send(cost = 1)
        assertEquals(7, second.state.value.today!!.units)
    }

    @Test
    fun `a new local day starts new totals`() {
        val ledger = ledger()

        ledger.send(cost = 2)
        wallMs += 24 * 60 * 60 * 1000L
        ledger.send(cost = 5)

        val days = ledger.state.value.days
        assertEquals(2, days.size)
        assertEquals(listOf(2, 5), days.map { it.units })
        assertEquals(5, ledger.state.value.today!!.units)
    }

    @Test
    fun `only the last fourteen days are kept`() {
        val persistence = MemoryPersistence()
        val ledger = ledger(persistence)

        repeat(20) {
            ledger.send()
            wallMs += 24 * 60 * 60 * 1000L
        }

        assertEquals(RequestLedger.KEEP_DAYS, ledger.state.value.days.size)
    }

    @Test
    fun `a day that leaves the ledger leaves the stored copy too`() {
        val persistence = MemoryPersistence()
        val ledger = ledger(persistence)

        repeat(20) {
            ledger.send()
            wallMs += 24 * 60 * 60 * 1000L
        }

        val kept = ledger.state.value.days.map { it.day }
        assertEquals(RequestLedger.KEEP_DAYS, persistence.stored.size)
        assertEquals(kept, persistence.stored.keys.sorted())
        assertTrue("2026-12-02" !in persistence.stored)
    }

    @Test
    fun `days an older run left behind are cleared at the next start`() {
        val persistence = MemoryPersistence()
        repeat(20) { offset ->
            val day = java.time.LocalDate.of(2026, 11, 1).plusDays(offset.toLong()).toString()
            persistence.writeDay(DayTotals(day, requests = 1, units = 1))
        }

        val ledger = ledger(persistence)

        assertEquals(RequestLedger.KEEP_DAYS, ledger.state.value.days.size)
        assertEquals(ledger.state.value.days.map { it.day }, persistence.stored.keys.sorted())
    }

    @Test
    fun `a neighbour's spend shows as unexplained units`() {
        val ledger = ledger()

        ledger.send(cost = 1, remaining = 29)
        clock.advanceBy(1_000)
        ledger.send(cost = 1, remaining = 25)

        assertEquals("the server dropped 4, this app spent 1", 3, ledger.state.value.unexplainedUnits)
    }

    @Test
    fun `reset forgets the requests but keeps the day`() {
        val ledger = ledger()
        ledger.send(cost = 2)

        ledger.reset()

        assertTrue(ledger.state.value.recent.isEmpty())
        assertEquals(0, ledger.state.value.totalUnits)
        assertEquals(2, ledger.state.value.today!!.units)
    }

    private companion object {
        /** 2026-12-02 12:00 UTC. */
        const val DAY_ONE_NOON_UTC = 1_796_212_800_000L
    }
}
