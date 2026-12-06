package com.anisync.android.worker

import com.anisync.android.data.freshness.InMemoryFreshness
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class AiringSyncProgressTest {

    private var now = 10_000_000L
    private val progress = AiringSyncProgress(InMemoryFreshness(), wallClock = { now })

    private val today = 1_796_169_600L

    @Test
    fun `a sync that never ran starts at the first page`() {
        assertEquals(1, progress.resumePage(owner = 1, windowStart = today))
    }

    @Test
    fun `an interrupted sync resumes after the last stored page`() {
        progress.pageStored(owner = 1, windowStart = today, page = 1)
        progress.pageStored(owner = 1, windowStart = today, page = 2)

        now += 5.minutes.inWholeMilliseconds

        assertEquals(3, progress.resumePage(owner = 1, windowStart = today))
    }

    @Test
    fun `a finished sync starts over`() {
        progress.pageStored(owner = 1, windowStart = today, page = 1)
        progress.finished(owner = 1)

        assertEquals(1, progress.resumePage(owner = 1, windowStart = today))
    }

    @Test
    fun `a resume that waited too long starts over`() {
        progress.pageStored(owner = 1, windowStart = today, page = 2)

        now += 30.minutes.inWholeMilliseconds

        assertEquals(1, progress.resumePage(owner = 1, windowStart = today))
    }

    @Test
    fun `a new day starts over because the window moved`() {
        progress.pageStored(owner = 1, windowStart = today, page = 2)

        assertEquals(1, progress.resumePage(owner = 1, windowStart = today + 86_400))
    }

    @Test
    fun `another account does not resume this one`() {
        progress.pageStored(owner = 1, windowStart = today, page = 2)

        assertEquals(1, progress.resumePage(owner = 2, windowStart = today))
        assertEquals(3, progress.resumePage(owner = 1, windowStart = today))
    }

    @Test
    fun `a clock set back starts over`() {
        progress.pageStored(owner = 1, windowStart = today, page = 2)

        now -= 60_000

        assertEquals(1, progress.resumePage(owner = 1, windowStart = today))
    }
}
