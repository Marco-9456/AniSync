package com.anisync.android.data.network

import com.anisync.android.data.LinkPreviewNetwork
import com.anisync.android.domain.parser.LinkPreviewKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What a link preview lookup sends over the real request stack, with and without the users. */
@OptIn(ExperimentalCoroutinesApi::class)
class LinkPreviewNetworkTest {

    private val alice = LinkPreviewKey("user", 0, "alice")
    private val bob = LinkPreviewKey("user", 0, "bob")
    private val anime = LinkPreviewKey("anime", 1)
    private val character = LinkPreviewKey("character", 2)

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private fun ScenarioNetwork.lookups(users: () -> Boolean) =
        LinkPreviewNetwork(dagger.Lazy { client }, users)

    @Test
    fun `each user is a request of one unit while user previews are on`() = runTest {
        val net = ScenarioNetwork(this)

        net.lookups { true }.fetch(setOf(alice, bob))

        assertEquals(listOf("GetUserPreview", "GetUserPreview"), net.seen)
        assertEquals(2, net.unitsCharged)
    }

    @Test
    fun `users cost nothing while user previews are off`() = runTest {
        val net = ScenarioNetwork(this)

        val found = net.lookups { false }.fetch(setOf(alice, bob))

        assertEquals(emptyList<String>(), net.seen)
        assertEquals(0, net.unitsCharged)
        assertTrue(found.isEmpty())
    }

    @Test
    fun `a title and a character beside a user still go out as one request when users are off`() = runTest {
        val net = ScenarioNetwork(this)

        net.lookups { false }.fetch(setOf(anime, alice, character))

        assertEquals(listOf("GetLinkPreviews"), net.seen)
    }

    @Test
    fun `the setting is read at each lookup, not when the lookup is built`() = runTest {
        val net = ScenarioNetwork(this)
        var on = false
        val lookups = net.lookups { on }

        lookups.fetch(setOf(alice))
        assertEquals(emptyList<String>(), net.seen)

        on = true
        lookups.fetch(setOf(alice))
        assertEquals(listOf("GetUserPreview"), net.seen)
    }
}
