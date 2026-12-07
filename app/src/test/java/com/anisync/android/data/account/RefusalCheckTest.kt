package com.anisync.android.data.account

import com.anisync.android.data.util.ApiError
import com.apollographql.apollo.exception.ApolloNetworkException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RefusalCheckTest {

    private val askedAt = mutableListOf<Long>()

    private fun refused() = ApolloNetworkException("Error while executing", ApiError.TokenRejected())

    private suspend fun kotlinx.coroutines.test.TestScope.check(vararg answers: Throwable?): Boolean {
        val queue = ArrayDeque(answers.toList())
        return refusedThroughout(RefusalCheck.PAUSES) {
            askedAt += testScheduler.currentTime
            queue.removeFirst()
        }
    }

    @Test
    fun `a token refused for the whole minute is refused for good`() = runTest {
        assertTrue(check(refused(), refused()))
        assertEquals(listOf(10_000L, 60_000L), askedAt)
    }

    @Test
    fun `an answer on the second look keeps the account and asks nothing more`() = runTest {
        assertFalse(check(null))
        assertEquals(listOf(10_000L), askedAt)
    }

    @Test
    fun `a refusal that clears within the minute keeps the account`() = runTest {
        assertFalse(check(refused(), null))
    }

    @Test
    fun `other failures are not refusals`() = runTest {
        assertFalse(check(ApolloNetworkException("offline", ApiError.Offline(IOException()))))
        assertFalse(check(ApiError.RateLimited(retryAfterSeconds = 60)))
        assertFalse(check(IllegalStateException("parse")))
    }

    @Test
    fun `no pause asks once at once`() = runTest {
        val asked = mutableListOf<Long>()
        assertTrue(refusedThroughout(RefusalCheck.NOW) { asked += testScheduler.currentTime; refused() })
        assertEquals(listOf(0L), asked)
    }
}
