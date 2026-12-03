package com.anisync.android.presentation.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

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
    fun `forgetting makes the next visit due`() {
        cooldown.fetched()
        cooldown.forget()

        assertTrue(cooldown.due())
    }
}
