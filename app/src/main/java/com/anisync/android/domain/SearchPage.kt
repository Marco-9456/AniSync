package com.anisync.android.domain

import androidx.compose.runtime.Immutable

/**
 * Result page for media search. `total` powers the live "Show N results"
 * count in advanced search; `entries` is empty when only a count was
 * requested (`countOnly`).
 */
@Immutable
data class SearchPage(
    val entries: List<LibraryEntry>,
    val total: Int,
    val hasNextPage: Boolean,
    val currentPage: Int
)

/**
 * Combined result of a single [SearchRepository.searchEverything] request. Carries
 * the anime + manga media pages and the non-media entity buckets together so the
 * universal search overlay renders from one round-trip instead of three. Buckets
 * not requested for a given search (via the `want*` gates) come back empty.
 */
@Immutable
data class SearchEverythingResult(
    val anime: List<LibraryEntry> = emptyList(),
    val manga: List<LibraryEntry> = emptyList(),
    val animeHasNextPage: Boolean = false,
    val mangaHasNextPage: Boolean = false,
    /** Every match AniList counts for the bucket, not only the page that came back. */
    val animeTotal: Int = 0,
    val mangaTotal: Int = 0,
    val charactersHasNextPage: Boolean = false,
    val staffHasNextPage: Boolean = false,
    val usersHasNextPage: Boolean = false,
    val studiosHasNextPage: Boolean = false,
    val grouped: GroupedSearchResults = GroupedSearchResults()
) {
    /** Whether the list [category] shows has another page behind the one that came back. */
    fun hasNextPageFor(category: ResultCategory): Boolean = when (category) {
        ResultCategory.ANIME -> animeHasNextPage
        ResultCategory.MANGA -> mangaHasNextPage
        ResultCategory.CHARACTERS -> charactersHasNextPage
        ResultCategory.STAFF -> staffHasNextPage
        ResultCategory.USERS -> usersHasNextPage
        ResultCategory.STUDIOS -> studiosHasNextPage
        ResultCategory.ALL -> false
    }
}
