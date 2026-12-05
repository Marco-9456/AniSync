package com.anisync.android.presentation.util

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressBurstTest {

    private val sent = mutableListOf<Pair<Int, Int>>()
    private val sentFor = mutableListOf<Int>()
    private var account = 1

    private fun TestScope.burst(
        saveTakes: Long = 0,
        held: (startedFrom: Int, settled: Int) -> Int? = { _, settled -> settled }
    ) = ProgressBurst(this, quietMs = 600, activeOwner = { account }) { startedFrom, settled, owner ->
        sent += startedFrom to settled
        sentFor += owner
        delay(saveTakes)
        held(startedFrom, settled)
    }

    @Test
    fun `ten quick taps send one save of the last count`() = runTest {
        val burst = burst()

        repeat(10) {
            burst.tap(rowProgress = 0, target = it + 1)
            advanceTimeBy(300)
        }
        advanceUntilIdle()

        assertEquals(listOf(0 to 10), sent)
        assertNull(burst.shown.value)
    }

    @Test
    fun `the running count is shown at once and cleared once the save is done`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 4, target = 5)
        assertEquals(5, burst.shown.value)
        burst.tap(rowProgress = 4, target = 6)
        assertEquals(6, burst.shown.value)
        advanceUntilIdle()

        assertNull(burst.shown.value)
    }

    @Test
    fun `a run that ends where it began sends nothing`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 5, target = 6)
        burst.tap(rowProgress = 5, target = 5)
        advanceUntilIdle()

        assertEquals(emptyList<Pair<Int, Int>>(), sent)
        assertNull(burst.shown.value)
    }

    @Test
    fun `nothing is sent before the quiet gap has passed`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 0, target = 1)
        advanceTimeBy(599)
        runCurrent()
        assertEquals(emptyList<Pair<Int, Int>>(), sent)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(0 to 1), sent)
    }

    @Test
    fun `taps further apart than the quiet gap save one by one`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 0, target = 1)
        advanceTimeBy(2_000)
        burst.tap(rowProgress = 1, target = 2)
        advanceUntilIdle()

        assertEquals(listOf(0 to 1, 1 to 2), sent)
    }

    @Test
    fun `a tap while a save is out waits for it and carries on from what it wrote`() = runTest {
        val burst = burst(saveTakes = 1_000)

        burst.tap(rowProgress = 0, target = 1)
        advanceTimeBy(700)
        runCurrent()
        assertEquals(listOf(0 to 1), sent)

        burst.tap(rowProgress = 0, target = 2)
        assertEquals(2, burst.shown.value)
        advanceUntilIdle()

        assertEquals(listOf(0 to 1, 1 to 2), sent)
        assertNull(burst.shown.value)
    }

    @Test
    fun `taps that arrive during a save that did not take are dropped`() = runTest {
        val burst = burst(saveTakes = 1_000, held = { startedFrom, _ -> startedFrom })

        burst.tap(rowProgress = 0, target = 1)
        advanceTimeBy(700)
        runCurrent()
        burst.tap(rowProgress = 0, target = 2)
        advanceUntilIdle()

        assertEquals(listOf(0 to 1), sent)
        assertNull(burst.shown.value)
    }

    @Test
    fun `an entry found changed elsewhere ends the run on AniList's count`() = runTest {
        val burst = burst(held = { _, _ -> 9 })

        burst.tap(rowProgress = 3, target = 4)
        advanceUntilIdle()

        assertNull(burst.shown.value)
        burst.tap(rowProgress = 9, target = 10)
        advanceUntilIdle()
        assertEquals(listOf(3 to 4, 9 to 10), sent)
    }

    @Test
    fun `a save that throws ends the run and the next tap starts a new one`() = runTest {
        var fail = true
        val burst = ProgressBurst(this, quietMs = 600) { startedFrom, settled, _ ->
            sent += startedFrom to settled
            if (fail) throw IllegalStateException("boom")
            settled
        }

        burst.tap(rowProgress = 0, target = 1)
        advanceUntilIdle()
        assertNull(burst.shown.value)

        fail = false
        burst.tap(rowProgress = 0, target = 1)
        advanceUntilIdle()

        assertEquals(listOf(0 to 1, 0 to 1), sent)
    }

    @Test
    fun `a run settles under the account it started under`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 0, target = 1)
        advanceUntilIdle()

        assertEquals(listOf(1), sentFor)
    }

    @Test
    fun `a run is dropped when another account is active by the time it settles`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 0, target = 1)
        burst.tap(rowProgress = 0, target = 2)
        advanceTimeBy(300)
        account = 2
        advanceUntilIdle()

        assertEquals(emptyList<Pair<Int, Int>>(), sent)
        assertNull(burst.shown.value)
    }

    @Test
    fun `the first tap under the new account starts a run of its own`() = runTest {
        val burst = burst()

        burst.tap(rowProgress = 0, target = 1)
        advanceTimeBy(300)
        account = 2
        advanceUntilIdle()
        burst.tap(rowProgress = 5, target = 6)
        advanceUntilIdle()

        assertEquals(listOf(5 to 6), sent)
        assertEquals(listOf(2), sentFor)
    }

    @Test
    fun `taps carried on after a save are dropped when the account changed during it`() = runTest {
        val burst = burst(saveTakes = 1_000)

        burst.tap(rowProgress = 0, target = 1)
        advanceTimeBy(700)
        runCurrent()
        burst.tap(rowProgress = 0, target = 2)
        account = 2
        advanceUntilIdle()

        assertEquals(listOf(0 to 1), sent)
        assertEquals(listOf(1), sentFor)
        assertNull(burst.shown.value)
    }
}
