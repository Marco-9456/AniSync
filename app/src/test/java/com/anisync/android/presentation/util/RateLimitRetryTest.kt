package com.anisync.android.presentation.util

import com.anisync.android.domain.Result
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitRetryTest {

    private val rateLimited = Result.Error("Too many requests", code = 429, countdownSeconds = 30)
    private val offline = Result.Error("Offline")

    @Test
    fun `a rate limit is asked again once its wait is over`() = runTest {
        val answers = ArrayDeque(listOf(rateLimited, Result.Success("page")))
        var asked = 0

        val result = retryRateLimited { asked++; answers.removeFirst() }

        assertEquals(Result.Success("page"), result)
        assertEquals(2, asked)
        assertEquals(31_000L, currentTime)
    }

    @Test
    fun `a failure without a wait is handed back at once`() = runTest {
        var asked = 0

        val result = retryRateLimited<String> { asked++; offline }

        assertEquals(offline, result)
        assertEquals(1, asked)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `retries stop after the last allowed one`() = runTest {
        var asked = 0

        val result = retryRateLimited<String>(maxRetries = 3) { asked++; rateLimited }

        assertTrue(result is Result.Error)
        assertEquals(4, asked)
    }
}
