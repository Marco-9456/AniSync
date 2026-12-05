package com.anisync.android.data.freshness

import com.anisync.android.GetViewerQuery
import com.anisync.android.cache.Cache
import com.anisync.android.data.network.NetLog
import com.anisync.android.data.network.ScenarioNetwork
import com.anisync.android.domain.RefreshMode
import com.apollographql.apollo.ApolloCall
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.api.SchemaCoordinatesMaxAgeProvider
import com.apollographql.cache.normalized.apolloStore
import com.apollographql.cache.normalized.clock
import com.apollographql.cache.normalized.fetchPolicy
import com.apollographql.cache.normalized.garbageCollect
import com.apollographql.cache.normalized.isFromCache
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * Apollo's max ages expire a cached page a few hours after it came down, whatever the freshness
 * store says. Manual promises a screen is refreshed only by a pull, so in Manual a read the store has
 * approved takes the cache as it is, and the daily cleanup leaves old fields alone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StaleInManualTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    @After
    fun backToAutomatic() {
        Lifetimes.use(RefreshMode.Automatic)
    }

    /** Three days on, past every max age the schema gives. */
    private fun threeDaysOnMillis() = System.currentTimeMillis() + 3 * 86_400_000L

    private suspend fun ScenarioNetwork.cacheTheViewer() {
        client.query(GetViewerQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute()
    }

    private fun ScenarioNetwork.laterCachedRead(): ApolloCall<GetViewerQuery.Data> =
        client.query(GetViewerQuery())
            .fetchPolicy(FetchPolicy.CacheFirst)
            .clock(threeDaysOnMillis().let { later -> { later } })

    private fun ScenarioNetwork.viewerRequests() = seen.count { it == "GetViewer" }

    @Test
    fun `only Manual lets a read take stale records`() {
        assertEquals(Duration.INFINITE, staleAllowedIn(RefreshMode.Manual))
        assertEquals(Duration.ZERO, staleAllowedIn(RefreshMode.Automatic))
        assertEquals(Duration.ZERO, staleAllowedIn(RefreshMode.DataSaver))
    }

    @Test
    fun `in Automatic a read past its max age asks again`() = runTest {
        Lifetimes.use(RefreshMode.Automatic)
        val net = ScenarioNetwork(this)
        net.cacheTheViewer()

        val response = net.laterCachedRead().allowStaleInManual().execute()

        assertFalse(response.isFromCache)
        assertEquals(2, net.viewerRequests())
    }

    @Test
    fun `in Data saver a read past its max age asks again`() = runTest {
        Lifetimes.use(RefreshMode.DataSaver)
        val net = ScenarioNetwork(this)
        net.cacheTheViewer()

        val response = net.laterCachedRead().allowStaleInManual().execute()

        assertFalse(response.isFromCache)
        assertEquals(2, net.viewerRequests())
    }

    @Test
    fun `in Manual a read past its max age comes from the cache`() = runTest {
        Lifetimes.use(RefreshMode.Manual)
        val net = ScenarioNetwork(this)
        net.cacheTheViewer()

        val response = net.laterCachedRead().allowStaleInManual().execute()

        assertTrue(response.isFromCache)
        assertNotNull(response.data)
        assertEquals(1, net.viewerRequests())
    }

    @Test
    fun `in Manual a page that was never cached still goes to the network`() = runTest {
        Lifetimes.use(RefreshMode.Manual)
        val net = ScenarioNetwork(this)

        val response = net.laterCachedRead().allowStaleInManual().execute()

        assertFalse(response.isFromCache)
        assertEquals(1, net.viewerRequests())
    }

    @Test
    fun `the cleanup keeps old fields in Manual and drops them otherwise`() = runTest {
        val maxAges = SchemaCoordinatesMaxAgeProvider(Cache.maxAges, defaultMaxAge = 1.days)
        val later = threeDaysOnMillis()

        val manual = ScenarioNetwork(this)
        manual.cacheTheViewer()
        manual.client.apolloStore.garbageCollect(
            maxAges,
            maxStale = staleAllowedIn(RefreshMode.Manual),
            clock = { later },
        )
        Lifetimes.use(RefreshMode.Manual)
        val kept = manual.laterCachedRead().fetchPolicy(FetchPolicy.CacheOnly).allowStaleInManual().execute()

        val automatic = ScenarioNetwork(this)
        automatic.cacheTheViewer()
        automatic.client.apolloStore.garbageCollect(
            maxAges,
            maxStale = staleAllowedIn(RefreshMode.Automatic),
            clock = { later },
        )
        val dropped = automatic.laterCachedRead().fetchPolicy(FetchPolicy.CacheOnly).execute()

        assertNotNull("Manual kept the record", kept.data)
        assertNull("Automatic collected it", dropped.data)
    }
}
