package com.anisync.android.data.local

import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.RecommendedMedia

/** The reviews with AniList's count for [reviewId] after a rating, every other one untouched. */
internal fun List<MediaReview>.withRating(
    reviewId: Int,
    rating: Int,
    ratingAmount: Int,
    userRating: String?,
): List<MediaReview> = map {
    if (it.id == reviewId) it.copy(rating = rating, ratingAmount = ratingAmount, userRating = userRating) else it
}

/** The recommendations with AniList's rating for the title [recommendedId] after a vote. */
internal fun List<RecommendedMedia>.withRating(
    recommendedId: Int,
    rating: Int,
    userRating: String?,
): List<RecommendedMedia> = map {
    if (it.id == recommendedId) it.copy(rating = rating, userRating = userRating) else it
}
