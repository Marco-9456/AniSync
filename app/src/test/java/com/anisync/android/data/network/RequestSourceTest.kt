package com.anisync.android.data.network

import com.anisync.android.data.util.InflightTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

class RequestSourceTest {

    @Test
    fun `a coroutine nobody tagged has no source`() = runTest {
        assertEquals(UNTAGGED_SOURCE, resolveRequestSource())
    }

    @Test
    fun `withRequestSource tags everything inside it and nothing after`() = runTest {
        val inside = withRequestSource("discover.rails") { resolveRequestSource() }

        assertEquals("discover.rails", inside)
        assertEquals(UNTAGGED_SOURCE, resolveRequestSource())
    }

    @Test
    fun `an inner tag wins and the outer one comes back`() = runTest {
        withRequestSource("outer") {
            assertEquals("inner", withRequestSource("inner") { resolveRequestSource() })
            assertEquals("outer", resolveRequestSource())
        }
    }

    @Test
    fun `a tag on launch reaches the coroutine it starts`() = runTest {
        var seen: String? = null
        launch(requestSource("library.sync")) { seen = resolveRequestSource() }.join()

        assertEquals("library.sync", seen)
    }

    @Test
    fun `a tag survives a dispatcher switch`() = runTest {
        val seen = withRequestSource("worker.airing") {
            withContext(Dispatchers.Default) { resolveRequestSource() }
        }

        assertEquals("worker.airing", seen)
    }

    @Test
    fun `a tag and a priority live side by side`() = runTest {
        val seen = withRequestSource("feed.page") {
            withRequestPriority(RequestPriority.Background) {
                resolveRequestSource() to resolveRequestPriority()
            }
        }

        assertEquals("feed.page" to RequestPriority.Background, seen)
    }

    @Test
    fun `shared work keeps the tag of the caller that started it`() = runTest {
        val tracker = InflightTracker()
        val release = CompletableDeferred<Unit>()

        val leader = async(requestSource("profile.open")) {
            tracker.deduplicate("key") {
                release.await()
                resolveRequestSource()
            }
        }
        val joiner = async(requestSource("feed.page")) {
            tracker.deduplicate<String>("key") { error("a joiner must not run its own block") }
        }
        testScheduler.advanceUntilIdle()
        release.complete(Unit)

        assertEquals("profile.open", leader.await())
        assertEquals("profile.open", joiner.await())
    }
}
