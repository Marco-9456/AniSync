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
import com.anisync.android.domain.BackgroundSyncPlan
import com.anisync.android.domain.WidgetSyncJob
import com.anisync.android.domain.WidgetSyncPlan
import com.anisync.android.domain.WidgetSyncState
import com.anisync.android.widget.core.WidgetUse
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

/**
 * Keeps the airing schedule sync and the trending sync scheduled only while something reads them.
 * Both feed widgets and nothing else, so they stand down when no widget that shows them is placed
 * or Update widgets in the background is off, and start again, with a sync at once if what they hold
 * is old, when a widget is placed or the setting comes back on.
 *
 * Both run from one periodic job, [BackgroundSyncWorker]. Its name carries its period, so a change in
 * which widgets are placed that moves the period replaces the job instead of editing it in place.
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

        // The two periodic syncs an earlier version scheduled one by one, now run by the job below.
        workManager.cancelUniqueWork(LEGACY_AIRING_NAME)
        workManager.cancelUniqueWork(LEGACY_TRENDING_NAME)

        val placed = buildList {
            if (plan.airing) add(WidgetSyncState(WidgetSyncJob.Airing, airingAge, airingLifetime))
            if (plan.trending) add(WidgetSyncState(WidgetSyncJob.Trending, trendingAge, trendingLifetime))
        }
        val period = BackgroundSyncPlan.period(placed)
        if (period == null) {
            TICK_NAMES.forEach { workManager.cancelUniqueWork(it) }
        } else {
            val name = tickName(period)
            TICK_NAMES.filter { it != name }.forEach { workManager.cancelUniqueWork(it) }
            // Six hourly with the airing schedule, twelve hourly with the trending list alone. The
            // schedule's query window is bucketed to the start of the day, so an hourly run refetched
            // three pages of near-identical data twenty four times over, and the countdown users
            // actually see is computed locally from each episode's airingAt.
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            workManager.enqueueUniquePeriodicWork(
                name,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BackgroundSyncWorker>(period.inWholeHours, TimeUnit.HOURS)
                    .setConstraints(network)
                    .setInitialDelay((BackgroundSyncPlan.firstRunIn(placed) ?: period).inWholeMilliseconds, TimeUnit.MILLISECONDS)
                    .build(),
            )
        }

        if (plan.airing) {
            if (plan.airingNow) AiringScheduleWorker.enqueueImmediate(context)
        } else {
            AiringScheduleWorker.cancelImmediate(context)
        }
        if (plan.trending) {
            if (plan.trendingNow) TrendingWorker.enqueueImmediate(context)
        } else {
            TrendingWorker.cancelImmediate(context)
        }
    }

    private companion object {
        const val LEGACY_AIRING_NAME = "AiringScheduleWorker"
        const val LEGACY_TRENDING_NAME = "TrendingWorker"
        val TICK_NAMES = WidgetSyncJob.entries.map { tickName(it.period) }.distinct()

        fun tickName(period: Duration) = "BackgroundSync-${period.inWholeHours}h"
    }
}
