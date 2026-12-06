package com.anisync.android.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class DataAgeTest {

    private val now = 10_000_000_000L
    private val lifetime = 15.minutes

    private fun shows(ageMs: Long?, mode: RefreshMode, lifetime: kotlin.time.Duration = this.lifetime) =
        DataAge.shows(ageMs?.let { now - it }, now, lifetime, mode)

    @Test
    fun `data inside its lifetime says nothing in Automatic`() {
        assertFalse(shows(14.minutes.inWholeMilliseconds, RefreshMode.Automatic))
    }

    @Test
    fun `data at its lifetime says how old it is in Automatic`() {
        assertTrue(shows(15.minutes.inWholeMilliseconds, RefreshMode.Automatic))
        assertTrue(shows(3.hours.inWholeMilliseconds, RefreshMode.Automatic))
    }

    @Test
    fun `Data saver follows the longer lifetime it is given`() {
        val longer = 1.hours
        assertFalse(shows(40.minutes.inWholeMilliseconds, RefreshMode.DataSaver, longer))
        assertTrue(shows(61.minutes.inWholeMilliseconds, RefreshMode.DataSaver, longer))
    }

    @Test
    fun `Manual always says how old the data is`() {
        assertTrue(shows(0L, RefreshMode.Manual, kotlin.time.Duration.INFINITE))
        assertTrue(shows(10.minutes.inWholeMilliseconds, RefreshMode.Manual, kotlin.time.Duration.INFINITE))
    }

    @Test
    fun `a resource never fetched says nothing in any mode`() {
        RefreshMode.entries.forEach { assertFalse(shows(null, it)) }
    }

    @Test
    fun `a clock set back says nothing in any mode`() {
        RefreshMode.entries.forEach { assertFalse(DataAge.shows(now + 60_000, now, lifetime, it)) }
    }
}
