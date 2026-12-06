package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NextAiringEpisodeTest {

    private val now = 1_800_000_000L

    private fun episode(airingAt: Long, snapshot: Int = 14_400) =
        NextAiringEpisode(episode = 5, airingAt = airingAt, timeUntilAiring = snapshot)

    @Test
    fun `an episode still to come counts down from the absolute time`() {
        assertEquals(3_600, episode(airingAt = now + 3_600).secondsLeft(now))
    }

    @Test
    fun `the count follows the clock and not the snapshot taken at fetch time`() {
        val held = episode(airingAt = now + 3_600, snapshot = 14_400)

        assertEquals(3_000, held.secondsLeft(now + 600))
    }

    @Test
    fun `an episode that aired since the fetch reads zero and keeps no stale countdown`() {
        // Fetched four hours before it aired, opened an hour after: the snapshot still says 14400.
        assertEquals(0, episode(airingAt = now - 3_600, snapshot = 14_400).secondsLeft(now))
    }

    @Test
    fun `the second it airs reads zero`() {
        assertEquals(0, episode(airingAt = now).secondsLeft(now))
    }

    @Test
    fun `an episode with no airing time falls back to the snapshot`() {
        assertEquals(14_400, episode(airingAt = 0, snapshot = 14_400).secondsLeft(now))
    }

    @Test
    fun `a negative snapshot with no airing time reads zero`() {
        assertEquals(0, episode(airingAt = 0, snapshot = -30).secondsLeft(now))
    }

    @Test
    fun `a far future time does not overflow`() {
        assertEquals(Int.MAX_VALUE, episode(airingAt = now + 10_000_000_000L).secondsLeft(now))
    }
}
