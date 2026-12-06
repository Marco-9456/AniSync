package com.anisync.android.data

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.RefreshMode
import com.anisync.android.domain.Result
import com.anisync.android.domain.ReviewSortOption
import com.anisync.android.domain.UserReviewsPage
import com.anisync.android.type.MediaType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class ReviewListMemoryTest {

    private var now = 9_000_000L
    private var account = 1
    private val memory = ReviewListMemory(wallClock = { now }, owner = { account })

    private var loads = 0

    @After
    fun backToAutomatic() = Lifetimes.use(RefreshMode.Automatic)

    private fun aReview(id: Int) = MediaReview(
        id = id,
        summary = "review $id",
        body = null,
        score = 80,
        rating = 3,
        ratingAmount = 4,
        userRating = null,
        userName = "reader",
        userAvatarUrl = null,
        createdAt = 0L,
    )

    private suspend fun read(
        mediaType: MediaType? = MediaType.ANIME,
        mediaId: Int? = null,
        userId: Int? = null,
        sort: ReviewSortOption = ReviewSortOption.Default,
        page: Int = 1,
        refresh: Boolean = false,
    ) = memory.page(mediaType, mediaId, userId, sort, page, refresh) {
        loads++
        Result.Success(UserReviewsPage(reviews = listOf(aReview(loads)), hasNextPage = true))
    }

    private fun Result<UserReviewsPage>.firstId() = (this as Result.Success).data.reviews.first().id

    @Test
    fun `the same page asked twice inside the lifetime is asked for once`() = runTest {
        read()
        now += 2.minutes.inWholeMilliseconds
        val second = read()

        assertEquals(1, loads)
        assertEquals(1, second.firstId())
    }

    @Test
    fun `a page older than the lifetime is asked for again`() = runTest {
        read()
        now += Lifetimes.REVIEW_LIST.inWholeMilliseconds + 1
        read()

        assertEquals(2, loads)
    }

    @Test
    fun `every filter, sort and page is a page of its own`() = runTest {
        read(mediaType = MediaType.ANIME)
        read(mediaType = MediaType.MANGA)
        read(mediaType = null)
        read(mediaType = null, mediaId = 21)
        read(mediaType = null, userId = 5)
        read(sort = ReviewSortOption.HIGHEST_SCORE)
        read(page = 2)
        assertEquals(7, loads)

        read(mediaType = MediaType.ANIME)
        read(mediaType = MediaType.MANGA)
        read(mediaType = null)
        read(mediaType = null, mediaId = 21)
        read(mediaType = null, userId = 5)
        read(sort = ReviewSortOption.HIGHEST_SCORE)
        read(page = 2)
        assertEquals("flipping back to a filter already read costs nothing", 7, loads)
    }

    @Test
    fun `a pull asks again and what it brings replaces the page`() = runTest {
        read()
        val pulled = read(refresh = true)
        val after = read()

        assertEquals(2, loads)
        assertEquals(2, pulled.firstId())
        assertEquals(2, after.firstId())
    }

    @Test
    fun `a failure is never kept`() = runTest {
        val failed = memory.page(MediaType.ANIME, null, null, ReviewSortOption.Default, 1, refresh = false) {
            loads++
            Result.Error("offline")
        }
        read()

        assertTrue(failed is Result.Error)
        assertEquals(2, loads)
    }

    @Test
    fun `a vote or a saved review ends every remembered page`() = runTest {
        read(mediaType = MediaType.ANIME)
        read(mediaType = MediaType.MANGA)

        memory.changed()
        read(mediaType = MediaType.ANIME)
        read(mediaType = MediaType.MANGA)

        assertEquals(4, loads)
    }

    @Test
    fun `another account does not read the first one's pages`() = runTest {
        read()
        account = 2
        read()
        assertEquals(2, loads)

        account = 1
        read()
        assertEquals("the first account's page is still there", 2, loads)
    }

    @Test
    fun `data saver and manual keep a page for half an hour`() = runTest {
        listOf(RefreshMode.DataSaver, RefreshMode.Manual).forEach { mode ->
            Lifetimes.use(mode)
            memory.changed()
            loads = 0
            read(page = 9)
            now += 29.minutes.inWholeMilliseconds
            read(page = 9)
            assertEquals("$mode inside half an hour", 1, loads)

            now += 2.minutes.inWholeMilliseconds
            read(page = 9)
            assertEquals("$mode after half an hour", 2, loads)
        }
    }

    @Test
    fun `the oldest page goes first once eight are held`() = runTest {
        (1..9).forEach { read(page = it) }
        assertEquals(9, loads)

        read(page = 9)
        assertEquals("the newest is still held", 9, loads)

        read(page = 1)
        assertEquals("the oldest was let go", 10, loads)
    }
}
