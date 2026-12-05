package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class WidgetSyncPlanTest {

    private fun plan(
        enabled: Boolean = true,
        airingPlaced: Boolean = true,
        trendingPlaced: Boolean = true,
        airingFresh: Boolean = true,
        trendingFresh: Boolean = true,
    ) = WidgetSyncPlan.of(enabled, airingPlaced, trendingPlaced, airingFresh, trendingFresh)

    @Test
    fun `with every widget placed and fresh data both syncs are scheduled and neither runs now`() {
        assertEquals(WidgetSyncPlan(airing = true, airingNow = false, trending = true, trendingNow = false), plan())
    }

    @Test
    fun `no placed widget means no sync, whatever the data looks like`() {
        assertEquals(
            WidgetSyncPlan(airing = false, airingNow = false, trending = false, trendingNow = false),
            plan(airingPlaced = false, trendingPlaced = false, airingFresh = false, trendingFresh = false),
        )
    }

    @Test
    fun `a trending widget alone does not ask for the airing schedule and the reverse`() {
        assertEquals(WidgetSyncPlan(airing = false, airingNow = false, trending = true, trendingNow = false), plan(airingPlaced = false))
        assertEquals(WidgetSyncPlan(airing = true, airingNow = false, trending = false, trendingNow = false), plan(trendingPlaced = false))
    }

    @Test
    fun `stale data runs a sync at once and only for a sync that is scheduled`() {
        val stale = plan(airingFresh = false, trendingFresh = false, trendingPlaced = false)

        assertEquals(WidgetSyncPlan(airing = true, airingNow = true, trending = false, trendingNow = false), stale)
    }

    @Test
    fun `fresh data lets the new periodic sync wait until it would go stale`() {
        val ageMs = 80.minutes.inWholeMilliseconds

        assertEquals(100.minutes, WidgetSyncPlan.firstRunIn(ageMs, lifetime = 3.hours, period = 6.hours))
    }

    @Test
    fun `fresh data is never held longer than a period`() {
        val ageMs = 10.minutes.inWholeMilliseconds

        assertEquals(6.hours, WidgetSyncPlan.firstRunIn(ageMs, lifetime = 12.hours, period = 6.hours))
        assertEquals(6.hours, WidgetSyncPlan.firstRunIn(ageMs, lifetime = Duration.INFINITE, period = 6.hours))
    }

    @Test
    fun `stale or unknown data waits a whole period because the sync asked for now covers it`() {
        assertEquals(6.hours, WidgetSyncPlan.firstRunIn(null, lifetime = 3.hours, period = 6.hours))
        assertEquals(6.hours, WidgetSyncPlan.firstRunIn(3.hours.inWholeMilliseconds, lifetime = 3.hours, period = 6.hours))
        assertEquals(12.hours, WidgetSyncPlan.firstRunIn(5.hours.inWholeMilliseconds, lifetime = 3.hours, period = 12.hours))
    }

    @Test
    fun `the setting off stops both`() {
        assertEquals(
            WidgetSyncPlan(airing = false, airingNow = false, trending = false, trendingNow = false),
            plan(enabled = false, airingFresh = false, trendingFresh = false),
        )
    }
}
