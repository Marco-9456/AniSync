package com.anisync.android.presentation.discover

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.type.MediaType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * What Discover has already asked AniList for, per media type and rail, and when.
 *
 * Opening the screen used to send every rail's request at once, hidden rails included, and a switch
 * between Anime and Manga forgot the other tab and sent them all again. This keeps the decision in
 * one place so the screen asks only for what the viewer can see and what is not already known.
 *
 * It holds times and nothing else. The rails' contents stay in the view model, whose lifetime is
 * the same, so a rebuilt screen after an account switch starts empty and cannot show one account's
 * adult filter to another.
 *
 * Wall clock on purpose, like [com.anisync.android.data.freshness.FreshnessStore]: a monotonic
 * clock stops while the phone sleeps, and a rail seen again after a night must read as old. A clock
 * set backwards reads the same way.
 *
 * Touched from the main thread only.
 */
class DiscoverRailMemory(
    private val lifetime: () -> Duration = { Lifetimes.DISCOVER_RAILS },
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val pullCooldown: Duration = Lifetimes.PULL_COOLDOWN,
) {
    /** For a lifetime that never changes. */
    constructor(
        lifetime: Duration,
        wallClock: () -> Long = System::currentTimeMillis,
        pullCooldown: Duration = Lifetimes.PULL_COOLDOWN,
    ) : this({ lifetime }, wallClock, pullCooldown)

    private data class Key(val type: MediaType, val section: DiscoverSection)

    private val inFlight = HashSet<Key>()
    private val attemptedAt = HashMap<Key, Long>()
    private val fetchedAt = HashMap<Key, Long>()

    /**
     * The rails to ask for when the screen opens or the tab changes: the first [INITIAL_RAILS] of
     * [order] that are due. Rails that failed last time are tried again here, because opening the
     * tab again is the viewer asking.
     */
    fun dueOnOpen(type: MediaType, order: List<DiscoverSection>): List<DiscoverSection> =
        order.filter { it.supports(type) }
            .take(INITIAL_RAILS)
            .filter { isDue(type, it, retryFailed = true) }

    /**
     * The rails of [candidates] that are due now that they are on screen or about to be. A rail
     * that failed shows its own Retry card, so it is left for that button.
     */
    fun dueWhenSeen(type: MediaType, candidates: List<DiscoverSection>): List<DiscoverSection> =
        candidates.filter { it.supports(type) && isDue(type, it, retryFailed = false) }

    /**
     * Every rail a pull to refresh should fetch again: the ones the viewer has been shown, plus the
     * first [INITIAL_RAILS] of [order] in case none was ever asked for. A rail whose answer came
     * back inside the pull cooldown has nothing newer to bring and is left out.
     */
    fun dueOnPull(type: MediaType, order: List<DiscoverSection>): List<DiscoverSection> {
        val asked = order.filter { it.supports(type) && Key(type, it) in attemptedAt }
        val first = order.filter { it.supports(type) }.take(INITIAL_RAILS)
        return (first + asked).distinct().filterNot { answeredJustNow(Key(type, it)) }
    }

    private fun answeredJustNow(key: Key): Boolean {
        val fetched = fetchedAt[key] ?: return false
        return wallClock() - fetched in 0 until pullCooldown.inWholeMilliseconds
    }

    /** Records that [section] is being asked for. False when it already is, so one rail is never fetched twice at once. */
    fun begin(type: MediaType, section: DiscoverSection): Boolean {
        val key = Key(type, section)
        if (!inFlight.add(key)) return false
        attemptedAt[key] = wallClock()
        return true
    }

    fun end(type: MediaType, section: DiscoverSection, succeeded: Boolean) {
        val key = Key(type, section)
        inFlight -= key
        if (succeeded) fetchedAt[key] = wallClock()
    }

    private fun isDue(type: MediaType, section: DiscoverSection, retryFailed: Boolean): Boolean {
        val key = Key(type, section)
        if (key in inFlight) return false
        val tried = attemptedAt[key] ?: return true
        val sinceTried = wallClock() - tried
        val fetched = fetchedAt[key] ?: return retryFailed && settled(sinceTried)
        val age = wallClock() - fetched
        return (age < 0 || age >= lifetime().inWholeMilliseconds) && settled(sinceTried)
    }

    /** A failed or stale rail is not asked again within this gap, so a rail scrolled in and out of view cannot loop. */
    private fun settled(sinceTried: Long) = sinceTried < 0 || sinceTried >= RETRY_GAP.inWholeMilliseconds

    companion object {
        /** The rails the screen asks for before it knows what is on screen. */
        const val INITIAL_RAILS = 3

        private val RETRY_GAP = 60.seconds
    }
}

/**
 * The rails to ask for given what the list shows: those on screen and the one below, so its
 * request is on its way before the viewer scrolls to it.
 *
 * [firstKey] and [lastKey] are the keys of the first and last visible list items. Every item of a
 * rail has a key that starts with the rail's id and an underscore, which is how a key finds its rail.
 */
internal fun railsNearViewport(
    order: List<DiscoverSection>,
    firstKey: Any?,
    lastKey: Any?,
): List<DiscoverSection> {
    val first = order.indexOfFirst { it.owns(firstKey) }
    val last = order.indexOfFirst { it.owns(lastKey) }
    if (first < 0 || last < 0) return emptyList()
    return order.subList(minOf(first, last), minOf(maxOf(first, last) + 1 + LOOKAHEAD_RAILS, order.size))
}

private fun DiscoverSection.owns(key: Any?): Boolean = key is String && key.startsWith("${id}_")

private const val LOOKAHEAD_RAILS = 1
