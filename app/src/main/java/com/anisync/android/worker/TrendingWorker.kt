package com.anisync.android.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.anisync.android.data.AppSettings
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import com.anisync.android.widget.core.WidgetUse
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * The trending sync asked for at once, when the trending widget is placed or Update widgets in the
 * background comes back on. The recurring runs go through [BackgroundSyncWorker].
 */
@HiltWorker
class TrendingWorker @AssistedInject constructor(
    @Assisted val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val sync: TrendingSync,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val INITIAL_WORK_NAME = "TrendingWorkerInitial"

        /** A sync now, for a widget just placed or the setting just switched on. KEEP, so a running one is not restarted. */
        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<TrendingWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(INITIAL_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun cancelImmediate(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(INITIAL_WORK_NAME)
        }
    }

    override suspend fun doWork(): Result {
        // Only the trending widget reads this list, and a run queued before a tick filled it has
        // nothing to do. In Manual the lifetime never ends, so only a list never fetched is worth a run.
        if (!appSettings.widgetsUpdateInBackground.value || !WidgetUse.trending(appContext)) return Result.success()
        if (freshness.isFresh(FreshnessKey.TRENDING, Lifetimes.TRENDING)) return Result.success()
        // Every request this run makes yields to whatever the user is doing. When the
        // budget is short the gate refuses instead of waiting, and WorkManager reruns us.
        return withRequestPriority(RequestPriority.Background, source = "worker.trending") { sync.run().toResult() }
    }
}
