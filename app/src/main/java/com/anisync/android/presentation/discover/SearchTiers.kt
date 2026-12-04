package com.anisync.android.presentation.discover

import com.anisync.android.domain.ResultCategory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** The buckets one `SearchEverything` request asks for. Each list in it costs a unit. */
data class SearchBuckets(
    val anime: Boolean = false,
    val manga: Boolean = false,
    val characters: Boolean = false,
    val staff: Boolean = false,
    val users: Boolean = false,
    val studios: Boolean = false,
) {
    /** Any of the lists that are found by a name, which studios are not asked for with. */
    val people: Boolean
        get() = characters || staff || users

    companion object {
        val MEDIA = SearchBuckets(anime = true, manga = true)
        val PEOPLE = SearchBuckets(characters = true, staff = true, users = true, studios = true)
        val STUDIOS = SearchBuckets(studios = true)
        val ALL = SearchBuckets(
            anime = true, manga = true, characters = true, staff = true, users = true, studios = true
        )
    }
}

/**
 * Which buckets of a search are asked for first, and when the rest follow.
 *
 * One search used to ask for six lists at once, two of titles and four of characters, staff, users
 * and studios. Most searches end in a tap on a title, so the people lists are asked for only once
 * the reader has stayed on the results for [PEOPLE_MOMENT], or at once when the titles come back so
 * thin that the query was probably a name.
 */
object SearchTiers {
    /** How long the results are looked at before the people lists are asked for. */
    val PEOPLE_MOMENT: Duration = 1_000.milliseconds

    /** Fewer titles than this in all, and the query is taken for a name. */
    const val THIN_MEDIA = 3

    /** What the first request carries. A text query on a people category wants all of it at once. */
    fun first(query: String, browsingStudios: Boolean, activeCategory: ResultCategory): SearchBuckets = when {
        browsingStudios -> SearchBuckets.STUDIOS
        query.isBlank() -> SearchBuckets.MEDIA
        activeCategory.isPeople -> SearchBuckets.ALL
        else -> SearchBuckets.MEDIA
    }

    /**
     * What is still to ask for after [first] came back with [mediaTotal] titles, and how long to
     * wait before asking. Null when the first request carried everything the query needs.
     */
    fun rest(first: SearchBuckets, query: String, mediaTotal: Int): Pair<SearchBuckets, Duration>? {
        if (query.isBlank() || first.people || first.studios) return null
        val wait = if (mediaTotal < THIN_MEDIA) Duration.ZERO else PEOPLE_MOMENT
        return SearchBuckets.PEOPLE to wait
    }

    /**
     * True when [rest] is the speculative follow-up and the refresh mode does not allow speculative
     * requests. The people lists then wait behind a chip and a reader who wants them taps it. A
     * name search asks for them at once as its answer, so that never waits.
     */
    fun waitsForTap(rest: Pair<SearchBuckets, Duration>?, prefetch: Boolean): Boolean =
        rest != null && rest.second > Duration.ZERO && !prefetch

    /**
     * What the next page of [category] asks for, which is its own list and nothing else. A page of
     * characters used to carry staff, users and studios as well, four units for the one list that
     * was being scrolled. All has no pages of its own.
     */
    fun more(category: ResultCategory): SearchBuckets? = when (category) {
        ResultCategory.ANIME -> SearchBuckets(anime = true)
        ResultCategory.MANGA -> SearchBuckets(manga = true)
        ResultCategory.CHARACTERS -> SearchBuckets(characters = true)
        ResultCategory.STAFF -> SearchBuckets(staff = true)
        ResultCategory.USERS -> SearchBuckets(users = true)
        ResultCategory.STUDIOS -> SearchBuckets.STUDIOS
        ResultCategory.ALL -> null
    }

    private val ResultCategory.isPeople: Boolean
        get() = this == ResultCategory.CHARACTERS || this == ResultCategory.STAFF ||
            this == ResultCategory.USERS || this == ResultCategory.STUDIOS
}
