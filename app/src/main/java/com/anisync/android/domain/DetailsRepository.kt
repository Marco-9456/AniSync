package com.anisync.android.domain

import com.anisync.android.type.MediaType
import kotlinx.coroutines.flow.Flow

interface DetailsRepository {
    /**
     * Observe media details from local cache (reactive).
     */
    fun observeMediaDetails(id: Int): Flow<MediaDetails?>

    /**
     * Fetch fresh media details from network and update cache.
     */
    suspend fun refreshMediaDetails(id: Int): Result<Unit>

    /**
     * Refresh from network only when the cached copy is missing or older than its
     * status-based TTL (stale-while-revalidate). Cheap no-op when the cache is still
     * fresh. Called on screen entry so a revisited page self-updates (e.g. a newly
     * published airing schedule or changed cover) without a manual pull-to-refresh,
     * while finished media rarely re-hits the API.
     */
    suspend fun refreshMediaDetailsIfStale(id: Int): Result<Unit>

    /**
     * Asks AniList for the viewer's own entry on [mediaId] when the library's copy has gone a minute
     * without being checked. The website and other apps change it far more often than the title
     * changes, so a page whose media is still fresh can hold an entry that is not. Does nothing for a
     * title the library has no row for.
     */
    suspend fun refreshListEntryIfStale(mediaId: Int): Result<Unit>

    /**
     * Asks AniList for the viewer's own entry on [mediaId] now, however recently it was checked. For
     * a save that counts from the entry, where a change made elsewhere a moment ago is the one it
     * would write over.
     */
    suspend fun checkListEntry(mediaId: Int): Result<Unit>

    /**
     * Asks AniList for the viewer's own entry on [card]'s title now, whether or not the library holds
     * a row for it, and brings the row in line with the answer the way [checkListEntry] does. [card]
     * is the title as the caller shows it, and gives a row added elsewhere its title half.
     *
     * Gives back the row as it stands after the answer, or the title on no list (id 0) with the type
     * and totals AniList sent.
     */
    suspend fun loadListEntry(card: LibraryEntry): Result<LibraryEntry>

    /**
     * Sets the viewer's status on [mediaId], adding the title when it is not on a list. A null
     * [progress] leaves AniList's as it is, so adding a title the library has not synced yet keeps
     * the progress logged on it elsewhere.
     *
     * The answer to the save is written to the library row without fetching the title again. The
     * row's title half comes from the library, from the cached details or from [card], the title as
     * the caller shows it. The details are fetched only when none of them knows the title.
     */
    suspend fun updateMediaListEntry(
        mediaId: Int,
        status: LibraryStatus,
        progress: Int? = null,
        card: LibraryEntry? = null
    ): Result<Unit>

    /**
     * Delete media list entry.
     * @param entryId The list entry ID to delete from the API
     * @param mediaId The media ID to remove from local library cache
     */
    suspend fun deleteMediaListEntry(entryId: Int, mediaId: Int): Result<Unit>

    /**
     * Toggle favorite status for a media.
     */
    suspend fun toggleFavourite(mediaId: Int, mediaType: MediaType): Result<Boolean>

    suspend fun toggleCharacterFavourite(characterId: Int, newState: Boolean): Result<Unit>

    suspend fun toggleStaffFavourite(staffId: Int, newState: Boolean): Result<Unit>

    suspend fun toggleStudioFavourite(studioId: Int, newState: Boolean): Result<Unit>

    /**
     * A character's page. With [allowCached], a first page read within the last few minutes comes
     * from the cache, which is what opening the page again asks for. A retry, a pull and every
     * later page leave it off and ask the network. The staff and studio pages work the same way.
     */
    suspend fun getCharacterDetails(
        id: Int,
        page: Int = 1,
        allowCached: Boolean = false
    ): Result<CharacterDetails>

    suspend fun getStaffDetails(
        id: Int,
        page: Int = 1,
        staffMediaPage: Int = 1,
        allowCached: Boolean = false
    ): Result<StaffDetails>

    /**
     * Page 2+ of the voiced-characters grid. [getStaffDetails] re-fetches the whole Staff
     * object including a staffMedia page the caller discards, so paging a prolific VA goes
     * through this instead (#125).
     */
    suspend fun getStaffCharactersPage(id: Int, page: Int): Result<StaffVoicedCharactersPage>

    /** Page 2+ of the production-roles grid. Mirror of [getStaffCharactersPage]. */
    suspend fun getStaffProductionPage(id: Int, page: Int): Result<StaffProductionMediaPage>

    suspend fun getStudioDetails(id: Int, page: Int = 1, allowCached: Boolean = false): Result<StudioDetails>

    /**
     * Fetch a page of this media's full character (Cast) list. The base
     * [MediaDetails] only carries the first page (perPage 25) for the preview rail,
     * so the See-all grid pages through this to show the complete cast (#83).
     * Returns the page's characters and whether a further page exists.
     *
     * [sort] maps to AniList `CharacterSort` and is applied server-side; null requests the
     * API default (moderator/relevance) order, which is what the AniList website shows.
     */
    suspend fun getMediaCharacters(
        mediaId: Int,
        page: Int,
        perPage: Int = 25,
        sort: List<com.anisync.android.type.CharacterSort>? = null
    ): Result<Pair<List<CharacterInfo>, Boolean>>

    /**
     * Fetch a page of this media's full staff list. Mirrors [getMediaCharacters];
     * the base [MediaDetails] only carries the first page for the preview rail.
     *
     * [sort] maps to AniList `StaffSort`. Unlike characters, staff RELEVANCE is well-curated
     * (creator/director/design/music first), so callers pass `[RELEVANCE, ID]` as the default
     * rather than relying on the API's unsorted order.
     */
    suspend fun getMediaStaff(
        mediaId: Int,
        page: Int,
        perPage: Int = 25,
        sort: List<com.anisync.android.type.StaffSort>? = null
    ): Result<Pair<List<StaffInfo>, Boolean>>

    /**
     * Fetch the community statistics shown on the media Stats tab (rankings,
     * recent activity trend, per-episode airing progression and the score/status
     * distributions). Loaded lazily the first time the tab is opened — the base
     * [MediaDetails] payload doesn't carry any of this.
     */
    suspend fun getMediaStats(mediaId: Int): Result<MediaStats>

    /**
     * Rate a media review.
     *
     * @param mediaId the title whose page lists the review, when the caller is that page. AniList's
     * answer is written into that title's cached reviews, so the page shows it without refetching
     * the title. Left out, nothing is cached and the caller applies the answer itself.
     */
    suspend fun rateReview(
        reviewId: Int,
        rating: com.anisync.android.type.ReviewRating,
        mediaId: Int? = null
    ): Result<MediaReview>

    /**
     * Get paginated media reviews.
     * Returns a pair of: List of reviews, and a boolean indicating if there is a next page.
     */
    suspend fun getMediaReviews(mediaId: Int, page: Int): Result<Pair<List<MediaReview>, Boolean>>

    /**
     * Get paginated list of media list entries belonging to users the viewer follows.
     * Returns a pair of: list of entries, and a boolean indicating if there is a next page.
     *
     * @param allowCached lets a caller that only shows a preview accept a cached answer within its
     * freshness window, rather than spending a request on every visit to the same page. Screens
     * that show the full list leave it off.
     */
    suspend fun getMediaFollowing(
        mediaId: Int,
        page: Int,
        perPage: Int,
        allowCached: Boolean = false
    ): Result<Pair<List<MediaFollowingEntry>, Boolean>>

    /**
     * Rate a recommendation (like/dislike/clear). AniList's answer is written into the source
     * title's cached recommendations, so its page shows it without refetching the title.
     * @param mediaId The source media ID
     * @param recommendationId The recommended media ID
     * @param rating The rating to apply
     * @return Updated rating and userRating
     */
    suspend fun rateRecommendation(
        mediaId: Int,
        recommendationId: Int,
        rating: com.anisync.android.type.RecommendationRating
    ): Result<Pair<Int, String?>>

    /**
     * Fetch the authenticated viewer's own review for a media, if one exists.
     * Returns null when the viewer hasn't reviewed this media (used to decide
     * between create vs. edit in the review editor).
     */
    suspend fun getViewerReview(mediaId: Int): Result<ViewerReview?>

    /**
     * Create or update a review. Pass [reviewId] to update an existing review,
     * or null to create a new one.
     */
    suspend fun saveReview(
        reviewId: Int?,
        mediaId: Int,
        body: String,
        summary: String,
        score: Int,
        private: Boolean
    ): Result<Int>

    /**
     * Delete the viewer's review. [mediaId] is used to refresh the cached media
     * details so the removed review drops out of the reviews section.
     */
    suspend fun deleteReview(reviewId: Int, mediaId: Int): Result<Unit>
}

/**
 * The authenticated viewer's own review for a media, with the raw markdown body
 * so it can be loaded back into the editor for editing.
 */
data class ViewerReview(
    val id: Int,
    val summary: String,
    val body: String,
    val score: Int,
    val isPrivate: Boolean
)