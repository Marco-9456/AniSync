package com.anisync.android.domain

import com.anisync.android.type.MediaType

interface SearchRepository {
    suspend fun searchMedia(
        query: String,
        type: MediaType,
        filters: SearchFilters = SearchFilters(),
        page: Int = 1,
        perPage: Int = 20
    ): Result<SearchPage>

    /**
     * Members matching [query], best match first, one list for one request. The pickers that choose an
     * author read only this list. An answer is kept for a while, so the same name asked again costs nothing.
     */
    suspend fun searchUsers(query: String): Result<List<SearchResult.UserResult>>

    /**
     * Universal search in a single request. Collapses the former 3-request fan-out
     * (anime media + manga media + entity lookup) into one operation. The caller
     * passes which lists it wants, and each one costs a unit of the rate limit.
     * Unrequested lists are skipped server-side via @include and come back empty.
     * Used by the discover search overlay.
     */
    suspend fun searchEverything(
        query: String,
        filters: SearchFilters = SearchFilters(),
        page: Int = 1,
        perPage: Int = 20,
        wantAnime: Boolean,
        wantManga: Boolean,
        wantCharacters: Boolean,
        wantStaff: Boolean,
        wantUsers: Boolean,
        wantStudios: Boolean
    ): Result<SearchEverythingResult>

    /** AniList genre vocabulary. Cached aggressively — changes rarely. */
    suspend fun getGenres(): Result<List<String>>

    /** Full AniList tag taxonomy (200+ entries, includes adult tags). */
    suspend fun getTags(): Result<List<MediaTag>>
}
