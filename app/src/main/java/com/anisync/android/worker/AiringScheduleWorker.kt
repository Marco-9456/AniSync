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
import com.anisync.android.domain.RefreshMode
import com.anisync.android.widget.core.WidgetUse
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * The airing sync as a WorkManager job, for the recurring schedule and for the one asked for at once
 * when a schedule widget is placed or Update widgets in the background comes back on.
 */
@HiltWorker
class AiringScheduleWorker @AssistedInject constructor(
    @Assisted val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val sync: AiringSync,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val INITIAL_WORK_NAME = "AiringScheduleWorkerInitial"

        /** Takes back a sync asked for with [enqueueImmediate] that has not run yet. */
        fun cancelImmediate(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(INITIAL_WORK_NAME)
        }

        /**
         * Asks for one sync now. KEEP, so an app start does not cancel a sync that is already
         * running or waiting to retry, which used to restart it from the first page.
         */
        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<AiringScheduleWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                INITIAL_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        // Only widgets read this table. A run queued before the last widget went, or before the
        // setting went off, has nothing to do.
        if (!appSettings.widgetsUpdateInBackground.value || !WidgetUse.airing(appContext)) return Result.success()
        // Data saver halves the cadence, six hourly runs against a twelve hour lifetime.
        if (Lifetimes.current == RefreshMode.DataSaver &&
            freshness.isFresh(FreshnessKey.AIRING_SCHEDULE, Lifetimes.AIRING_SCHEDULE)
        ) {
            return Result.success()
        }
        // Every request this run makes yields to whatever the user is doing. When the
        // budget is short the gate refuses instead of waiting, and WorkManager reruns us.
        return withRequestPriority(RequestPriority.Background, source = "worker.airing") { sync.run().toResult() }
    }
}
