package com.anisync.android.data.freshness

import com.anisync.android.domain.RefreshMode
import com.anisync.android.domain.RefreshModes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LifetimesTest {

    @After
    fun backToAutomatic() = Lifetimes.use(RefreshMode.Automatic)

    @Test
    fun `automatic keeps the lifetimes the screens were built around`() {
        Lifetimes.use(RefreshMode.Automatic)

        assertEquals(30.minutes, Lifetimes.DISCOVER_RAILS)
        assertEquals(3.hours, Lifetimes.AIRING_SCHEDULE)
        assertEquals(2.minutes, Lifetimes.FEED_REVISIT)
        assertEquals(15.minutes, Lifetimes.LIBRARY)
        assertEquals(10.minutes, Lifetimes.PROFILE)
        assertEquals(10.minutes, Lifetimes.SEARCH_RESULT)
        assertEquals(2.minutes, Lifetimes.UNREAD_BADGE)
        assertTrue(Lifetimes.prefetch)
    }

    @Test
    fun `data saver lengthens what the plan lists`() {
        Lifetimes.use(RefreshMode.DataSaver)

        assertEquals(3.hours, Lifetimes.DISCOVER_RAILS)
        assertEquals(12.hours, Lifetimes.AIRING_SCHEDULE)
        assertEquals(15.minutes, Lifetimes.FEED_REVISIT)
        assertEquals(1.hours, Lifetimes.LIBRARY)
        assertEquals(1.hours, Lifetimes.PROFILE)
        assertEquals(1.hours, Lifetimes.SEARCH_RESULT)
        assertEquals(15.minutes, Lifetimes.UNREAD_BADGE)
        assertFalse(Lifetimes.prefetch)
    }

    @Test
    fun `manual keeps what a screen browses until it is pulled`() {
        Lifetimes.use(RefreshMode.Manual)

        assertEquals(Duration.INFINITE, Lifetimes.DISCOVER_RAILS)
        assertEquals(Duration.INFINITE, Lifetimes.AIRING_SCHEDULE)
        assertEquals(Duration.INFINITE, Lifetimes.FEED_REVISIT)
        assertEquals(Duration.INFINITE, Lifetimes.LIBRARY)
        assertEquals(Duration.INFINITE, Lifetimes.PROFILE)
        assertEquals(Duration.INFINITE, Lifetimes.UNREAD_BADGE)
        assertEquals(Duration.INFINITE, Lifetimes.ENTITY_PAGE)
        assertFalse(Lifetimes.prefetch)
    }

    @Test
    fun `manual still checks the account options daily and keeps a search for ten minutes`() {
        Lifetimes.use(RefreshMode.Manual)

        assertEquals(1.days, Lifetimes.USER_OPTIONS)
        assertEquals(10.minutes, Lifetimes.SEARCH_RESULT)
    }

    @Test
    fun `manual keeps the reviews list for half an hour because that screen has no pull`() {
        Lifetimes.use(RefreshMode.Automatic)
        assertEquals(5.minutes, Lifetimes.REVIEW_LIST)

        Lifetimes.use(RefreshMode.DataSaver)
        assertEquals(30.minutes, Lifetimes.REVIEW_LIST)

        Lifetimes.use(RefreshMode.Manual)
        assertEquals(30.minutes, Lifetimes.REVIEW_LIST)
    }

    @Test
    fun `the pull cooldown and the options screen never change`() {
        RefreshMode.entries.forEach { mode ->
            Lifetimes.use(mode)

            assertEquals(10.seconds, Lifetimes.PULL_COOLDOWN)
            assertEquals(2.minutes, Lifetimes.USER_OPTIONS_SCREEN)
        }
    }

    @Test
    fun `a title's details ladder triples on data saver and waits for a pull on manual`() {
        Lifetimes.use(RefreshMode.Automatic)
        assertEquals(3.hours, Lifetimes.details(3.hours))

        Lifetimes.use(RefreshMode.DataSaver)
        assertEquals(9.hours, Lifetimes.details(3.hours))

        Lifetimes.use(RefreshMode.Manual)
        assertEquals(Duration.INFINITE, Lifetimes.details(3.hours))
    }

    @Test
    fun `a lifetime read after the mode changes follows the new mode`() {
        val read = { Lifetimes.FEED_REVISIT }
        Lifetimes.use(RefreshMode.Automatic)
        assertEquals(2.minutes, read())

        Lifetimes.use(RefreshMode.DataSaver)
        assertEquals(15.minutes, read())
    }

    @Test
    fun `no mode makes a lifetime shorter than automatic's`() {
        val automatic = collect(RefreshMode.Automatic)

        listOf(RefreshMode.DataSaver, RefreshMode.Manual).forEach { mode ->
            collect(mode).forEachIndexed { index, lifetime ->
                assertTrue("lifetime $index in $mode", lifetime >= automatic[index])
            }
        }
    }

    private fun collect(mode: RefreshMode): List<Duration> {
        Lifetimes.use(mode)
        return listOf(
            Lifetimes.DISCOVER_RAILS, Lifetimes.AIRING_SCHEDULE, Lifetimes.FEED_REVISIT, Lifetimes.FORUM_OVERVIEW,
            Lifetimes.INBOX_FILTER, Lifetimes.CALENDAR, Lifetimes.LIBRARY, Lifetimes.USER_OPTIONS, Lifetimes.PROFILE,
            Lifetimes.SEARCH_RESULT, Lifetimes.UNREAD_BADGE, Lifetimes.VIEWER, Lifetimes.PEOPLE_COUNTS,
            Lifetimes.ENTITY_PAGE, Lifetimes.THREAD_PAGE, Lifetimes.ACTIVITY_PAGE, Lifetimes.REVIEW_LIST,
        )
    }

    @Test
    fun `android data saver turns automatic into data saver and nothing else`() {
        assertEquals(RefreshMode.DataSaver, RefreshModes.effective(RefreshMode.Automatic, androidDataSaver = true))
        assertEquals(RefreshMode.Automatic, RefreshModes.effective(RefreshMode.Automatic, androidDataSaver = false))
        assertEquals(RefreshMode.Manual, RefreshModes.effective(RefreshMode.Manual, androidDataSaver = true))
        assertEquals(RefreshMode.DataSaver, RefreshModes.effective(RefreshMode.DataSaver, androidDataSaver = false))
    }

    @Test
    fun `a stored name that no build knows reads as automatic`() {
        assertEquals(RefreshMode.Automatic, RefreshModes.fromName(null))
        assertEquals(RefreshMode.Automatic, RefreshModes.fromName("Eager"))
        assertEquals(RefreshMode.Manual, RefreshModes.fromName("Manual"))
        assertEquals(RefreshMode.DataSaver, RefreshModes.fromName("DataSaver"))
    }
}
