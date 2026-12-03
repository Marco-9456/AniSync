package com.anisync.android.data.network

import com.anisync.android.data.util.ApiError
import com.anisync.android.data.util.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

/**
 * What the gate does for a window other people share: a margin kept back from the user, reserves
 * that grow while neighbours spend heavily, and a pause for background work when the API is off.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RateLimitGateNeighboursTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    /** What the ledger would say other devices spent over the last minute. */
    private var neighbourUnits = 0

    private fun TestScope.gate(config: RateLimitConfig = RateLimitConfig(jitterMs = 0)) = RateLimitGate(
        clock = Clock { testScheduler.currentTime },
        monitor = RateLimitMonitor(),
        persistence = RateLimitPersistence.None,
        config = config,
        random = Random(0),
        neighbours = NeighbourSpend { neighbourUnits },
    )

    private suspend fun RateLimitGate.take(priority: RequestPriority = RequestPriority.Interactive, cost: Int = 1) {
        acquire(priority, cost)
        release()
    }

    private suspend fun RateLimitGate.spend(units: Int) = repeat(units) { take() }

    private suspend fun RateLimitGate.assertDeferred(priority: RequestPriority): ApiError.Deferred {
        try {
            take(priority)
        } catch (e: ApiError.Deferred) {
            return e
        }
        fail("$priority should have been deferred")
        error("unreachable")
    }

    @Test
    fun `with no neighbours the user may spend the last unit`() = runTest {
        val gate = gate()
        gate.spend(29)

        gate.take()
    }

    @Test
    fun `a neighbour keeps the last unit back from the user`() = runTest {
        val gate = gate()
        neighbourUnits = 3
        gate.spend(29)

        try {
            gate.take()
            fail("the last unit should be kept back")
        } catch (e: ApiError.RateLimited) {
            assertTrue(e.retryAfterSeconds > 0)
        }
    }

    @Test
    fun `heavy neighbours keep two units back`() = runTest {
        val gate = gate()
        neighbourUnits = 12
        gate.spend(28)

        try {
            gate.take()
            fail("two units should be kept back with 2 left")
        } catch (_: ApiError.RateLimited) {
            // Expected.
        }
    }

    @Test
    fun `a light neighbour does not keep two units back`() = runTest {
        val gate = gate()
        neighbourUnits = 3
        gate.spend(28)

        gate.take()
    }

    @Test
    fun `the margin never keeps a request off a fresh window`() = runTest {
        val gate = gate()
        neighbourUnits = 20

        gate.take(cost = 30)
    }

    @Test
    fun `the margin follows the neighbours as they come and go`() = runTest {
        val gate = gate()
        gate.spend(29)

        neighbourUnits = 5
        try {
            gate.take()
            fail("a neighbour is spending")
        } catch (_: ApiError.RateLimited) {
            // Expected.
        }

        neighbourUnits = 0
        gate.take()
    }

    @Test
    fun `heavy neighbours raise what background work leaves`() = runTest {
        val gate = gate()
        gate.spend(14)

        neighbourUnits = 12
        gate.assertDeferred(RequestPriority.Background)

        neighbourUnits = 0
        gate.take(RequestPriority.Background)
    }

    @Test
    fun `heavy neighbours raise what prefetch leaves`() = runTest {
        val gate = gate()
        gate.spend(18)

        neighbourUnits = 12
        gate.assertDeferred(RequestPriority.Prefetch)

        neighbourUnits = 0
        gate.take(RequestPriority.Prefetch)
    }

    @Test
    fun `a light neighbour leaves the reserves where they were`() = runTest {
        val gate = gate()
        gate.spend(14)
        neighbourUnits = 3

        gate.take(RequestPriority.Background)
    }

    @Test
    fun `a 403 pauses background and prefetch for several minutes`() = runTest {
        val gate = gate()
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)

        assertEquals(300, gate.assertDeferred(RequestPriority.Background).retryAfterSeconds)
        assertEquals(300, gate.assertDeferred(RequestPriority.Prefetch).retryAfterSeconds)
    }

    @Test
    fun `the user is still served while the API is off`() = runTest {
        val gate = gate()
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)

        gate.take()
    }

    @Test
    fun `the pause counts down and ends`() = runTest {
        val gate = gate()
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)

        delay(200_000)
        assertEquals(100, gate.assertDeferred(RequestPriority.Background).retryAfterSeconds)

        delay(100_001)
        gate.take(RequestPriority.Background)
    }

    @Test
    fun `an answer from the API ends the pause at once`() = runTest {
        val gate = gate()
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)
        gate.onResponse(statusCode = 200, limit = 30, remaining = 28, retryAfterSeconds = null)

        gate.take(RequestPriority.Background)
    }

    @Test
    fun `another 403 restarts the pause`() = runTest {
        val gate = gate()
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)
        delay(200_000)
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)

        assertEquals(300, gate.assertDeferred(RequestPriority.Background).retryAfterSeconds)
    }

    @Test
    fun `a failure that is not a 403 pauses nothing`() = runTest {
        val gate = gate()
        gate.onResponse(statusCode = 500, limit = 30, remaining = 29, retryAfterSeconds = null)

        gate.take(RequestPriority.Background)
    }

    @Test
    fun `a pause of zero turns the backoff off`() = runTest {
        val gate = gate(RateLimitConfig(jitterMs = 0, apiDisabledBackoffMs = 0))
        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)

        gate.take(RequestPriority.Background)
    }

    @Test
    fun `the monitor reports how long background work is paused`() = runTest {
        val monitor = RateLimitMonitor()
        val gate = RateLimitGate(
            clock = Clock { testScheduler.currentTime },
            monitor = monitor,
            persistence = RateLimitPersistence.None,
            config = RateLimitConfig(jitterMs = 0),
            random = Random(0),
        )

        gate.onResponse(statusCode = 403, limit = 30, remaining = 29, retryAfterSeconds = null)

        assertEquals(300_000L, monitor.stats.value.apiPausedForMs)
    }
}
