package com.anisync.android.data.network

import com.anisync.android.GetViewerQuery
import com.anisync.android.data.util.ApiError
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The gate as the app wires it to the ledger, over the real request stack: what the ledger guesses
 * other devices on the address spent decides how much the gate leaves.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NeighbourWiringTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    /** One viewer request. A gate that says no throws, which [viewer] does not hide. */
    private suspend fun ScenarioNetwork.viewer(priority: RequestPriority = RequestPriority.Interactive) =
        withRequestPriority(priority) {
            client.query(GetViewerQuery()).fetchPolicy(FetchPolicy.NetworkOnly).doNotStore(true).execute()
        }

    /** What the ledger recorded for a request, whether the gate let it through or not. */
    private suspend fun ScenarioNetwork.outcomeOf(priority: RequestPriority = RequestPriority.Interactive): RequestOutcome {
        try {
            viewer(priority)
        } catch (_: ApiError) {
            // The ledger holds what happened.
        } catch (_: ApolloException) {
            // A status the app does not turn into an ApiError until a repository sees it.
        }
        return ledger.state.value.recent.first().outcome
    }

    /** Two requests with a neighbour's units taken between them, so the ledger has something to see. */
    private suspend fun ScenarioNetwork.afterNeighboursSpend(units: Int) {
        viewer()
        neighbourSpends(units)
        viewer()
    }

    @Test
    fun `units a neighbour took show up in the ledger`() = runTest {
        val net = ScenarioNetwork(this)

        net.afterNeighboursSpend(12)

        assertEquals(12, net.ledger.unexplainedUnits())
    }

    @Test
    fun `an app alone on the address sees nothing unexplained`() = runTest {
        val net = ScenarioNetwork(this)

        repeat(5) { net.viewer() }

        assertEquals(0, net.ledger.unexplainedUnits())
    }

    @Test
    fun `background work leaves more once neighbours spend heavily`() = runTest {
        val net = ScenarioNetwork(this)
        net.afterNeighboursSpend(12)

        assertEquals(RequestOutcome.Deferred, net.outcomeOf(RequestPriority.Background))
    }

    @Test
    fun `the same background request goes out when nobody else is spending`() = runTest {
        val net = ScenarioNetwork(this)
        // The same 16 units left, spent by this app alone.
        repeat(14) { net.viewer() }

        assertEquals(RequestOutcome.Ok, net.outcomeOf(RequestPriority.Background))
    }

    @Test
    fun `a gate that does not read the ledger lets the background request go`() = runTest {
        val net = ScenarioNetwork(this, neighbourAware = false)
        net.afterNeighboursSpend(12)

        assertEquals(RequestOutcome.Ok, net.outcomeOf(RequestPriority.Background))
    }

    @Test
    fun `the user keeps a unit back once a neighbour has been seen`() = runTest {
        val net = ScenarioNetwork(this)
        net.afterNeighboursSpend(3)
        // 25 left after those two requests, take all but the last one.
        repeat(24) { net.viewer() }

        assertEquals(RequestOutcome.Refused, net.outcomeOf())
    }

    @Test
    fun `without the ledger the user spends the last unit`() = runTest {
        val net = ScenarioNetwork(this, neighbourAware = false)
        net.afterNeighboursSpend(3)
        repeat(24) { net.viewer() }

        assertEquals(RequestOutcome.Ok, net.outcomeOf())
    }

    @Test
    fun `a 403 from the server pauses background work, and the user's next answer ends it`() = runTest {
        var forbidden = true
        val net = ScenarioNetwork(
            this,
            chaos = Chaos { if (forbidden) Answer(403, it.limit, it.remaining, null) else it },
        )

        assertEquals(RequestOutcome.Failed, net.outcomeOf())
        forbidden = false

        assertEquals(RequestOutcome.Deferred, net.outcomeOf(RequestPriority.Background))
        assertEquals(RequestOutcome.Ok, net.outcomeOf())
        assertEquals(RequestOutcome.Ok, net.outcomeOf(RequestPriority.Background))
    }

    @Test
    fun `a 403 pause ends by itself after the backoff`() = runTest {
        var forbidden = true
        val net = ScenarioNetwork(
            this,
            chaos = Chaos { if (forbidden) Answer(403, it.limit, it.remaining, null) else it },
        )
        net.outcomeOf()
        forbidden = false

        delay(5 * 60_000L + 1)

        assertEquals(RequestOutcome.Ok, net.outcomeOf(RequestPriority.Background))
    }
}
