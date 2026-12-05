package com.anisync.android.worker

import androidx.work.ListenableWorker

/** How one run of a background sync ended, which the job that owns the schedule turns into a WorkManager result. */
enum class SyncOutcome {
    Done,
    Retry,
    Failed;

    fun toResult(): ListenableWorker.Result = when (this) {
        Done -> ListenableWorker.Result.success()
        Retry -> ListenableWorker.Result.retry()
        Failed -> ListenableWorker.Result.failure()
    }
}
