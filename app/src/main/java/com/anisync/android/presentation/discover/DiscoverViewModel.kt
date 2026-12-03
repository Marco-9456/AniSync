package com.anisync.android.presentation.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.SearchSurface
import com.anisync.android.domain.ADULT_GENRES
import com.anisync.android.domain.AdultMode
import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.CalendarRepository
import com.anisync.android.domain.DiscoverRepository
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.GroupedSearchResults
import com.anisync.android.domain.sortedByUpcomingBirthday
import com.anisync.android.domain.IntRangeFilter
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.MediaTag
import com.anisync.android.domain.OriginCountry
import com.anisync.android.domain.Result
import com.anisync.android.domain.ResultCategory
import com.anisync.android.domain.SearchFilters
import com.anisync.android.domain.SearchRepository
import com.anisync.android.domain.SearchSort
import com.anisync.android.domain.SearchSortColumn
import com.anisync.android.domain.seasonOfMonth
import com.anisync.android.presentation.discover.components.BrowseChip
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import com.anisync.android.domain.MainTab
import com.anisync.android.domain.observeTab

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val discoverRepository: DiscoverRepository,
    private val calendarRepository: CalendarRepository,
    private val detailsRepository: DetailsRepository,
    private val searchRepository: SearchRepository,
    private val appSettings: com.anisync.android.data.AppSettings,
    private val searchLauncher: com.anisync.android.domain.DiscoverSearchLauncher,
    private val toastManager: com.anisync.android.presentation.components.alert.ToastManager,
    private val tabReselectBus: com.anisync.android.domain.TabReselectBus
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage
    val showAdultContent = appSettings.showAdultContent

    private val _uiState = MutableStateFlow(
        DiscoverUiState(
            mediaType = appSettings.discoverMediaType.value,
            searchFilters = appSettings.getDiscoverSearchFilters(),
            viewModes = ResultCategory.entries.associateWith(appSettings::getDiscoverSearchViewMode)
        )
    )
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private val _taxonomy = MutableStateFlow(SearchTaxonomy())
    val taxonomy: StateFlow<SearchTaxonomy> = _taxonomy.asStateFlow()

    private val searchTrigger = MutableStateFlow(SearchTriggerState())

    private data class SearchTriggerState(
        val query: String = "",
        val filterHash: Int = 0,
        val category: ResultCategory = ResultCategory.ANIME,
        /** Tells the Studios chip apart from a cleared search, which carries the same query and filters. */
        val browsingStudios: Boolean = false,
        /** A blank-query browse request, fired only while the search overlay is open. */
        val browsingDefault: Boolean = false,
        /** The search key or a recent search, which skip the pause that waits for typing to stop. */
        val submitted: Boolean = false
    ) {
        fun isSameSearch(other: SearchTriggerState): Boolean =
            copy(submitted = false) == other.copy(submitted = false)
    }


    /** The search the results on screen came from. */
    private var lastRunTrigger = SearchTriggerState()

    /** Preset launches choose their own category and must not be overridden by the browse mode. */
    private var preserveNextSearchCategory = false

    init {
        observeSectionOrder()
        loadDiscoveryData()
        observeSearchQuery()
        observeAdultContent()
        observeTabReselect()
        observeRecentSearches()
    }

    private fun observeRecentSearches() {
        viewModelScope.launch {
            appSettings.recentSearches(SearchSurface.DISCOVER).collect { recent ->
                _uiState.update { it.copy(recentSearches = recent) }
            }
        }
    }

    /** The bottom bar's reselect gestures: scroll back to the top, or open the search overlay. */
    private fun observeTabReselect() {
        tabReselectBus.observeTab(
            tab = MainTab.DISCOVER,
            scope = viewModelScope,
            onScrollToTop = { _uiState.update { s -> s.copy(scrollToTopRequest = s.scrollToTopRequest + 1) } },
            onSearch = { _uiState.update { s -> s.copy(searchOverlayRequest = s.searchOverlayRequest + 1) } }
        )
    }

    /** Pending preset requests are consumed only by the RESUMED Discover destination. */
    val pendingSearchLaunches = searchLauncher.pending

    /** Apply a preset after this Discover destination becomes active, then consume it. */
    fun applySearchLaunchRequest(request: com.anisync.android.domain.DiscoverSearchRequest) {
        openPresetSearch(request.filters, request.category, request.query)
        searchLauncher.consume()
    }

    private fun openPresetSearch(filters: SearchFilters, category: ResultCategory, query: String = "") {
        preserveNextSearchCategory = true
        appSettings.setDiscoverSearchFilters(filters)
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchFilters = filters,
                loadedSearchCategories = emptySet(),
                activeCategory = category,
                searchOverlayRequest = it.searchOverlayRequest + 1
            )
        }
        loadTaxonomyIfNeeded()
        searchTrigger.value = SearchTriggerState(
            query = query,
            filterHash = filters.hashCode(),
            category = category,
            browsingStudios = category == ResultCategory.STUDIOS
        )
    }

    /**
     * Strip adult-only filter values when the user turns Show adult content off,
     * so a stale Hentai genre or NSFW tag doesn't keep silently filtering results.
     */
    private fun observeAdultContent() {
        viewModelScope.launch {
            showAdultContent.collect { enabled ->
                if (enabled) return@collect
                val state = _uiState.value
                val nsfwTagNames = _taxonomy.value.tags
                    .asSequence()
                    .filter { it.isAdult }
                    .map { it.name }
                    .toSet()
                val current = state.searchFilters
                val cleaned = current.copy(
                    genresIncluded = current.genresIncluded - ADULT_GENRES,
                    genresExcluded = current.genresExcluded - ADULT_GENRES,
                    tagsIncluded = current.tagsIncluded - nsfwTagNames,
                    tagsExcluded = current.tagsExcluded - nsfwTagNames,
                    adultMode = if (current.adultMode == AdultMode.ONLY) AdultMode.ANY
                    else current.adultMode
                )
                if (cleaned != current) updateFilters(cleaned)
            }
        }
    }

    fun onAction(action: DiscoverAction) {
        when (action) {
            is DiscoverAction.OnMediaTypeChange -> onMediaTypeChange(action.type)
            is DiscoverAction.Refresh -> refresh()
            is DiscoverAction.OnSearchQueryChange -> onSearchQueryChange(action.query)
            is DiscoverAction.OnSearchActiveChange -> onSearchActiveChange(action.active)
            is DiscoverAction.OnSearch -> onSearch(action.query)
            is DiscoverAction.LoadMoreResults -> loadMoreResults()
            is DiscoverAction.UpdateFilters -> updateFilters(action.filters)
            is DiscoverAction.ClearFilters -> clearFilters()
            is DiscoverAction.LoadTaxonomy -> loadTaxonomyIfNeeded()
            is DiscoverAction.OnViewModeChange -> {
                val category = _uiState.value.activeCategory
                _uiState.update { current ->
                    current.copy(viewModes = current.viewModes + (category to action.mode))
                }
                appSettings.setDiscoverSearchViewMode(category, action.mode)
            }
            is DiscoverAction.OnCategoryChange -> onCategoryChange(action.category)
            is DiscoverAction.SaveRecentSearch ->
                appSettings.addRecentSearch(SearchSurface.DISCOVER, action.query)
            is DiscoverAction.RemoveRecentSearch ->
                appSettings.removeRecentSearch(SearchSurface.DISCOVER, action.query)
            is DiscoverAction.ClearRecentSearches -> appSettings.clearRecentSearches(SearchSurface.DISCOVER)
            is DiscoverAction.ReorderSections -> reorderSections(action.order)
            is DiscoverAction.SetSectionVisible -> setSectionVisible(action.section, action.visible)
            is DiscoverAction.ResetSectionOrder -> resetSectionOrder()
            is DiscoverAction.OnBrowseChip -> onBrowseChip(action.chip)
            is DiscoverAction.AddToPlanning -> addToPlanning(action.mediaId)
            is DiscoverAction.RetrySection -> retrySection(action.section)
            is DiscoverAction.LoadMoreSection -> loadMoreSection(action.section)
        }
    }

    private fun onCategoryChange(category: ResultCategory) {
        val current = _uiState.value
        if (current.activeCategory == category || category == ResultCategory.ALL) return
        val alreadyLoaded = category in current.loadedSearchCategories
        _uiState.update {
            it.copy(
                activeCategory = category,
                isSearching = !alreadyLoaded && it.shouldSearch()
            )
        }
        if (alreadyLoaded) return
        searchTrigger.value = SearchTriggerState(
            query = current.searchQuery,
            filterHash = current.searchFilters.hashCode(),
            category = category,
            browsingStudios = category == ResultCategory.STUDIOS,
            browsingDefault = current.searchQuery.isBlank() && current.isSearchActive &&
                !current.searchFilters.hasActiveFilters
        )
    }

    private fun onMediaTypeChange(type: MediaType) {
        val currentState = _uiState.value
        if (currentState.mediaType == type) return
        appSettings.setDiscoverMediaType(type)
        // The tabs do not share a rail set, so the order and the feeds both start over.
        _uiState.update {
            currentState.copy(
                mediaType = type,
                feeds = DiscoverFeeds(),
                sectionOrder = visibleSections(type),
                hiddenSections = hiddenSections(type)
            )
        }

        loadDiscoveryData()
    }

    private fun refresh() {
        // A deliberate page refresh is also the explicit way to discard saved search filters.
        appSettings.setDiscoverSearchFilters(SearchFilters())
        _uiState.update { it.copy(searchFilters = SearchFilters()) }
        loadDiscoveryData(isRefresh = true)
    }

    private fun onSearchQueryChange(query: String) {
        val currentState = _uiState.value
        _uiState.update {
            currentState.copy(
                searchQuery = query,
                loadedSearchCategories = if (query != currentState.searchQuery) emptySet()
                    else currentState.loadedSearchCategories
            )
        }
        searchTrigger.value = SearchTriggerState(
            query = query,
            filterHash = currentState.searchFilters.hashCode(),
            category = currentState.activeCategory,
            browsingDefault = query.isBlank() && currentState.isSearchActive &&
                !currentState.searchFilters.hasActiveFilters
        )
    }

    private fun onSearchActiveChange(active: Boolean) {
        val currentState = _uiState.value
        if (active) {
            // A normal search opened from Discover follows the currently selected
            // Anime/Manga browse mode. Explicit preset launches retain their own category.
            val category = if (preserveNextSearchCategory) {
                currentState.activeCategory
            } else {
                when (currentState.mediaType) {
                    MediaType.ANIME -> ResultCategory.ANIME
                    MediaType.MANGA -> ResultCategory.MANGA
                    else -> ResultCategory.ANIME
                }
            }
            preserveNextSearchCategory = false
            val categoryChanged = category != currentState.activeCategory
            val updatedState = currentState.copy(
                isSearchActive = true,
                activeCategory = category,
                loadedSearchCategories = if (categoryChanged) emptySet() else currentState.loadedSearchCategories
            )
            _uiState.value = updatedState
            if (updatedState.searchQuery.isBlank() && !updatedState.searchFilters.hasActiveFilters) {
                // Reopening the overlay reuses results already loaded for this category.
                val trigger = SearchTriggerState(
                    query = "",
                    filterHash = updatedState.searchFilters.hashCode(),
                    category = category,
                    browsingDefault = true
                )
                if (category !in updatedState.loadedSearchCategories) {
                    searchTrigger.value = trigger
                } else {
                    lastRunTrigger = trigger
                }
            } else if (categoryChanged) {
                searchTrigger.value = SearchTriggerState(
                    query = updatedState.searchQuery,
                    filterHash = updatedState.searchFilters.hashCode(),
                    category = category
                )
            }
        } else {
            _uiState.update { currentState.copy(isSearchActive = false) }
            lastRunTrigger = SearchTriggerState()
            preserveNextSearchCategory = false
        }
    }

    private fun onSearch(query: String) {
        val currentState = _uiState.value
        val trigger = SearchTriggerState(
            query = query,
            filterHash = currentState.searchFilters.hashCode(),
            category = currentState.activeCategory,
            browsingStudios = currentState.activeCategory == ResultCategory.STUDIOS,
            submitted = true
        )
        val submitted = currentState.copy(searchQuery = query)
        // Spinning from the tap, since the request only starts a moment later and until then an
        // empty result list reads as No results.
        val categoryAlreadyLoadedForQuery = query == lastRunTrigger.query &&
            currentState.searchFilters.hashCode() == lastRunTrigger.filterHash &&
            currentState.activeCategory in currentState.loadedSearchCategories
        val startsSearch = submitted.shouldSearch() &&
            !categoryAlreadyLoadedForQuery &&
            !trigger.isSameSearch(lastRunTrigger)
        _uiState.update {
            submitted.copy(
                loadedSearchCategories = if (query != currentState.searchQuery) emptySet()
                    else currentState.loadedSearchCategories,
                isSearching = it.isSearching || startsSearch
            )
        }
        if (!categoryAlreadyLoadedForQuery) searchTrigger.value = trigger
        appSettings.addRecentSearch(SearchSurface.DISCOVER, query)
    }

    /**
     * Appends the next page of the active category's results. Media buckets page
     * independently; the four entity buckets share one request/page counter, so
     * paging one entity category also grows the other three. Studios listed before
     * a name is typed page alone. A fresh search (new
     * trigger) resets the paging state wholesale, which implicitly invalidates any
     * in-flight append: the guard re-reads the state after the response and drops
     * the page if the query/filters changed underneath it.
     */
    private fun loadMoreResults() {
        val currentState = _uiState.value
        val paging = currentState.searchPaging
        val category = currentState.activeCategory
        if (paging.isLoadingMore || !paging.hasNextFor(category)) return

        val wantAnime = category == ResultCategory.ANIME
        val wantManga = category == ResultCategory.MANGA
        val wantEntities = category == ResultCategory.CHARACTERS ||
            category == ResultCategory.STAFF || category == ResultCategory.USERS
        val wantStudios = category == ResultCategory.STUDIOS
        val nextPage = when {
            wantAnime -> paging.animePage + 1
            wantManga -> paging.mangaPage + 1
            wantStudios -> paging.studiosPage + 1
            else -> paging.entitiesPage + 1
        }
        val query = currentState.searchQuery
        val filters = currentState.searchFilters
        val defaultBrowse = query.isBlank() && !filters.hasActiveFilters
        val effectiveFilters = if (defaultBrowse) filters.copy(
            sort = com.anisync.android.domain.SearchSort(
                column = com.anisync.android.domain.SearchSortColumn.TRENDING,
                descending = true
            )
        ) else filters

        _uiState.update { currentState.copy(searchPaging = paging.copy(isLoadingMore = true)) }
        viewModelScope.launch {
            val result = searchRepository.searchEverything(
                query = query,
                filters = effectiveFilters,
                page = nextPage,
                perPage = 50,
                wantAnime = wantAnime,
                wantManga = wantManga,
                wantEntities = wantEntities,
                wantStudios = wantStudios
            )

            // Outside the update block, which re-runs under contention. The results already on
            // screen are kept either way, so the toast is the only thing saying the next page
            // failed rather than simply not existing. It repeats the block's staleness test: a
            // newer search has already replaced these results, and Retry would run the new query.
            val latest = _uiState.value
            if (result is Result.Error &&
                latest.searchQuery == query &&
                latest.searchFilters == filters
            ) {
                toastManager.showResultError(result, toastManager.retryAction { loadMoreResults() })
            }

            _uiState.update { st ->
                // A newer search replaced the results while this page was in flight.
                if (st.searchQuery != query || st.searchFilters != filters) return@update st

                when (result) {
                    is Result.Error -> st.copy(
                        searchPaging = st.searchPaging.copy(isLoadingMore = false)
                    )

                    is Result.Success -> {
                        val data = result.data
                        val grouped = st.groupedResults
                        val appended = data.grouped
                        st.copy(
                            searchAnime = (st.searchAnime + data.anime).distinctBy { it.mediaId },
                            searchManga = (st.searchManga + data.manga).distinctBy { it.mediaId },
                            groupedResults = grouped.copy(
                                characters = (grouped.characters + appended.characters).distinctBy { it.id }
                                    .let { if (defaultBrowse) it.sortedByUpcomingBirthday() else it },
                                staff = (grouped.staff + appended.staff).distinctBy { it.id }
                                    .let { if (defaultBrowse) it.sortedByUpcomingBirthday() else it },
                                users = (grouped.users + appended.users).distinctBy { it.id },
                                studios = (grouped.studios + appended.studios).distinctBy { it.id }
                            ),
                            searchPaging = st.searchPaging.copy(
                                isLoadingMore = false,
                                animePage = if (wantAnime) nextPage else st.searchPaging.animePage,
                                animeHasNext = if (wantAnime) data.animeHasNextPage else st.searchPaging.animeHasNext,
                                mangaPage = if (wantManga) nextPage else st.searchPaging.mangaPage,
                                mangaHasNext = if (wantManga) data.mangaHasNextPage else st.searchPaging.mangaHasNext,
                                entitiesPage = if (wantEntities) nextPage else st.searchPaging.entitiesPage,
                                studiosPage = if (wantStudios) nextPage else st.searchPaging.studiosPage,
                                charactersHasNext = if (wantEntities) data.charactersHasNextPage else st.searchPaging.charactersHasNext,
                                staffHasNext = if (wantEntities) data.staffHasNextPage else st.searchPaging.staffHasNext,
                                usersHasNext = if (wantEntities) data.usersHasNextPage else st.searchPaging.usersHasNext,
                                studiosHasNext = if (wantStudios) data.studiosHasNextPage else st.searchPaging.studiosHasNext
                            )
                        )
                    }
                }
            }
        }
    }

    private fun updateFilters(filters: SearchFilters) {
        val currentState = _uiState.value
        _uiState.update {
            currentState.copy(
                searchFilters = filters,
                loadedSearchCategories = emptySet()
            )
        }
        appSettings.setDiscoverSearchFilters(filters)
        searchTrigger.value = SearchTriggerState(
            query = currentState.searchQuery,
            filterHash = filters.hashCode(),
            category = currentState.activeCategory,
            browsingStudios = currentState.activeCategory == ResultCategory.STUDIOS
        )
    }

    /** The order is a choice about how to read the results rather than a filter, so it stays. */
    private fun clearFilters() {
        updateFilters(SearchFilters(sort = _uiState.value.searchFilters.sort))
    }

    private fun loadTaxonomyIfNeeded() {
        if (_taxonomy.value.loaded) return
        viewModelScope.launch {
            val genresDeferred = async { searchRepository.getGenres() }
            val tagsDeferred = async { searchRepository.getTags() }
            val genres = (genresDeferred.await() as? Result.Success)?.data.orEmpty()
            val tags = (tagsDeferred.await() as? Result.Success)?.data.orEmpty()
            _taxonomy.value = SearchTaxonomy(genres = genres, tags = tags, loaded = true)
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchQuery() {
        viewModelScope.launch {
            searchTrigger
                .debounce { if (it.submitted) 0L else 350L }
                .distinctUntilChanged { old, new -> old.isSameSearch(new) }
                .collectLatest { trigger ->
                    val previousTrigger = lastRunTrigger
                    val sameCriteria = previousTrigger.query == trigger.query &&
                        previousTrigger.filterHash == trigger.filterHash &&
                        previousTrigger.browsingDefault == trigger.browsingDefault
                    lastRunTrigger = trigger
                    val currentState = _uiState.value
                    val query = currentState.searchQuery
                    val filters = currentState.searchFilters

                    if (!currentState.shouldSearch()) {
                        _uiState.update {
                            currentState.copy(
                                searchAnime = emptyList(),
                                searchManga = emptyList(),
                                groupedResults = GroupedSearchResults(),
                                loadedSearchCategories = emptySet(),
                                isSearching = false,
                                searchError = null
                            )
                        }
                        return@collectLatest
                    }

                    if (!sameCriteria) {
                        _uiState.update {
                            it.copy(
                                searchAnime = emptyList(),
                                searchManga = emptyList(),
                                groupedResults = GroupedSearchResults(),
                                searchTotals = SearchTotals(),
                                loadedSearchCategories = emptySet(),
                                searchPaging = SearchPaging(),
                                searchError = null
                            )
                        }
                    }
                    _uiState.update { it.copy(isSearching = true) }

                    // Only fetch the selected category. Character, staff and user results share
                    // AniList's entity fields; studios are fetched separately.
                    val category = trigger.category
                    val wantAnime = category == ResultCategory.ANIME
                    val wantManga = category == ResultCategory.MANGA
                    val wantEntities = category == ResultCategory.CHARACTERS ||
                        category == ResultCategory.STAFF || category == ResultCategory.USERS
                    val wantStudios = category == ResultCategory.STUDIOS
                    val defaultBrowse = query.isBlank() && !filters.hasActiveFilters
                    val effectiveFilters = if (defaultBrowse) filters.copy(
                        sort = com.anisync.android.domain.SearchSort(
                            column = com.anisync.android.domain.SearchSortColumn.TRENDING,
                            descending = true
                        )
                    ) else filters
                    val result = searchRepository.searchEverything(
                        query = query,
                        filters = effectiveFilters,
                        perPage = 50,
                        wantAnime = wantAnime,
                        wantManga = wantManga,
                        wantEntities = wantEntities,
                        wantStudios = wantStudios
                    )

                    val data = (result as? Result.Success)?.data
                    val animeEntries = data?.anime.orEmpty()
                    val mangaEntries = data?.manga.orEmpty()
                    val grouped = data?.grouped ?: GroupedSearchResults()
                    val error = (result as? Result.Error)?.message

                    _uiState.update { st ->
                        val oldGrouped = st.groupedResults
                        val nextGrouped = oldGrouped.copy(
                            characters = if (wantEntities) {
                                if (defaultBrowse) grouped.characters.sortedByUpcomingBirthday() else grouped.characters
                            } else oldGrouped.characters,
                            staff = if (wantEntities) {
                                if (defaultBrowse) grouped.staff.sortedByUpcomingBirthday() else grouped.staff
                            } else oldGrouped.staff,
                            users = if (wantEntities) grouped.users else oldGrouped.users,
                            studios = if (wantStudios) grouped.studios else oldGrouped.studios
                        )
                        st.copy(
                            searchAnime = if (wantAnime) animeEntries else st.searchAnime,
                            searchManga = if (wantManga) mangaEntries else st.searchManga,
                            groupedResults = nextGrouped,
                            loadedSearchCategories = if (result is Result.Success) {
                                st.loadedSearchCategories + when {
                                    wantAnime -> setOf(ResultCategory.ANIME)
                                    wantManga -> setOf(ResultCategory.MANGA)
                                    wantEntities -> setOf(
                                        ResultCategory.CHARACTERS,
                                        ResultCategory.STAFF,
                                        ResultCategory.USERS
                                    )
                                    wantStudios -> setOf(ResultCategory.STUDIOS)
                                    else -> emptySet()
                                }
                            } else st.loadedSearchCategories,
                            searchTotals = st.searchTotals.copy(
                                anime = if (wantAnime) data?.animeTotal ?: 0 else st.searchTotals.anime,
                                manga = if (wantManga) data?.mangaTotal ?: 0 else st.searchTotals.manga
                            ),
                            isSearching = false,
                            searchError = error,
                            searchPaging = st.searchPaging.copy(
                                animePage = if (wantAnime) 1 else st.searchPaging.animePage,
                                animeHasNext = if (wantAnime) data?.animeHasNextPage ?: false else st.searchPaging.animeHasNext,
                                mangaPage = if (wantManga) 1 else st.searchPaging.mangaPage,
                                mangaHasNext = if (wantManga) data?.mangaHasNextPage ?: false else st.searchPaging.mangaHasNext,
                                entitiesPage = if (wantEntities) 1 else st.searchPaging.entitiesPage,
                                charactersHasNext = if (wantEntities) data?.charactersHasNextPage ?: false else st.searchPaging.charactersHasNext,
                                staffHasNext = if (wantEntities) data?.staffHasNextPage ?: false else st.searchPaging.staffHasNext,
                                usersHasNext = if (wantEntities) data?.usersHasNextPage ?: false else st.searchPaging.usersHasNext,
                                studiosPage = if (wantStudios) 1 else st.searchPaging.studiosPage,
                                studiosHasNext = if (wantStudios) data?.studiosHasNextPage ?: false else st.searchPaging.studiosHasNext
                            )
                        )
                    }
                }
        }
    }

    /**
     * Fans every rail out and lets each land on its own.
     *
     * The old version awaited all five media requests and, if any one of them failed, replaced the
     * whole screen with a single error. Each rail now writes only its own slice of the state, so a
     * failed request costs that rail and nothing else. Only rails the current tab actually shows
     * are requested: the airing timeline is anime only and Releasing now is manga only.
     */
    private fun loadDiscoveryData(isRefresh: Boolean = false) {
        val mediaType = _uiState.value.mediaType
        val supported = DiscoverSection.defaultOrder(mediaType).toSet()

        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            _uiState.update { state ->
                state.copy(
                    isRefreshing = isRefresh,
                    feeds = state.feeds.let { f ->
                        f.copy(
                            trending = f.trending.copy(isLoading = true, error = null),
                            airingToday = f.airingToday.copy(isLoading = true, error = null),
                            releasing = f.releasing.copy(isLoading = true, error = null),
                            popular = f.popular.copy(isLoading = true, error = null),
                            notYetReleased = f.notYetReleased.copy(isLoading = true, error = null),
                            newlyAdded = f.newlyAdded.copy(isLoading = true, error = null),
                            reviews = f.reviews.copy(isLoading = true, error = null)
                        )
                    }
                )
            }

            val jobs = buildList {
                add(launch { loadEntries(mediaType, DiscoverSection.TRENDING, "trending") })
                add(launch { loadEntries(mediaType, DiscoverSection.POPULAR, "latest") })
                add(launch { loadEntries(mediaType, DiscoverSection.NOT_YET_RELEASED, "not_yet_released") })
                add(launch { loadEntries(mediaType, DiscoverSection.NEWLY_ADDED, "newly_added") })
                add(launch { loadReviews(mediaType) })
                if (DiscoverSection.AIRING_TODAY in supported) {
                    add(launch { loadAiringToday(mediaType) })
                }
                if (DiscoverSection.RELEASING_NOW in supported) {
                    add(launch { loadEntries(mediaType, DiscoverSection.RELEASING_NOW, "releasing") })
                }
            }
            jobs.forEach { it.join() }

            if (isRefresh) {
                // The pull-to-refresh spinner reads as a glitch if it vanishes instantly.
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed < MIN_REFRESH_SPINNER_MS) delay(MIN_REFRESH_SPINNER_MS - elapsed)
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    /** Load the first page of one catalogue rail. Every rail owns its own page cursor. */
    private suspend fun loadEntries(
        mediaType: MediaType,
        section: DiscoverSection,
        sectionType: String
    ) {
        val result = discoverRepository.getPaginatedSection(sectionType, mediaType, page = 1)
        val feed = when (result) {
            is Result.Success -> SectionFeed(
                items = result.data.items,
                isLoading = false,
                page = result.data.currentPage,
                hasNextPage = result.data.hasNextPage
            )
            is Result.Error -> SectionFeed<LibraryEntry>(isLoading = false, error = result.message)
        }
        _uiState.update { state ->
            if (state.mediaType != mediaType) state
            else state.copy(feeds = state.feeds.withFeed(section, feed))
        }
    }

    /** Fetch and append the next page only for the rail whose end is approaching. */
    private fun loadMoreSection(section: DiscoverSection) {
        val state = _uiState.value
        val mediaType = state.mediaType
        if (section !in CATALOG_SECTIONS || !section.supports(mediaType)) return
        val current = state.feeds.of(section) as? SectionFeed<LibraryEntry> ?: return
        if (!current.hasNextPage || current.isLoading || current.isLoadingMore) return
        val sectionType = section.catalogueSectionType()
        _uiState.update { s ->
            if (s.mediaType != mediaType) s else s.copy(
                feeds = s.feeds.withFeed(section, current.copy(isLoadingMore = true))
            )
        }
        viewModelScope.launch {
            when (val result = discoverRepository.getPaginatedSection(
                sectionType = sectionType,
                type = mediaType,
                page = current.page + 1
            )) {
                is Result.Success -> _uiState.update { s ->
                    if (s.mediaType != mediaType) s else {
                        val latest = s.feeds.of(section) as? SectionFeed<LibraryEntry> ?: current
                        val appended = (latest.items + result.data.items).distinctBy { it.mediaId }
                        s.copy(feeds = s.feeds.withFeed(
                            section,
                            latest.copy(
                                items = appended,
                                page = result.data.currentPage,
                                hasNextPage = result.data.hasNextPage,
                                isLoadingMore = false
                            )
                        ))
                    }
                }
                is Result.Error -> _uiState.update { s ->
                    if (s.mediaType != mediaType) s else {
                        val latest = s.feeds.of(section) as? SectionFeed<LibraryEntry> ?: current
                        s.copy(feeds = s.feeds.withFeed(section, latest.copy(isLoadingMore = false, hasNextPage = false)))
                    }
                }
            }
        }
    }

    private fun DiscoverFeeds.withFeed(
        section: DiscoverSection,
        feed: SectionFeed<LibraryEntry>
    ): DiscoverFeeds = when (section) {
        DiscoverSection.TRENDING -> copy(trending = feed)
        DiscoverSection.POPULAR -> copy(popular = feed)
        DiscoverSection.NOT_YET_RELEASED -> copy(notYetReleased = feed)
        DiscoverSection.NEWLY_ADDED -> copy(newlyAdded = feed)
        DiscoverSection.RELEASING_NOW -> copy(releasing = feed)
        else -> this
    }

    private fun DiscoverSection.catalogueSectionType(): String = when (this) {
        DiscoverSection.TRENDING -> "trending"
        DiscoverSection.POPULAR -> "latest"
        DiscoverSection.NOT_YET_RELEASED -> "not_yet_released"
        DiscoverSection.NEWLY_ADDED -> "newly_added"
        DiscoverSection.RELEASING_NOW -> "releasing"
        else -> error("Section is not a paginated media catalogue")
    }

    private suspend fun loadReviews(mediaType: MediaType) {
        val result = discoverRepository.getRecentReviews(mediaType = mediaType, page = 1)
        val feed = when (result) {
            is Result.Success -> SectionFeed(items = result.data.reviews, isLoading = false)
            is Result.Error -> SectionFeed<MediaReview>(isLoading = false, error = result.message)
        }
        _uiState.update {
            if (it.mediaType != mediaType) it else it.copy(feeds = it.feeds.copy(reviews = feed))
        }
    }

    /**
     * Today's airing schedule, in the device's own day. `airingSchedules` is sorted by TIME, so the
     * list arrives in the order the timeline draws it. Manga has no counterpart, which is why this
     * only runs on the Anime tab.
     */
    private suspend fun loadAiringToday(mediaType: MediaType) {
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis / 1000
        val result = calendarRepository.getWeekSchedule(dayStart, dayStart + DAY_SECONDS)
        val feed = when (result) {
            is Result.Success -> SectionFeed(items = result.data, isLoading = false)
            is Result.Error -> SectionFeed<AiringEpisode>(isLoading = false, error = result.message)
        }
        _uiState.update {
            if (it.mediaType != mediaType) it else it.copy(feeds = it.feeds.copy(airingToday = feed))
        }
    }

    /**
     * A browse chip is a saved search. Rather than inventing a browse screen per axis, each chip
     * applies the filters that describe it and opens the search overlay on the results, which is
     * the same path the genre and tag chips on media details already take.
     *
     * Schedule is the exception and never reaches here: the screen sends it to the airing calendar.
     */
    private fun onBrowseChip(chip: BrowseChip) {
        val tabCategory =
            if (_uiState.value.mediaType == MediaType.ANIME) ResultCategory.ANIME else ResultCategory.MANGA
        when (chip) {
            BrowseChip.RECOMMENDATIONS -> openPresetSearch(
                SearchFilters(sort = SearchSort(SearchSortColumn.RANDOM)),
                ResultCategory.ANIME
            )
            BrowseChip.SEASONAL -> {
                val now = Calendar.getInstance()
                openPresetSearch(
                    SearchFilters(
                        season = seasonOfMonth(now.get(Calendar.MONTH)),
                        yearRange = IntRangeFilter(
                            min = now.get(Calendar.YEAR),
                            max = now.get(Calendar.YEAR)
                        )
                    ),
                    ResultCategory.ANIME
                )
            }
            BrowseChip.TOP_100 -> openPresetSearch(
                SearchFilters(sort = SearchSort(SearchSortColumn.SCORE)),
                tabCategory
            )
            BrowseChip.STUDIOS -> openPresetSearch(SearchFilters(), ResultCategory.STUDIOS)
            BrowseChip.MANHWA -> openPresetSearch(
                SearchFilters(country = OriginCountry.SOUTH_KOREA),
                ResultCategory.MANGA
            )
            BrowseChip.MANHUA -> openPresetSearch(
                SearchFilters(country = OriginCountry.CHINA),
                ResultCategory.MANGA
            )
            BrowseChip.LIGHT_NOVELS -> openPresetSearch(
                SearchFilters(formats = setOf(MediaFormat.NOVEL)),
                ResultCategory.MANGA
            )
            // Genres has no single preset to apply. Open the consolidated filter panel
            // directly and let the screen position it at the genre section near the bottom.
            BrowseChip.GENRES -> {
                openPresetSearch(SearchFilters(), tabCategory)
                _uiState.update { it.copy(openGenreFilterRequest = it.openGenreFilterRequest + 1) }
            }
            BrowseChip.SCHEDULE -> Unit
        }
    }

    /**
     * Add the spotlight title to Planning.
     *
     * No result handling beyond the request itself: the mutation writes through to Room, and the
     * card's own list indicator is fed by [com.anisync.android.presentation.util.LocalLibraryStatuses],
     * so a success shows up as the status chip replacing the button.
     */
    private fun addToPlanning(mediaId: Int) {
        viewModelScope.launch {
            detailsRepository.updateMediaListEntry(mediaId, LibraryStatus.PLANNING)
        }
    }

    /**
     * Re-run one rail's request.
     *
     * Reloading the whole screen to recover a single failed section would throw away six
     * responses that already arrived, and spend six requests against the rate limit to do it.
     */
    private fun retrySection(section: DiscoverSection) {
        val mediaType = _uiState.value.mediaType
        if (!section.supports(mediaType)) return
        _uiState.update { it.copy(feeds = it.feeds.markLoading(section)) }
        viewModelScope.launch {
            when (section) {
                DiscoverSection.TRENDING -> loadEntries(mediaType, section, "trending")
                DiscoverSection.POPULAR -> loadEntries(mediaType, section, "latest")
                DiscoverSection.NOT_YET_RELEASED -> loadEntries(mediaType, section, "not_yet_released")
                DiscoverSection.NEWLY_ADDED -> loadEntries(mediaType, section, "newly_added")
                DiscoverSection.RELEASING_NOW -> loadEntries(mediaType, section, "releasing")
                DiscoverSection.AIRING_TODAY -> loadAiringToday(mediaType)
                DiscoverSection.REVIEWS -> loadReviews(mediaType)
            }
        }
    }

    /** Mirror the persisted rail order and hidden set into the state for the active tab. */
    private fun observeSectionOrder() {
        viewModelScope.launch {
            combine(
                appSettings.discoverAnimeSectionOrder,
                appSettings.discoverMangaSectionOrder,
                appSettings.hiddenDiscoverAnimeSections,
                appSettings.hiddenDiscoverMangaSections
            ) { _, _, _, _ -> Unit }.collect {
                _uiState.update { state ->
                    state.copy(
                        sectionOrder = visibleSections(state.mediaType),
                        hiddenSections = hiddenSections(state.mediaType)
                    )
                }
            }
        }
    }

    /** The stored order for [type], hidden rails removed. */
    private fun visibleSections(type: MediaType): List<DiscoverSection> {
        val hidden = hiddenSections(type)
        return orderedSections(type).filterNot { it in hidden }
    }

    /** The stored order for [type], hidden rails included, which is what the reorder sheet lists. */
    private fun orderedSections(type: MediaType): List<DiscoverSection> = DiscoverSection.resolveOrder(
        type,
        if (type == MediaType.ANIME) appSettings.discoverAnimeSectionOrder.value
        else appSettings.discoverMangaSectionOrder.value
    )

    private fun hiddenSections(type: MediaType): Set<DiscoverSection> =
        (
            if (type == MediaType.ANIME) appSettings.hiddenDiscoverAnimeSections.value
            else appSettings.hiddenDiscoverMangaSections.value
            )
            .mapNotNull(DiscoverSection::fromId)
            .toSet()

    /** Full order for the reorder sheet, hidden rails still in place. */
    fun sectionsForReorder(): List<DiscoverSection> = orderedSections(_uiState.value.mediaType)

    private fun reorderSections(order: List<DiscoverSection>) {
        appSettings.setDiscoverSectionOrder(_uiState.value.mediaType, order.map { it.id })
    }

    private fun setSectionVisible(section: DiscoverSection, visible: Boolean) {
        val type = _uiState.value.mediaType
        val hidden = hiddenSections(type)
        val next = if (visible) hidden - section else hidden + section
        appSettings.setHiddenDiscoverSections(type, next.map { it.id }.toSet())
    }

    private fun resetSectionOrder() {
        val type = _uiState.value.mediaType
        appSettings.setDiscoverSectionOrder(type, emptyList())
        appSettings.setHiddenDiscoverSections(type, emptySet())
    }

    private fun DiscoverUiState.shouldSearch(): Boolean =
        searchQuery.trim().length >= MIN_SEARCH_QUERY_LENGTH ||
            searchFilters.hasActiveFilters ||
            isBrowsingStudios() ||
            (isSearchActive && searchQuery.isBlank())

    private fun DiscoverUiState.isBrowsingStudios(): Boolean =
        activeCategory == ResultCategory.STUDIOS && searchQuery.isBlank()
}

/**
 * Minimum query length before a text-driven search fires. Single-character queries
 * match almost everything and just burn rate-limit budget; filters can still drive
 * a search with a shorter/blank query.
 */
private const val MIN_SEARCH_QUERY_LENGTH = 2

/** How long the refresh spinner stays up even when the network beats it. */
private const val MIN_REFRESH_SPINNER_MS = 800L

private const val DAY_SECONDS = 24L * 60 * 60

private val CATALOG_SECTIONS = setOf(
    DiscoverSection.TRENDING,
    DiscoverSection.POPULAR,
    DiscoverSection.NOT_YET_RELEASED,
    DiscoverSection.NEWLY_ADDED,
    DiscoverSection.RELEASING_NOW
)

data class SearchTaxonomy(
    val genres: List<String> = emptyList(),
    val tags: List<MediaTag> = emptyList(),
    val loaded: Boolean = false
)

/** The categories this search actually returned something for. */
private fun populatedCategories(
    animeEntries: List<com.anisync.android.domain.LibraryEntry>,
    mangaEntries: List<com.anisync.android.domain.LibraryEntry>,
    grouped: GroupedSearchResults
): Set<ResultCategory> = buildSet {
    if (animeEntries.isNotEmpty()) add(ResultCategory.ANIME)
    if (mangaEntries.isNotEmpty()) add(ResultCategory.MANGA)
    if (grouped.characters.isNotEmpty()) add(ResultCategory.CHARACTERS)
    if (grouped.staff.isNotEmpty()) add(ResultCategory.STAFF)
    if (grouped.users.isNotEmpty()) add(ResultCategory.USERS)
    if (grouped.studios.isNotEmpty()) add(ResultCategory.STUDIOS)
}

private fun ResultCategory.clampedTo(populated: Set<ResultCategory>): ResultCategory =
    if (this in populated) this else ResultCategory.ALL
