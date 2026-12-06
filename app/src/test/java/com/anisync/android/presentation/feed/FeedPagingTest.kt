package com.anisync.android.presentation.feed

import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.UserActivity
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPagingTest {

    private fun state(
        hasNextPage: Boolean = true,
        isLoading: Boolean = false,
        isPaginating: Boolean = false,
        paginationFailed: Boolean = false,
    ) = FeedUiState(
        isLoading = isLoading,
        isPaginating = isPaginating,
        hasNextPage = hasNextPage,
        paginationFailed = paginationFailed,
    )

    @Test
    fun `an item near the end asks for the next page`() {
        assertTrue(state().wantsNextPage(index = 46, size = 50))
        assertTrue(state().wantsNextPage(index = 49, size = 50))
    }

    @Test
    fun `an item far from the end does not`() {
        assertFalse(state().wantsNextPage(index = 45, size = 50))
    }

    @Test
    fun `nothing is asked for while a load is on its way or when there is no next page`() {
        assertFalse(state(isLoading = true).wantsNextPage(49, 50))
        assertFalse(state(isPaginating = true).wantsNextPage(49, 50))
        assertFalse(state(hasNextPage = false).wantsNextPage(49, 50))
    }

    @Test
    fun `a page that failed is not asked for again until the reader scrolls`() {
        assertFalse(state(paginationFailed = true).wantsNextPage(49, 50))
    }

    @Test
    fun `a failed later page holds paging and keeps what is on screen`() {
        val failed = state().copy(isPaginating = true).afterFailedLoad(step = 3, silent = false, message = "offline", code = null)

        assertTrue(failed.paginationFailed)
        assertFalse(failed.isPaginating)
        assertEquals("offline", failed.errorMessage)
        assertFalse(failed.wantsNextPage(49, 50))
    }

    @Test
    fun `a failed first page does not hold paging`() {
        val failed = state(isLoading = true).afterFailedLoad(step = 1, silent = false, message = "offline", code = null)

        assertFalse(failed.paginationFailed)
        assertFalse(failed.isLoading)
    }

    @Test
    fun `a rate limit keeps its code for the wording`() {
        val failed = state().afterFailedLoad(step = 2, silent = false, message = "Too many requests", code = 429)

        assertEquals(429, failed.errorCode)
        assertTrue(failed.paginationFailed)
    }

    @Test
    fun `a silent refresh that fails under a drawn feed leaves the error it had`() {
        val drawn = FeedUiState(items = persistentListOf(activityStub()), errorMessage = null)

        val failed = drawn.afterFailedLoad(step = 1, silent = true, message = "offline", code = 0)

        assertNull(failed.errorMessage)
        assertFalse(failed.paginationFailed)
    }

    @Test
    fun `a failure never lifts a hold that is standing`() {
        val held = state(paginationFailed = true).afterFailedLoad(step = 1, silent = false, message = "offline", code = null)

        assertTrue(held.paginationFailed)
    }

    private fun activityStub() = UserActivity(id = 1, type = ActivityType.TEXT, timestamp = 0L, userId = 1, userName = "someone")
}
