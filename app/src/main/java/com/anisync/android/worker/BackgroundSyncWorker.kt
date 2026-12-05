package com.anisync.android.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.anisync.android.data.AppSettings
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import com.anisync.android.domain.BackgroundSyncPlan
import com.anisync.android.domain.WidgetSyncJob
import com.anisync.android.domain.WidgetSyncState
import com.anisync.android.widget.core.WidgetUse
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * The one periodic job behind the syncs only widgets read. It ticks at the shortest period among the
 * syncs a placed widget needs and runs whichever of them is due, the airing schedule first. When one
 * asks to be retried it stops there, because the next would meet the same refusal from the gate.
 */
@HiltWorker
class BackgroundSyncWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
    private val airing: AiringSync,
    private val trending: TrendingSync,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // A tick queued before the last widget went, or before the setting went off, has nothing to do.
        if (!appSettings.widgetsUpdateInBackground.value) return Result.success()
        val placed = buildList {
            if (WidgetUse.airing(appContext)) {
                add(WidgetSyncState(WidgetSyncJob.Airing, freshness.ageMs(FreshnessKey.AIRING_SCHEDULE), Lifetimes.AIRING_SCHEDULE))
            }
            if (WidgetUse.trending(appContext)) {
                add(WidgetSyncState(WidgetSyncJob.Trending, freshness.ageMs(FreshnessKey.TRENDING), Lifetimes.TRENDING))
            }
        }
        var failed = false
        for (job in BackgroundSyncPlan.due(placed, Lifetimes.current)) {
            // Every request a job makes yields to whatever the user is doing. When the budget is
            // short the gate refuses instead of waiting, and WorkManager reruns the tick.
            val outcome = when (job) {
                WidgetSyncJob.Airing ->
                    withRequestPriority(RequestPriority.Background, source = "worker.airing") { airing.run() }
                WidgetSyncJob.Trending ->
                    withRequestPriority(RequestPriority.Background, source = "worker.trending") { trending.run() }
            }
            when (outcome) {
                SyncOutcome.Retry -> return Result.retry()
                SyncOutcome.Failed -> failed = true
                SyncOutcome.Done -> Unit
            }
        }
        // A failed sync does not hold back the next one, but the tick still reads as failed in the work metrics.
        return if (failed) Result.failure() else Result.success()
    }
}
