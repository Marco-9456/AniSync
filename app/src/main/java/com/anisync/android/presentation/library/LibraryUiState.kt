package com.anisync.android.presentation.library

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryPriority
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.Tag
import com.anisync.android.presentation.components.filtersheet.TriState
import com.anisync.android.presentation.recap.RecapEntry
import com.anisync.android.presentation.util.LIBRARY_ALL_TAB_ID
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaType

/**
 * The filters library search can apply on top of the query.
 *
 * Every field here is answerable from data already cached on the device, which is the whole
 * constraint: a filter that needed a network round trip would be a different feature.
 *
 * Genres and tags match the way AniList search does. Every included one has to be there, no
 * excluded one may be, and a tag only counts above [MIN_TAG_RANK].
 */
@Immutable
data class LibraryFilters(
    val formats: Set<MediaFormat> = emptySet(),
    /** Raw AniList `MediaStatus` names — RELEASING, FINISHED, NOT_YET_RELEASED, … */
    val airingStatuses: Set<String> = emptySet(),
    val genresIncluded: Set<String> = emptySet(),
    val genresExcluded: Set<String> = emptySet(),
    val tagsIncluded: Set<String> = emptySet(),
    val tagsExcluded: Set<String> = emptySet()
) {
    val activeCount: Int
        get() = formats.size + airingStatuses.size + genresIncluded.size + genresExcluded.size +
            tagsIncluded.size + tagsExcluded.size
    val isEmpty: Boolean get() = activeCount == 0

    fun matches(entry: LibraryEntry, tags: List<Tag>): Boolean {
        if (formats.isNotEmpty() && entry.format !in formats) return false
        if (airingStatuses.isNotEmpty() && entry.mediaStatus !in airingStatuses) return false
        if (!entry.genres.containsAll(genresIncluded)) return false
        if (entry.genres.any { it in genresExcluded }) return false
        if (tagsIncluded.isEmpty() && tagsExcluded.isEmpty()) return true
        val counted = tags.filter { it.countsForFilters() }.mapTo(HashSet()) { it.name }
        return counted.containsAll(tagsIncluded) && counted.none { it in tagsExcluded }
    }

    fun genreState(genre: String): TriState = stateOf(genre, genresIncluded, genresExcluded)

    fun withGenre(genre: String, state: TriState): LibraryFilters = copy(
        genresIncluded = genresIncluded.with(genre, state == TriState.INCLUDED),
        genresExcluded = genresExcluded.with(genre, state == TriState.EXCLUDED)
    )

    fun tagState(tag: String): TriState = stateOf(tag, tagsIncluded, tagsExcluded)

    fun withTag(tag: String, state: TriState): LibraryFilters = copy(
        tagsIncluded = tagsIncluded.with(tag, state == TriState.INCLUDED),
        tagsExcluded = tagsExcluded.with(tag, state == TriState.EXCLUDED)
    )

    companion object {
        val None = LibraryFilters()
    }
}

private fun stateOf(value: String, included: Set<String>, excluded: Set<String>): TriState = when (value) {
    in included -> TriState.INCLUDED
    in excluded -> TriState.EXCLUDED
    else -> TriState.OFF
}

private fun Set<String>.with(value: String, present: Boolean): Set<String> =
    if (present) this + value else this - value

/** Which of the two batch operations that cost one request per entry is running. */
enum class BulkKind { ADD_TO_LIST, REMOVE }

/**
 * Progress of a running batch.
 *
 * Only the per-entry operations report progress. Status, score and private are a single
 * `UpdateMediaListEntries` call and complete without a dialog.
 */
@Immutable
data class BulkOperation(
    val kind: BulkKind,
    val done: Int,
    val total: Int,
    /** The custom list being filled, for [BulkKind.ADD_TO_LIST]. */
    val listName: String? = null
)

@Stable
data class LibraryUiState(
    val mediaType: MediaType = MediaType.ANIME,
    val sortOption: LibrarySort = LibrarySort.AIRING_SOON,
    val isAscending: Boolean = true,
    val isRefreshing: Boolean = false,
    /** When the open type's list last came down, wall clock, for the line that says how old it is. */
    val dataFetchedAt: Long? = null,
    val searchQuery: String = "",
    val recentSearches: List<String> = emptyList(),
    /** Bumped when the Library tab is reselected, asking the open list to scroll to the top. */
    val scrollToTopRequest: Long = 0L,
    /** Bumped when the tab is double-tapped, asking the search bar to expand. */
    val searchOverlayRequest: Long = 0L,
    val titleLanguage: TitleLanguage = TitleLanguage.ROMAJI,
    val userScoreFormat: ScoreFormat = ScoreFormat.POINT_100,
    /** Every visible entry across all status lists, sorted — feeds the synthetic "All" tab. */
    val entries: List<LibraryEntry> = emptyList(),
    val groupedEntries: Map<LibraryStatus, List<LibraryEntry>> = emptyMap(),
    val customListNames: List<String> = emptyList(),
    /** The viewer's advanced scoring categories for the open tab; empty when the feature is off. */
    val advancedScoringCategories: List<String> = emptyList(),
    val customListEntries: Map<String, List<LibraryEntry>> = emptyMap(),
    val favoriteEntries: List<LibraryEntry> = emptyList(),
    val hiddenListNames: Set<String> = emptySet(),
    val tabOrder: List<String> = emptyList(),
    /** Raw entry count per tab id (incl. [LIBRARY_ALL_TAB_ID]); unaffected by [searchQuery]. */
    val tabCounts: Map<String, Int> = emptyMap(),
    /** Flat list of all entries matching [searchQuery] and [filters] (across every status list). */
    val searchMatches: List<LibraryEntry> = emptyList(),
    /** Query matches grouped by tab id (status ids, favorites, custom names); non-empty only. */
    val searchMatchesByCategory: Map<String, List<LibraryEntry>> = emptyMap(),
    /** The search category chip currently selected; [LIBRARY_ALL_TAB_ID] shows everything. */
    val activeSearchCategory: String = LIBRARY_ALL_TAB_ID,
    val showPrivateEntries: Boolean = true,
    val showScoreOnCards: Boolean = true,
    val showAverageScoreOnCards: Boolean = false,
    /** An entry a + just finished with no score on it, waiting on the score sheet. */
    val scorePromptEntry: LibraryEntry? = null,
    /** The entry the edit sheet is open on, checked against AniList before it opened. */
    val editingEntry: LibraryEntry? = null,
    /** Poster grid (true) or single-column rows. One choice for every list, not one per list. */
    val isGridView: Boolean = true,
    /** Narrows library search only. The lists themselves are never filtered. */
    val filters: LibraryFilters = LibraryFilters.None,
    /** Every genre present in the loaded library, sorted, for the filter sheet. */
    val availableGenres: List<String> = emptyList(),
    /** Every tag that counts on some title in the loaded library, sorted, for the filter sheet. */
    val availableTags: List<LibraryTagOption> = emptyList(),
    val showAdultContent: Boolean = false,
    /** Every format present in the loaded library, in declaration order, for the filter sheet. */
    val availableFormats: List<MediaFormat> = emptyList(),
    /** Every AniList media status present in the loaded library, for the filter sheet. */
    val availableAiringStatuses: List<String> = emptyList(),
    /**
     * Media list entry ids ([LibraryEntry.id]) in the current selection.
     *
     * Entry ids, not media ids: `UpdateMediaListEntries` and `DeleteMediaListEntry` both key off
     * the list entry, while the +1 path keys off the media.
     */
    val selectedEntryIds: Set<Int> = emptySet(),
    /** The tab the selection was started in. Selection never spans lists. */
    val selectionTabId: String? = null,
    val bulkOperation: BulkOperation? = null,
    val initialTabId: String? = null,
    /** A new recap the anime library points at for its first week, until it is opened or closed. */
    val recapBanner: RecapEntry? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
) {
    val isSelectionMode: Boolean get() = selectionTabId != null
}

/**
 * The library's sort columns. The stored direction flag means "this column's own order", which is
 * high to low for a score or a date and A to Z for a title, so [naturallyDescending] is what turns
 * it into the direction the list really runs in.
 */
enum class LibrarySort(val naturallyDescending: Boolean) {
    TITLE(false),
    PROGRESS(true),
    AIRING_SOON(false),
    SCORE(true),
    LAST_UPDATED(true),
    LAST_ADDED(true),
    START_DATE(true),
    RELEASE_DATE(true),
    PRIORITY(true);

    /** Real ascending from the stored flag, and the stored flag from real ascending. */
    fun flipDirection(ascending: Boolean): Boolean = if (naturallyDescending) !ascending else ascending
}

sealed interface LibraryAction {
    data object OnScreenVisible : LibraryAction
    data object Refresh : LibraryAction

    /** The pull gesture: a refresh, unless the list came down a moment ago. */
    data object PullRefresh : LibraryAction
    data class OnMediaTypeChange(val type: MediaType) : LibraryAction
    data class OnSortOptionChange(val sort: LibrarySort, val ascending: Boolean) : LibraryAction
    data class OnSearchQueryChange(val query: String) : LibraryAction
    data class OnSearchCategoryChange(val categoryId: String) : LibraryAction
    data class OnSearchOpened(val currentTabId: String) : LibraryAction

    /** The search key or a recent search: matches now, past the typing pause, and keeps the query. */
    data class OnSearch(val query: String) : LibraryAction

    data class RemoveRecentSearch(val query: String) : LibraryAction
    data object ClearRecentSearches : LibraryAction
    data class IncrementProgress(val mediaId: Int) : LibraryAction
    data class DecrementProgress(val mediaId: Int) : LibraryAction
    data class EditEntry(val entry: LibraryEntry) : LibraryAction
    data object DismissEditor : LibraryAction
    data class UpdateEntry(val entry: LibraryEntry) : LibraryAction
    data class SaveCompletionScore(
        val score: Double,
        val advancedScores: Map<String, Double>,
        val notes: String
    ) : LibraryAction
    data object DismissCompletionScore : LibraryAction
    data class DeleteEntry(val entryId: Int, val mediaId: Int) : LibraryAction
    data class ToggleListVisibility(val listName: String, val hidden: Boolean) : LibraryAction
    data class ReorderTabs(val tabOrder: List<String>) : LibraryAction
    data class CreateCustomList(val listName: String, val type: MediaType) : LibraryAction
    data class DeleteCustomList(val listName: String) : LibraryAction
    data class TogglePrivateVisibility(val show: Boolean) : LibraryAction
    data class SetGridView(val isGrid: Boolean) : LibraryAction
    data class OnTabSelected(val tabId: String) : LibraryAction
    data object ConsumeInitialTab : LibraryAction

    data class SetFilters(val filters: LibraryFilters) : LibraryAction
    data object ClearFilters : LibraryAction

    /** Long-press on a row. Starts selection in [tabId] with [entryId] already ticked. */
    data class EnterSelection(val entryId: Int, val tabId: String) : LibraryAction
    data class ToggleSelection(val entryId: Int) : LibraryAction
    data class SelectAll(val entryIds: List<Int>) : LibraryAction
    data object ClearSelection : LibraryAction

    /** One `UpdateMediaListEntries` call, whatever the selection size. */
    data class BulkSetStatus(val status: LibraryStatus) : LibraryAction
    data class BulkSetScore(val score: Double) : LibraryAction
    data class BulkSetPriority(val priority: LibraryPriority) : LibraryAction
    data class BulkSetPrivate(val isPrivate: Boolean) : LibraryAction

    /** One request per entry. Reports progress and can be cancelled. */
    data class BulkAddToCustomList(val listName: String) : LibraryAction
    data object BulkRemove : LibraryAction
    data object CancelBulkOperation : LibraryAction

    /** Hides the recap banner until next month. */
    data object CloseRecapBanner : LibraryAction
}
