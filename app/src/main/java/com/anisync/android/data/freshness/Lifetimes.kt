package com.anisync.android.data.freshness

import com.anisync.android.domain.RefreshMode
import com.anisync.android.type.MediaType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * How long each resource stays fresh. One place, so the contract between the app and the 30
 * requests a minute AniList allows is readable at a glance and changes in one edit.
 *
 * Each lifetime is written as three numbers, for Automatic, for Data saver and for Manual, and
 * reads the one that matches the mode set with [use]. Manual means "until pulled" for everything
 * a screen browses, which is [Duration.INFINITE], and a shorter figure only where the app has to
 * stay correct on its own. Every consumer reads a lifetime when it asks, never when it is built, so
 * a change of mode applies to the next question and not the next start.
 *
 * A pull to refresh ignores all of these except [PULL_COOLDOWN]. They are a starting point, the
 * request ledger and the soak adjust them.
 */
object Lifetimes {
    @Volatile
    private var mode: RefreshMode = RefreshMode.Automatic

    /** The mode every lifetime reads from now on. Set at start and whenever the setting or Data Saver changes. */
    fun use(mode: RefreshMode) {
        this.mode = mode
    }

    /** The mode in force, for the screens that say how fresh what they show is. */
    val current: RefreshMode get() = mode

    /** True when speculative requests may go out, which only Automatic allows. */
    val prefetch: Boolean get() = mode == RefreshMode.Automatic

    private fun pick(automatic: Duration, dataSaver: Duration, manual: Duration = Duration.INFINITE): Duration =
        when (mode) {
            RefreshMode.Automatic -> automatic
            RefreshMode.DataSaver -> dataSaver
            RefreshMode.Manual -> manual
        }

    /**
     * How long a title's details stay fresh, given the age its status already allows. Data saver
     * triples it and Manual keeps it until a pull. In Automatic an airing countdown that ran out
     * still ends it, the other modes leave that to the lifetime.
     */
    fun details(ladder: Duration): Duration = pick(ladder, ladder * 3)

    val DISCOVER_RAILS get() = pick(30.minutes, 3.hours)
    val AIRING_SCHEDULE get() = pick(3.hours, 12.hours)

    /** The trending list the trending widget shows. Only the widget reads it, see the sync that feeds it. */
    val TRENDING get() = pick(12.hours, 24.hours)
    val FEED_REVISIT get() = pick(2.minutes, 15.minutes)

    /** The Forum Overview's three sections, shown as they are on a return to the Overview inside this window. */
    val FORUM_OVERVIEW get() = pick(2.minutes, 15.minutes)

    /** A notification filter's first page, shown as it is when its chip is tapped again inside this window. */
    val INBOX_FILTER get() = pick(1.minutes, 5.minutes)

    /**
     * A pull this soon after a screen's last answer has nothing to add, so it is turned down and the
     * spinner fades. The one place a pull is not honoured, kept short so a person who waits means it.
     */
    val PULL_COOLDOWN = 10.seconds

    /** A calendar week or month, and Discover's airing today, held in memory. */
    val CALENDAR get() = pick(1.hours, 6.hours)

    val LIBRARY get() = pick(15.minutes, 1.hours)

    /** The account's AniList options. Manual still checks daily, they change how the app behaves. */
    val USER_OPTIONS get() = pick(30.minutes, 3.hours, manual = 1.days)

    /** Opening the AniList options screen asks a little more often, the person is looking at them. */
    val USER_OPTIONS_SCREEN = 2.minutes

    /** A profile with its activity feed, and the statistics page that carries the activity heatmap. */
    val PROFILE get() = pick(10.minutes, 1.hours)

    /**
     * A search's answer, the universal search's pages and the pickers' lists alike. Manual keeps the
     * ten minutes, a search is something the person asked for a moment ago.
     */
    val SEARCH_RESULT get() = pick(10.minutes, 1.hours, manual = 10.minutes)

    /** A figure for the unread badge, from any request that carried it, before the badge asks again. */
    val UNREAD_BADGE get() = pick(2.minutes, 15.minutes)

    /** The viewer the unread badge fetched, which the options pull reuses instead of asking again. */
    val VIEWER get() = pick(2.minutes, 15.minutes)
    val PEOPLE_COUNTS get() = pick(1.hours, 6.hours)

    /**
     * A character, staff or studio page, served from the cache inside this window. It carries the
     * viewer's own favourite and list marks, so the window is short.
     */
    val ENTITY_PAGE get() = pick(10.minutes, 1.hours)

    /**
     * A thread and its first page of comments, kept in memory so opening it again costs nothing.
     * Replies and likes come in all the time, so the window is short, and anything the viewer does
     * to the thread ends it at once.
     */
    val THREAD_PAGE get() = pick(2.minutes, 15.minutes)

    /**
     * A page of the recent reviews list, held in memory. The Reviews screen has no pull, so Manual keeps
     * Data saver's figure and does not wait for a gesture the screen lacks. A vote, a saved review or a
     * deleted one ends it at once.
     */
    val REVIEW_LIST get() = pick(5.minutes, 30.minutes, manual = 30.minutes)

    /**
     * An open activity page, when a reply of the viewer's is saved. Inside it nobody else is likely
     * to have replied, so the page is not read again to find out.
     */
    val ACTIVITY_PAGE get() = pick(2.minutes, 10.minutes)
}

/** The keys under which [FreshnessStore] records each resource. */
object FreshnessKey {
    fun library(type: MediaType) = "library.${type.rawValue}"
    const val USER_OPTIONS = "options"
    const val AIRING_SCHEDULE = "airing"
    const val TRENDING = "trending"
    fun profile(userId: Int) = "profile.$userId"
    fun stats(userId: Int) = "stats.$userId"
    fun character(id: Int) = "character.$id"
    fun staff(id: Int) = "staff.$id"
    fun studio(id: Int) = "studio.$id"

    /** What the keys of [character], [staff] and [studio] start with, for dropping every page of the three kinds. */
    val ENTITY_PAGE_PREFIXES = listOf("character.", "staff.", "studio.")
}

/**
 * A title joined or left the viewer's list. Character, staff and studio pages mark which of their
 * titles are on it, so none of those pages is served from the cache as it was.
 */
fun FreshnessStore.forgetEntityPages(owner: Int = owner()) {
    FreshnessKey.ENTITY_PAGE_PREFIXES.forEach { forgetPrefix(it, owner) }
}
