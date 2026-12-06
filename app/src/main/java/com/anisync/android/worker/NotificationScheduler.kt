package com.anisync.android.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.anisync.android.data.NotificationCadence
import com.anisync.android.domain.NotificationIntervals
import com.anisync.android.domain.ScheduleAction
import com.anisync.android.domain.scheduleAction
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cadence: NotificationCadence,
) {
    companion object {
        private const val WORK_NAME = "notification_worker"
        private const val PLANNING_TIMER_NAME = "planning_alert_timer"
        private const val MIN_TIMER_DELAY_MS = 60_000L
    }

    private val workManager by lazy { WorkManager.getInstance(context) }

    /**
     * Puts the periodic poll at the cadence the setting and [com.anisync.android.domain.Dormancy]
     * ask for. A poll already at that cadence is left alone, so a start does not push its next run
     * back. Returns false when nothing should poll, which also takes down a poll that exists.
     */
    fun schedule(): Boolean {
        val minutes = cadence.effectiveMinutes()
        when (scheduleAction(minutes, cadence.scheduledMinutes())) {
            ScheduleAction.Cancel -> cancel()
            ScheduleAction.Keep -> enqueue(minutes!!, ExistingPeriodicWorkPolicy.KEEP)
            ScheduleAction.Update -> {
                enqueue(minutes!!, ExistingPeriodicWorkPolicy.UPDATE)
                // A slower poll leaves the premieres to timers, which only a run of the worker sets,
                // so one is asked for now instead of after the first slow wait.
                if (pollIsSlow()) armPlanningTimer(0)
            }
        }
        return minutes != null
    }

    /** The poll's own check. Moves the schedule when dormancy changed what it should be, false when it should stop. */
    fun adjust(): Boolean {
        val minutes = cadence.effectiveMinutes()
        if (scheduleAction(minutes, cadence.scheduledMinutes()) == ScheduleAction.Keep) return true
        return schedule()
    }

    /**
     * The app was opened, which ends any slowdown. Cheap enough for the main thread, the caller
     * follows it with [adjust] off the main thread to put the poll back.
     */
    fun markOpened() = cadence.markOpened()

    fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
        cancelPlanningTimer()
        cadence.setScheduledMinutes(0)
    }

    /** True while the poll is meant to run at all, which a timer's run checks before it spends anything. */
    fun polling(): Boolean = cadence.effectiveMinutes() != null

    /** True when the poll comes less often than the fastest choice, so a premiere can come due between two runs. */
    fun pollIsSlow(): Boolean = (cadence.effectiveMinutes() ?: 0) > NotificationIntervals.CHOICES.first()

    /**
     * One run of the Planning alerts alone, [delayMs] from now, for the premiere that comes due
     * before the poll gets there. It replaces any timer already set, so there is only ever one.
     */
    fun armPlanningTimer(delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<NotificationWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(MIN_TIMER_DELAY_MS), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(NotificationWorker.PLANNING_ONLY to true))
            .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniqueWork(PLANNING_TIMER_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelPlanningTimer() {
        workManager.cancelUniqueWork(PLANNING_TIMER_NAME)
    }

    private fun enqueue(minutes: Int, policy: ExistingPeriodicWorkPolicy) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = PeriodicWorkRequestBuilder<NotificationWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
            // The worker retries on AniList rate limits; wait out the limit window instead of
            // hammering again seconds later (default backoff starts at 30s).
            .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(WORK_NAME, policy, workRequest)
        cadence.setScheduledMinutes(minutes)
    }
}
