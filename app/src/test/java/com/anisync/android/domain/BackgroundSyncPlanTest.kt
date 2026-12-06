package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class BackgroundSyncPlanTest {

    private fun airing(age: Duration?, lifetime: Duration = 3.hours) =
        WidgetSyncState(WidgetSyncJob.Airing, age?.inWholeMilliseconds, lifetime)

    private fun trending(age: Duration?, lifetime: Duration = 12.hours) =
        WidgetSyncState(WidgetSyncJob.Trending, age?.inWholeMilliseconds, lifetime)

    private fun due(vararg placed: WidgetSyncState, mode: RefreshMode = RefreshMode.Automatic) =
        BackgroundSyncPlan.due(placed.toList(), mode)

    @Test
    fun `the tick is the shortest period among the placed jobs`() {
        assertEquals(6.hours, BackgroundSyncPlan.period(listOf(airing(null), trending(null))))
        assertEquals(6.hours, BackgroundSyncPlan.period(listOf(airing(null))))
        assertEquals(12.hours, BackgroundSyncPlan.period(listOf(trending(null))))
    }

    @Test
    fun `no placed job means nothing to schedule`() {
        assertNull(BackgroundSyncPlan.period(emptyList()))
        assertNull(BackgroundSyncPlan.firstRunIn(emptyList()))
        assertEquals(emptyList<WidgetSyncJob>(), BackgroundSyncPlan.due(emptyList(), RefreshMode.Automatic))
    }

    @Test
    fun `a job that was never fetched is due in every mode`() {
        for (mode in RefreshMode.entries) {
            assertEquals(
                listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending),
                due(airing(null), trending(null), mode = mode),
            )
        }
    }

    @Test
    fun `data fetched minutes ago is left alone`() {
        assertEquals(emptyList<WidgetSyncJob>(), due(airing(10.minutes), trending(10.minutes)))
    }

    @Test
    fun `automatic runs the schedule once it passes its lifetime and the trending list at its period`() {
        assertEquals(listOf(WidgetSyncJob.Airing), due(airing(3.hours), trending(6.hours)))
        assertEquals(listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending), due(airing(6.hours), trending(12.hours)))
    }

    @Test
    fun `a tick that comes a little early still counts as the turn of the job`() {
        assertEquals(listOf(WidgetSyncJob.Trending), due(trending(11.hours + 40.minutes)))
        assertEquals(emptyList<WidgetSyncJob>(), due(trending(11.hours + 20.minutes)))
    }

    @Test
    fun `data saver waits out the longer lifetime`() {
        val saverAiring = { age: Duration -> airing(age, lifetime = 12.hours) }
        val saverTrending = { age: Duration -> trending(age, lifetime = 24.hours) }

        assertEquals(emptyList<WidgetSyncJob>(), due(saverAiring(6.hours), saverTrending(12.hours), mode = RefreshMode.DataSaver))
        assertEquals(listOf(WidgetSyncJob.Airing), due(saverAiring(12.hours), saverTrending(12.hours), mode = RefreshMode.DataSaver))
        assertEquals(listOf(WidgetSyncJob.Trending), due(saverAiring(6.hours), saverTrending(24.hours), mode = RefreshMode.DataSaver))
    }

    @Test
    fun `manual follows each period because its lifetime never ends`() {
        val manualAiring = { age: Duration -> airing(age, lifetime = Duration.INFINITE) }
        val manualTrending = { age: Duration -> trending(age, lifetime = Duration.INFINITE) }

        assertEquals(emptyList<WidgetSyncJob>(), due(manualAiring(1.hours), manualTrending(6.hours), mode = RefreshMode.Manual))
        assertEquals(listOf(WidgetSyncJob.Airing), due(manualAiring(6.hours), manualTrending(6.hours), mode = RefreshMode.Manual))
        assertEquals(
            listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending),
            due(manualAiring(6.hours), manualTrending(12.hours), mode = RefreshMode.Manual),
        )
    }

    @Test
    fun `due jobs come back in order of value whatever order they were listed in`() {
        assertEquals(
            listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending),
            due(trending(12.hours), airing(6.hours)),
        )
    }

    @Test
    fun `only the placed jobs are considered`() {
        assertEquals(listOf(WidgetSyncJob.Trending), due(trending(12.hours)))
    }

    @Test
    fun `fresh data sets the first tick to when the earliest job goes stale`() {
        val placed = listOf(airing(1.hours), trending(1.hours))

        assertEquals(2.hours, BackgroundSyncPlan.firstRunIn(placed))
    }

    @Test
    fun `stale or unknown jobs wait a whole period because the sync asked for now covers them`() {
        assertEquals(6.hours, BackgroundSyncPlan.firstRunIn(listOf(airing(null), trending(null))))
        assertEquals(12.hours, BackgroundSyncPlan.firstRunIn(listOf(trending(null))))
        assertEquals(6.hours, BackgroundSyncPlan.firstRunIn(listOf(airing(4.hours), trending(null))))
    }

    @Test
    fun `the first tick is never later than one period`() {
        assertEquals(6.hours, BackgroundSyncPlan.firstRunIn(listOf(airing(10.minutes, lifetime = Duration.INFINITE))))
        assertEquals(11.hours, BackgroundSyncPlan.firstRunIn(listOf(trending(1.hours))))
    }
}
