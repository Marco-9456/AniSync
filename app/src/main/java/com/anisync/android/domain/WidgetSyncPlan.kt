package com.anisync.android.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * What the two syncs that only widgets read should be doing: the global airing schedule and the
 * trending list. They run while a widget that shows them is on the home screen and the person left
 * Update widgets in the background on, and they refresh at once when what they hold is stale.
 */
data class WidgetSyncPlan(
    val airing: Boolean,
    val airingNow: Boolean,
    val trending: Boolean,
    val trendingNow: Boolean,
) {
    companion object {
        fun of(
            enabled: Boolean,
            airingPlaced: Boolean,
            trendingPlaced: Boolean,
            airingFresh: Boolean,
            trendingFresh: Boolean,
        ): WidgetSyncPlan {
            val airing = enabled && airingPlaced
            val trending = enabled && trendingPlaced
            return WidgetSyncPlan(
                airing = airing,
                airingNow = airing && !airingFresh,
                trending = trending,
                trendingNow = trending && !trendingFresh,
            )
        }

        /**
         * When a periodic sync created now should first run. WorkManager runs a new periodic request
         * at once, so a sync that was cancelled and comes back would spend requests on data it fetched
         * minutes ago. Fresh data waits until it would go stale. Stale or unknown data is covered by
         * the sync asked for with [WidgetSyncPlan.airingNow] and [WidgetSyncPlan.trendingNow], so the
         * periodic one waits a whole [period].
         */
        fun firstRunIn(ageMs: Long?, lifetime: Duration, period: Duration): Duration {
            val age = ageMs?.milliseconds ?: return period
            if (age >= lifetime) return period
            return minOf(lifetime - age, period)
        }
    }
}
