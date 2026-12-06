package com.anisync.android.data

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.ForumComment
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.PaginatedResult
import com.anisync.android.domain.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadPageMemoryTest {

    private var now = 7_000_000L
    private val memory = ThreadPageMemory(wallClock = { now })

    private var threadLoads = 0
    private var commentLoads = 0

    private val lifetimeMs = Lifetimes.THREAD_PAGE.inWholeMilliseconds

    private fun aThread(id: Int, title: String = "thread $id") = ForumThread(
        id = id,
        title = title,
        body = null,
        replyCount = 0,
        viewCount = 0,
        likeCount = 0,
        isLiked = false,
        isSubscribed = false,
        isLocked = false,
        authorId = 1,
        authorName = "author",
        authorAvatarUrl = null,
        categories = emptyList(),
        createdAt = 0,
        updatedAt = 0,
        siteUrl = null,
    )

    private fun aPage(total: Int = 0) = PaginatedResult<ForumComment>(
        items = emptyList(),
        hasNextPage = false,
        currentPage = 1,
        totalPages = 1,
        total = total,
    )

    private suspend fun openThread(
        id: Int = 41,
        owner: Int = 1,
        allowCached: Boolean = true,
        title: String = "thread $id",
    ) = memory.thread(owner, id, allowCached) {
        threadLoads++
        Result.Success(aThread(id, title))
    }

    private suspend fun openComments(
        id: Int = 41,
        owner: Int = 1,
        newestFirst: Boolean = false,
        allowCached: Boolean = true,
        total: Int = 0,
    ) = memory.comments(owner, id, newestFirst, allowCached) {
        commentLoads++
        Result.Success(aPage(total))
    }

    @Test
    fun `a thread opened twice is asked for once`() = runTest {
        openThread()
        val second = openThread()

        assertEquals(1, threadLoads)
        assertEquals(41, (second as Result.Success).data.id)
    }

    @Test
    fun `its first page of comments is asked for once`() = runTest {
        openComments()
        openComments()

        assertEquals(1, commentLoads)
    }

    @Test
    fun `a thread older than its lifetime is asked for again`() = runTest {
        openThread()
        openComments()

        now += lifetimeMs
        openThread()
        openComments()

        assertEquals(2, threadLoads)
        assertEquals(2, commentLoads)
    }

    @Test
    fun `a thread just inside its lifetime is still remembered`() = runTest {
        openThread()

        now += lifetimeMs - 1
        openThread()

        assertEquals(1, threadLoads)
    }

    @Test
    fun `a caller that does not allow memory asks and replaces what is held`() = runTest {
        openThread(title = "old")
        openThread(allowCached = false, title = "new")
        val third = openThread(title = "never loaded")

        assertEquals(2, threadLoads)
        assertEquals("new", (third as Result.Success).data.title)
    }

    @Test
    fun `a pull on the comments replaces the first page too`() = runTest {
        openComments(total = 3)
        openComments(allowCached = false, total = 9)
        val third = openComments(total = 0)

        assertEquals(2, commentLoads)
        assertEquals(9, (third as Result.Success).data.total)
    }

    @Test
    fun `the two orders of a thread are kept apart`() = runTest {
        openComments(newestFirst = false)
        openComments(newestFirst = true)
        openComments(newestFirst = false)
        openComments(newestFirst = true)

        assertEquals(2, commentLoads)
    }

    @Test
    fun `threads are kept apart`() = runTest {
        openThread(41)
        openThread(42)
        openThread(41)

        assertEquals(2, threadLoads)
    }

    @Test
    fun `a thread seen by one account is not served to another`() = runTest {
        openThread(owner = 1)
        openComments(owner = 1)

        openThread(owner = 2)
        openComments(owner = 2)

        assertEquals(2, threadLoads)
        assertEquals(2, commentLoads)
    }

    @Test
    fun `a failure is not remembered`() = runTest {
        val failed = memory.thread(1, 41, allowCached = true) {
            threadLoads++
            Result.Error("offline")
        }
        openThread()

        assertTrue(failed is Result.Error)
        assertEquals(2, threadLoads)
    }

    @Test
    fun `a change to a thread drops it and its comments and no other`() = runTest {
        openThread(41)
        openComments(41)
        openComments(41, newestFirst = true)
        openThread(42)
        openComments(42)
        threadLoads = 0
        commentLoads = 0

        memory.changed(41)
        openThread(41)
        openComments(41)
        openComments(41, newestFirst = true)
        openThread(42)
        openComments(42)

        assertEquals(1, threadLoads)
        assertEquals(2, commentLoads)
    }

    @Test
    fun `a change to a thread drops it for every account`() = runTest {
        openThread(owner = 1)
        openThread(owner = 2)
        threadLoads = 0

        memory.changed(41)
        openThread(owner = 1)
        openThread(owner = 2)

        assertEquals(2, threadLoads)
    }

    @Test
    fun `a change to a comment of an unknown thread drops every page of comments and no thread`() = runTest {
        openThread(41)
        openComments(41)
        openComments(42)
        threadLoads = 0
        commentLoads = 0

        memory.commentChanged()
        openThread(41)
        openComments(41)
        openComments(42)

        assertEquals(0, threadLoads)
        assertEquals(2, commentLoads)
    }
}
