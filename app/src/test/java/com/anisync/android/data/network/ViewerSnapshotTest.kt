package com.anisync.android.data.network

import com.anisync.android.data.ViewerSnapshot
import com.anisync.android.domain.Result
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ViewerSnapshotTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private fun TestScope.snapshot(net: ScenarioNetwork, owner: () -> Int = { 1 }) =
        ViewerSnapshot(net.client, owner, net.wallClock)

    @Test
    fun `nothing is held before the first fetch`() = runTest {
        assertNull(snapshot(ScenarioNetwork(this)).recent())
    }

    @Test
    fun `a fetched viewer is recent for two minutes`() = runTest {
        val net = ScenarioNetwork(this)
        val snapshot = snapshot(net)

        snapshot.fetch()
        assertEquals(3, snapshot.recent()?.viewer?.unreadNotificationCount)

        delay(118.seconds)
        assertNotNull(snapshot.recent())

        delay(3.seconds)
        assertNull(snapshot.recent())
    }

    @Test
    fun `the held answer remembers when its request left`() = runTest {
        val net = ScenarioNetwork(this)
        val snapshot = snapshot(net)
        delay(5.seconds)
        val left = net.wallClock()

        snapshot.fetch()
        delay(30.seconds)

        assertEquals(left, snapshot.recent()?.requestedAt)
    }

    @Test
    fun `fetching again replaces what is held and costs a request`() = runTest {
        val net = ScenarioNetwork(this)
        val snapshot = snapshot(net)

        snapshot.fetch()
        snapshot.fetch()

        assertEquals(2, net.seen.count { it == "GetViewer" })
    }

    @Test
    fun `another account does not see the viewer`() = runTest {
        val net = ScenarioNetwork(this)
        var owner = 1
        val snapshot = snapshot(net) { owner }
        snapshot.fetch()

        owner = 2
        assertNull(snapshot.recent())

        owner = 1
        assertNotNull(snapshot.recent())
    }

    @Test
    fun `an answer that lands after an account switch is not kept`() = runTest {
        val net = ScenarioNetwork(this)
        var owner = 1
        val snapshot = snapshot(net) { owner }

        val fetch = launch { snapshot.fetch() }
        delay(100)
        owner = 2
        fetch.join()

        owner = 1
        assertNull(snapshot.recent())
    }

    @Test
    fun `clearing drops the held viewer`() = runTest {
        val net = ScenarioNetwork(this)
        val snapshot = snapshot(net)
        snapshot.fetch()

        snapshot.clear()

        assertNull(snapshot.recent())
    }

    @Test
    fun `a failed fetch is an error and keeps nothing`() = runTest {
        val net = ScenarioNetwork(this, respond = { "null" })
        val snapshot = snapshot(net)

        val result = snapshot.fetch()

        assertTrue(result is Result.Error)
        assertNull(snapshot.recent())
    }
}
