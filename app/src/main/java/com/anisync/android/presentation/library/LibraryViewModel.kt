package com.anisync.android.presentation.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.SearchSurface
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.requestSource
import com.anisync.android.data.network.withRequestPriority
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryRepository
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.LibraryTabs
import com.anisync.android.domain.ProfileRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.Tag
import com.anisync.android.domain.shouldAskForScore
import com.anisync.android.domain.withCompletionScore
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.recap.RecapEntries
import com.anisync.android.presentation.util.LIBRARY_ALL_TAB_ID
import com.anisync.android.presentation.util.LIBRARY_FAVORITES_TAB_ID
import com.anisync.android.type.MediaType
import com.anisync.android.util.getTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import com.anisync.android.domain.MainTab
import com.anisync.android.domain.TabReselectBus
import com.anisync.android.domain.observeTab

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val detailsRepository: DetailsRepository,
    private val profileRepository: ProfileRepository,
    private val appSettings: AppSettings,
    private val toastManager: ToastManager,
    private val recapEntries: RecapEntries,
    private val freshness: FreshnessStore,
    private val accountStore: com.anisync.android.data.account.AccountStore,
    tabReselectBus: TabReselectBus
) : ViewModel() {

    companion object {
        /** Canonical tab identifiers for the built-in (non-custom) tabs. */
        /** AniList `MediaStatus` values, in the order the filter sheet lists them. */
        val AIRING_STATUS_ORDER = listOf(
            "RELEASING",
            "FINISHED",
            "NOT_YET_RELEASED",
            "HIATUS",
            "CANCELLED"
        )

        val DEFAULT_TAB_IDS = listOf(
            "status:CURRENT",
            "status:REPEATING",
            "status:PAUSED",
            "status:COMPLETED",
            "status:PLANNING",
            "status:DROPPED",
            "status:FAVORITES"
        )

        /** Long enough for the check on a slow connection, short enough not to feel like a hang. */
        private const val EDITOR_CHECK_TIMEOUT_MS = 2_000L
    }

    private val _uiState = MutableStateFlow(
        LibraryUiState(
            mediaType = appSettings.libraryMediaType.value,
            isGridView = appSettings.libraryGridView.value,
            sortOption = runCatching { LibrarySort.valueOf(appSettings.librarySortOption.value) }
                .getOrDefault(LibrarySort.AIRING_SOON),
            isAscending = appSettings.librarySortAscending.value,
            titleLanguage = appSettings.titleLanguage.value,
            dataFetchedAt = freshness.fetchedAt(FreshnessKey.library(appSettings.libraryMediaType.value))
        )
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        tabReselectBus.observeTab(
            tab = MainTab.LIBRARY,
            scope = viewModelScope,
            onScrollToTop = { _uiState.update { it.copy(scrollToTopRequest = it.scrollToTopRequest + 1) } },
            onSearch = { _uiState.update { it.copy(searchOverlayRequest = it.searchOverlayRequest + 1) } }
        )
        recapEntries.banner()
            .catch { emit(null) }
            .onEach { banner -> _uiState.update { it.copy(recapBanner = banner) } }
            .launchIn(viewModelScope)
        viewModelScope.launch { recapEntries.prefetchSongs() }
    }

    private val _actions = MutableSharedFlow<LibraryAction>()
    val actions: SharedFlow<LibraryAction> = _actions.asSharedFlow()

    private var hasLoadedInitially = false
    private var hasRestoredTab = false

    private data class LibraryComputed(
        val allEntries: List<LibraryEntry>,
        val grouped: Map<LibraryStatus, List<LibraryEntry>>,
        val customNames: List<String>,
        val customEntries: Map<String, List<LibraryEntry>>,
        val favorites: List<LibraryEntry>,
        val hiddenListNames: Set<String>,
        val tabOrder: List<String>,
        val tabCounts: Map<String, Int>,
        val searchMatches: List<LibraryEntry>,
        val searchMatchesByCategory: Map<String, List<LibraryEntry>>,
        val availableGenres: List<String>,
        val availableTags: List<LibraryTagOption>,
        val availableFormats: List<com.anisync.android.type.MediaFormat>,
        val availableAiringStatuses: List<String>
    )

    private class LibrarySources(
        val entries: List<LibraryEntry>,
        val favorites: List<LibraryEntry>,
        val listOrder: List<String>,
        val hiddenLists: Set<String>,
        val tagsByMedia: Map<Int, List<Tag>>
    )

    init {
        appSettings.titleLanguage.onEach { lang ->
            _uiState.update { it.copy(titleLanguage = lang) }
        }.launchIn(viewModelScope)
        
        appSettings.showPrivateEntries.onEach { show ->
            _uiState.update { it.copy(showPrivateEntries = show) }
        }.launchIn(viewModelScope)
        
        appSettings.userScoreFormat.onEach { format ->
            _uiState.update { it.copy(userScoreFormat = format) }
        }.launchIn(viewModelScope)

        combine(
            appSettings.animeAdvancedScoring,
            appSettings.animeAdvancedScoringEnabled,
            appSettings.mangaAdvancedScoring,
            appSettings.mangaAdvancedScoringEnabled,
            _uiState.map { it.mediaType }.distinctUntilChanged()
        ) { animeCategories, animeEnabled, mangaCategories, mangaEnabled, type ->
            when {
                type == com.anisync.android.type.MediaType.MANGA && mangaEnabled -> mangaCategories
                type != com.anisync.android.type.MediaType.MANGA && animeEnabled -> animeCategories
                else -> emptyList()
            }
        }.onEach { categories ->
            _uiState.update { it.copy(advancedScoringCategories = categories) }
        }.launchIn(viewModelScope)

        appSettings.showScoreOnCards.onEach { show ->
            _uiState.update { it.copy(showScoreOnCards = show) }
        }.launchIn(viewModelScope)

        appSettings.showAverageScoreOnCards.onEach { show ->
            _uiState.update { it.copy(showAverageScoreOnCards = show) }
        }.launchIn(viewModelScope)

        appSettings.libraryGridView.onEach { isGrid ->
            _uiState.update { it.copy(isGridView = isGrid) }
        }.launchIn(viewModelScope)

        appSettings.recentSearches(SearchSurface.LIBRARY).onEach { recent ->
            _uiState.update { it.copy(recentSearches = recent) }
        }.launchIn(viewModelScope)

        // A sync that finishes while the screen is open, such as the widget's, moves the list's age too.
        freshness.version.onEach { readDataAge() }.launchIn(viewModelScope)

        // Turning adult content off drops any adult tag still selected, the same as Search does, so
        // a filter the sheet no longer shows cannot keep narrowing the list.
        appSettings.showAdultContent.onEach { show ->
            _uiState.update { state ->
                if (show) return@update state.copy(showAdultContent = true)
                val adult = state.availableTags.filter { it.isAdult }.mapTo(HashSet()) { it.name }
                state.copy(
                    showAdultContent = false,
                    filters = state.filters.copy(
                        tagsIncluded = state.filters.tagsIncluded - adult,
                        tagsExcluded = state.filters.tagsExcluded - adult
                    )
                )
            }
        }.launchIn(viewModelScope)

        observeLibraryData()
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.OnScreenVisible -> onScreenVisible()
            is LibraryAction.CloseRecapBanner -> recapEntries.closeBanner()
            is LibraryAction.Refresh -> refresh()
            is LibraryAction.PullRefresh -> {
                // A list that came down seconds ago has nothing newer, and a pull fetches all of it again.
                val type = _uiState.value.mediaType
                if (!freshness.isFresh(FreshnessKey.library(type), Lifetimes.PULL_COOLDOWN)) refresh()
            }
            is LibraryAction.OnMediaTypeChange -> {
                hasRestoredTab = false
                appSettings.setLibraryMediaType(action.type)
                _uiState.update {
                    it.copy(
                        mediaType = action.type,
                        isLoading = true,
                        errorMessage = null,
                        initialTabId = null,
                        activeSearchCategory = LIBRARY_ALL_TAB_ID,
                        // Entry ids and filter vocabulary are per media type; neither survives the switch.
                        selectedEntryIds = emptySet(),
                        // The chips keep their places while the other type loads, without its counts.
                        tabCounts = emptyMap(),
                        selectionTabId = null,
                        filters = LibraryFilters.None
                    )
                }
                readDataAge()
                refreshIfStale()
            }

            is LibraryAction.OnSortOptionChange -> {
                appSettings.setLibrarySort(action.sort.name, action.ascending)
                _uiState.update {
                    it.copy(
                        sortOption = action.sort,
                        isAscending = action.ascending
                    )
                }
            }

            is LibraryAction.OnSearchQueryChange -> setSearchQuery(action.query)

            is LibraryAction.OnSearch -> {
                setSearchQuery(action.query)
                appSettings.addRecentSearch(SearchSurface.LIBRARY, action.query)
            }

            is LibraryAction.OnSearchCategoryChange -> {
                _uiState.update { it.copy(activeSearchCategory = action.categoryId) }
            }

            is LibraryAction.OnSearchOpened -> {
                // Seed the category to the tab search was opened from (the "search this list" case);
                // the UI falls back to "All" if that list has no matches for the current query.
                _uiState.update { it.copy(activeSearchCategory = action.currentTabId) }
            }

            is LibraryAction.RemoveRecentSearch ->
                appSettings.removeRecentSearch(SearchSurface.LIBRARY, action.query)
            is LibraryAction.ClearRecentSearches -> appSettings.clearRecentSearches(SearchSurface.LIBRARY)

            is LibraryAction.IncrementProgress -> updateProgress(action.mediaId, 1)
            is LibraryAction.DecrementProgress -> updateProgress(action.mediaId, -1)
            is LibraryAction.EditEntry -> openEditor(action.entry)
            is LibraryAction.DismissEditor -> closeEditor()
            is LibraryAction.UpdateEntry -> updateEntry(action.entry)
            is LibraryAction.SaveCompletionScore ->
                saveCompletionScore(action.score, action.advancedScores, action.notes)
            is LibraryAction.DismissCompletionScore -> _uiState.update { it.copy(scorePromptEntry = null) }
            is LibraryAction.DeleteEntry -> deleteEntry(action.entryId, action.mediaId)
            is LibraryAction.ToggleListVisibility -> toggleListVisibility(
                action.listName,
                action.hidden
            )

            is LibraryAction.ReorderTabs -> reorderTabs(action.tabOrder)
            is LibraryAction.CreateCustomList -> createCustomList(action.listName, action.type)
            is LibraryAction.DeleteCustomList -> deleteCustomList(action.listName)
            is LibraryAction.TogglePrivateVisibility -> appSettings.setShowPrivateEntries(action.show)
            is LibraryAction.SetGridView -> appSettings.setLibraryGridView(action.isGrid)

            is LibraryAction.OnTabSelected -> {
                // A selection belongs to the list it was started in; leaving that list ends it.
                if (_uiState.value.selectionTabId != null &&
                    _uiState.value.selectionTabId != action.tabId
                ) {
                    clearSelection()
                }
                saveSelectedTab(action.tabId)
            }

            is LibraryAction.ConsumeInitialTab -> _uiState.update { it.copy(initialTabId = null) }

            is LibraryAction.SetFilters -> _uiState.update { it.copy(filters = action.filters) }
            is LibraryAction.ClearFilters ->
                _uiState.update { it.copy(filters = LibraryFilters.None) }

            is LibraryAction.EnterSelection -> _uiState.update {
                it.copy(selectionTabId = action.tabId, selectedEntryIds = setOf(action.entryId))
            }

            is LibraryAction.ToggleSelection -> _uiState.update { st ->
                val next = if (action.entryId in st.selectedEntryIds) {
                    st.selectedEntryIds - action.entryId
                } else {
                    st.selectedEntryIds + action.entryId
                }
                // Unticking the last row leaves selection mode, matching every other list app.
                if (next.isEmpty()) {
                    st.copy(selectedEntryIds = emptySet(), selectionTabId = null)
                } else {
                    st.copy(selectedEntryIds = next)
                }
            }

            is LibraryAction.SelectAll -> _uiState.update {
                it.copy(selectedEntryIds = action.entryIds.toSet())
            }

            is LibraryAction.ClearSelection -> clearSelection()

            is LibraryAction.BulkSetStatus -> bulkUpdate(status = action.status)
            is LibraryAction.BulkSetScore -> bulkUpdate(score = action.score)
            is LibraryAction.BulkSetPriority -> bulkUpdate(priority = action.priority.raw)
            is LibraryAction.BulkSetPrivate -> bulkUpdate(isPrivate = action.isPrivate)
            is LibraryAction.BulkAddToCustomList -> bulkAddToCustomList(action.listName)
            is LibraryAction.BulkRemove -> bulkRemove()
            is LibraryAction.CancelBulkOperation -> bulkJob?.cancel()
        }
    }

    private fun clearSelection() {
        _uiState.update { it.copy(selectedEntryIds = emptySet(), selectionTabId = null) }
    }

    /** The selected entries, resolved against the merged list so custom-list tabs work too. */
    private fun selectedEntries(): List<LibraryEntry> {
        val ids = _uiState.value.selectedEntryIds
        if (ids.isEmpty()) return emptyList()
        return _uiState.value.entries.filter { it.id in ids }
    }

    /**
     * Status, score and private in one `UpdateMediaListEntries` call, whatever the selection size.
     *
     * The repository writes Room first, so a failure has to pull the server's truth back rather
     * than leave the optimistic value sitting there.
     */
    private fun bulkUpdate(
        status: LibraryStatus? = null,
        score: Double? = null,
        priority: Int? = null,
        isPrivate: Boolean? = null
    ) {
        val ids = _uiState.value.selectedEntryIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            when (val result = libraryRepository.bulkUpdateEntries(ids, status, score, priority, isPrivate)) {
                is Result.Success -> {
                    clearSelection()
                    toastManager.showToast(
                        ToastType.SUCCESS,
                        message = "Updated ${ids.size} ${entryWord(ids.size)}"
                    )
                }

                is Result.Error -> {
                    showResultError(result)
                    refresh()
                }
            }
        }
    }

    private var bulkJob: kotlinx.coroutines.Job? = null

    private fun bulkAddToCustomList(listName: String) {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        _uiState.update {
            it.copy(
                bulkOperation = BulkOperation(
                    kind = BulkKind.ADD_TO_LIST,
                    done = 0,
                    total = entries.size,
                    listName = listName
                )
            )
        }
        bulkJob = viewModelScope.launch {
            try {
                val result = libraryRepository.bulkAddToCustomList(entries, listName) { done ->
                    _uiState.update { st -> st.copy(bulkOperation = st.bulkOperation?.copy(done = done)) }
                }
                onBulkFinished(result) { count -> "Added $count ${entryWord(count)} to $listName" }
            } finally {
                _uiState.update { it.copy(bulkOperation = null) }
            }
        }
    }

    private fun bulkRemove() {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        _uiState.update {
            it.copy(bulkOperation = BulkOperation(BulkKind.REMOVE, done = 0, total = entries.size))
        }
        bulkJob = viewModelScope.launch {
            try {
                val result = libraryRepository.bulkDeleteEntries(entries) { done ->
                    _uiState.update { st -> st.copy(bulkOperation = st.bulkOperation?.copy(done = done)) }
                }
                onBulkFinished(result) { count -> "Removed $count ${entryWord(count)}" }
            } finally {
                _uiState.update { it.copy(bulkOperation = null) }
            }
        }
    }

    private fun onBulkFinished(result: Result<Int>, message: (Int) -> String) {
        when (result) {
            is Result.Success -> {
                clearSelection()
                toastManager.showToast(ToastType.SUCCESS, message = message(result.data))
            }

            is Result.Error -> showResultError(result)
        }
    }

    private fun entryWord(count: Int) = if (count == 1) "entry" else "entries"

    private fun observeLibraryData() {
        viewModelScope.launch {
            _uiState
                .map { it.mediaType }
                .distinctUntilChanged()
                .flatMapLatest { type ->
                    val listOrderFlow = if (type == com.anisync.android.type.MediaType.ANIME) appSettings.animeListOrder else appSettings.mangaListOrder
                    val hiddenListsFlow = if (type == com.anisync.android.type.MediaType.ANIME) appSettings.hiddenAnimeLists else appSettings.hiddenMangaLists
                    
                    combine(
                        libraryRepository.observeLibrary("", type),
                        profileRepository.observeProfile(),
                        listOrderFlow,
                        hiddenListsFlow,
                        libraryRepository.observeLibraryTags()
                    ) { libraryEntries, profile, listOrder, hiddenLists, tagsByMedia ->
                        val favorites =
                            profile?.favoriteAnime?.filter { it.type == type } ?: emptyList()
                        LibrarySources(libraryEntries, favorites, listOrder, hiddenLists, tagsByMedia)
                    }
                }
                .combine(
                    _uiState.map { state ->
                        listOf(
                            state.sortOption,
                            state.isAscending,
                            state.searchQuery,
                            state.titleLanguage,
                            state.showPrivateEntries,
                            state.filters
                        )
                    }.distinctUntilChanged()
                ) { sources, combinedState ->
                    val sort = combinedState[0] as LibrarySort
                    val ascending = combinedState[1] as Boolean
                    val query = combinedState[2] as String
                    val titleLang = combinedState[3] as com.anisync.android.data.TitleLanguage
                    val showPrivate = combinedState[4] as Boolean
                    val filters = combinedState[5] as LibraryFilters
                    val entries = sources.entries
                    val favorites = sources.favorites
                    val listOrder = sources.listOrder
                    val hiddenLists = sources.hiddenLists
                    val tagsByMedia = sources.tagsByMedia
                    fun LibraryEntry.matches() = filters.matches(this, tagsByMedia[mediaId].orEmpty())

                    // No early return for an empty library: the sort/group/count logic below all
                    // collapses to empties cleanly, and favorites/custom lists can still be non-empty.
                    class SortableEntry(val entry: LibraryEntry, val sortTitle: String)

                    // Guard against any duplicate-media rows still cached locally (e.g. a stale id=0
                    // optimistic-add row not yet reconciled by a sync): render one card per media,
                    // otherwise the lazy grid crashes on the colliding key.
                    val dedupedEntries = entries
                        .groupBy { it.mediaId }
                        .map { (_, dups) -> dups.maxByOrNull { it.updatedAt ?: 0L } ?: dups.first() }
                    val sortableEntries =
                        dedupedEntries.map { SortableEntry(it, it.getTitle(titleLang).lowercase()) }

                    val titleDir = if (ascending) 1 else -1
                    val keyDir = -titleDir
                    val titleCmp = Comparator<SortableEntry> { a, b ->
                        a.sortTitle.compareTo(b.sortTitle) * titleDir
                    }
                    fun <K : Comparable<K>> primaryDesc(key: (SortableEntry) -> K?): Comparator<SortableEntry> =
                        Comparator { a, b ->
                            val ka = key(a); val kb = key(b)
                            val cmp = when {
                                ka == null && kb == null -> 0
                                ka == null -> 1
                                kb == null -> -1
                                else -> ka.compareTo(kb)
                            }
                            if (cmp != 0) cmp * keyDir else titleCmp.compare(a, b)
                        }

                    val sortedEntries = when (sort) {
                        LibrarySort.TITLE -> sortableEntries.sortedWith(titleCmp)
                        LibrarySort.PROGRESS -> sortableEntries.sortedWith(primaryDesc { it.entry.progress })
                        LibrarySort.AIRING_SOON -> sortableEntries.sortedWith(
                            Comparator { a, b ->
                                val ka = a.entry.nextAiringEpisodeTime
                                val kb = b.entry.nextAiringEpisodeTime
                                val cmp = when {
                                    ka == null && kb == null -> 0
                                    ka == null -> 1
                                    kb == null -> -1
                                    else -> ka.compareTo(kb)
                                }
                                val withDir = if (ascending) cmp else -cmp
                                if (withDir != 0) withDir else titleCmp.compare(a, b)
                            }
                        )
                        LibrarySort.SCORE -> sortableEntries.sortedWith(primaryDesc { it.entry.score })
                        LibrarySort.LAST_UPDATED -> sortableEntries.sortedWith(primaryDesc { it.entry.updatedAt })
                        LibrarySort.LAST_ADDED -> sortableEntries.sortedWith(primaryDesc { it.entry.createdAt })
                        LibrarySort.START_DATE -> sortableEntries.sortedWith(primaryDesc { it.entry.startedAt })
                        LibrarySort.RELEASE_DATE -> sortableEntries.sortedWith(primaryDesc { it.entry.mediaStartDate })
                        // On the level, not the raw Int: anything at or above 2 reads as High, so
                        // sorting on the raw value would order two rows the list draws identically.
                        LibrarySort.PRIORITY -> sortableEntries.sortedWith(primaryDesc { it.entry.priorityLevel.ordinal })
                    }

                    val customEntriesMap = HashMap<String, MutableList<LibraryEntry>>()
                    val customNames = HashSet<String>()
                    val visibilityFiltered = ArrayList<SortableEntry>(sortedEntries.size)
                    for (s in sortedEntries) {
                        val e = s.entry
                        val notPrivate = showPrivate || e.isPrivate != true
                        if (notPrivate) {
                            for (name in e.customLists) {
                                customNames.add(name)
                                customEntriesMap.getOrPut(name) { ArrayList() }.add(e)
                            }
                        }
                        if (notPrivate && !e.hiddenFromStatusLists) {
                            visibilityFiltered.add(s)
                        }
                    }
                    customNames.addAll(listOrder)

                    // The tabs (and their count badges) always show the full lists — the search box
                    // no longer shrinks them. Searching is computed separately below and surfaced
                    // only in the search overlay (#91).
                    // The filter vocabulary is read off everything visible, not off the
                    // filtered result, so the sheet's options don't vanish as you narrow.
                    val availableGenres = sortedEntries
                        .flatMap { it.entry.genres }
                        .distinct()
                        .sorted()
                    val availableTags = libraryTagOptions(dedupedEntries, tagsByMedia)
                    val availableFormats = com.anisync.android.type.MediaFormat.entries
                        .filter { format -> sortedEntries.any { it.entry.format == format } }
                    val availableAiringStatuses = AIRING_STATUS_ORDER
                        .filter { status -> sortedEntries.any { it.entry.mediaStatus == status } }

                    val allEntries = visibilityFiltered.map { it.entry }
                    val grouped = allEntries.groupBy { it.status }

                    val customNamesSet = customNames.toSet()
                    val tabOrder = buildTabOrder(listOrder, customNamesSet)

                    // Extract sorted custom names from the tab order for the UI
                    val sortedCustomNames = tabOrder.filter { LibraryTabs.isCustomList(it) && it in customNamesSet }

                    val sortedFavorites = favorites
                        .sortedBy { it.getTitle(titleLang).lowercase() }

                    // Raw per-tab counts (independent of the query) for the tab badges.
                    val tabCounts = buildMap {
                        put(LIBRARY_ALL_TAB_ID, allEntries.size)
                        grouped.forEach { (status, list) -> put("status:${status.name}", list.size) }
                        put(LIBRARY_FAVORITES_TAB_ID, sortedFavorites.size)
                        customEntriesMap.forEach { (name, list) -> put(name, list.size) }
                    }

                    // Search matches every title variant + notes, narrowed by the filters, grouped by
                    // list so the overlay can offer Discover-style category chips. Filters alone are
                    // enough to search, the way they are in Discover.
                    val trimmedQuery = query.trim()
                    val searchMatches: List<LibraryEntry>
                    val searchMatchesByCategory: Map<String, List<LibraryEntry>>
                    if (trimmedQuery.isBlank() && filters.isEmpty) {
                        searchMatches = emptyList()
                        searchMatchesByCategory = emptyMap()
                    } else {
                        val lowerQuery = trimmedQuery.lowercase()
                        fun LibraryEntry.found() =
                            (lowerQuery.isEmpty() || matchesQuery(lowerQuery)) && matches()
                        val matches = allEntries.filter { it.found() }
                        val byCategory = LinkedHashMap<String, List<LibraryEntry>>()
                        matches.groupBy { it.status }.forEach { (status, list) ->
                            byCategory["status:${status.name}"] = list
                        }
                        sortedFavorites.filter { it.found() }
                            .takeIf { it.isNotEmpty() }
                            ?.let { byCategory[LIBRARY_FAVORITES_TAB_ID] = it }
                        customEntriesMap.forEach { (name, list) ->
                            list.filter { it.found() }
                                .takeIf { it.isNotEmpty() }
                                ?.let { byCategory[name] = it }
                        }
                        searchMatches = matches
                        searchMatchesByCategory = byCategory
                    }

                    LibraryComputed(
                        allEntries = allEntries,
                        grouped = grouped,
                        customNames = sortedCustomNames,
                        customEntries = customEntriesMap,
                        favorites = sortedFavorites,
                        hiddenListNames = hiddenLists,
                        tabOrder = tabOrder,
                        tabCounts = tabCounts,
                        searchMatches = searchMatches,
                        searchMatchesByCategory = searchMatchesByCategory,
                        availableGenres = availableGenres,
                        availableTags = availableTags,
                        availableFormats = availableFormats,
                        availableAiringStatuses = availableAiringStatuses
                    )
                }
                .flowOn(Dispatchers.Default)
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = e.message ?: "Unknown error"
                        )
                    }
                }
                .collect { computed ->
                    // On first emission, resolve saved tab with fallback ("all" is always visible).
                    val resolvedInitialTab = if (!hasRestoredTab) {
                        hasRestoredTab = true
                        val savedTabId = if (_uiState.value.mediaType == com.anisync.android.type.MediaType.ANIME) {
                            appSettings.lastSelectedAnimeTab.value
                        } else {
                            appSettings.lastSelectedMangaTab.value
                        }
                        val visibleTabs = computed.tabOrder.filter { it !in computed.hiddenListNames }
                        when {
                            savedTabId != null && savedTabId in visibleTabs -> savedTabId
                            // With nothing saved, default to Watching rather than the first tab ("All").
                            "status:CURRENT" in visibleTabs -> "status:CURRENT"
                            else -> null
                        }
                    } else {
                        null
                    }

                    _uiState.update {
                        it.copy(
                            entries = computed.allEntries,
                            groupedEntries = computed.grouped,
                            customListNames = computed.customNames,
                            customListEntries = computed.customEntries,
                            favoriteEntries = computed.favorites,
                            hiddenListNames = computed.hiddenListNames,
                            tabOrder = computed.tabOrder,
                            tabCounts = computed.tabCounts,
                            searchMatches = computed.searchMatches,
                            searchMatchesByCategory = computed.searchMatchesByCategory,
                            availableGenres = computed.availableGenres,
                            availableTags = computed.availableTags,
                            availableFormats = computed.availableFormats,
                            availableAiringStatuses = computed.availableAiringStatuses,
                            initialTabId = resolvedInitialTab ?: it.initialTabId,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
        }
    }

    private fun onScreenVisible() {
        readDataAge()
        if (!hasLoadedInitially) {
            hasLoadedInitially = true
            refreshIfStale()
        }
    }

    /** Reads when the open type's list last came down, which the line under the header turns into its words. */
    private fun readDataAge() {
        val fetchedAt = freshness.fetchedAt(FreshnessKey.library(_uiState.value.mediaType))
        _uiState.update { if (it.dataFetchedAt == fetchedAt) it else it.copy(dataFetchedAt = fetchedAt) }
    }

    /** Room already holds a list that came down lately, so showing it costs nothing. */
    private fun refreshIfStale() {
        val type = _uiState.value.mediaType
        if (freshness.isFresh(FreshnessKey.library(type), Lifetimes.LIBRARY)) return
        refresh()
    }

    private fun setSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                // A blank query resets the category chips back to "All".
                activeSearchCategory = if (query.isBlank()) LIBRARY_ALL_TAB_ID else it.activeSearchCategory
            )
        }
    }

    private fun refresh() {
        viewModelScope.launch(requestSource("library.refresh")) {
            _uiState.update { it.copy(isRefreshing = true) }
            val type = _uiState.value.mediaType
            when (val result = libraryRepository.refreshLibrary(type)) {
                is Result.Success -> syncTags(type)
                is Result.Error -> showResultError(result)
            }
            _uiState.update { it.copy(isRefreshing = false) }
            readDataAge()
        }
    }

    private var tagSyncJob: Job? = null

    /**
     * Tags come down on a request of their own rather than with the refresh, which they made two to
     * three times slower. Nobody waits on them, so they go at background priority and a failure
     * stays quiet until the next refresh tries again.
     */
    private fun syncTags(type: MediaType) {
        if (tagSyncJob?.isActive == true) return
        tagSyncJob = viewModelScope.launch {
            withRequestPriority(RequestPriority.Background, source = "library.tags") {
                libraryRepository.syncLibraryTags(type)
            }
        }
    }

    // Coalesces rapid +/- taps on the same media into one SaveMediaListEntry of the
    // settled value (was one network save per tap). Each tap updates the UI
    // optimistically across every list the entry appears in; a +1 then −1 nets to a
    // no-op. On failure the optimistic value rolls back to the last known-good one.
    private val progressBaseline = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    // The status before the first tap of a burst, so the settled save can tell whether the burst is
    // what finished the entry.
    private val statusBaseline = java.util.concurrent.ConcurrentHashMap<Int, LibraryStatus>()
    // The account active at the latest tap, which the save is made out to and refused without.
    private val progressOwner = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val progressCoalescer: com.anisync.android.presentation.util.MutationCoalescer<Int, Int> =
        com.anisync.android.presentation.util.MutationCoalescer(viewModelScope, debounceMs = com.anisync.android.presentation.util.PROGRESS_BURST_MS) { mediaId, progress ->
            val startedFrom = progressBaseline[mediaId]
            val elsewhere = startedFrom?.let {
                progressChangedElsewhere(detailsRepository, libraryRepository, mediaId, it)
            }
            if (elsewhere != null) {
                // The taps counted from an older row. Show AniList's count instead of writing over it.
                progressBaseline[mediaId] = elsewhere
                statusBaseline.remove(mediaId)
                progressCoalescer.reset(mediaId, elsewhere)
                patchEntryProgress(mediaId, elsewhere)
                toastManager.showToast(ToastType.INFO, R.string.library_progress_changed_elsewhere, elsewhere)
                return@MutationCoalescer false
            }
            val owner = progressOwner[mediaId] ?: accountStore.activeOwnerId()
            when (val result = libraryRepository.updateProgress(mediaId, progress, owner)) {
                is Result.Success -> {
                    progressBaseline[mediaId] = progress
                    askForScoreIfFinished(mediaId, statusBaseline.remove(mediaId))
                    true
                }
                is Result.Error -> {
                    statusBaseline.remove(mediaId)
                    progressBaseline[mediaId]?.let { patchEntryProgress(mediaId, it) }
                    showResultError(result)
                    false
                }
            }
        }

    private fun updateProgress(mediaId: Int, delta: Int) {
        val entry = _uiState.value.entries.find { it.mediaId == mediaId } ?: return
        progressCoalescer.seed(mediaId, entry.progress)
        progressBaseline.putIfAbsent(mediaId, entry.progress)
        statusBaseline.putIfAbsent(mediaId, entry.status)
        progressOwner[mediaId] = accountStore.activeOwnerId()
        val newProgress = (entry.progress + delta).coerceAtLeast(0)
        patchEntryProgress(mediaId, newProgress)
        progressCoalescer.submit(mediaId, newProgress)
    }

    /** Optimistically set [mediaId]'s progress across every list it appears in. */
    private fun patchEntryProgress(mediaId: Int, newProgress: Int) {
        fun List<LibraryEntry>.patched(): List<LibraryEntry> =
            map { if (it.mediaId == mediaId) it.copy(progress = newProgress) else it }
        _uiState.update { st ->
            st.copy(
                entries = st.entries.patched(),
                groupedEntries = st.groupedEntries.mapValues { it.value.patched() },
                customListEntries = st.customListEntries.mapValues { it.value.patched() },
                favoriteEntries = st.favoriteEntries.patched()
            )
        }
    }

    private suspend fun askForScoreIfFinished(mediaId: Int, statusBefore: LibraryStatus?) {
        if (!appSettings.scoreOnComplete.value) return
        val after = libraryRepository.getEntry(mediaId)
        if (shouldAskForScore(statusBefore, after)) {
            _uiState.update { it.copy(scorePromptEntry = after) }
        }
    }

    private fun saveCompletionScore(score: Double, advancedScores: Map<String, Double>, notes: String) {
        val prompted = _uiState.value.scorePromptEntry ?: return
        _uiState.update { it.copy(scorePromptEntry = null) }
        viewModelScope.launch {
            val current = libraryRepository.getEntry(prompted.mediaId) ?: prompted
            updateEntry(current.withCompletionScore(score, advancedScores, notes))
        }
    }

    private var editorJob: Job? = null

    /**
     * Opens the edit sheet on [entry] as AniList has it now. The row can be up to a list refresh old,
     * and a sheet opened on it would show its older progress. It asks AniList every time, even right
     * after a sync, and a slow or refused check leaves the row as it is.
     */
    private fun openEditor(entry: LibraryEntry) {
        editorJob?.cancel()
        editorJob = viewModelScope.launch {
            withTimeoutOrNull(EDITOR_CHECK_TIMEOUT_MS) {
                withRequestPriority(RequestPriority.Prefetch) {
                    detailsRepository.checkListEntry(entry.mediaId)
                }
            }
            // Gone means it was taken off the list elsewhere, and the card goes with it.
            val current = libraryRepository.getEntry(entry.mediaId) ?: return@launch
            _uiState.update { it.copy(editingEntry = current) }
        }
    }

    private fun closeEditor() {
        editorJob?.cancel()
        _uiState.update { it.copy(editingEntry = null) }
    }

    private fun updateEntry(entry: LibraryEntry) {
        val baseline = _uiState.value.editingEntry?.takeIf { it.mediaId == entry.mediaId }
        viewModelScope.launch {
            when (val result = libraryRepository.updateEntry(entry, baseline)) {
                is Result.Success -> toastManager.showToast(ToastType.SUCCESS, message = "Entry updated")
                is Result.Error -> showResultError(result)
            }
        }
    }

    private fun deleteEntry(entryId: Int, mediaId: Int) {
        viewModelScope.launch {
            when (val result = libraryRepository.deleteEntry(entryId, mediaId)) {
                is Result.Success -> toastManager.showToast(ToastType.SUCCESS, R.string.entry_deleted)
                is Result.Error -> showResultError(result)
            }
        }
    }

    private fun toggleListVisibility(listName: String, hidden: Boolean) {
        val current = _uiState.value.hiddenListNames.toMutableSet()
        if (hidden) current.add(listName) else current.remove(listName)
        
        if (_uiState.value.mediaType == com.anisync.android.type.MediaType.ANIME) {
            appSettings.setHiddenAnimeLists(current)
        } else {
            appSettings.setHiddenMangaLists(current)
        }
    }

    /**
     * Saves the new full tab order after a drag-to-reorder operation.
     */
    private fun reorderTabs(newOrder: List<String>) {
        if (_uiState.value.mediaType == com.anisync.android.type.MediaType.ANIME) {
            appSettings.setAnimeListOrder(newOrder)
        } else {
            appSettings.setMangaListOrder(newOrder)
        }
    }

    /**
     * Persist the selected tab for the current media type.
     */
    private fun saveSelectedTab(tabId: String) {
        if (_uiState.value.mediaType == com.anisync.android.type.MediaType.ANIME) {
            appSettings.setLastSelectedAnimeTab(tabId)
        } else {
            appSettings.setLastSelectedMangaTab(tabId)
        }
    }

    /**
     * Builds a unified tab order from the stored order and discovered custom list names.
     * Handles backward compatibility: if the stored order contains no "status:" entries,
     * it's treated as a legacy custom-only order and the default tabs are prepended.
     */
    private fun buildTabOrder(storedOrder: List<String>, customNames: Set<String>): List<String> {
        fun isKnown(id: String) =
            id == LIBRARY_ALL_TAB_ID || id.startsWith("status:") || id in customNames

        val hasStatusEntries = storedOrder.any { it.startsWith("status:") }

        val base: List<String> = if (!hasStatusEntries) {
            // Legacy or empty format: stored order contains only custom list names (or nothing)
            val storedSet = storedOrder.toSet()
            DEFAULT_TAB_IDS +
                    storedOrder.filter { it in customNames } +
                    customNames.filter { it !in storedSet }
        } else {
            // Unified format: stored order contains everything the user has arranged
            val storedSet = storedOrder.toSet()
            val result = storedOrder.filter { isKnown(it) }.toMutableList()

            // Append any missing default tabs (safety net)
            for (tab in DEFAULT_TAB_IDS) {
                if (tab !in storedSet) result.add(tab)
            }

            // Append any new custom lists not in stored order
            for (name in customNames) {
                if (name !in storedSet) result.add(name)
            }

            result
        }

        // The "All" tab always exists and is reorderable/hideable like any other. If the stored order
        // predates it (existing users) or is a legacy order, pin it first; once the user has moved or
        // hidden it, that choice lives in the stored order and is respected here.
        return if (LIBRARY_ALL_TAB_ID in base) base else listOf(LIBRARY_ALL_TAB_ID) + base
    }

    private fun createCustomList(listName: String, type: com.anisync.android.type.MediaType) {
        viewModelScope.launch(requestSource("library.lists")) {
            when (val result = libraryRepository.createCustomList(listName, type)) {
                // A new list has no entries to fetch, and its tab comes from the order saved with it.
                is Result.Success -> toastManager.showToast(ToastType.SUCCESS, R.string.list_created, listName)
                is Result.Error -> showResultError(result)
            }
        }
    }

    private fun deleteCustomList(listName: String) {
        viewModelScope.launch(requestSource("library.lists")) {
            when (val result =
                libraryRepository.deleteCustomList(listName, _uiState.value.mediaType)) {
                is Result.Success -> {
                    // Remove from settings
                    val currentOrder = _uiState.value.tabOrder.toMutableList()
                    currentOrder.remove(listName)
                    
                    val hiddenLists = _uiState.value.hiddenListNames.toMutableSet()
                    hiddenLists.remove(listName)
                    
                    if (_uiState.value.mediaType == com.anisync.android.type.MediaType.ANIME) {
                        appSettings.setAnimeListOrder(currentOrder)
                        appSettings.setHiddenAnimeLists(hiddenLists)
                    } else {
                        appSettings.setMangaListOrder(currentOrder)
                        appSettings.setHiddenMangaLists(hiddenLists)
                    }

                    toastManager.showToast(ToastType.SUCCESS, R.string.list_deleted, listName)
                    refresh()
                }

                is Result.Error -> showResultError(result)
            }
        }
    }

    private fun showResultError(result: Result.Error) {
        toastManager.showResultError(result)
    }
}

/**
 * Case-insensitive match of [lowerQuery] against every title variant and the entry's notes, so
 * search finds a title regardless of the user's display-language preference (#91) and still matches
 * on note text (#75).
 */
private fun LibraryEntry.matchesQuery(lowerQuery: String): Boolean =
    titleRomaji?.contains(lowerQuery, ignoreCase = true) == true ||
        titleEnglish?.contains(lowerQuery, ignoreCase = true) == true ||
        titleNative?.contains(lowerQuery, ignoreCase = true) == true ||
        titleUserPreferred.contains(lowerQuery, ignoreCase = true) ||
        notes?.contains(lowerQuery, ignoreCase = true) == true