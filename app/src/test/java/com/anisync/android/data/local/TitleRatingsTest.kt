package com.anisync.android.data.local

import com.anisync.android.data.local.entity.MediaDetailsEntity
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.RecommendedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TitleRatingsTest {

    private fun review(id: Int, rating: Int = 10, amount: Int = 12, userRating: String? = null) = MediaReview(
        id = id,
        summary = "Review $id",
        score = 80,
        rating = rating,
        ratingAmount = amount,
        userRating = userRating,
        userName = "reader$id",
        userAvatarUrl = null,
        createdAt = 1_796_000_000L,
    )

    private fun recommendation(id: Int, rating: Int = 4, userRating: String? = null) = RecommendedMedia(
        id = id,
        titleRomaji = "Title $id",
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Title $id",
        coverUrl = null,
        format = "TV",
        score = 80,
        rating = rating,
        userRating = userRating,
    )

    private fun title(
        reviews: List<MediaReview> = emptyList(),
        recommendations: List<RecommendedMedia> = emptyList(),
        isFavourite: Boolean = false,
    ) = MediaDetailsEntity(
        id = 7,
        titleRomaji = "Title 7",
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Title 7",
        coverUrl = null,
        bannerUrl = null,
        description = "About it",
        score = 80,
        episodes = 12,
        chapters = null,
        volumes = null,
        mediaType = null,
        status = "FINISHED",
        format = "TV",
        genres = listOf("Drama"),
        source = null,
        studio = null,
        year = 2020,
        startDate = null,
        endDate = null,
        season = null,
        seasonYear = null,
        duration = 24,
        tags = emptyList(),
        trailer = null,
        listEntryId = null,
        listStatus = null,
        listProgress = null,
        characters = emptyList(),
        relations = emptyList(),
        externalLinks = emptyList(),
        recommendations = recommendations,
        reviews = reviews,
        isFavourite = isFavourite,
        lastUpdated = 5_000L,
    )

    @Test
    fun `a vote changes the review it was cast on and nothing else`() {
        val reviews = listOf(review(1), review(2), review(3))

        val updated = reviews.withRating(reviewId = 2, rating = 11, ratingAmount = 13, userRating = "UP_VOTE")

        assertEquals(reviews[0], updated[0])
        assertEquals(reviews[2], updated[2])
        assertEquals(11, updated[1].rating)
        assertEquals(13, updated[1].ratingAmount)
        assertEquals("UP_VOTE", updated[1].userRating)
        assertEquals("Review 2", updated[1].summary)
        assertEquals("reader2", updated[1].userName)
    }

    @Test
    fun `taking a vote back clears the viewer's rating`() {
        val reviews = listOf(review(1, rating = 11, amount = 13, userRating = "UP_VOTE"))

        val updated = reviews.withRating(reviewId = 1, rating = 10, ratingAmount = 12, userRating = null)

        assertNull(updated.single().userRating)
        assertEquals(10, updated.single().rating)
    }

    @Test
    fun `a review the page does not list changes nothing`() {
        val reviews = listOf(review(1), review(2))

        assertEquals(reviews, reviews.withRating(reviewId = 9, rating = 99, ratingAmount = 99, userRating = "UP_VOTE"))
    }

    @Test
    fun `a vote changes the recommendation it was cast on and nothing else`() {
        val recommendations = listOf(recommendation(10), recommendation(20), recommendation(30))

        val updated = recommendations.withRating(recommendedId = 20, rating = 5, userRating = "RATE_UP")

        assertEquals(recommendations[0], updated[0])
        assertEquals(recommendations[2], updated[2])
        assertEquals(5, updated[1].rating)
        assertEquals("RATE_UP", updated[1].userRating)
        assertEquals("Title 20", updated[1].titleUserPreferred)
    }

    @Test
    fun `a recommendation the page does not list changes nothing`() {
        val recommendations = listOf(recommendation(10))

        assertEquals(recommendations, recommendations.withRating(recommendedId = 99, rating = 9, userRating = "RATE_UP"))
    }

    @Test
    fun `a switch takes the viewer's votes off a title and leaves the rest of it`() {
        val stored = title(
            reviews = listOf(review(1, rating = 11, amount = 13, userRating = "UP_VOTE"), review(2)),
            recommendations = listOf(recommendation(10, rating = 6, userRating = "RATE_UP"), recommendation(20)),
            isFavourite = true,
        )

        val cleared = stored.withoutVotes()

        assertEquals(listOf(null, null), cleared.reviews.map { it.userRating })
        assertEquals(listOf(null, null), cleared.recommendations.map { it.userRating })
        assertEquals(11, cleared.reviews[0].rating)
        assertEquals(13, cleared.reviews[0].ratingAmount)
        assertEquals(6, cleared.recommendations[0].rating)
        assertEquals(stored.titleUserPreferred, cleared.titleUserPreferred)
        assertEquals(stored.genres, cleared.genres)
    }

    @Test
    fun `a title with no votes comes back as it was`() {
        val stored = title(reviews = listOf(review(1)), recommendations = listOf(recommendation(10)))

        assertEquals(stored, stored.withoutVotes())
        assertFalse(stored.withoutVotes().isFavourite)
    }
}
