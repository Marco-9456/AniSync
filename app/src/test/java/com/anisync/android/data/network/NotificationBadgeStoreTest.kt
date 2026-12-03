package com.anisync.android.data.network

import com.anisync.android.data.NotificationBadgeStore
import com.anisync.android.data.ViewerSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationBadgeStoreTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private fun TestScope.store(net: ScenarioNetwork) =
        NotificationBadgeStore(ViewerSnapshot(net.client, { 1 }, net.wallClock), net.wallClock)

    private fun ScenarioNetwork.viewerRequests() = seen.count { it == "GetViewer" }

    @Test
    fun `the first refresh asks and shows the count`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)

        store.refresh()

        assertEquals(1, net.viewerRequests())
        assertEquals(3, store.unreadCount.value)
    }

    @Test
    fun `returns inside two minutes ask once`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)

        repeat(4) {
            store.refresh()
            delay(25.seconds)
        }

        assertEquals(1, net.viewerRequests())
    }

    @Test
    fun `a return after two minutes asks again`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)
        store.refresh()

        delay(121.seconds)
        store.refresh()

        assertEquals(2, net.viewerRequests())
    }

    @Test
    fun `a count another request carried stands in for the ask`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)

        store.setFromServer(7, net.wallClock())
        store.refresh()

        assertEquals(0, net.viewerRequests())
        assertEquals(7, store.unreadCount.value)
    }

    @Test
    fun `a carried count older than two minutes does not`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)
        store.setFromServer(7, net.wallClock())

        delay(121.seconds)
        store.refresh()

        assertEquals(1, net.viewerRequests())
        assertEquals(3, store.unreadCount.value)
    }

    @Test
    fun `marking the inbox read lets the next return ask`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)
        store.refresh()

        delay(10.seconds)
        store.markedAllRead()
        store.refresh()

        assertEquals(2, net.viewerRequests())
    }

    @Test
    fun `a new account asks at once`() = runTest {
        val net = ScenarioNetwork(this)
        val store = store(net)
        store.refresh()

        store.reset()
        store.refresh()

        assertEquals(2, net.viewerRequests())
    }

    @Test
    fun `a failed ask keeps the last count and is asked again`() = runTest {
        val net = ScenarioNetwork(this, respond = { "null" })
        val store = store(net)
        store.setFromServer(5, net.wallClock())
        delay(121.seconds)

        store.refresh()
        store.refresh()

        assertEquals(2, net.viewerRequests())
        assertEquals(5, store.unreadCount.value)
    }
}
