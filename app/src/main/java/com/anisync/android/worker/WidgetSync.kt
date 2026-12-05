package com.anisync.android.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.anisync.android.data.AppSettings
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.WidgetSyncPlan
import com.anisync.android.widget.core.WidgetUse
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the airing schedule sync and the trending sync scheduled only while something reads them.
 * Both feed widgets and nothing else, so they stand down when no widget that shows them is placed
 * or Update widgets in the background is off, and start again, with a sync at once if what they hold
 * is old, when a widget is placed or the setting comes back on.
 */
@Singleton
class WidgetSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
) {
    /** Makes the schedule match what is placed and what the person asked for. Cheap, safe to call often. */
    fun reconcile() {
        val airingLifetime = Lifetimes.AIRING_SCHEDULE
        val trendingLifetime = Lifetimes.TRENDING
        val airingAge = freshness.ageMs(FreshnessKey.AIRING_SCHEDULE)
        val trendingAge = freshness.ageMs(FreshnessKey.TRENDING)
        val plan = WidgetSyncPlan.of(
            enabled = appSettings.widgetsUpdateInBackground.value,
            airingPlaced = WidgetUse.airing(context),
            trendingPlaced = WidgetUse.trending(context),
            airingFresh = freshness.isFresh(FreshnessKey.AIRING_SCHEDULE, airingLifetime),
            trendingFresh = freshness.isFresh(FreshnessKey.TRENDING, trendingLifetime),
        )
        val workManager = WorkManager.getInstance(context)
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        if (plan.airing) {
            // Six hourly, not hourly. The query window is bucketed to the start of the day, so an
            // hourly run refetched three pages of near-identical data twenty four times over, and the
            // countdown users actually see is computed locally from each episode's airingAt.
            workManager.enqueueUniquePeriodicWork(
                AIRING_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AiringScheduleWorker>(AIRING_PERIOD.inWholeHours, TimeUnit.HOURS)
                    .setConstraints(network)
                    .setInitialDelay(WidgetSyncPlan.firstRunIn(airingAge, airingLifetime, AIRING_PERIOD).inWholeMilliseconds, TimeUnit.MILLISECONDS)
                    .build(),
            )
            if (plan.airingNow) AiringScheduleWorker.enqueueImmediate(context)
        } else {
            workManager.cancelUniqueWork(AIRING_NAME)
            AiringScheduleWorker.cancelImmediate(context)
        }

        if (plan.trending) {
            workManager.enqueueUniquePeriodicWork(
                TRENDING_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TrendingWorker>(TRENDING_PERIOD.inWholeHours, TimeUnit.HOURS)
                    .setConstraints(network)
                    .setInitialDelay(WidgetSyncPlan.firstRunIn(trendingAge, trendingLifetime, TRENDING_PERIOD).inWholeMilliseconds, TimeUnit.MILLISECONDS)
                    .build(),
            )
            if (plan.trendingNow) TrendingWorker.enqueueImmediate(context)
        } else {
            workManager.cancelUniqueWork(TRENDING_NAME)
            TrendingWorker.cancelImmediate(context)
        }
    }

    private companion object {
        const val AIRING_NAME = "AiringScheduleWorker"
        const val TRENDING_NAME = "TrendingWorker"
        val AIRING_PERIOD = 6.hours
        val TRENDING_PERIOD = 12.hours
    }
}
