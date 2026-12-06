package com.anisync.android.presentation.profile

import com.anisync.android.domain.ActivityRoot
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.UserActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileExtraActivitiesTest {

    private fun activity(id: Int) = UserActivity(
        id = id,
        type = ActivityType.TEXT,
        timestamp = id * 1_000L,
    )

    @Test
    fun `the status filter asks for the status page`() {
        assertEquals(setOf(ActivityRoot.TEXT), ProfileActivityFilter.STATUS.extraRoots(own = true))
        assertEquals(setOf(ActivityRoot.TEXT), ProfileActivityFilter.STATUS.extraRoots(own = false))
    }

    @Test
    fun `the messages filter asks for the sent page on your own profile only`() {
        assertEquals(
            setOf(ActivityRoot.RECEIVED, ActivityRoot.SENT),
            ProfileActivityFilter.MESSAGES.extraRoots(own = true),
        )
        assertEquals(setOf(ActivityRoot.RECEIVED), ProfileActivityFilter.MESSAGES.extraRoots(own = false))
    }

    @Test
    fun `the filters the profile feed already covers ask for nothing`() {
        for (filter in listOf(
            ProfileActivityFilter.ALL,
            ProfileActivityFilter.LISTS,
            ProfileActivityFilter.REVIEWS,
            ProfileActivityFilter.THREADS,
            ProfileActivityFilter.COMMENTS,
        )) {
            assertTrue("$filter", filter.extraRoots(own = true).isEmpty())
        }
    }

    @Test
    fun `a filter that has not been asked for is due`() {
        assertTrue(ProfileExtraActivities().shouldAsk(ProfileActivityFilter.STATUS))
    }

    @Test
    fun `a filter on its way is not asked for again`() {
        val state = ProfileExtraActivities().asking(ProfileActivityFilter.STATUS)

        assertFalse(state.shouldAsk(ProfileActivityFilter.STATUS))
        assertFalse(state.shouldAsk(ProfileActivityFilter.STATUS, force = true))
        assertTrue(state.shouldAsk(ProfileActivityFilter.MESSAGES))
    }

    @Test
    fun `an answered filter keeps its answer`() {
        val state = ProfileExtraActivities()
            .asking(ProfileActivityFilter.STATUS)
            .answered(ProfileActivityFilter.STATUS, listOf(activity(1), activity(2)), epoch = 0)

        assertFalse(state.shouldAsk(ProfileActivityFilter.STATUS))
        assertEquals(listOf(1, 2), state.activities.map { it.id })
        assertTrue(state.loading.isEmpty())
    }

    @Test
    fun `an answered filter is asked again on a retry`() {
        val state = ProfileExtraActivities()
            .answered(ProfileActivityFilter.STATUS, listOf(activity(1)), epoch = 0)

        assertTrue(state.shouldAsk(ProfileActivityFilter.STATUS, force = true))
    }

    @Test
    fun `two filters share one list without repeating an activity`() {
        val state = ProfileExtraActivities()
            .answered(ProfileActivityFilter.STATUS, listOf(activity(1), activity(2)), epoch = 0)
            .answered(ProfileActivityFilter.MESSAGES, listOf(activity(2), activity(3)), epoch = 0)

        assertEquals(listOf(1, 2, 3), state.activities.map { it.id })
    }

    @Test
    fun `a failed filter is marked and asked again`() {
        val state = ProfileExtraActivities()
            .asking(ProfileActivityFilter.MESSAGES)
            .failed(ProfileActivityFilter.MESSAGES, epoch = 0)

        assertTrue(ProfileActivityFilter.MESSAGES in state.failed)
        assertTrue(state.loading.isEmpty())
        assertTrue(state.shouldAsk(ProfileActivityFilter.MESSAGES))
    }

    @Test
    fun `asking again clears the failure`() {
        val state = ProfileExtraActivities()
            .failed(ProfileActivityFilter.MESSAGES, epoch = 0)
            .asking(ProfileActivityFilter.MESSAGES)

        assertTrue(state.failed.isEmpty())
        assertTrue(ProfileActivityFilter.MESSAGES in state.loading)
    }

    @Test
    fun `a pull starts over`() {
        val state = ProfileExtraActivities()
            .answered(ProfileActivityFilter.STATUS, listOf(activity(1)), epoch = 0)
            .cleared()

        assertTrue(state.activities.isEmpty())
        assertTrue(state.shouldAsk(ProfileActivityFilter.STATUS))
    }

    @Test
    fun `an answer that was on its way when a pull started is dropped`() {
        val asked = ProfileExtraActivities().asking(ProfileActivityFilter.STATUS)
        val epoch = asked.epoch
        val afterPull = asked.cleared()

        val late = afterPull.answered(ProfileActivityFilter.STATUS, listOf(activity(1)), epoch)

        assertEquals(afterPull, late)
        assertTrue(late.shouldAsk(ProfileActivityFilter.STATUS))
    }

    @Test
    fun `a failure that was on its way when a pull started is dropped`() {
        val asked = ProfileExtraActivities().asking(ProfileActivityFilter.STATUS)
        val epoch = asked.epoch
        val afterPull = asked.cleared()

        assertEquals(afterPull, afterPull.failed(ProfileActivityFilter.STATUS, epoch))
    }
}
