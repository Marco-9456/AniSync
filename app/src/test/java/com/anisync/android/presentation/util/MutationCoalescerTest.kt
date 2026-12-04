package com.anisync.android.presentation.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MutationCoalescerTest {

    private val sent = mutableListOf<Pair<Int, Boolean>>()

    private fun TestScope.coalescer(
        commit: suspend (Int, Boolean) -> Boolean = { key, value ->
            sent += key to value
            true
        }
    ) = MutationCoalescer(backgroundScope, debounceMs = 500, commit = commit)

    @Test
    fun `a burst of taps sends the last value once`() = runTest {
        val coalescer = coalescer()
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(100)
        coalescer.submit(1, false)
        advanceTimeBy(100)
        coalescer.submit(1, true)
        advanceTimeBy(499)
        runCurrent()
        assertTrue(sent.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(1 to true), sent)
    }

    @Test
    fun `a burst that ends where it began sends nothing`() = runTest {
        val coalescer = coalescer()
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(100)
        coalescer.submit(1, false)
        advanceTimeBy(2_000)
        runCurrent()

        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a tap while a commit is out does not cut it and is sent after it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val coalescer = coalescer { key, value ->
            sent += key to value
            if (sent.size == 1) gate.await()
            true
        }
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf(1 to true), sent)

        coalescer.submit(1, false)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(listOf(1 to true), sent)

        gate.complete(Unit)
        runCurrent()
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf(1 to true, 1 to false), sent)
    }

    @Test
    fun `a tap that agrees with the commit that was out sends nothing more`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val coalescer = coalescer { key, value ->
            sent += key to value
            gate.await()
            true
        }
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(500)
        runCurrent()
        coalescer.submit(1, true)
        gate.complete(Unit)
        runCurrent()
        advanceTimeBy(2_000)
        runCurrent()

        assertEquals(listOf(1 to true), sent)
    }

    @Test
    fun `a failed commit keeps the baseline so the next tap tries again`() = runTest {
        var accept = false
        val coalescer = coalescer { key, value ->
            sent += key to value
            accept
        }
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(500)
        runCurrent()
        accept = true
        coalescer.submit(1, true)
        advanceTimeBy(500)
        runCurrent()

        assertEquals(listOf(1 to true, 1 to true), sent)
    }

    @Test
    fun `a reset drops the value waiting behind a commit`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val coalescer = coalescer { key, value ->
            sent += key to value
            gate.await()
            false
        }
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(500)
        runCurrent()
        coalescer.submit(1, false)
        coalescer.reset(1, true)
        gate.complete(Unit)
        runCurrent()
        advanceTimeBy(2_000)
        runCurrent()

        assertEquals(listOf(1 to true), sent)
    }

    @Test
    fun `a cancel drops a value that has not gone out`() = runTest {
        val coalescer = coalescer()
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(100)
        coalescer.cancel(1)
        advanceTimeBy(2_000)
        runCurrent()

        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a cancel leaves a commit that is out to finish`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var finished = false
        val coalescer = coalescer { key, value ->
            sent += key to value
            gate.await()
            finished = true
            true
        }
        coalescer.seed(1, false)

        coalescer.submit(1, true)
        advanceTimeBy(500)
        runCurrent()
        coalescer.cancel(1)
        gate.complete(Unit)
        runCurrent()

        assertTrue(finished)
    }

    @Test
    fun `keys are coalesced apart`() = runTest {
        val coalescer = coalescer()
        coalescer.seed(1, false)
        coalescer.seed(2, false)

        coalescer.submit(1, true)
        coalescer.submit(2, true)
        advanceTimeBy(500)
        runCurrent()

        assertEquals(setOf(1 to true, 2 to true), sent.toSet())
    }
}
