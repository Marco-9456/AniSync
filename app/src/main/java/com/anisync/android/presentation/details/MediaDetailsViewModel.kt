package com.anisync.android.presentation.details

import com.anisync.android.R
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.AppSettings
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.ForumRepository
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.library.progressChangedElsewhere
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.GetMediaDetailsUseCase
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryRepository
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MalAnimeStats
import com.anisync.android.domain.MalMediaStatusDistribution
import com.anisync.android.data.MalAnimeStatsProvider
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaFollowingEntry
import com.anisync.android.domain.Result
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.shouldAskForScore
import com.anisync.android.domain.withCompletionScore
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.MediaArtworkSchemes
import com.anisync.android.util.ShareUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class MediaDetailsViewModel @Inject constructor(
    private val getMediaDetailsUseCase: GetMediaDetailsUseCase,
    private val detailsRepository: DetailsRepository,
    private val libraryRepository: LibraryRepository,
    private val libraryDao: LibraryDao,
    private val accountStore: com.anisync.android.data.account.AccountStore,
    private val appSettings: AppSettings,
    private val toastManager: com.anisync.android.presentation.components.alert.ToastManager,
    private val forumRepository: ForumRepository,
    private val discoverSearchLauncher: com.anisync.android.domain.DiscoverSearchLauncher,
    private val artworkSchemes: MediaArtworkSchemes,
    private val malAnimeStatsProvider: MalAnimeStatsProvider,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    // True only while an explicit pull-to-refresh network fetch is in flight (drives the PTR spinner).
    // The silent initial fetch for an uncached entry doesn't set it — DetailsUiState.Loading covers it.
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _showEditSheet = MutableStateFlow(false)
    val showEditSheet: StateFlow<Boolean> = _showEditSheet.asStateFlow()

    private val _draftEntry = MutableStateFlow<LibraryEntry?>(null)
    val draftEntry: StateFlow<LibraryEntry?> = _draftEntry.asStateFlow()

    /** An entry a quick action just finished with no score on it, waiting on the score sheet. */
    private val _scorePromptEntry = MutableStateFlow<LibraryEntry?>(null)
    val scorePromptEntry: StateFlow<LibraryEntry?> = _scorePromptEntry.asStateFlow()

    private val _following = MutableStateFlow<List<MediaFollowingEntry>>(emptyList())
    val following: StateFlow<List<MediaFollowingEntry>> = _following.asStateFlow()

    private val _hasMoreFollowing = MutableStateFlow(false)
    val hasMoreFollowing: StateFlow<Boolean> = _hasMoreFollowing.asStateFlow()

    /** Forum threads that have this media as a `mediaCategory` (Discussions section). */
    private val _discussions = MutableStateFlow<List<ForumThread>>(emptyList())
    val discussions: StateFlow<List<ForumThread>> = _discussions.asStateFlow()

    private val _hasMoreDiscussions = MutableStateFlow(false)
    val hasMoreDiscussions: StateFlow<Boolean> = _hasMoreDiscussions.asStateFlow()

    // ---- Full Cast / Staff paging for the See-all grids (#83) ----
    // GetMediaDetails only carries page 1 (perPage 25) of characters/staff for the
    // preview rails; the grids page through these to show the complete list.
    private val _cast = MutableStateFlow(PagedPeople<com.anisync.android.domain.CharacterInfo>())
    val cast: StateFlow<PagedPeople<com.anisync.android.domain.CharacterInfo>> = _cast.asStateFlow()
    private var castPage = 0
    private var castLoading = false
    /** AniList CharacterSort applied server-side to the cast list; null = API default order. */
    private var castApiSort: List<com.anisync.android.type.CharacterSort>? = null
    /** Bumped on each sort change so a page load started under the previous sort is discarded. */
    private var castGeneration = 0

    private val _staff = MutableStateFlow(PagedPeople<com.anisync.android.domain.StaffInfo>())
    val staff: StateFlow<PagedPeople<com.anisync.android.domain.StaffInfo>> = _staff.asStateFlow()
    private var staffPage = 0
    private var staffLoading = false
    /** AniList StaffSort applied server-side; staff RELEVANCE is well-curated (creator/director
     *  first), so unlike the cast this defaults to it rather than the API's unsorted order. */
    private var staffApiSort: List<com.anisync.android.type.StaffSort>? =
        listOf(com.anisync.android.type.StaffSort.RELEVANCE, com.anisync.android.type.StaffSort.ID)
    private var staffGeneration = 0

    // ---- Community stats (Stats tab) ----
    // Lazily fetched the first time the tab is opened; kept for the screen's lifetime.
    private val _stats = MutableStateFlow(MediaStatsState())
    val stats: StateFlow<MediaStatsState> = _stats.asStateFlow()
    private val _malStatusDistribution = MutableStateFlow<MalMediaStatusDistribution?>(null)
    val malStatusDistribution: StateFlow<MalMediaStatusDistribution?> = _malStatusDistribution.asStateFlow()
    private var statsLoading = false

    // MAL is fetched separately so the Room/AniList media schema stays untouched.
    private val _malAnimeStats = MutableStateFlow<MalAnimeStats?>(null)
    val malAnimeStats: StateFlow<MalAnimeStats?> = _malAnimeStats.asStateFlow()
    private var requestedMalId: Int? = null
    private var requestedMalType: MediaType? = null
    // Keep the MAL-members request identity separate from Stats-tab retry identity.
    // ensureStatsLoaded stores requestedMalId/type before the screen effect may run;
    // sharing those fields made loadMalStats think the members request had already started.
    private var malStatsFetchId: Int? = null
    private var malStatsFetchType: MediaType? = null
    private var malStatsJob: Job? = null

    val userScoreFormat: StateFlow<ScoreFormat> = appSettings.userScoreFormat
    
    val animeCustomLists: StateFlow<List<String>> = appSettings.animeListOrder
        .map { order -> order.filterNot { it.startsWith("status:") } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val mangaCustomLists: StateFlow<List<String>> = appSettings.mangaListOrder
        .map { order -> order.filterNot { it.startsWith("status:") } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val animeAdvancedScoring: StateFlow<List<String>> = combine(
        appSettings.animeAdvancedScoring,
        appSettings.animeAdvancedScoringEnabled
    ) { categories, enabled -> if (enabled) categories else emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val mangaAdvancedScoring: StateFlow<List<String>> = combine(
        appSettings.mangaAdvancedScoring,
        appSettings.mangaAdvancedScoringEnabled
    ) { categories, enabled -> if (enabled) categories else emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Get the ID directly from the navigation route "details/{mediaId}"
    private val mediaId: Int = checkNotNull(savedStateHandle["mediaId"]) {
        "Media ID is required for MediaDetailsViewModel"
    }

    /**
     * Observe media details from local cache, with the viewer's entry overlaid from their library.
     * The library row is what the edit sheet opens on and what every write lands in first, and each
     * details fetch brings it up to date, whereas the media_details copy only moves when the title
     * itself is refetched. Reading status and progress from that copy let the tracker show one
     * version of the entry while the edit sheet opened on another.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<DetailsUiState> = combine(
        getMediaDetailsUseCase(mediaId),
        accountStore.activeAccount.flatMapLatest { account ->
            libraryDao.observeEntry(account?.id ?: -1, mediaId)
        }
    ) { details, libraryEntry ->
        when {
            details == null -> DetailsUiState.Loading // No cached data yet, still loading
            // Only fall back to the media_details copy when the entry isn't cached for this account.
            libraryEntry != null -> DetailsUiState.Success(details.withListEntry(libraryEntry))
            else -> DetailsUiState.Success(details)
        }
    }
        // Holds the page back until its artwork palette is built off the main thread, so the first
        // themed frame doesn't stall on it.
        .onEach { state ->
            if (state is DetailsUiState.Success) artworkSchemes.prepare(state.details.coverColor)
        }
        .catch { e -> emit(DetailsUiState.Error(e.message ?: "Unknown error")) }
        // Coming back after five seconds away restarts the flow. The page it already holds stays up
        // meanwhile, rather than flashing the skeleton until the cache answers again.
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DetailsUiState.Loading
        )

    /**
     * Fetch MAL community counters for anime or manga. Jikan and this provider cache
     * responses for 24 hours, and the media type is part of the request identity.
     */
    fun loadMalStats(malId: Int?, mediaType: MediaType?) {
        if (malId == null || malId <= 0 ||
            (mediaType != MediaType.ANIME && mediaType != MediaType.MANGA)
        ) {
            malStatsJob?.cancel()
            requestedMalId = null
            requestedMalType = null
            malStatsFetchId = null
            malStatsFetchType = null
            _malAnimeStats.value = null
            return
        }
        if (malStatsFetchId == malId && malStatsFetchType == mediaType &&
            (malStatsJob?.isActive == true || _malAnimeStats.value != null)
        ) return
        malStatsFetchId = malId
        malStatsFetchType = mediaType
        requestedMalId = malId
        requestedMalType = mediaType
        malStatsJob?.cancel()
        _malAnimeStats.value = null
        malStatsJob = viewModelScope.launch {
            // Jikan can fail transiently (especially after a cold start or when the Stats tab
            // requests its status breakdown at the same time). A failed first response must not
            // leave the header's combined popularity and MAL rank stuck at placeholders forever.
            val fetch: suspend () -> MalAnimeStats? = {
                if (mediaType == MediaType.MANGA) {
                    malAnimeStatsProvider.getMangaStats(malId)
                } else {
                    malAnimeStatsProvider.getStats(malId)
                }
            }
            var result: MalAnimeStats? = null
            repeat(3) { attempt ->
                if (result == null) {
                    result = fetch()
                    if (result == null && attempt < 2) {
                        delay(if (attempt == 0) 2_000L else 5_000L)
                    }
                }
            }
            // A title can change while a retry is waiting. Never publish stale MAL data.
            if (malStatsFetchId == malId && malStatsFetchType == mediaType) {
                _malAnimeStats.value = result
            }
        }
    }

    init {
        // Offline-first + stale-while-revalidate: the Room-backed uiState flow renders the cached
        // copy instantly (and survives rotation / re-entry, so no flash), while a silent background
        // fetch refreshes it when the cached row is missing or older than its status-based TTL.
        // This is why a revisited page picks up a newly-published airing schedule, score, or cover
        // on its own — no manual pull-to-refresh required. PTR still forces [refresh].
        refreshIfStale()
        loadFollowingPreview()
        loadDiscussionsPreview()
    }

    /**
     * Background revalidation on entry. Does not drive the PTR spinner and never blocks the cache
     * render — the repository decides (by cache age + media status) whether a network call happens.
     */
    private fun refreshIfStale() {
        viewModelScope.launch {
            refreshMediaIfStale()
            // Nobody is waiting on this, the page already shows the library's copy.
            withRequestPriority(RequestPriority.Prefetch) {
                detailsRepository.refreshListEntryIfStale(mediaId)
            }
        }
    }

    private suspend fun refreshMediaIfStale() {
        var attempts = 0
        while (true) {
            val result = detailsRepository.refreshMediaDetailsIfStale(mediaId)
            // Only a rate limit says when it will be worth asking again. Anything else is left
            // alone, and anything already cached is on screen regardless.
            val waitSeconds = (result as? Result.Error)?.countdownSeconds
            if (waitSeconds == null || waitSeconds <= 0) return
            if (++attempts > MAX_RATE_LIMIT_RETRIES) return
            // The skeleton is the honest state while AniList is refusing requests. What it must
            // not do is stay there once the wait is over, which is what happened when this
            // dropped the failure and nobody ever asked again.
            delay(waitSeconds * 1_000 + RETRY_GRACE_MS)
        }
    }

    /**
     * Loads a small preview of forum threads tagged with this media. Mirrors
     * [loadFollowingPreview]: a separate StateFlow, silent on failure so the
     * section just stays hidden. Reuses the rate-limit-safe [ForumRepository.searchThreads].
     */
    private fun loadDiscussionsPreview(allowCached: Boolean = true) {
        // Speculative: the section hides itself on failure, so it must not spend budget the
        // details screen itself is about to need.
        viewModelScope.launch {
            val result = withRequestPriority(RequestPriority.Prefetch) {
                forumRepository.searchThreads(
                    mediaCategoryId = mediaId,
                    sort = com.anisync.android.domain.ThreadSortOption.RECENTLY_REPLIED,
                    page = 1,
                    allowCached = allowCached
                )
            }
            when (result) {
                is Result.Success -> {
                    _discussions.value = result.data.items.take(DISCUSSIONS_PREVIEW_LIMIT)
                    _hasMoreDiscussions.value =
                        result.data.hasNextPage || result.data.items.size > DISCUSSIONS_PREVIEW_LIMIT
                }

                is Result.Error -> {
                    // Deliberately silent. Nobody asked for this preview, it hides itself when
                    // empty, and an error banner for a section the user did not open would be
                    // louder than the thing it is reporting.
                }
            }
        }
    }

    private fun loadFollowingPreview(allowCached: Boolean = true) {
        viewModelScope.launch {
            val result = withRequestPriority(RequestPriority.Prefetch) {
                detailsRepository.getMediaFollowing(
                    mediaId = mediaId,
                    page = 1,
                    perPage = FOLLOWING_PREVIEW_LIMIT,
                    allowCached = allowCached
                )
            }
            when (result) {
                is Result.Success -> {
                    val (entries, hasNext) = result.data
                    _following.value = entries
                    _hasMoreFollowing.value = hasNext
                }

                is Result.Error -> {
                    // Deliberately silent. Nobody asked for this preview, it hides itself when
                    // empty, and an error banner for a section the user did not open would be
                    // louder than the thing it is reporting.
                }
            }
        }
    }

    /**
     * Explicit user-driven refresh (pull-to-refresh) — always hits the network.
     * Besides the details themselves, revalidates the lazily-fetched tab data the
     * screen is already holding: community stats (kept for the screen's lifetime
     * otherwise) and the Social previews (loaded once on entry). All of those are
     * stale-while-revalidate — current data stays on screen until replaced.
     */
    fun refresh() {
        if (_stats.value.initialized && !statsLoading) loadStats(requestedMalId, requestedMalType)
        // Pull-to-refresh is the user asking for current data, so the previews skip the cache
        // here even though entering the screen accepts a cached answer.
        loadFollowingPreview(allowCached = false)
        loadDiscussionsPreview(allowCached = false)
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                detailsRepository.refreshMediaDetails(mediaId)
                // Result errors could be handled with a snackbar if needed
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /** A null [progress] leaves AniList's alone, which a status change from the tracker always does. */
    fun saveMediaListEntry(status: LibraryStatus, progress: Int? = null) {
        viewModelScope.launch {
            _isSaving.value = true
            val statusBefore = currentListStatus()

            when (val result = detailsRepository.updateMediaListEntry(mediaId, status, progress)) {
                is Result.Success -> askForScoreIfFinished(statusBefore)
                is Result.Error -> toastManager.showResultError(result)
            }
            
            _isSaving.value = false
        }
    }

    /**
     * The tracker's +/-. Goes through the same [LibraryRepository.updateProgress] as the library
     * card's, so reaching the last episode completes the entry and dates it the same way from both.
     */
    fun updateProgress(progress: Int) {
        viewModelScope.launch {
            val statusBefore = currentListStatus()
            val row = libraryRepository.getEntry(mediaId)
            if (row != null) {
                val elsewhere = progressChangedElsewhere(detailsRepository, libraryRepository, mediaId, row.progress)
                if (elsewhere != null) {
                    // The tracker counted from an older row. The page follows the row, so it shows AniList's count.
                    toastManager.showToast(ToastType.INFO, R.string.library_progress_changed_elsewhere, elsewhere)
                    return@launch
                }
            }
            if (row == null) {
                // Not in the local library yet (that list was never fetched), so there is no row
                // for the library path to update. Same rule as that path: the last one completes it.
                val details = (uiState.value as? DetailsUiState.Success)?.details
                val total = if (details?.type == MediaType.MANGA) details.chapters else details?.episodes
                val finished = total != null && total > 0 && progress >= total
                saveMediaListEntry(
                    if (finished) LibraryStatus.COMPLETED else statusBefore ?: LibraryStatus.CURRENT,
                    progress
                )
                return@launch
            }
            _isSaving.value = true
            when (val result = libraryRepository.updateProgress(mediaId, progress)) {
                is Result.Success -> {
                    detailsRepository.refreshMediaDetails(mediaId)
                    askForScoreIfFinished(statusBefore)
                }
                is Result.Error -> toastManager.showResultError(result)
            }
            _isSaving.value = false
        }
    }

    private fun currentListStatus(): LibraryStatus? =
        (uiState.value as? DetailsUiState.Success)?.details?.listStatus

    private suspend fun askForScoreIfFinished(statusBefore: LibraryStatus?) {
        if (!appSettings.scoreOnComplete.value || _scorePromptEntry.value != null) return
        val after = libraryRepository.getEntry(mediaId)
        if (shouldAskForScore(statusBefore, after)) _scorePromptEntry.value = after
    }

    fun saveCompletionScore(score: Double, advancedScores: Map<String, Double>, notes: String) {
        val prompted = _scorePromptEntry.value ?: return
        _scorePromptEntry.value = null
        viewModelScope.launch {
            val current = libraryRepository.getEntry(mediaId) ?: prompted
            when (val result = libraryRepository.updateEntry(current.withCompletionScore(score, advancedScores, notes))) {
                is Result.Success -> refresh()
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    fun dismissCompletionScore() {
        _scorePromptEntry.value = null
    }

    fun openEditSheet() {
        viewModelScope.launch {
            val details = (uiState.value as? DetailsUiState.Success)?.details ?: return@launch

            var existingEntry = libraryRepository.getEntry(mediaId)
            if (existingEntry == null) {
                // No library row to edit. AniList can still have an entry added elsewhere since the
                // last sync, even while this page shows none, and a blank draft would save over it.
                // Fetching writes the row.
                val result = detailsRepository.refreshMediaDetails(mediaId)
                if (result is Result.Error) {
                    toastManager.showResultError(result)
                    return@launch
                }
                existingEntry = libraryRepository.getEntry(mediaId)
            } else {
                // The page skips a row synced in the last minute, and a change made elsewhere in
                // that minute would show here as the old progress. A slow check opens on the row.
                withTimeoutOrNull(EDITOR_CHECK_TIMEOUT_MS) {
                    withRequestPriority(RequestPriority.Prefetch) {
                        detailsRepository.checkListEntry(mediaId)
                    }
                }
                existingEntry = libraryRepository.getEntry(mediaId) ?: existingEntry
            }
            val draft = existingEntry ?: LibraryEntry(
                id = 0,
                mediaId = details.id,
                titleRomaji = details.titleRomaji,
                titleEnglish = details.titleEnglish,
                titleNative = details.titleNative,
                titleUserPreferred = details.titleUserPreferred,
                coverUrl = details.coverUrl,
                progress = 0,
                totalEpisodes = details.episodes,
                totalChapters = details.chapters,
                totalVolumes = details.volumes,
                type = details.type,
                status = LibraryStatus.PLANNING,
                isPrivate = false,
                hiddenFromStatusLists = false
            )

            _draftEntry.value = draft
            _showEditSheet.value = true
        }
    }

    fun closeEditSheet() {
        _showEditSheet.value = false
        _draftEntry.value = null
    }

    fun saveLibraryEntry(entry: LibraryEntry) {
        val baseline = _draftEntry.value?.takeIf { it.mediaId == entry.mediaId }
        viewModelScope.launch {
            _isSaving.value = true
            when (val result = libraryRepository.updateEntry(entry, baseline)) {
                is Result.Success -> {
                    refresh()
                    closeEditSheet()
                }
                // The sheet is left open on a failure, with the edits still in it to try again.
                is Result.Error -> toastManager.showResultError(result)
            }
            _isSaving.value = false
        }
    }

    fun deleteMediaListEntry() {
        viewModelScope.launch {
            val details = (uiState.value as? DetailsUiState.Success)?.details ?: return@launch
            val listEntryId = details.listEntryId ?: return@launch

            _isSaving.value = true

            when (val result = detailsRepository.deleteMediaListEntry(listEntryId, mediaId)) {
                is Result.Success -> {
                    // Refresh to update the UI
                    refresh()
                }
                is Result.Error -> toastManager.showResultError(result)
            }

            _isSaving.value = false
        }
    }

    // Coalesces rating taps so dragging through values sends one rate + one refresh
    // instead of one pair per intermediate value. Ratings are absolute sets, so no
    // baseline seeding is needed (a re-submit of the same value is a no-op).
    private val reviewRatingCoalescer =
        com.anisync.android.presentation.util.MutationCoalescer<Int, com.anisync.android.type.ReviewRating>(viewModelScope) { reviewId, rating ->
            when (val result = detailsRepository.rateReview(reviewId, rating)) {
                is Result.Success -> { refresh(); true }
                is Result.Error -> { toastManager.showResultError(result); false }
            }
        }
    private val recommendationRatingCoalescer =
        com.anisync.android.presentation.util.MutationCoalescer<Int, com.anisync.android.type.RecommendationRating>(viewModelScope) { recId, rating ->
            when (val result = detailsRepository.rateRecommendation(mediaId, recId, rating)) {
                is Result.Success -> { refresh(); true }
                is Result.Error -> { toastManager.showResultError(result); false }
            }
        }

    /**
     * Toggle favourite status for the current media.
     */
    fun toggleFavourite() {
        // Favourite is a toggle endpoint and eventually-consistent on AniList, so
        // stacking toggles risks flip-flopping. Drop taps while one is in flight —
        // same in-flight guard the feed like button uses.
        if (_isSaving.value) return
        viewModelScope.launch {
            val details = (uiState.value as? DetailsUiState.Success)?.details ?: return@launch
            val mediaType = details.type ?: return@launch

            _isSaving.value = true

            when (val result = detailsRepository.toggleFavourite(mediaId, mediaType)) {
                is Result.Success -> {
                    // Cache updated via refresh, Flow emits automatically
                }
                is Result.Error -> toastManager.showResultError(result)
            }

            _isSaving.value = false
        }
    }

    /**
     * Share the current media via Android's share sheet.
     * Generates an AniList URL (e.g., https://anilist.co/anime/16498) for the media.
     *
     * @param context The context required to start the share activity
     */
    fun shareMedia(context: Context) {
        val details = (uiState.value as? DetailsUiState.Success)?.details ?: return

        ShareUtils.shareMedia(
            context = context,
            title = details.titleUserPreferred,
            mediaId = details.id,
            mediaType = details.type
        )
    }

    /**
     * Rate a review.
     */
    fun rateReview(reviewId: Int, rating: com.anisync.android.type.ReviewRating) {
        reviewRatingCoalescer.submit(reviewId, rating)
    }

    companion object {
        private const val FOLLOWING_PREVIEW_LIMIT = 10
        private const val DISCUSSIONS_PREVIEW_LIMIT = 5

        // AniList caps nested character/staff connections at 25 per page.
        private const val PEOPLE_PAGE_SIZE = 25

        /** Enough to sit out a couple of windows. Past that something else is wrong. */
        private const val MAX_RATE_LIMIT_RETRIES = 3

        /** Asking on the exact instant the window turns over tends to land just before it. */
        private const val RETRY_GRACE_MS = 1_000L

        private const val EDITOR_CHECK_TIMEOUT_MS = 2_000L
    }

    fun rateRecommendation(recommendationId: Int, rating: com.anisync.android.type.RecommendationRating) {
        recommendationRatingCoalescer.submit(recommendationId, rating)
    }

    /**
     * Recommend a media as similar to the current one. Upvotes (creates) the
     * recommendation pairing this media -> [mediaRecommendationId], then refreshes
     * details so the new entry appears in the Recommendations section.
     */
    fun recommendMedia(mediaRecommendationId: Int) {
        viewModelScope.launch {
            when (val result = detailsRepository.rateRecommendation(
                mediaId = mediaId,
                recommendationId = mediaRecommendationId,
                rating = com.anisync.android.type.RecommendationRating.RATE_UP
            )) {
                is Result.Success -> {
                    refresh()
                    toastManager.showToast(
                        type = com.anisync.android.presentation.components.alert.ToastType.SUCCESS,
                        message = R.string.recommend_added
                    )
                }
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    /** Kick off the first page of the full cast list when the See-all grid opens. */
    fun ensureCastLoaded() {
        if (castPage == 0 && !castLoading) loadMoreCast()
    }

    /**
     * Change the cast sort order. Resets pagination and refetches page 1 under the new [sort]
     * (server-side ordering, see GetMediaCharacters). No-op when the sort is unchanged.
     */
    fun setCastSort(sort: List<com.anisync.android.type.CharacterSort>?) {
        if (sort == castApiSort && _cast.value.initialized) return
        castApiSort = sort
        castGeneration++
        castPage = 0
        castLoading = false
        _cast.value = PagedPeople(isLoading = true)
        loadMoreCast()
    }

    /** Append the next page of the full cast list; no-op while one is in flight or exhausted. */
    fun loadMoreCast() {
        if (castLoading) return
        if (castPage > 0 && !_cast.value.hasNextPage) return
        castLoading = true
        _cast.update { it.copy(isLoading = true) }
        val generation = castGeneration
        val sort = castApiSort
        viewModelScope.launch {
            val next = castPage + 1
            val result = withRequestPriority(RequestPriority.Prefetch) {
                detailsRepository.getMediaCharacters(mediaId, next, PEOPLE_PAGE_SIZE, sort)
            }
            // A sort change since this load began owns the state now — drop this stale page.
            if (generation != castGeneration) return@launch
            when (result) {
                is Result.Success -> {
                    val (items, hasNext) = result.data
                    castPage = next
                    _cast.update { cur ->
                        cur.copy(
                            items = (cur.items + items).distinctBy { "${it.id}_${it.role}" },
                            hasNextPage = hasNext,
                            isLoading = false,
                            initialized = true
                        )
                    }
                }

                is Result.Error -> _cast.update {
                    it.copy(isLoading = false, initialized = true)
                }
            }
            castLoading = false
        }
    }

    /**
     * Ask the Discover tab to open its search overlay with [filters] preset, on the
     * [type] the title belongs to. Ranking cards and genre/tag chips route through
     * this. MainScreen handles the tab switch; DiscoverViewModel applies and
     * consumes the request.
     */
    fun openDiscoverSearch(
        filters: com.anisync.android.domain.SearchFilters,
        type: com.anisync.android.type.MediaType?,
        query: String = ""
    ) {
        discoverSearchLauncher.launch(
            filters,
            if (type == com.anisync.android.type.MediaType.MANGA) {
                com.anisync.android.domain.ResultCategory.MANGA
            } else {
                com.anisync.android.domain.ResultCategory.ANIME
            },
            query
        )
    }

    /** Fetch the community stats the first time the Stats tab is opened. */
    fun ensureStatsLoaded(malId: Int?, mediaType: MediaType?) {
        // Start the members/rank lookup here too: the Stats tab can be opened before
        // the screen-level LaunchedEffect runs. loadMalStats has its own request key,
        // so this safely deduplicates with the normal header lookup.
        loadMalStats(malId, mediaType)
        // The Stats tab can open before the screen's MAL lookup effect has run.
        // Pass the media's identifiers directly so the MAL request never races
        // requestedMalId/requestedMalType being initialized.
        if (malId != null && malId > 0 &&
            (mediaType == MediaType.ANIME || mediaType == MediaType.MANGA)
        ) {
            requestedMalId = malId
            requestedMalType = mediaType
        }
        if (statsLoading || _stats.value.initialized) return
        loadStats(malId, mediaType)
    }

    /** Explicit retry from the Stats tab error state. */
    fun retryStats() {
        if (statsLoading) return
        loadStats(requestedMalId, requestedMalType)
    }

    private fun loadStats(malId: Int?, mediaType: MediaType?) {
        statsLoading = true
        _stats.update { it.copy(isLoading = true, isError = false) }
        viewModelScope.launch {
            try {
                // Start MAL's status breakdown in parallel, but never let it hold up
                // AniList's charts. The Stats page should render as soon as its main
                // response arrives; MAL is supplementary data.
                val malStatusRequest = async {
                    if (malId != null && malId > 0 &&
                        (mediaType == MediaType.ANIME || mediaType == MediaType.MANGA)
                    ) {
                        malAnimeStatsProvider.getStatusDistribution(
                            malId = malId,
                            isManga = mediaType == MediaType.MANGA
                        )
                    } else {
                        null
                    }
                }

                val result = withRequestPriority(RequestPriority.Interactive) {
                    detailsRepository.getMediaStats(mediaId)
                }
                when (result) {
                    is Result.Success -> _stats.value = MediaStatsState(
                        stats = result.data,
                        initialized = true
                    )

                    is Result.Error -> _stats.update {
                        it.copy(isLoading = false, isError = true)
                    }
                }

                // MAL can be slower or rate-limited; update its section independently.
                _malStatusDistribution.value = runCatching { malStatusRequest.await() }.getOrNull()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _stats.update { it.copy(isLoading = false, isError = true) }
            } finally {
                statsLoading = false
            }
        }
    }

    /** Kick off the first page of the full staff list when the See-all grid opens. */
    fun ensureStaffLoaded() {
        if (staffPage == 0 && !staffLoading) loadMoreStaff()
    }

    /**
     * Change the staff sort order. Resets pagination and refetches page 1 under the new [sort]
     * (server-side ordering, see GetMediaStaff). No-op when the sort is unchanged.
     */
    fun setStaffSort(sort: List<com.anisync.android.type.StaffSort>?) {
        if (sort == staffApiSort && _staff.value.initialized) return
        staffApiSort = sort
        staffGeneration++
        staffPage = 0
        staffLoading = false
        _staff.value = PagedPeople(isLoading = true)
        loadMoreStaff()
    }

    /** Append the next page of the full staff list; no-op while one is in flight or exhausted. */
    fun loadMoreStaff() {
        if (staffLoading) return
        if (staffPage > 0 && !_staff.value.hasNextPage) return
        staffLoading = true
        _staff.update { it.copy(isLoading = true) }
        val generation = staffGeneration
        val sort = staffApiSort
        viewModelScope.launch {
            val next = staffPage + 1
            val result = withRequestPriority(RequestPriority.Prefetch) {
                detailsRepository.getMediaStaff(mediaId, next, PEOPLE_PAGE_SIZE, sort)
            }
            // A sort change since this load began owns the state now — drop this stale page.
            if (generation != staffGeneration) return@launch
            when (result) {
                is Result.Success -> {
                    val (items, hasNext) = result.data
                    staffPage = next
                    _staff.update { cur ->
                        cur.copy(
                            items = (cur.items + items).distinctBy { "${it.id}_${it.role}" },
                            hasNextPage = hasNext,
                            isLoading = false,
                            initialized = true
                        )
                    }
                }

                is Result.Error -> _staff.update {
                    it.copy(isLoading = false, initialized = true)
                }
            }
            staffLoading = false
        }
    }
}

private fun MediaDetails.withListEntry(entry: LibraryEntryEntity) = copy(
    listEntryId = entry.id,
    listStatus = entry.status,
    listProgress = entry.progress,
    listNotes = entry.notes?.takeIf { it.isNotBlank() },
    listEntryPrivate = entry.isPrivate,
    listEntryHiddenFromStatusLists = entry.hiddenFromStatusLists
)

/**
 * Paging state for the full Cast / Staff See-all grids. [items] is the running,
 * de-duplicated list across all loaded pages; [initialized] flips true once the
 * first page settles (so the grid can fall back to the cached preview list until
 * then); [hasNextPage] gates further loads.
 */
data class PagedPeople<T>(
    val items: List<T> = emptyList(),
    val hasNextPage: Boolean = true,
    val isLoading: Boolean = false,
    val initialized: Boolean = false
)

/**
 * Lazy-loaded community statistics for the Stats tab. [initialized] flips true
 * once a fetch succeeds (the data is then kept for the screen's lifetime);
 * [isError] drives the tab's retry state after a failed fetch.
 */
data class MediaStatsState(
    val stats: com.anisync.android.domain.MediaStats? = null,
    val isLoading: Boolean = false,
    val isError: Boolean = false,
    val initialized: Boolean = false
)
