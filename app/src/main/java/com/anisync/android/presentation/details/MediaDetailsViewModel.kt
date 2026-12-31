package com.anisync.android.presentation.details

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.requestSource
import com.anisync.android.data.network.withRequestPriority
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.ForumRepository
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.LibraryTabs
import com.anisync.android.domain.GetMediaDetailsUseCase
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryRepository
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaFollowingEntry
import com.anisync.android.domain.Result
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.shouldAskForScore
import com.anisync.android.domain.withCompletionScore
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.entryeditor.EntryDraft
import com.anisync.android.presentation.entryeditor.EntryEditorLoader
import com.anisync.android.presentation.entryeditor.EntryHoldTip
import com.anisync.android.presentation.entryeditor.asEntryCard
import com.anisync.android.presentation.library.progressChangedElsewhere
import com.anisync.android.presentation.util.ProgressBurst
import com.anisync.android.presentation.util.RecentPages
import com.anisync.android.presentation.util.RevisitCooldown
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.retryRateLimited
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.MediaArtworkSchemes
import com.anisync.android.util.ShareUtils
import com.anisync.android.util.getTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val artworkSchemes: MediaArtworkSchemes,
    private val recentPages: RecentPages,
    private val entryEditorLoader: EntryEditorLoader,
    private val entryHoldTip: EntryHoldTip,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    // A run of tracker taps becomes one check and one save of the count it settles on, as the
    // library card does it, and the row only moves when that save goes out. The scope is not the
    // page's, so a reader who leaves before the run settles still sends it, and so it is the run
    // that remembers which account it was made under.
    private val progressBurst = ProgressBurst(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + requestSource("title.progress")),
        activeOwner = accountStore::activeOwnerId,
        commit = ::commitProgress
    )
    // Taps queue here so the first one's row read finishes before the next counts from it.
    private val tapLock = Mutex()

    // True only while an explicit pull-to-refresh network fetch is in flight (drives the PTR spinner).
    // The silent initial fetch for an uncached entry doesn't set it — DetailsUiState.Loading covers it.
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** A pull right after the last one came back has nothing newer to bring. */
    private val pulled = RevisitCooldown(Lifetimes.PULL_COOLDOWN)

    private val _showEditSheet = MutableStateFlow(false)
    val showEditSheet: StateFlow<Boolean> = _showEditSheet.asStateFlow()

    private val _draftEntry = MutableStateFlow<LibraryEntry?>(null)
    val draftEntry: StateFlow<LibraryEntry?> = _draftEntry.asStateFlow()

    private val _editLoading = MutableStateFlow(false)
    val editLoading: StateFlow<Boolean> = _editLoading.asStateFlow()

    private val _editLoadFailed = MutableStateFlow(false)
    val editLoadFailed: StateFlow<Boolean> = _editLoadFailed.asStateFlow()

    private var editLoadJob: Job? = null

    /** Holding the cover opens the editor, which needs an account to keep the entry on. */
    val canHoldCover: StateFlow<Boolean> = accountStore.activeAccount
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, accountStore.activeAccount.value != null)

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

    private val _discussionsLoad = MutableStateFlow(PreviewLoad.Loading)
    val discussionsLoad: StateFlow<PreviewLoad> = _discussionsLoad.asStateFlow()

    private val socialPreviews = SocialPreviews()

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
    private var statsLoading = false

    val userScoreFormat: StateFlow<ScoreFormat> = appSettings.userScoreFormat
    
    val animeCustomLists: StateFlow<List<String>> = appSettings.animeListOrder
        .map { order -> order.filter(LibraryTabs::isCustomList) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val mangaCustomLists: StateFlow<List<String>> = appSettings.mangaListOrder
        .map { order -> order.filter(LibraryTabs::isCustomList) }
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

    private val sourceScreen: String = savedStateHandle["sourceScreen"] ?: ""

    private fun ownerId(): Int = accountStore.activeOwnerId()

    /** What the card that opened the page knew, drawn until the page itself is known. */
    private val handoff: MediaHandoff? = MediaHandoffs.take(mediaId)

    /** The opening card's cover in memory, which the header draws until its own copy loads. */
    val handoffCoverKey: String? = MediaHandoffs.takeCoverKey(mediaId)

    /**
     * The card's cover colour joins the page once its scheme is built, so the first frame never
     * builds one on the main thread. A card left on screen for a moment usually built it already.
     */
    private val handoffPaletteReady = MutableStateFlow(artworkSchemes.isReady(handoff?.details?.coverColor))

    private fun MediaHandoff.asState(libraryEntry: LibraryEntryEntity?, entryChecked: Boolean): DetailsUiState {
        val withEntry = if (libraryEntry != null) details.withListEntry(libraryEntry) else details
        val palette = if (handoffPaletteReady.value) withEntry else withEntry.copy(coverColor = null)
        return DetailsUiState.Partial(palette, known.copy(entry = known.entry || entryChecked))
    }

    /**
     * The page as it was last drawn, so a revisit is complete from its first frame, with the entry the
     * opening card holds now. Otherwise the card's part of it, or nothing.
     */
    private val initialState: DetailsUiState =
        recentPages.media.get(ownerId(), mediaId)
            ?.takeIf { artworkSchemes.isReady(it.coverColor) }
            ?.let { DetailsUiState.Success(it.withEntryFrom(handoff?.details)) }
            ?: handoff?.asState(libraryEntry = null, entryChecked = false)
            ?: DetailsUiState.Loading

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
        },
        handoffPaletteReady,
        progressBurst.shown
    ) { details, libraryEntry, _, tapped ->
        when {
            // Not cached yet. The card's part stays up, and the library has now said whether the
            // viewer tracks the title.
            details == null -> handoff?.asState(libraryEntry, entryChecked = true) ?: DetailsUiState.Loading
            // Only fall back to the media_details copy when the entry isn't cached for this account.
            libraryEntry != null -> DetailsUiState.Success(details.withListEntry(libraryEntry).withProgress(tapped))
            else -> DetailsUiState.Success(details)
        }
    }
        // Holds the page back until its artwork palette is built off the main thread, so the first
        // themed frame doesn't stall on it.
        .onEach { state ->
            if (state is DetailsUiState.Success) {
                artworkSchemes.prepare(state.details.coverColor)
                recentPages.media.put(ownerId(), mediaId, state.details)
            }
        }
        .catch { e -> emit(DetailsUiState.Error(e.message ?: "Unknown error")) }
        // Coming back after five seconds away restarts the flow. The page it already holds stays up
        // meanwhile, rather than flashing the skeleton until the cache answers again.
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = initialState
        )

    init {
        // Offline-first + stale-while-revalidate: the Room-backed uiState flow renders the cached
        // copy instantly (and survives rotation / re-entry, so no flash), while a silent background
        // fetch refreshes it when the cached row is missing or older than its status-based TTL.
        // This is why a revisited page picks up a newly-published airing schedule, score, or cover
        // on its own — no manual pull-to-refresh required. PTR still forces [refresh].
        refreshIfStale()
        if (!handoffPaletteReady.value) {
            viewModelScope.launch {
                artworkSchemes.prepare(handoff?.details?.coverColor)
                handoffPaletteReady.value = true
            }
        }
    }

    /**
     * The details on screen, complete or the opening card's part of them. Actions that only need the
     * title, its totals or the viewer's entry work on either.
     */
    private fun shownDetails(): MediaDetails? = when (val state = uiState.value) {
        is DetailsUiState.Success -> state.details
        is DetailsUiState.Partial -> state.details.takeIf { state.known.header }
        else -> null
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

    // Any other failure is left alone, and anything already cached is on screen regardless. The
    // skeleton is the honest state while AniList refuses requests, but not once the wait is over.
    private suspend fun refreshMediaIfStale() {
        retryRateLimited { detailsRepository.refreshMediaDetailsIfStale(mediaId) }
    }

    /** The Social tab is showing, which is the first time its two previews are wanted. */
    fun ensureSocialLoaded() {
        if (!socialPreviews.shown()) return
        loadFollowingPreview(RequestPriority.Interactive)
        loadDiscussionsPreview(RequestPriority.Interactive)
    }

    fun retryDiscussions() {
        loadDiscussionsPreview(RequestPriority.Interactive, allowCached = false)
        if (socialPreviews.followingMissed()) {
            loadFollowingPreview(RequestPriority.Interactive, allowCached = false)
        }
    }

    /**
     * Loads a small preview of forum threads tagged with this media. Mirrors
     * [loadFollowingPreview]: a separate StateFlow. Reuses the rate-limit-safe
     * [ForumRepository.searchThreads].
     */
    private fun loadDiscussionsPreview(priority: RequestPriority, allowCached: Boolean = true) {
        if (_discussionsLoad.value == PreviewLoad.Failed) _discussionsLoad.value = PreviewLoad.Loading
        viewModelScope.launch {
            val result = withRequestPriority(priority) {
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
                    _discussionsLoad.value = PreviewLoad.Loaded
                }

                // A reload that fails leaves the threads on the page, a first load offers a retry.
                is Result.Error -> if (_discussionsLoad.value != PreviewLoad.Loaded) {
                    _discussionsLoad.value = PreviewLoad.Failed
                }
            }
        }
    }

    private fun loadFollowingPreview(priority: RequestPriority, allowCached: Boolean = true) {
        viewModelScope.launch {
            val result = withRequestPriority(priority) {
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
                    socialPreviews.followingLoaded()
                }

                is Result.Error -> {
                    // Silent. The section hides itself when empty and a failure looks the same.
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
        if (!pulled.due()) return
        if (_stats.value.initialized && !statsLoading) loadStats()
        // Pull-to-refresh is the user asking for current data, so the previews skip the cache
        // here even though the tab accepts a cached answer. Only if the tab was ever shown.
        if (socialPreviews.pulled()) {
            loadFollowingPreview(RequestPriority.Prefetch, allowCached = false)
            loadDiscussionsPreview(RequestPriority.Prefetch, allowCached = false)
        }
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                if (detailsRepository.refreshMediaDetails(mediaId) is Result.Success) pulled.fetched()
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
     * No details refetch follows, the page draws the entry from the library row that save wrote.
     */
    fun updateProgress(progress: Int) {
        viewModelScope.launch {
            tapLock.withLock {
                val row = libraryRepository.getEntry(mediaId)
                if (row == null) {
                    // Not in the local library yet (that list was never fetched), so there is no row
                    // for the library path to update. Same rule as that path: the last one completes it.
                    val details = shownDetails()
                    val total = if (details?.type == MediaType.MANGA) details.chapters else details?.episodes
                    val finished = total != null && total > 0 && progress >= total
                    saveMediaListEntry(
                        if (finished) LibraryStatus.COMPLETED else currentListStatus() ?: LibraryStatus.CURRENT,
                        progress
                    )
                } else {
                    progressBurst.tap(rowProgress = row.progress, target = progress)
                }
            }
        }
    }

    /** The settled count of a run of taps. Returns what the row holds afterwards, see [ProgressBurst]. */
    private suspend fun commitProgress(startedFrom: Int, settled: Int, owner: Int): Int? {
        val statusBefore = currentListStatus()
        _isSaving.value = true
        try {
            val elsewhere = progressChangedElsewhere(detailsRepository, libraryRepository, mediaId, startedFrom)
            // A switch during the check leaves the row and the answer to the other account.
            if (accountStore.activeOwnerId() != owner) return null
            if (elsewhere != null) {
                // The taps counted from an older row. The page follows the row, so it shows AniList's count.
                toastManager.showToast(ToastType.INFO, R.string.library_progress_changed_elsewhere, elsewhere)
                return elsewhere
            }
            return when (val result = libraryRepository.updateProgress(mediaId, settled, owner)) {
                is Result.Success -> {
                    askForScoreIfFinished(statusBefore)
                    settled
                }
                is Result.Error -> {
                    toastManager.showResultError(result)
                    libraryRepository.getEntry(mediaId)?.progress
                }
            }
        } finally {
            _isSaving.value = false
        }
    }

    private fun currentListStatus(): LibraryStatus? =
        shownDetails()?.listStatus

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
            // The library row the page draws is already written, there is nothing to refetch.
            val result = libraryRepository.updateEntry(current.withCompletionScore(score, advancedScores, notes))
            if (result is Result.Error) toastManager.showResultError(result)
        }
    }

    fun dismissCompletionScore() {
        _scorePromptEntry.value = null
    }

    /**
     * Opens the edit sheet at once, its controls waiting while AniList is asked for the entry, see
     * [EntryEditorLoader].
     */
    fun openEditSheet() {
        if (_showEditSheet.value) return
        val details = shownDetails() ?: return
        val card = details.asEntryCard()
        editLoadJob?.cancel()
        editLoadJob = viewModelScope.launch {
            // The heading tells a title on a list from one on none while the controls still wait.
            _draftEntry.value = libraryRepository.getEntry(mediaId) ?: card
            _editLoadFailed.value = false
            _editLoading.value = true
            _showEditSheet.value = true
            loadDraft(card)
        }
    }

    fun retryEditSheet() {
        val card = shownDetails()?.asEntryCard() ?: return
        editLoadJob?.cancel()
        editLoadJob = viewModelScope.launch {
            _editLoadFailed.value = false
            _editLoading.value = true
            loadDraft(card)
        }
    }

    private suspend fun loadDraft(card: LibraryEntry) {
        when (val draft = entryEditorLoader.load(card, source = "title.edit")) {
            is EntryDraft.Ready -> _draftEntry.value = draft.entry
            is EntryDraft.Failed -> _editLoadFailed.value = true
        }
        _editLoading.value = false
    }

    fun closeEditSheet() {
        editLoadJob?.cancel()
        _showEditSheet.value = false
        _draftEntry.value = null
        _editLoading.value = false
        _editLoadFailed.value = false
        // The Library keeps its hold for selecting, so a page opened from it has no cover to point at.
        if (!sourceScreen.startsWith(TransitionKeys.LIBRARY)) entryHoldTip.offer(mediaId, sourceScreen)
    }

    fun saveLibraryEntry(entry: LibraryEntry) {
        if (_editLoading.value || _isSaving.value) return
        val baseline = _draftEntry.value?.takeIf { it.mediaId == entry.mediaId }
        viewModelScope.launch {
            _isSaving.value = true
            // The save writes the row the page draws, a new entry's too, so the page needs no refetch.
            when (val result = libraryRepository.updateEntry(entry, baseline)) {
                is Result.Success -> closeEditSheet()
                // The sheet is left open on a failure, with the edits still in it to try again.
                is Result.Error -> toastManager.showResultError(result)
            }
            _isSaving.value = false
        }
    }

    fun deleteMediaListEntry() {
        viewModelScope.launch {
            val details = shownDetails() ?: return@launch
            val listEntryId = details.listEntryId ?: return@launch

            _isSaving.value = true

            // Deleting clears the library row and the copy on the title, which is all the page reads.
            val result = detailsRepository.deleteMediaListEntry(listEntryId, mediaId)
            if (result is Result.Error) toastManager.showResultError(result)

            _isSaving.value = false
        }
    }

    // Coalesces rating taps so dragging through values sends one rate instead of one per
    // intermediate value. Ratings are absolute sets, so no baseline seeding is needed (a
    // re-submit of the same value is a no-op). The answer is written into the cached title, which
    // is what the page draws, so nothing is refetched.
    private val reviewRatingCoalescer =
        com.anisync.android.presentation.util.MutationCoalescer<Int, com.anisync.android.type.ReviewRating>(viewModelScope) { reviewId, rating ->
            when (val result = detailsRepository.rateReview(reviewId, rating, mediaId)) {
                is Result.Success -> true
                is Result.Error -> { toastManager.showResultError(result); false }
            }
        }
    private val recommendationRatingCoalescer =
        com.anisync.android.presentation.util.MutationCoalescer<Int, com.anisync.android.type.RecommendationRating>(viewModelScope) { recId, rating ->
            when (val result = detailsRepository.rateRecommendation(mediaId, recId, rating)) {
                is Result.Success -> true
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
        val details = shownDetails() ?: return

        ShareUtils.shareMedia(
            context = context,
            title = details.getTitle(titleLanguage.value),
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
    }

    fun rateRecommendation(recommendationId: Int, rating: com.anisync.android.type.RecommendationRating) {
        recommendationRatingCoalescer.submit(recommendationId, rating)
    }

    /**
     * Recommend a media as similar to the current one. Upvotes (creates) the
     * recommendation pairing this media -> [mediaRecommendationId], then refetches the title alone
     * so the new entry appears in the Recommendations section. The answer to the save carries only
     * the rating, not the recommended title, so this is the one write here that cannot skip it.
     */
    fun recommendMedia(mediaRecommendationId: Int) {
        viewModelScope.launch {
            when (val result = detailsRepository.rateRecommendation(
                mediaId = mediaId,
                recommendationId = mediaRecommendationId,
                rating = com.anisync.android.type.RecommendationRating.RATE_UP
            )) {
                is Result.Success -> {
                    launch { detailsRepository.refreshMediaDetails(mediaId) }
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
            val result = detailsRepository.getMediaCharacters(mediaId, next, PEOPLE_PAGE_SIZE, sort)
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

    /** Fetch the community stats the first time the Stats tab is opened. */
    fun ensureStatsLoaded() {
        if (statsLoading || _stats.value.initialized) return
        loadStats()
    }

    /** Explicit retry from the Stats tab error state. */
    fun retryStats() {
        if (statsLoading) return
        loadStats()
    }

    private fun loadStats() {
        statsLoading = true
        _stats.update { it.copy(isLoading = true, isError = false) }
        viewModelScope.launch {
            when (val result = detailsRepository.getMediaStats(mediaId)) {
                is Result.Success -> _stats.value = MediaStatsState(
                    stats = result.data,
                    initialized = true
                )

                is Result.Error -> _stats.update {
                    it.copy(isLoading = false, isError = true)
                }
            }
            statsLoading = false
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
            val result = detailsRepository.getMediaStaff(mediaId, next, PEOPLE_PAGE_SIZE, sort)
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

/** The count a run of taps has reached, or the details as they are while none is running. */
private fun MediaDetails.withProgress(tapped: Int?) = if (tapped == null) this else copy(listProgress = tapped)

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

/** How the Discussions preview stands, so its section says nothing until it knows. */
enum class PreviewLoad { Loading, Loaded, Failed }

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
