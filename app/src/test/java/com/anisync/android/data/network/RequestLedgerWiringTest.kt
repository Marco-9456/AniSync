package com.anisync.android.data.network

import com.anisync.android.GetSearchTaxonomyQuery
import com.anisync.android.GetViewerQuery
import com.anisync.android.data.util.ApiError
import com.anisync.android.data.util.Clock
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.Result
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.interceptor.ApolloInterceptor
import com.apollographql.mockserver.MockResponse
import com.apollographql.mockserver.MockServer
import com.apollographql.mockserver.enqueueString
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

/**
 * The ledger as the app wires it: the Apollo interceptors stamp a request, the HTTP interceptor
 * records it, and a tag set on the calling coroutine arrives as the source.
 */
class RequestLedgerWiringTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private val mockServer = MockServer()

    @After
    fun tearDown() {
        mockServer.close()
    }

    private class FakeSession : SessionTokens {
        override fun getToken() = "t"
        override fun onSessionExpired() = Unit
    }

    private val clock = Clock { System.nanoTime() / 1_000_000 }
    private val ledger = RequestLedger(clock)
    private val gate = RateLimitGate(
        clock = clock,
        monitor = RateLimitMonitor(),
        persistence = RateLimitPersistence.None,
        config = RateLimitConfig(minGapMs = 0, jitterMs = 0),
        random = Random(0),
    )

    private val viewerJson =
        """{"data":{"Viewer":{"__typename":"User","id":1,"name":"n","avatar":null,"unreadNotificationCount":0,"options":null,"mediaListOptions":null,"bannerImage":null}}}"""

    private suspend fun client(): ApolloClient {
        val auth = FakeSession()
        return ApolloClient.Builder()
            .serverUrl(mockServer.url())
            .addHttpInterceptor(AniListHttpInterceptor(auth, gate, ledger))
            .httpExposeErrorBody(true)
            .addInterceptor(RequestCoalescer(), ApolloInterceptor.InsertionPoint.BeforeNetwork)
            .addInterceptor(
                AniListErrorInterceptor(auth, gate, RetryPolicy(RetryConfig(jitterMs = 0), Random(0))),
                ApolloInterceptor.InsertionPoint.BeforeNetwork,
            )
            .addInterceptor(RequestCostInterceptor(), ApolloInterceptor.InsertionPoint.BeforeNetwork)
            .build()
    }

    private fun answerWithBudget(remaining: Int, body: String = viewerJson) = MockResponse.Builder()
        .statusCode(200)
        .addHeader("Content-Type", "application/json")
        .addHeader("X-RateLimit-Limit", "30")
        .addHeader("X-RateLimit-Remaining", remaining.toString())
        .body(body)
        .build()

    @Test
    fun `a request is recorded with its operation, source, cost and the count the server reported`() = runTest {
        mockServer.enqueue(answerWithBudget(remaining = 28, body = """{"data":{"GenreCollection":[],"MediaTagCollection":[]}}"""))

        withRequestSource("search.taxonomy") { client().query(GetSearchTaxonomyQuery()).execute() }

        val entry = ledger.state.value.recent.single()
        assertEquals("GetSearchTaxonomy", entry.operation)
        assertEquals("search.taxonomy", entry.source)
        assertEquals(RequestPriority.Interactive, entry.priority)
        assertEquals("two roots, two units", 2, entry.cost)
        assertEquals(RequestOutcome.Ok, entry.outcome)
        assertEquals(200, entry.status)
        assertEquals(28, entry.remaining)
    }

    @Test
    fun `the stamp stays on the device`() = runTest {
        mockServer.enqueueString(viewerJson)

        client().query(GetViewerQuery()).execute()

        val headers = mockServer.takeRequest().headers.mapKeys { it.key.lowercase() }
        assertNull(headers[RequestStamp.HEADER.lowercase()])
        assertNull(headers[RequestCost.HEADER.lowercase()])
    }

    @Test
    fun `a request with no tag is attributed to nothing in particular`() = runTest {
        mockServer.enqueueString(viewerJson)

        client().query(GetViewerQuery()).execute()

        assertEquals(UNTAGGED_SOURCE, ledger.state.value.recent.single().source)
    }

    @Test
    fun `identical queries joined in flight are one network request`() = runTest {
        mockServer.enqueueString(viewerJson)
        val apollo = client()

        coroutineScope {
            List(3) { async { withRequestSource("a") { apollo.query(GetViewerQuery()).execute() } } }.awaitAll()
        }

        assertEquals(1, ledger.state.value.totalRequests)
        assertEquals(1, ledger.state.value.totalUnits)
    }

    @Test
    fun `a background request the gate bounces is recorded as deferred and costs nothing`() = runTest {
        mockServer.enqueue(answerWithBudget(remaining = 3))
        val apollo = client()
        apollo.query(GetViewerQuery()).execute()

        val result = withRequestPriority(RequestPriority.Background) {
            withRequestSource("worker.airing") {
                safeApiCall { apollo.query(GetSearchTaxonomyQuery()).execute() }
            }
        }

        assertTrue("was $result", (result as Result.Error).exception is ApiError.Deferred)
        val entry = ledger.state.value.recent.first()
        assertEquals(RequestOutcome.Deferred, entry.outcome)
        assertEquals("worker.airing", entry.source)
        assertEquals(RequestPriority.Background, entry.priority)
        assertEquals(0, entry.units)
        assertEquals("only the first request reached the server", 1, ledger.state.value.totalRequests)
    }

    @Test
    fun `the same query asked twice in a row is flagged as a repeat`() = runTest {
        mockServer.enqueueString(viewerJson)
        mockServer.enqueueString(viewerJson)
        val apollo = client()

        apollo.query(GetViewerQuery()).execute()
        apollo.query(GetViewerQuery()).execute()

        val (second, first) = ledger.state.value.recent
        assertNull(first.repeatGapMs)
        assertTrue(second.repeatGapMs != null)
        assertEquals(1, ledger.state.value.bySource.single().repeatUnits)
    }
}
