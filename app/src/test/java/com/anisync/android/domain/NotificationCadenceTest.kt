package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class NotificationCadenceTest {

    @Test
    fun `the choices are the ones a periodic job can honour`() {
        assertEquals(listOf(15, 30, 60, 180), NotificationIntervals.CHOICES)
        assertEquals(15, NotificationIntervals.DEFAULT)
    }

    @Test
    fun `a stored value that is not a choice becomes the nearest slower one`() {
        assertEquals(15, NotificationIntervals.coerce(0))
        assertEquals(15, NotificationIntervals.coerce(15))
        assertEquals(30, NotificationIntervals.coerce(20))
        assertEquals(60, NotificationIntervals.coerce(45))
        assertEquals(180, NotificationIntervals.coerce(120))
        assertEquals(180, NotificationIntervals.coerce(10_000))
    }

    @Test
    fun `an install opened in the last three days polls at the chosen cadence`() {
        NotificationIntervals.CHOICES.forEach { chosen ->
            assertEquals(chosen, Dormancy.effectiveMinutes(chosen, 0))
            assertEquals(chosen, Dormancy.effectiveMinutes(chosen, 3.days.inWholeMilliseconds - 1))
        }
    }

    @Test
    fun `after three days the poll is at most hourly`() {
        assertEquals(60, Dormancy.effectiveMinutes(15, 3.days.inWholeMilliseconds))
        assertEquals(60, Dormancy.effectiveMinutes(30, 10.days.inWholeMilliseconds))
        assertEquals(60, Dormancy.effectiveMinutes(60, 14.days.inWholeMilliseconds - 1))
    }

    @Test
    fun `a person who chose a slower cadence is never sped up`() {
        assertEquals(180, Dormancy.effectiveMinutes(180, 4.days.inWholeMilliseconds))
        assertEquals(180, Dormancy.effectiveMinutes(180, 20.days.inWholeMilliseconds))
    }

    @Test
    fun `after two weeks the poll is at most every three hours`() {
        assertEquals(180, Dormancy.effectiveMinutes(15, 14.days.inWholeMilliseconds))
        assertEquals(180, Dormancy.effectiveMinutes(60, 29.days.inWholeMilliseconds))
    }

    @Test
    fun `after thirty days the poll stops`() {
        assertNull(Dormancy.effectiveMinutes(15, 30.days.inWholeMilliseconds))
        assertNull(Dormancy.effectiveMinutes(180, 400.days.inWholeMilliseconds))
    }

    @Test
    fun `a clock that went backwards counts as just opened`() {
        assertEquals(15, Dormancy.effectiveMinutes(15, -5.hours.inWholeMilliseconds))
    }

    @Test
    fun `a poll that does not exist yet is created`() {
        assertEquals(ScheduleAction.Update, scheduleAction(effectiveMinutes = 15, scheduledMinutes = 0))
    }

    @Test
    fun `a poll at the right cadence is kept so its next run is not pushed back`() {
        assertEquals(ScheduleAction.Keep, scheduleAction(effectiveMinutes = 30, scheduledMinutes = 30))
    }

    @Test
    fun `a poll at the wrong cadence is replaced`() {
        assertEquals(ScheduleAction.Update, scheduleAction(effectiveMinutes = 60, scheduledMinutes = 15))
        assertEquals(ScheduleAction.Update, scheduleAction(effectiveMinutes = 15, scheduledMinutes = 180))
    }

    @Test
    fun `a paused poll is cancelled whether or not one exists`() {
        assertEquals(ScheduleAction.Cancel, scheduleAction(effectiveMinutes = null, scheduledMinutes = 60))
        assertEquals(ScheduleAction.Cancel, scheduleAction(effectiveMinutes = null, scheduledMinutes = 0))
    }

    @Test
    fun `a day of dormancy stays well inside the slow window`() {
        assertEquals(15, Dormancy.effectiveMinutes(15, 1.days.inWholeMilliseconds + 90.minutes.inWholeMilliseconds))
    }

    @Test
    fun `the poll runs at the chosen cadence when the switch, an account and the system all allow it`() {
        NotificationIntervals.CHOICES.forEach { chosen ->
            assertEquals(chosen, pollMinutes(switchedOn = true, signedIn = true, mayPost = true, chosen = chosen, sinceOpenedMs = 0))
        }
        assertEquals(60, pollMinutes(switchedOn = true, signedIn = true, mayPost = true, chosen = 15, sinceOpenedMs = 4.days.inWholeMilliseconds))
    }

    @Test
    fun `a switched off poll never runs, whatever the cadence`() {
        NotificationIntervals.CHOICES.forEach { chosen ->
            assertNull(pollMinutes(switchedOn = false, signedIn = true, mayPost = true, chosen = chosen, sinceOpenedMs = 0))
        }
    }

    @Test
    fun `a poll with nobody signed in or nowhere to post does not run`() {
        assertNull(pollMinutes(switchedOn = true, signedIn = false, mayPost = true, chosen = 15, sinceOpenedMs = 0))
        assertNull(pollMinutes(switchedOn = true, signedIn = true, mayPost = false, chosen = 15, sinceOpenedMs = 0))
    }

    @Test
    fun `a run that starts as the switch goes off cancels and does not schedule itself again`() {
        // The switch was turned off and the schedule cleared, so what the poll remembers is 0.
        val minutes = pollMinutes(switchedOn = false, signedIn = true, mayPost = true, chosen = 15, sinceOpenedMs = 0)

        assertEquals(ScheduleAction.Cancel, scheduleAction(minutes, scheduledMinutes = 0))
    }
}
