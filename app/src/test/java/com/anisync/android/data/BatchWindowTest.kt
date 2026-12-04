package com.anisync.android.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class BatchWindowTest {

    private val fetches = mutableListOf<Set<Int>>()

    /** A window whose lookup answers every key with its own name, and notes which keys it was asked for. */
    private fun TestScope.window(
        answer: suspend (Set<Int>) -> Map<Int, String> = { keys -> keys.associateWith { "item $it" } }
    ) = BatchWindow<Int, String>(
        window = 100.milliseconds,
        scope = backgroundScope,
        fetch = { keys ->
            fetches += keys
            answer(keys)
        }
    )

    @Test
    fun `callers inside one window share a single lookup`() = runTest {
        val batch = window()

        val first = async { batch.get(listOf(1, 2)) }
        val second = async { batch.get(listOf(2, 3)) }
        val third = async { batch.get(listOf(4)) }
        first.await()
        second.await()
        third.await()

        assertEquals(listOf(setOf(1, 2, 3, 4)), fetches)
    }

    @Test
    fun `each caller gets the answers for its own keys only`() = runTest {
        val batch = window()

        val first = async { batch.get(listOf(1, 2)) }
        val second = async { batch.get(listOf(2, 3)) }

        assertEquals(mapOf(1 to "item 1", 2 to "item 2"), first.await())
        assertEquals(mapOf(2 to "item 2", 3 to "item 3"), second.await())
    }

    @Test
    fun `a caller after the window closes opens a new lookup`() = runTest {
        val batch = window()

        batch.get(listOf(1))
        batch.get(listOf(2))

        assertEquals(listOf(setOf(1), setOf(2)), fetches)
    }

    @Test
    fun `the lookup waits for the window before it goes out`() = runTest {
        val batch = window()

        val answer = async { batch.get(listOf(1)) }
        advanceTimeBy(99)
        runCurrent()
        assertTrue(fetches.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, fetches.size)
        answer.await()
    }

    @Test
    fun `a key already in flight is not asked for again`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val batch = window { keys ->
            gate.await()
            keys.associateWith { "item $it" }
        }

        val first = async { batch.get(listOf(1, 2)) }
        advanceTimeBy(150)
        runCurrent()
        val second = async { batch.get(listOf(2, 3)) }
        advanceTimeBy(150)
        runCurrent()
        gate.complete(Unit)

        assertEquals(mapOf(1 to "item 1", 2 to "item 2"), first.await())
        assertEquals(mapOf(2 to "item 2", 3 to "item 3"), second.await())
        assertEquals(listOf(setOf(1, 2), setOf(3)), fetches)
    }

    @Test
    fun `a key the lookup had nothing for is missing from the answer`() = runTest {
        val batch = window { keys -> keys.filter { it != 2 }.associateWith { "item $it" } }

        assertEquals(mapOf(1 to "item 1"), batch.get(listOf(1, 2)))
    }

    @Test
    fun `a failed lookup answers nothing and the keys can be asked for again`() = runTest {
        var failing = true
        val batch = window { keys ->
            if (failing) error("offline")
            keys.associateWith { "item $it" }
        }

        assertEquals(emptyMap<Int, String>(), batch.get(listOf(1)))

        failing = false
        assertEquals(mapOf(1 to "item 1"), batch.get(listOf(1)))
        assertEquals(2, fetches.size)
    }

    @Test
    fun `a caller that leaves does not take the lookup with it`() = runTest {
        val batch = window()

        val leaver = async { batch.get(listOf(1)) }
        val stayer = async { batch.get(listOf(2)) }
        delay(10)
        leaver.cancel()

        assertEquals(mapOf(2 to "item 2"), stayer.await())
        assertEquals(listOf(setOf(1, 2)), fetches)
    }

    @Test
    fun `asking for nothing asks for nothing`() = runTest {
        val batch = window()

        assertEquals(emptyMap<Int, String>(), batch.get(emptyList()))
        assertTrue(fetches.isEmpty())
    }
}
