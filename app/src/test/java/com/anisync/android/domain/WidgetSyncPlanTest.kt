package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test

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
    fun `the setting off stops both`() {
        assertEquals(
            WidgetSyncPlan(airing = false, airingNow = false, trending = false, trendingNow = false),
            plan(enabled = false, airingFresh = false, trendingFresh = false),
        )
    }
}
