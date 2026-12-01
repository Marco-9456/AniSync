package com.anisync.android.presentation.review

import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.TitleSet
import com.anisync.android.presentation.util.HandoffStore

/**
 * Hands the review a tapped card showed to the review page, so the page opens on it instead of a
 * spinner. Cards from Discover carry the whole body, so the page is complete on its first frame.
 */
object ReviewHandoffs {
    private val offers = HandoffStore<Int, MediaReview>()

    fun offer(review: MediaReview) = offers.offer(review.id, review)

    fun take(reviewId: Int): MediaReview? = offers.take(reviewId)
}

/** A title page's review with the title it belongs to, which the page draws in its header. */
internal fun MediaReview.withTitle(details: MediaDetails): MediaReview = copy(
    mediaId = details.id,
    mediaTitle = details.titleUserPreferred,
    mediaTitles = TitleSet(details.titleRomaji, details.titleEnglish, details.titleNative, details.titleUserPreferred),
    mediaCoverUrl = details.coverUrl,
    mediaCover = details.cover,
    mediaBannerUrl = details.bannerUrl,
    mediaCoverColor = details.coverColor,
)
