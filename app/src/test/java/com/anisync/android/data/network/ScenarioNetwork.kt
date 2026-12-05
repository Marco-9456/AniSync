package com.anisync.android.data.network

import com.anisync.android.cache.Cache.cache
import com.anisync.android.data.PeopleCountsMemory
import com.anisync.android.data.PeopleCountsSource
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.InMemoryFreshness
import com.anisync.android.data.util.Clock
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.interceptor.ApolloInterceptor
import com.apollographql.apollo.network.http.HttpEngine
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withContext
import okio.Buffer
import java.time.ZoneOffset
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.time.Duration.Companion.days

/**
 * The app's real request stack on virtual time, with AniList replaced by [FakeAniList].
 *
 * Everything from the Apollo interceptors down is production code: the coalescer, the error
 * interceptor, the cost stamp, [AniListHttpInterceptor], [RateLimitGate] and [RequestLedger]. Only
 * the socket is fake. A scenario drives repositories or operations through [client] and reads what
 * it cost from [ledger], so a unit budget is a measurement of the real chain, not arithmetic.
 *
 * Virtual time is shared: the gate's clock, `delay` and the test dispatcher all read the scheduler
 * of [scope], so a minute of pacing costs nothing and a run is reproducible.
 *
 * @param respond the `data` object AniList would answer an operation with. The default is an empty
 *   one, which the generated adapters read as every root field being null.
 */
internal class ScenarioNetwork(
    scope: TestScope,
    limit: Int = RateLimitWindow.DEFAULT_LIMIT,
    private val latencyMs: Long = SCENARIO_LATENCY_MS,
    private val respond: (operation: String) -> String = { emptyData(it) },
    /** Whether the gate reads the ledger's guess at what neighbours spent, as the app wires it. */
    neighbourAware: Boolean = true,
    /** Reshapes what the fake AniList answers, for a scenario that needs a status it never gives. */
    chaos: Chaos = Chaos.None,
) {
    private val scheduler = scope.testScheduler

    val clock = Clock { scheduler.currentTime }

    /** Epoch milliseconds on the scenario's clock, for anything that records when it happened. */
    val wallClock: () -> Long = { START_OF_DAY_UTC_MS + scheduler.currentTime }

    /** A scope that outlives any one script step and runs on the scenario's clock, as an app scope would. */
    val appScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
    val monitor = RateLimitMonitor()
    val server = FakeAniList(clock, limit = limit, windowStartMs = 0, chaos = chaos)
    val ledger = RequestLedger(
        clock = clock,
        wallClock = wallClock,
        capacity = LEDGER_CAPACITY,
        zone = ZoneOffset.UTC,
    )
    val gate = modelGate(
        clock,
        monitor,
        neighbours = if (neighbourAware) NeighbourSpend(ledger::unexplainedUnits) else NeighbourSpend.None,
    )

    /** What the app remembers between starts, on the same clock as everything else. */
    val freshness = FreshnessStore(
        persistence = InMemoryFreshness(),
        ownerId = { Assumed.ME },
        wallClock = wallClock,
    )

    /** Every operation name AniList was asked for, in the order it saw them, 429s included. */
    val seen = mutableListOf<String>()

    private val session = object : SessionTokens {
        override fun getToken() = "token"
        override fun onSessionExpired() = Unit
    }

    val client: ApolloClient = ApolloClient.Builder()
        .serverUrl("https://scenario.invalid/graphql")
        .httpEngine(ModelEngine())
        .dispatcher(StandardTestDispatcher(scheduler))
        // Outermost, so it sees the headers the Apollo layer stamped before the real one strips them.
        .addHttpInterceptor(PriceEcho())
        .addHttpInterceptor(AniListHttpInterceptor(session, gate, ledger))
        .httpExposeErrorBody(true)
        .addInterceptor(RequestCoalescer(session), ApolloInterceptor.InsertionPoint.BeforeNetwork)
        .addInterceptor(
            AniListErrorInterceptor(
                session,
                gate,
                RetryPolicy(RetryConfig(jitterMs = 0), Random(0)),
            ),
            ApolloInterceptor.InsertionPoint.BeforeNetwork,
        )
        .addInterceptor(RequestCostInterceptor(), ApolloInterceptor.InsertionPoint.BeforeNetwork)
        .cache(MemoryCacheFactory(maxSizeBytes = 10 * 1024 * 1024), defaultMaxAge = 1.days)
        .build()

    /** The follower and following totals, asked for through the source the app uses. */
    val peopleCounts = PeopleCountsSource(client, PeopleCountsMemory(wallClock))

    /** Units AniList charged for everything it served. */
    val unitsCharged: Int get() = ledger.state.value.totalUnits

    /** Takes [units] off the shared window the way another device on the address would. */
    fun neighbourSpends(units: Int) {
        repeat(units) { server.answer(1) }
    }

    private class Price(val units: Int, val operation: String) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Price>
    }

    /** Carries what the request costs and what it is down the chain to the fake engine. */
    private class PriceEcho : HttpInterceptor {
        override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
            val units = request.headers.intValue(RequestCost.HEADER) ?: 1
            val (operation, _) = RequestStamp.decode(
                request.headers.firstOrNull { it.name.equals(RequestStamp.HEADER, ignoreCase = true) }?.value,
            )
            return withContext(Price(units, operation)) { chain.proceed(request) }
        }
    }

    private inner class ModelEngine : HttpEngine {
        override suspend fun execute(request: HttpRequest): HttpResponse {
            val price = currentCoroutineContext()[Price]
            val operation = price?.operation ?: RequestStamp.UNKNOWN_OPERATION
            delay(latencyMs)
            seen += operation
            val answer = server.answer(price?.units ?: 1)

            val builder = HttpResponse.Builder(answer.status)
                .addHeader("Content-Type", "application/json")
            answer.limit?.let { builder.addHeader("X-RateLimit-Limit", it.toString()) }
            answer.remaining?.let { builder.addHeader("X-RateLimit-Remaining", it.toString()) }
            answer.retryAfterSeconds?.let { builder.addHeader("Retry-After", it.toString()) }
            val body = if (answer.status == 429) {
                """{"data":null,"errors":[{"message":"Too Many Requests.","status":429}]}"""
            } else {
                """{"data":${respond(operation)}}"""
            }
            return builder.body(Buffer().writeUtf8(body)).build()
        }

        override fun close() = Unit
    }

    companion object {
        /**
         * What AniList answers with when the scenario does not care about the content.
         *
         * Operations that keep their discriminating argument below `Page` get an empty page rather
         * than nothing, or the cache would answer `GetMediaFollowing(12)` from the null `Page` that
         * `GetMediaFollowing(11)` stored, and a scenario would count cache hits AniList never gives.
         */
        fun emptyData(operation: String): String = when (operation) {
            "GetMediaFollowing", "GetForumThreads" -> """{"Page":{}}"""
            "GetLinkPreviews" -> """{"mediaPage":{},"characterPage":{},"staffPage":{}}"""
            "GetViewer" -> """{"Viewer":{"__typename":"User","id":1,"name":"scenario","avatar":null,"unreadNotificationCount":3,"options":null,"mediaListOptions":null}}"""
            else -> "{}"
        }

        /** 2026-12-02 00:00 UTC, so day totals land on a fixed date. */
        const val START_OF_DAY_UTC_MS = 1_796_169_600_000L

        /**
         * A round trip that does not divide the 500 ms the profile waits before its second load,
         * so two requests never start and finish on the same tick and a join is never a tie break.
         */
        const val SCENARIO_LATENCY_MS = 400L

        /** Room for a whole day of workers, so no scenario loses entries to the ring. */
        const val LEDGER_CAPACITY = 5_000
    }
}
