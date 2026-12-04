package com.anisync.android.data.freshness

import com.anisync.android.type.MediaType
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * How long each resource stays fresh on Automatic. One place, so the contract between the app and
 * the 30 requests a minute AniList allows is readable at a glance and changes in one edit.
 *
 * A pull to refresh ignores all of these except [PULL_COOLDOWN]. They are a starting point, the
 * request ledger and the soak adjust them.
 */
object Lifetimes {
    val DISCOVER_RAILS = 30.minutes
    val AIRING_SCHEDULE = 3.hours
    val FEED_REVISIT = 2.minutes

    /** The Forum Overview's three sections, shown as they are on a return to the Overview inside this window. */
    val FORUM_OVERVIEW = 2.minutes

    /** A notification filter's first page, shown as it is when its chip is tapped again inside this window. */
    val INBOX_FILTER = 1.minutes

    /**
     * A pull this soon after a screen's last answer has nothing to add, so it is turned down and the
     * spinner fades. The one place a pull is not honoured, kept short so a person who waits means it.
     */
    val PULL_COOLDOWN = 10.seconds

    /** A calendar week or month, and Discover's airing today, held in memory. */
    val CALENDAR = 1.hours

    val LIBRARY = 15.minutes
    val USER_OPTIONS = 30.minutes

    /** Opening the AniList options screen asks a little more often, the person is looking at them. */
    val USER_OPTIONS_SCREEN = 2.minutes

    /** A profile with its activity feed, and the statistics page that carries the activity heatmap. */
    val PROFILE = 10.minutes

    /** A search's answer, the universal search's pages and the pickers' lists alike. */
    val SEARCH_RESULT = 10.minutes

    /** A figure for the unread badge, from any request that carried it, before the badge asks again. */
    val UNREAD_BADGE = 2.minutes

    /** The viewer the unread badge fetched, which the options pull reuses instead of asking again. */
    val VIEWER = 2.minutes
    val PEOPLE_COUNTS = 1.hours

    /**
     * A character, staff or studio page, served from the cache inside this window. It carries the
     * viewer's own favourite and list marks, so the window is short.
     */
    val ENTITY_PAGE = 10.minutes

    /**
     * A thread and its first page of comments, kept in memory so opening it again costs nothing.
     * Replies and likes come in all the time, so the window is short, and anything the viewer does
     * to the thread ends it at once.
     */
    val THREAD_PAGE = 2.minutes

    /**
     * An open activity page, when a reply of the viewer's is saved. Inside it nobody else is likely
     * to have replied, so the page is not read again to find out.
     */
    val ACTIVITY_PAGE = 2.minutes
}

/** The keys under which [FreshnessStore] records each resource. */
object FreshnessKey {
    fun library(type: MediaType) = "library.${type.rawValue}"
    const val USER_OPTIONS = "options"
    const val AIRING_SCHEDULE = "airing"
    fun profile(userId: Int) = "profile.$userId"
    fun stats(userId: Int) = "stats.$userId"
    fun peopleCounts(userId: Int) = "people.$userId"
    fun character(id: Int) = "character.$id"
    fun staff(id: Int) = "staff.$id"
    fun studio(id: Int) = "studio.$id"
}
