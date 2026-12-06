package com.anisync.android.data.network

import com.anisync.android.AiringScheduleQuery
import com.anisync.android.GetViewerQuery
import com.anisync.android.data.DiscoverRepositoryImpl
import com.anisync.android.data.ReviewListMemory
import com.anisync.android.type.MediaType
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The scenario harness proving itself: real repositories over the real request stack, and a
 * ledger that agrees with the server's own count to the unit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScenarioNetworkTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    /** Discover's six rails on the anime tab, the way `DiscoverViewModel.loadDiscoveryData` asks. */
    private suspend fun ScenarioNetwork.openDiscoverAnime() {
        val repository = DiscoverRepositoryImpl(client, ReviewListMemory(System::currentTimeMillis) { Assumed.ME })
        coroutineScope {
            listOf(
                async { repository.getTrending(MediaType.ANIME) },
                async { repository.getPopular(MediaType.ANIME) },
                async { repository.getNotYetReleased(MediaType.ANIME) },
                async { repository.getNewlyAdded(MediaType.ANIME) },
                async { repository.getRecentReviews(mediaType = MediaType.ANIME, page = 1) },
                async {
                    client.query(
                        AiringScheduleQuery(
                            page = Optional.present(1),
                            perPage = Optional.present(50),
                            airingAtGreater = Optional.present(0),
                            airingAtLesser = Optional.present(86_400),
                        ),
                    ).fetchPolicy(FetchPolicy.NetworkFirst).execute()
                },
            ).awaitAll()
        }
    }

    @Test
    fun `opening Discover on anime is six requests of one unit`() = runTest {
        val net = ScenarioNetwork(this)

        net.openDiscoverAnime()

        assertEquals(6, net.seen.size)
        assertEquals(6, net.unitsCharged)
        assertEquals("the ledger and the server agree", net.server.unitsServed, net.unitsCharged)
        assertEquals(0, net.server.rateLimited)
    }

    @Test
    fun `the ledger names every request and its source`() = runTest {
        val net = ScenarioNetwork(this)

        withRequestSource("discover.rails") { net.openDiscoverAnime() }

        val state = net.ledger.state.value
        assertEquals(listOf("discover.rails"), state.bySource.map { it.source })
        assertEquals(6, state.byOperation.sumOf { it.requests })
        assertEquals(3, state.byOperation.single { it.operation == "GetMediaBySort" }.requests)
        assertEquals(1, state.byOperation.single { it.operation == "GetUpcomingMedia" }.requests)
    }

    @Test
    fun `a second open costs the same again because nothing is remembered`() = runTest {
        val net = ScenarioNetwork(this)

        net.openDiscoverAnime()
        net.openDiscoverAnime()

        assertEquals(12, net.unitsCharged)
    }

    @Test
    fun `a burst past the window is paced, not refused`() = runTest {
        val net = ScenarioNetwork(this)

        repeat(3) { net.openDiscoverAnime() }

        assertEquals(18, net.unitsCharged)
        assertEquals(0, net.server.rateLimited)
        assertEquals("requests were spaced by the gate", true, testScheduler.currentTime >= 17 * 120L)
    }

    @Test
    fun `a neighbour's spend shows up as unexplained units`() = runTest {
        val net = ScenarioNetwork(this)

        net.client.query(GetViewerQuery()).execute()
        net.neighbourSpends(6)
        net.client.query(GetViewerQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute()

        assertEquals(6, net.ledger.state.value.unexplainedUnits)
    }
}
