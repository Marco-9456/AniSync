package com.anisync.android.presentation.discover

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.Result
import com.anisync.android.type.MediaType

/**
 * One rail's own load state.
 *
 * Discover used to gate the whole screen on all five media requests succeeding, so a single failed
 * list replaced everything with one centred error. Each rail now carries its own state and a
 * failure hides that rail alone.
 *
 * A rail nobody has asked for yet looks like a loading one and keeps its skeleton, which is also
 * what brings it into the viewport's request. [requested] tells the two apart.
 */
@Immutable
data class SectionFeed<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val requested: Boolean = false
) {
    /** True once the rail has finished and has nothing worth drawing. */
    val isEmpty: Boolean get() = !isLoading && items.isEmpty()

    /** The rail finished and failed, which is what earns an inline message instead of silence. */
    val hasFailed: Boolean get() = !isLoading && error != null

    /** This rail's answer. A refresh that fails keeps what the rail already shows when [keepOnError]. */
    fun settled(result: Result<List<T>>, keepOnError: Boolean): SectionFeed<T> = when (result) {
        is Result.Success -> SectionFeed(items = result.data, isLoading = false, requested = true)
        is Result.Error ->
            if (keepOnError && items.isNotEmpty()) copy(isLoading = false, error = null)
            else SectionFeed(isLoading = false, error = result.message, requested = true)
    }
}

/**
 * Every rail's contents. Keyed by concrete field rather than a map so the screen reads each one
 * with its own element type.
 */
@Stable
data class DiscoverFeeds(
    val trending: SectionFeed<LibraryEntry> = SectionFeed(),
    val airingToday: SectionFeed<AiringEpisode> = SectionFeed(),
    val releasing: SectionFeed<LibraryEntry> = SectionFeed(),
    val popular: SectionFeed<LibraryEntry> = SectionFeed(),
    val notYetReleased: SectionFeed<LibraryEntry> = SectionFeed(),
    val newlyAdded: SectionFeed<LibraryEntry> = SectionFeed(),
    val reviews: SectionFeed<MediaReview> = SectionFeed()
) {
    fun of(section: DiscoverSection): SectionFeed<*> = when (section) {
        DiscoverSection.TRENDING -> trending
        DiscoverSection.AIRING_TODAY -> airingToday
        DiscoverSection.RELEASING_NOW -> releasing
        DiscoverSection.POPULAR -> popular
        DiscoverSection.NOT_YET_RELEASED -> notYetReleased
        DiscoverSection.NEWLY_ADDED -> newlyAdded
        DiscoverSection.REVIEWS -> reviews
    }

    fun markLoading(section: DiscoverSection): DiscoverFeeds = when (section) {
        DiscoverSection.TRENDING -> copy(trending = trending.retrying())
        DiscoverSection.AIRING_TODAY -> copy(airingToday = airingToday.retrying())
        DiscoverSection.RELEASING_NOW -> copy(releasing = releasing.retrying())
        DiscoverSection.POPULAR -> copy(popular = popular.retrying())
        DiscoverSection.NOT_YET_RELEASED -> copy(notYetReleased = notYetReleased.retrying())
        DiscoverSection.NEWLY_ADDED -> copy(newlyAdded = newlyAdded.retrying())
        DiscoverSection.REVIEWS -> copy(reviews = reviews.retrying())
    }
}

private fun <T> SectionFeed<T>.retrying(): SectionFeed<T> = copy(isLoading = true, error = null, requested = true)

@Stable
data class DiscoverUiState(
    val feeds: DiscoverFeeds = DiscoverFeeds(),
    val mediaType: MediaType = MediaType.ANIME,
    /**
     * The rails to draw, in the viewer's order and already stripped of hidden ones and of
     * anything the current tab cannot show. Only these are ever asked for.
     */
    val sectionOrder: List<DiscoverSection> = emptyList(),
    /** Rails switched off for this tab, kept so the reorder sheet can list them. */
    val hiddenSections: Set<DiscoverSection> = emptySet(),
    val isRefreshing: Boolean = false,
    /** Bumped when the Discover tab is tapped twice, asking the screen to open its search. */
    val searchOverlayRequest: Long = 0L,
    /** Bumped when the Discover tab is reselected, asking the list to scroll back to the top. */
    val scrollToTopRequest: Long = 0L
) {
    /**
     * No rail has finished and none has anything to draw yet, which is the only time the screen
     * shows a shimmer. A tab coming back after its lifetime refreshes behind the rails it still has.
     */
    val isInitialLoad: Boolean
        get() = sectionOrder.isNotEmpty() && sectionOrder.all { feeds.of(it).run { isLoading && items.isEmpty() } }

    /**
     * Every rail that was asked for has finished and none has anything to draw. Rails nobody asked
     * for yet do not count, they wait for the viewer to scroll to them. Distinguishing this from
     * "every section hidden" matters: one is a failure to report, the other is a choice the viewer
     * made and can reverse.
     */
    val hasNothingToShow: Boolean
        get() {
            val asked = sectionOrder.map { feeds.of(it) }.filter { it.requested }
            return asked.isNotEmpty() && asked.none { it.isLoading || it.items.isNotEmpty() }
        }
}

sealed interface DiscoverAction {
    data class OnMediaTypeChange(val type: MediaType) : DiscoverAction
    data object Refresh : DiscoverAction

    /** Reorder sheet: the full visible-plus-hidden order for the current tab. */
    data class ReorderSections(val order: List<DiscoverSection>) : DiscoverAction
    data class SetSectionVisible(val section: DiscoverSection, val visible: Boolean) : DiscoverAction
    data object ResetSectionOrder : DiscoverAction

    /** Spotlight's list button: put the title straight on Planning without leaving Discover. */
    data class AddToPlanning(val media: LibraryEntry) : DiscoverAction

    /** Re-run one rail's request, rather than the whole screen's. */
    data class RetrySection(val section: DiscoverSection) : DiscoverAction

    /** A rail is on screen or about to be, so ask for it now if nobody has lately. */
    data class RailVisible(val section: DiscoverSection) : DiscoverAction
}
