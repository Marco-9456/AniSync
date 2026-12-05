package com.anisync.android.worker

import com.anisync.android.domain.BackgroundSyncPlan
import com.anisync.android.domain.RefreshMode
import com.anisync.android.domain.WidgetSyncJob
import com.anisync.android.domain.WidgetSyncState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.hours

class BackgroundSyncTickTest {

    private val ran = mutableListOf<WidgetSyncJob>()

    private suspend fun tick(
        due: List<WidgetSyncJob> = WidgetSyncJob.entries,
        outcomes: Map<WidgetSyncJob, SyncOutcome> = emptyMap(),
    ) = runTick(due) { job ->
        ran += job
        outcomes[job] ?: SyncOutcome.Done
    }

    @Test
    fun `a tick with every job done is done`() = runTest {
        assertEquals(SyncOutcome.Done, tick())
        assertEquals(listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending), ran)
    }

    @Test
    fun `a tick with nothing due runs nothing and is done`() = runTest {
        assertEquals(SyncOutcome.Done, tick(due = emptyList()))
        assertEquals(emptyList<WidgetSyncJob>(), ran)
    }

    @Test
    fun `a retry ends the tick, so the next job never meets the same refusal`() = runTest {
        val end = tick(outcomes = mapOf(WidgetSyncJob.Airing to SyncOutcome.Retry))

        assertEquals(SyncOutcome.Retry, end)
        assertEquals(listOf(WidgetSyncJob.Airing), ran)
    }

    @Test
    fun `a failed job does not hold back the next, but the tick reads as failed`() = runTest {
        val end = tick(outcomes = mapOf(WidgetSyncJob.Airing to SyncOutcome.Failed))

        assertEquals(SyncOutcome.Failed, end)
        assertEquals(listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending), ran)
    }

    @Test
    fun `a retry after a failure still ends the tick as a retry`() = runTest {
        val end = tick(
            outcomes = mapOf(WidgetSyncJob.Airing to SyncOutcome.Failed, WidgetSyncJob.Trending to SyncOutcome.Retry),
        )

        assertEquals(SyncOutcome.Retry, end)
    }

    @Test
    fun `the airing schedule runs before the trending list whatever order the widgets were placed in`() = runTest {
        val placed = listOf(
            WidgetSyncState(WidgetSyncJob.Trending, ageMs = null, lifetime = 12.hours),
            WidgetSyncState(WidgetSyncJob.Airing, ageMs = null, lifetime = 3.hours),
        )

        tick(due = BackgroundSyncPlan.due(placed, RefreshMode.Automatic))

        assertEquals(listOf(WidgetSyncJob.Airing, WidgetSyncJob.Trending), ran)
    }
}
