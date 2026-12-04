package com.anisync.android.data

import com.anisync.android.domain.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class ResultMemoryTest {

    private var now = 5_000_000L
    private val memory = ResultMemory<String, Int>(lifetime = 10.minutes, capacity = 3, wallClock = { now })
    private var loads = 0

    private suspend fun load(key: String = "a", refresh: Boolean = false, value: Int = 1) =
        memory.load(key, refresh) {
            loads++
            Result.Success(value)
        }

    @Test
    fun `an answer asked for twice is fetched once`() = runTest {
        load()
        val second = load()

        assertEquals(1, loads)
        assertEquals(1, (second as Result.Success).data)
    }

    @Test
    fun `an answer older than its lifetime is fetched again`() = runTest {
        load()

        now += 10.minutes.inWholeMilliseconds
        load(value = 2)

        assertEquals(2, loads)
    }

    @Test
    fun `a pull bypasses memory and replaces the answer`() = runTest {
        load()
        load(refresh = true, value = 2)
        val third = load()

        assertEquals(2, loads)
        assertEquals(2, (third as Result.Success).data)
    }

    @Test
    fun `a failure is not remembered`() = runTest {
        val failed = memory.load("a", refresh = false) {
            loads++
            Result.Error("offline")
        }
        load()

        assertTrue(failed is Result.Error)
        assertEquals(2, loads)
    }

    @Test
    fun `a clock set back reads the answer as old`() = runTest {
        load()

        now -= 5.minutes.inWholeMilliseconds
        load()

        assertEquals(2, loads)
    }

    @Test
    fun `forgetting drops only the answers that match`() = runTest {
        load("a")
        load("b")

        memory.forget { it == "a" }
        load("a")
        load("b")

        assertEquals(3, loads)
    }

    @Test
    fun `forgetting what nobody holds changes nothing`() = runTest {
        load("a")

        memory.forget { it == "z" }
        load("a")

        assertEquals(1, loads)
    }

    @Test
    fun `the answer used longest ago goes first when memory is full`() = runTest {
        load("a")
        load("b")
        load("c")
        load("a")
        load("d")
        assertEquals(4, loads)

        load("a")
        load("c")
        load("d")
        assertEquals(4, loads)

        load("b")
        assertEquals(5, loads)
    }
}
