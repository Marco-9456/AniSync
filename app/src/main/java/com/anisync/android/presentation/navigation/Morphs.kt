package com.anisync.android.presentation.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import com.anisync.android.presentation.util.TransitionKeys

/**
 * Which pages open by growing out of the card that was tapped, and the key each card and page pair
 * shares.
 *
 * A route says where its page was opened from. A title page morphs when the cards of that source
 * carry the container key, and a person, studio, profile or review page when the card that opened it
 * passed its source along. Anything else, a link or a name in a line of text, slides in.
 */
object Morphs {
    /** The sources whose title cards carry [TransitionKeys.container]. */
    private val titleSources = setOf(
        TransitionKeys.LIBRARY,
        TransitionKeys.DISCOVER_TRENDING,
        TransitionKeys.DISCOVER_RELEASING,
        TransitionKeys.DISCOVER_POPULAR,
        TransitionKeys.DISCOVER_UPCOMING,
        TransitionKeys.DISCOVER_NEWLY_ADDED,
        TransitionKeys.DISCOVER_AIRING,
        TransitionKeys.CALENDAR,
        TransitionKeys.DISCOVER,
        TransitionKeys.LIBRARY_SEARCH,
        TransitionKeys.MEDIA_DETAILS,
        TransitionKeys.RECOMMENDATIONS,
        TransitionKeys.RELATIONS_GRID,
        TransitionKeys.RECOMMENDATIONS_GRID,
        TransitionKeys.CHARACTER,
        TransitionKeys.CHARACTER_GRID,
        TransitionKeys.STUDIO,
        TransitionKeys.STUDIO_GRID,
        TransitionKeys.STAFF_PRODUCTION_GRID,
    )

    fun isTitleSource(source: String?): Boolean = source != null && source in titleSources

    /** The key a title card and the title page it opens share, or null when that source slides. */
    fun titleKey(source: String?, mediaId: Int): String? =
        if (isTitleSource(source)) TransitionKeys.container(source!!, mediaId) else null

    /** The key a card and the [kind] of page it opens share, or null for a page opened without one. */
    fun pageKey(source: String?, kind: String, id: Int): String? =
        source?.let { TransitionKeys.container("${it}_$kind", id) }

    const val CHARACTER = "character"
    const val STAFF = "staff"
    const val STUDIO = "studio"
    const val USER = "user"
    const val REVIEW = "review"
}

/** The key this entry's page shares with the card it grows out of, or null when it slides in. */
internal fun NavBackStackEntry.morphKey(): String? = when {
    destination.hasRoute<MediaDetails>() -> toRoute<MediaDetails>().let { Morphs.titleKey(it.sourceScreen, it.mediaId) }
    else -> null
}
