package com.anisync.android.presentation.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RevisitCooldownTest {

    private var now = 9_000_000L
    private val cooldown = RevisitCooldown(lifetime = 2.minutes, wallClock = { now })

    @Test
    fun `the first visit is due`() {
        assertTrue(cooldown.due())
    }

    @Test
    fun `a visit inside the lifetime of the last fetch is not due`() {
        cooldown.fetched()

        now += 119_000
        assertFalse(cooldown.due())
    }

    @Test
    fun `a visit at the lifetime is due again`() {
        cooldown.fetched()

        now += 2.minutes.inWholeMilliseconds
        assertTrue(cooldown.due())
    }

    @Test
    fun `a fetch that comes back restarts the lifetime`() {
        cooldown.fetched()
        now += 3.minutes.inWholeMilliseconds
        assertTrue(cooldown.due())

        cooldown.fetched()
        now += 60_000
        assertFalse(cooldown.due())
    }

    @Test
    fun `a clock set back reads as due`() {
        cooldown.fetched()

        now -= 60_000
        assertTrue(cooldown.due())
    }

    @Test
    fun `a shorter window is due while the lifetime still holds`() {
        cooldown.fetched()

        now += 30_000
        assertFalse(cooldown.due())
        assertTrue(cooldown.due(within = 10.seconds))
    }

    @Test
    fun `a shorter window is not due inside it`() {
        cooldown.fetched()

        now += 9_999
        assertFalse(cooldown.due(within = 10.seconds))
    }

    @Test
    fun `a shorter window is due before any fetch and after a clock set back`() {
        assertTrue(cooldown.due(within = 10.seconds))

        cooldown.fetched()
        now -= 1_000
        assertTrue(cooldown.due(within = 10.seconds))
    }

    @Test
    fun `forgetting makes the next visit due`() {
        cooldown.fetched()
        cooldown.forget()

        assertTrue(cooldown.due())
    }
}
