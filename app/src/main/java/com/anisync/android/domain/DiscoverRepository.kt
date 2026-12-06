package com.anisync.android.domain

import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaType

/**
 * Repository interface for discover/browse operations.
 * Provides methods to fetch trending, popular, and upcoming media.
 */
interface DiscoverRepository {
    /**
     * Get trending media by type.
     * @param type Media type (ANIME or MANGA)
     * @return List of trending entries or error
     */
    suspend fun getTrending(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Get popular (all-time) media by type.
     * @param type Media type (ANIME or MANGA)
     * @return List of popular entries or error
     */
    suspend fun getPopular(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Get upcoming/not-yet-released media by type.
     * @param type Media type (ANIME or MANGA)
     * @return List of upcoming entries or error
     */
    suspend fun getUpcoming(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Get TBA (To Be Announced) media by type.
     * @param type Media type (ANIME or MANGA)
     * @return List of TBA entries or error
     */
    suspend fun getTBA(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Every not-yet-released entry in one call, tagged UPCOMING when AniList gave it a season and
     * TBA when it did not. Discover shows the two as one rail; [getUpcoming] and [getTBA] remain
     * for the section grids, which page each half on its own.
     * @param type Media type (ANIME or MANGA)
     */
    suspend fun getNotYetReleased(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Media that is actively coming out (status RELEASING), most trending first. Discover uses it
     * on the Manga tab, where the airing timeline has no counterpart.
     * @param type Media type (ANIME or MANGA)
     */
    suspend fun getReleasing(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Get newly added media by type — the entries most recently added to AniList
     * (sorted by descending database id).
     * @param type Media type (ANIME or MANGA)
     * @return List of newly added entries or error
     */
    suspend fun getNewlyAdded(type: MediaType): Result<List<LibraryEntry>>

    /**
     * Get recently published reviews across AniList.
     * @param mediaType Optional media-type filter (ANIME or MANGA); null returns both.
     *   Ignored by callers when [mediaId] is set (a specific media already fixes the type).
     * @param mediaId Optional specific-media filter (only reviews of this media)
     * @param userId Optional author filter (only reviews written by this user)
     * @param sort Ordering applied to the results; defaults to newest first
     * @param page Page number (1-indexed)
     * @param refresh Ask again and replace the page the app remembers, for a pull to refresh
     * @return Paginated reviews or error
     */
    suspend fun getRecentReviews(
        mediaType: MediaType?,
        mediaId: Int? = null,
        userId: Int? = null,
        sort: ReviewSortOption = ReviewSortOption.Default,
        page: Int,
        refresh: Boolean = false
    ): Result<UserReviewsPage>
    
    /**
     * Fetches paginated media for grid screens with optional format filtering.
     * @param sectionType One of: "trending", "popular", "upcoming", "tba",
     *   "newly_added", "releasing", "not_yet_released"
     * @param type MediaType (ANIME or MANGA)
     * @param page Page number (1-indexed)
     * @param format Optional format filter (TV, MOVIE, OVA, etc.)
     * @param perPage Items in the page. A grid that scrolls takes the size and page from [PageSchedule].
     * @return Paginated result with entries or error
     */
    suspend fun getPaginatedSection(
        sectionType: String,
        type: MediaType,
        page: Int,
        format: MediaFormat? = null,
        perPage: Int = 20
    ): Result<PaginatedResult<LibraryEntry>>
}
