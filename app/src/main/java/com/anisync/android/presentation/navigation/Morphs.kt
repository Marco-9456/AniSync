package com.anisync.android.presentation.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import com.anisync.android.presentation.util.HandoffStore
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.lruMap
import java.util.concurrent.atomic.AtomicLong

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
        TransitionKeys.DISCOVER_SPOTLIGHT,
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
        TransitionKeys.SECTION_GRID,
        TransitionKeys.PROFILE,
        PROFILE_LIST,
        PROFILE_WATCHING,
        PROFILE_FAVOURITES,
        STAFF_CREDITS,
        NOTES,
        FAVOURITE_ANIME,
        FAVOURITE_MANGA,
        COMPARE_BOTH,
        COMPARE_ALSO,
        COMPARE_TENS,
        COMPARE_ONLY,
    )

    private val inlineSourceIds = AtomicLong(0L)

    /** Unique morph source for an inline link card so duplicate links on one page do not collide. */
    fun nextInlineSource(): String = "${INLINE_LINK}_${inlineSourceIds.incrementAndGet()}"

    fun isTitleSource(source: String?): Boolean =
        source != null && (source in titleSources || source.startsWith("${INLINE_LINK}_"))

    /** The key a title card and the title page it opens share, or null when that source slides. */
    fun titleKey(source: String?, mediaId: Int): String? =
        if (isTitleSource(source)) TransitionKeys.container(source!!, mediaId) else null

    /** The key a card and the [kind] of page it opens share, or null for a page opened without one. */
    fun pageKey(source: String?, kind: String, id: Any): String? =
        source?.let { "${it}_${kind}_container_$id" }

    internal var now: () -> Long = { System.nanoTime() / 1_000_000 }

    /** The one card tapped last, by the kind and id of the page it opens. */
    private val offers = HandoffStore<Pair<String, String>, String>(
        capacity = 1,
        lifetimeMillis = OfferLifetimeMillis,
        now = { now() },
    )

    /**
     * Called by a card as it is tapped: the page it opens grows out of it. Pages other than titles
     * are opened by id alone from many places, so the card says where it sits rather than every
     * caller passing it along.
     */
    fun offer(kind: String, id: Any, source: String) = offers.offer(kind to id.toString(), source)

    /** The source a card offered for the page about to open, taken once. */
    fun take(kind: String, id: Any): String? {
        val source = offers.take(kind to id.toString())
        // An offer for another page does not outlive the navigation that passed it over.
        offers.clear()
        return source
    }

    /** Drops an offer that no navigation took. */
    fun clear() = offers.clear()

    /**
     * [route] with the source its card offered, for a page that grows out of the card it was opened
     * from. The kind and id come from the route itself, so a call cannot pair the wrong ones. A title
     * page keeps the source it was given when no card offered one.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> claim(route: T): T = when (route) {
        is MediaDetails -> route.copy(sourceScreen = take(TITLE, route.mediaId) ?: route.sourceScreen)
        is CharacterDetails -> route.copy(from = take(CHARACTER, route.characterId))
        is StaffDetails -> route.copy(from = take(STAFF, route.staffId))
        is StudioDetails -> route.copy(from = take(STUDIO, route.studioId))
        is UserProfile -> route.copy(from = take(USER, route.username))
        is ReviewDetail -> route.copy(from = take(REVIEW, route.reviewId))
        is ActivityDetail -> route.copy(from = take(ACTIVITY, route.activityId))
        is ForumThreadDetail -> route.copy(from = take(THREAD, route.threadId))
        else -> route
    } as T

    /** Long enough for the tap to reach the navigation call, short enough not to reach a later one. */
    private const val OfferLifetimeMillis = 1_000L

    const val TITLE = "title"
    const val CHARACTER = "character"
    const val STAFF = "staff"
    const val STUDIO = "studio"
    const val USER = "user"
    const val REVIEW = "review"
    const val THREAD = "thread"
    const val ACTIVITY = "activity"

    /** Search results for people, studios and users. */
    const val SEARCH = "search"

    /** A profile's list rows. */
    const val PROFILE_LIST = "profile_list"

    /** A profile overview's watching shelf. */
    const val PROFILE_WATCHING = "profile_watching"

    /** A profile overview's favourite titles shelf. */
    const val PROFILE_FAVOURITES = "profile_favourites"

    /** A staff page's production credits, where only a title's first row carries the morph. */
    const val STAFF_CREDITS = "staff_credits"

    /** The notes journal's cards. */
    const val NOTES = "notes"

    /** A profile's Favourites tab, anime and manga. */
    const val FAVOURITE_ANIME = "fav_anime"
    const val FAVOURITE_MANGA = "fav_manga"

    /** The shelves of a profile's comparison with the viewer's list. */
    const val COMPARE_BOTH = "compare_both"
    const val COMPARE_ALSO = "compare_also"
    const val COMPARE_TENS = "compare_tens"
    const val COMPARE_ONLY = "compare_only"

    /** Prefix for per-instance sources of inline AniList link preview cards. */
    const val INLINE_LINK = "inline_link"
}

/**
 * Each entry's morph key, decoded from its route once. A move asks for the keys of its two entries
 * several times while it picks its transitions.
 */
internal class EntryMorphKeys(private val capacity: Int = 16) {
    private val keys = lruMap<String, String?>(capacity)

    fun of(entry: NavBackStackEntry): String? = keyFor(entry.id) { entry.morphKey() }

    internal fun keyFor(entryId: String, decode: () -> String?): String? {
        if (keys.containsKey(entryId)) return keys[entryId]
        return decode().also { keys[entryId] = it }
    }
}

/** Pages that are mostly text, which grow out of their card line for line, see [MorphAnchor]. */
internal fun NavBackStackEntry.morphFits(): Boolean =
    destination.hasRoute<ActivityDetail>() || destination.hasRoute<ForumThreadDetail>()

/** The key this entry's page shares with the card it grows out of, or null when it slides in. */
internal fun NavBackStackEntry.morphKey(): String? = when {
    destination.hasRoute<MediaDetails>() -> toRoute<MediaDetails>().let { Morphs.titleKey(it.sourceScreen, it.mediaId) }
    destination.hasRoute<CharacterDetails>() ->
        toRoute<CharacterDetails>().let { Morphs.pageKey(it.from, Morphs.CHARACTER, it.characterId) }
    destination.hasRoute<StaffDetails>() -> toRoute<StaffDetails>().let { Morphs.pageKey(it.from, Morphs.STAFF, it.staffId) }
    destination.hasRoute<StudioDetails>() -> toRoute<StudioDetails>().let { Morphs.pageKey(it.from, Morphs.STUDIO, it.studioId) }
    destination.hasRoute<UserProfile>() -> toRoute<UserProfile>().let { Morphs.pageKey(it.from, Morphs.USER, it.username) }
    destination.hasRoute<ReviewDetail>() -> toRoute<ReviewDetail>().let { Morphs.pageKey(it.from, Morphs.REVIEW, it.reviewId) }
    destination.hasRoute<ActivityDetail>() ->
        toRoute<ActivityDetail>().let { Morphs.pageKey(it.from, Morphs.ACTIVITY, it.activityId) }
    destination.hasRoute<ForumThreadDetail>() ->
        toRoute<ForumThreadDetail>().let { Morphs.pageKey(it.from, Morphs.THREAD, it.threadId) }
    else -> null
}
