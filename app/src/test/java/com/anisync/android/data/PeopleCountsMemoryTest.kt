package com.anisync.android.data

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleCountsMemoryTest {

    private var now = 9_000_000L
    private val memory = PeopleCountsMemory(wallClock = { now })

    private var loads = 0

    private val lifetimeMs = Lifetimes.PEOPLE_COUNTS.inWholeMilliseconds

    private suspend fun ask(
        userId: Int,
        owner: Int = 1,
        totals: Pair<Int?, Int?> = 28 to 30,
    ) = memory.counts(owner, userId) {
        loads++
        Result.Success(totals)
    }

    @Test
    fun `a person asked about twice is asked for once`() = runTest {
        ask(userId = 5)
        val second = ask(userId = 5, totals = 0 to 0)

        assertEquals(1, loads)
        assertEquals(28 to 30, (second as Result.Success).data)
    }

    @Test
    fun `each person keeps their own totals`() = runTest {
        ask(userId = 5, totals = 28 to 30)
        ask(userId = 8, totals = 2 to 1)
        val backToFirst = ask(userId = 5, totals = 99 to 99)
        val backToSecond = ask(userId = 8, totals = 99 to 99)

        assertEquals(2, loads)
        assertEquals(28 to 30, (backToFirst as Result.Success).data)
        assertEquals(2 to 1, (backToSecond as Result.Success).data)
    }

    @Test
    fun `the same person under another account is asked again`() = runTest {
        ask(userId = 5, owner = 1)
        ask(userId = 5, owner = 2)

        assertEquals(2, loads)
    }

    @Test
    fun `totals older than their lifetime are asked for again`() = runTest {
        ask(userId = 5)

        now += lifetimeMs
        ask(userId = 5)

        assertEquals(2, loads)
    }

    @Test
    fun `totals just inside their lifetime are still remembered`() = runTest {
        ask(userId = 5)

        now += lifetimeMs - 1
        ask(userId = 5)

        assertEquals(1, loads)
    }

    @Test
    fun `forgetting a person leaves the others held`() = runTest {
        ask(userId = 5)
        ask(userId = 8)

        memory.forget(5)
        ask(userId = 8)
        ask(userId = 5)

        assertEquals(3, loads)
    }

    @Test
    fun `forgetting a person drops it for every account`() = runTest {
        ask(userId = 5, owner = 1)
        ask(userId = 5, owner = 2)

        memory.forget(5)
        ask(userId = 5, owner = 1)
        ask(userId = 5, owner = 2)

        assertEquals(4, loads)
    }

    @Test
    fun `a pull asks again and the new answer is the one kept`() = runTest {
        ask(userId = 5, totals = 28 to 30)

        val pulled = memory.counts(1, 5, refresh = true) {
            loads++
            Result.Success(29 to 31)
        }
        val after = ask(userId = 5, totals = 0 to 0)

        assertEquals(29 to 31, (pulled as Result.Success).data)
        assertEquals(29 to 31, (after as Result.Success).data)
        assertEquals(2, loads)
    }

    @Test
    fun `a pull that fails keeps what was held`() = runTest {
        ask(userId = 5, totals = 28 to 30)

        val pulled = memory.counts(1, 5, refresh = true) { Result.Error("offline") }
        val after = ask(userId = 5, totals = 0 to 0)

        assertTrue(pulled is Result.Error)
        assertEquals(28 to 30, (after as Result.Success).data)
        assertEquals(1, loads)
    }

    @Test
    fun `a failure is not kept`() = runTest {
        val failed = memory.counts(1, 5) { Result.Error("offline") }
        ask(userId = 5)

        assertTrue(failed is Result.Error)
        assertEquals(1, loads)
    }
}
