package com.anisync.android.worker

import com.anisync.android.domain.WidgetSyncJob

/**
 * Runs the [due] jobs in the order given and says how the tick ended. A job that asks to be retried
 * ends the tick there, because the next one would meet the same refusal from the gate. A job that
 * failed does not hold back the next, but the tick still reads as failed in the work metrics.
 */
internal suspend fun runTick(due: List<WidgetSyncJob>, run: suspend (WidgetSyncJob) -> SyncOutcome): SyncOutcome {
    var failed = false
    for (job in due) {
        when (run(job)) {
            SyncOutcome.Retry -> return SyncOutcome.Retry
            SyncOutcome.Failed -> failed = true
            SyncOutcome.Done -> Unit
        }
    }
    return if (failed) SyncOutcome.Failed else SyncOutcome.Done
}
