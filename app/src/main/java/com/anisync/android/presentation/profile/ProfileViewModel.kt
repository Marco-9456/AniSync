package com.anisync.android.presentation.profile

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.NotificationBadgeStore
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.filterAdultActivities
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.network.requestSource
import com.anisync.android.data.util.AppLocale
import com.anisync.android.domain.ADULT_GENRES
import com.anisync.android.domain.ActivityRepository
import com.anisync.android.domain.AnimeStatistics
import com.anisync.android.domain.CachePolicy
import com.anisync.android.domain.FavoriteKind
import com.anisync.android.domain.FavoriteKindItems
import com.anisync.android.domain.GenreStat
import com.anisync.android.domain.GetProfileUseCase
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MainTab
import com.anisync.android.domain.MangaStatistics
import com.anisync.android.domain.PeopleList
import com.anisync.android.domain.PeopleSort
import com.anisync.android.domain.PersonStat
import com.anisync.android.domain.ProfileRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.SocialList
import com.anisync.android.domain.StatisticsRepository
import com.anisync.android.domain.TabReselectBus
import com.anisync.android.domain.UserProfile
import com.anisync.android.domain.map
import com.anisync.android.domain.observeTab
import com.anisync.android.domain.stats.ScoreBucket
import com.anisync.android.domain.stats.activityInsights
import com.anisync.android.domain.stats.eras
import com.anisync.android.domain.stats.scoreBuckets
import com.anisync.android.domain.stats.summarizeScores
import com.anisync.android.domain.stats.uncountedChanges
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.feed.PrivatePostGate
import com.anisync.android.presentation.profile.lists.ProfileListDeriver
import com.anisync.android.presentation.profile.lists.ProfileListFilters
import com.anisync.android.presentation.profile.lists.ProfileListSheet
import com.anisync.android.presentation.profile.lists.ProfileListTools
import com.anisync.android.presentation.profile.lists.ProfileListView
import com.anisync.android.presentation.profile.lists.ProfileListsDerived
import com.anisync.android.presentation.profile.lists.withScoreFormat
import com.anisync.android.presentation.statistics.bucketActivityDays
import com.anisync.android.presentation.util.RecentPages
import com.anisync.android.type.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject

private val LIBRARY_STATUS_DISPLAY_ORDER = arrayOf(
    LibraryStatus.CURRENT,
    LibraryStatus.REPEATING,
    LibraryStatus.PAUSED,
    LibraryStatus.COMPLETED,
    LibraryStatus.PLANNING,
    LibraryStatus.DROPPED
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel @Inject constructor(
    private val getProfileUseCase: GetProfileUseCase,
    private val profileRepository: ProfileRepository,
    private val detailsRepository: com.anisync.android.domain.DetailsRepository,
    private val statisticsRepository: StatisticsRepository,
    private val activityRepository: ActivityRepository,
    private val libraryRepository: com.anisync.android.domain.LibraryRepository,
    private val accountManager: com.anisync.android.data.account.AccountManager,
    private val appSettings: AppSettings,
    private val notificationBadgeStore: NotificationBadgeStore,
    private val toastManager: ToastManager,
    private val recapEntries: com.anisync.android.presentation.recap.RecapEntries,
    private val statsLauncher: com.anisync.android.domain.ProfileStatsLauncher,
    private val accountStore: AccountStore,
    private val freshness: FreshnessStore,
    private val recentPages: RecentPages,
    private val followRequests: com.anisync.android.domain.FollowRequestRepository,
    @ApplicationContext private val context: Context,
    tabReselectBus: TabReselectBus,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val LIST_REFRESH_INTERVAL_MS = 5 * 60 * 1000L

        /** How many rate limit windows Statistics waits out with its loader up before it gives up. */
        private const val MAX_RATE_LIMIT_WAITS = 3
    }

    /** Serializes refresh() invocations so a double-pull only fans out once. */
    private val refreshMutex = Mutex()

    private val privateGate = PrivatePostGate(activityRepository::viewerIsPrivate)

    /** A private account's status, held while the person is asked whether to post it. */
    val heldPrivatePost: StateFlow<String?> = privateGate.held

    /**
     * Tick that re-fires the follow-state collector on every pull-to-refresh so
     * the user sees fresh follow state without scheduling a parallel job inside
     * refresh() (which would double-fire follow state on cold open).
     */
    private val followStateTick = MutableStateFlow(0L)

    // Settings from AppSettings (needed for display in profile)
    val titleLanguage: StateFlow<com.anisync.android.data.TitleLanguage> = appSettings.titleLanguage

    // Multi-account quick-switch (own-profile header).
    val accounts: StateFlow<List<com.anisync.android.data.account.Account>> = accountManager.accounts
    val activeAccountId: StateFlow<Int?> = accountManager.activeAccount
        .map { it?.id }
        .stateIn(viewModelScope, SharingStarted.Eagerly, accountManager.activeAccount.value?.id)

    /**
     * Switches the active account. The keyed MainScreen subtree rebuilds on the resulting session
     * epoch bump, so no explicit screen reload is needed here.
     */
    fun switchAccount(id: Int) {
        accountManager.switch(id)
    }

    private data class ProfileUiLocalState(
        val selectedTab: ProfileTab = ProfileTab.OVERVIEW,
        val lastListTab: ProfileTab = ProfileTab.ANIME,
        val pageReturnTab: ProfileTab = ProfileTab.OVERVIEW,
        val selectedActivityFilter: ProfileActivityFilter = ProfileActivityFilter.ALL,
        val selectedFavoritesFilter: ProfileFavoritesFilter = ProfileFavoritesFilter.ANIME,
        val selectedAnimeStatus: LibraryStatus? = LibraryStatus.CURRENT,
        val selectedMangaStatus: LibraryStatus? = LibraryStatus.CURRENT,
        val selectedSocialTab: ProfileSocialTab = ProfileSocialTab.FOLLOWING,
        val peopleOrder: PeopleOrder = PeopleOrder.NEWEST,
        val isStatusComposerVisible: Boolean = false,
        val compareType: MediaType = MediaType.ANIME,
        val compareExpanded: Set<String> = emptySet(),
        val isPostingStatus: Boolean = false,
        val selectedStatsType: ProfileStatsType = ProfileStatsType.ANIME,
        val selectedStatsView: StatsView = StatsView.OVERVIEW,
        val genreSort: GenreSort = GenreSort.TITLES,
        val peopleSorts: Map<PeopleList, PeopleSort> = emptyMap(),
        val peopleExpanded: Set<PeopleList> = emptySet(),
        val peopleFetched: Map<PeopleList, Map<PeopleSort, List<PersonStat>>> = emptyMap(),
        val isEditProfileDialogVisible: Boolean = false,
        val isBiographySheetVisible: Boolean = false,
        val activitiesFailed: Boolean = false,
        val selectedReview: com.anisync.android.domain.MediaReview? = null,
        val isMessageComposerVisible: Boolean = false,
        val isSendingMessage: Boolean = false,
        val messageSendError: String? = null,
        val messageSentEvent: Long? = null,
        val isRefreshing: Boolean = false,
        val dataFetchedAt: Long? = null,
        val isFollowingUser: Boolean = false,
        val isFollowerOfViewer: Boolean = false,
        val isFollowLoading: Boolean = false,
        val isFollowRequested: Boolean = false,
        val takesFollowRequests: Boolean = false,
        val isCancelRequestConfirmVisible: Boolean = false,
        val editingActivity: com.anisync.android.domain.UserActivity? = null,
        val isSavingActivityEdit: Boolean = false,
        val followerToRemove: com.anisync.android.domain.SocialUser? = null,
        val isSavingAbout: Boolean = false,
        val isUnfollowConfirmVisible: Boolean = false,
        val listSheet: ProfileListSheet = ProfileListSheet.NONE
    )

    private val localState = MutableStateFlow(ProfileUiLocalState())

    private data class SocialState(
        val isSocialLoading: Boolean = false,
        val socialFollowing: List<com.anisync.android.domain.SocialUser> = emptyList(),
        val socialFollowers: List<com.anisync.android.domain.SocialUser> = emptyList(),
        val socialMutuals: List<com.anisync.android.domain.SocialUser> = emptyList(),
        val socialThreads: List<com.anisync.android.domain.ForumThread> = emptyList(),
        val socialComments: List<com.anisync.android.domain.SocialThreadComment> = emptyList(),
        val socialErrorMessage: String? = null,
        val followingTotal: Int? = null,
        val followersTotal: Int? = null,
        val mutualsTotal: Int? = null,
        val fetchedSocial: Set<SocialList> = emptySet(),
        /** The last page loaded of each list, which page on their own. */
        val socialPages: Map<SocialList, Int> = emptyMap(),
        val followingHasNextPage: Boolean = false,
        val followersHasNextPage: Boolean = false,
        val mutualsHasNextPage: Boolean = false,
        val threadsHasNextPage: Boolean = false,
        val commentsHasNextPage: Boolean = false,
        val isSocialPaginating: Boolean = false,
        val followRequests: List<com.anisync.android.domain.SocialUser> = emptyList(),
        val followRequestsHasNextPage: Boolean = false,
        val hasFetchedFollowRequests: Boolean = false,
        val isFollowRequestsLoading: Boolean = false,
        val answeringFollowRequests: Set<Int> = emptySet()
    )

    private val socialState = MutableStateFlow(SocialState())

    private data class ReviewsState(
        val isReviewsLoading: Boolean = false,
        val reviews: List<com.anisync.android.domain.MediaReview> = emptyList(),
        val reviewsErrorMessage: String? = null,
        val hasFetchedReviews: Boolean = false,
        val reviewsPage: Int = 1,
        val reviewsHasNextPage: Boolean = false,
        val isReviewsPaginating: Boolean = false
    )

    private val reviewsState = MutableStateFlow(ReviewsState())

    private data class StatsState(
        val isStatsLoading: Boolean = false,
        val statsData: StatisticsUiModel? = null,
        val statsErrorMessage: String? = null,
        val statsRateLimited: Boolean = false,
        val hasFetchedStats: Boolean = false,
        val uncountedAnime: Int = 0,
        val uncountedManga: Int = 0
    )

    private val statsState = MutableStateFlow(StatsState())

    private data class MediaListState(
        val userAnimeList: List<LibraryEntry> = emptyList(),
        val animeStatusCounts: Map<LibraryStatus, Int> = emptyMap(),
        val isUserAnimeListLoading: Boolean = false,
        val hasFetchedAnimeList: Boolean = false,
        val lastAnimeListFetchAtMs: Long = 0L,
        val userMangaList: List<LibraryEntry> = emptyList(),
        val mangaStatusCounts: Map<LibraryStatus, Int> = emptyMap(),
        val isUserMangaListLoading: Boolean = false,
        val hasFetchedMangaList: Boolean = false,
        val lastMangaListFetchAtMs: Long = 0L,
        val animeListFailed: Boolean = false,
        val mangaListFailed: Boolean = false
    )

    private val mediaListState = MutableStateFlow(MediaListState())

    /**
     * Full favourite-anime list, loaded lazily when the Favorites tab opens. Null
     * until first fetch — the UI falls back to the page-1 preview the profile
     * itself carries. Keeping it out of the profile until populated means a normal
     * profile load/refresh never fans out across favourite pages.
     */
    private data class FavoritesState(
        // The favourite-anime list is paginated, so it's fetched lazily (all pages) when the tab
        // opens; the profile fetch only carries page 1. Manga/characters/staff show their page-1
        // overview directly (objective media fields only — no viewer-list enrichment).
        val fullAnime: List<LibraryEntry>? = null,
        val isAnimeLoading: Boolean = false,
        val animeFetched: Boolean = false,
        val kinds: Map<FavoriteKind, FavoriteKindItems> = emptyMap(),
        val loadingKinds: Set<FavoriteKind> = emptySet()
    )

    private val favoritesState = MutableStateFlow(FavoritesState())

    /**
     * Older activity pages loaded on demand as the user scrolls the Activity tab past
     * the initial batch the profile fetch carries. Starts empty with [hasNextPage] true
     * (optimistic — the profile fetch returns no activity pageInfo, so the first
     * load-more authoritatively sets it). [loadMoreActivities] appends pages; the
     * uiState combine merges them into the profile feed (deduped, newest-first).
     */
    private data class ActivityPaginationState(
        val appended: List<com.anisync.android.domain.UserActivity> = emptyList(),
        val page: Int = 1,
        val hasNextPage: Boolean = true,
        val isPaginating: Boolean = false,
        // Which profile filter this stream is paging. Pagination is server-side per type, so a
        // filter change re-seeds a fresh stream (see [seedActivityPagination]).
        val filter: ProfileActivityFilter = ProfileActivityFilter.ALL
    )

    private val activityPaginationState = MutableStateFlow(ActivityPaginationState())

    /** The Status and Messages pages, fetched when their filter first opens. */
    private val extraActivities = MutableStateFlow(ProfileExtraActivities())

    // Overlay for optimistic activity subscription toggles: activityId -> isSubscribed
    private val activitySubscriptionOverrides = MutableStateFlow<Map<Int, Boolean>>(emptyMap())

    // Overlay for optimistic activity like toggles: activityId -> (isLiked, likeCount).
    private val activityLikeOverrides =
        MutableStateFlow<Map<Int, Pair<Boolean, Int>>>(emptyMap())

    // Coalesces rapid like taps into a single network toggle. Each tap flips the
    // optimistic override instantly; only the settled state is sent, so a
    // like→unlike→like burst hits the network at most once (or not at all).
    private val activityLikeCoalescer =
        com.anisync.android.presentation.util.MutationCoalescer<Int, Boolean>(viewModelScope) { activityId, _ ->
            when (val result = activityRepository.toggleActivityLike(activityId)) {
                is Result.Success -> {
                    val server = result.data
                    activityLikeOverrides.update { it + (activityId to (server.isLiked to server.likeCount)) }
                    true
                }
                is Result.Error -> {
                    activityLikeOverrides.update { it - activityId }
                    toastManager.showResultError(result)
                    false
                }
            }
        }

    // Optimistically-deleted activity ids hidden from the UI until confirmed.
    private val deletedActivityIds = MutableStateFlow<Set<Int>>(emptySet())

    // Text of activities edited here, as AniList saved it: activityId -> saved copy.
    private val editedActivities =
        MutableStateFlow<Map<Int, com.anisync.android.domain.UserActivity>>(emptyMap())

    private val viewerIdFlow = MutableStateFlow<Int?>(null)

    private val linkTab: String? = savedStateHandle.get<String>("tab")
    private val linkSection: String? = savedStateHandle.get<String>("section")

    private val linkedUsername: String? = savedStateHandle.get<String>("username")
        ?.let(Uri::decode)
        ?.trim()
        ?.removePrefix("@")
        ?.takeIf { it.isNotBlank() }

    /** Your own name, from a link or a tap, opens your own profile with a way back. */
    val showsViewer: Boolean =
        linkedUsername != null && linkedUsername.equals(accountManager.activeAccount.value?.name, ignoreCase = true)

    private val targetUsername: String? = linkedUsername.takeUnless { showsViewer }

    private fun ownerId(): Int = accountStore.activeOwnerId()
    private val profileKey = targetUsername?.lowercase().orEmpty()

    /** The profile as it was last drawn, so opening it again draws it on the first frame. */
    private val rememberedProfile = recentPages.profiles.get(ownerId(), profileKey)
    // Payload `forceNetwork` controls Apollo fetch policy for the target-profile
    // path (other users). `false` is used by the cold-open auto-refresh so the
    // normalized cache renders instantly; `true` is used by pull-to-refresh.
    private val targetRefreshSignal = MutableSharedFlow<Boolean>(replay = 0, extraBufferCapacity = 1)

    /**
     * Last successfully-loaded target profile. Lets a refresh (e.g. the ON_RESUME
     * re-fetch) skip the Loading skeleton, so the content stays mounted and the
     * scroll position / selected tab survive re-entry instead of being reset.
     */
    private var lastLoadedTargetProfile: UserProfile? = rememberedProfile

    /** Whether a load of the target profile is in flight, so nothing cancels it to start the same one over. */
    @Volatile
    private var targetLoading = false

    /**
     * Own-profile load failure, set only once the retries below are spent and Room still holds
     * nothing for the active account. The observed profile flow can only emit null in that state,
     * so without this the screen would sit on a spinner with no way out (#115).
     */
    private val ownProfileFailed = MutableStateFlow(false)

    /** Whether Room currently holds a profile for the active account. Read by [loadOwnProfile]. */
    @Volatile
    private var hasCachedOwnProfile = false

    private val profileState = if (targetUsername.isNullOrBlank()) {
        combine(getProfileUseCase(), ownProfileFailed) { profileResult, failed ->
            when {
                profileResult != null -> ProfileUiState(isLoading = false, profile = profileResult)
                failed -> ProfileUiState(isLoading = false)
                else -> ProfileUiState(isLoading = true)
            }
        }
            // Keep the cached account name/avatar (account switcher + AniList settings) in sync with
            // the freshly-loaded own profile, so a picture changed on AniList shows up here too.
            .onEach { state ->
                hasCachedOwnProfile = state.profile != null
                state.profile?.let {
                    accountManager.updateActiveDetails(it.name, it.avatarUrl)
                    recentPages.profiles.put(ownerId(), profileKey, it)
                }
            }
            .onStart {
                emit(
                    rememberedProfile?.let { ProfileUiState(isLoading = false, profile = it) }
                        ?: ProfileUiState(isLoading = true)
                )
            }
            .catch { e -> emit(ProfileUiState(isLoading = false, errorMessage = e.message ?: "Unknown error")) }
    } else {
        targetRefreshSignal
            .onStart { emit(false) }
            .flatMapLatest { forceNetwork ->
                kotlinx.coroutines.flow.flow {
                    // Skeleton only on the first load. A refresh leaves the page as it is, saved copy
                    // notice included, so ProfileContent stays mounted and scroll and tab survive.
                    if (lastLoadedTargetProfile == null) emit(ProfileUiState(isLoading = true))
                    // A rate limit on the first visit keeps the loader up and asks again once it is over.
                    targetLoading = true
                    val fetched = try {
                        kotlinx.coroutines.withContext(requestSource("profile.open")) {
                            retryAfterRateLimit(shouldWait = { lastLoadedTargetProfile == null }) {
                                profileRepository.fetchUserProfile(targetUsername, forceNetwork)
                            }
                        }
                    } finally {
                        targetLoading = false
                    }
                    when (val result = fetched) {
                        is Result.Success -> {
                            lastLoadedTargetProfile = result.data.profile
                            recentPages.profiles.put(ownerId(), profileKey, result.data.profile)
                            localState.update { it.copy(activitiesFailed = result.data.activitiesFailed) }
                            emit(ProfileUiState(isLoading = false, profile = result.data.profile))
                        }
                        is Result.Error -> {
                            val cached = lastLoadedTargetProfile
                            val offline = result.exception is com.anisync.android.data.util.ApiError.Offline
                            if (cached != null) {
                                // Refresh failed but the profile is already on screen — keep it.
                                emit(ProfileUiState(isLoading = false, profile = cached, isShowingSavedCopy = offline))
                            } else if (result.code == 404 || result.message.contains("not found", ignoreCase = true)) {
                                // AniList answers 404 for a private account as well as a missing one.
                                emit(ProfileUiState(isLoading = false, loadFailure = ProfileLoadFailure.UNAVAILABLE))
                            } else if (offline) {
                                emit(ProfileUiState(isLoading = false, loadFailure = ProfileLoadFailure.NEVER_SAVED))
                            } else {
                                emit(ProfileUiState(isLoading = false, errorMessage = result.message))
                            }
                        }
                    }
                }
            }
            .onStart { lastLoadedTargetProfile?.let { emit(ProfileUiState(isLoading = false, profile = it)) } }
    }

    private val _scrollToTopRequest = MutableStateFlow(0L)

    /** Bumped when the Profile tab is reselected, asking the page to scroll back to the top. */
    val scrollToTopRequest: StateFlow<Long> = _scrollToTopRequest.asStateFlow()

    private val _dockRequest = MutableStateFlow(0L)

    /** Bumped when a recap asks for Statistics, so the page opens docked as a tab pick does. */
    val dockRequest: StateFlow<Long> = _dockRequest.asStateFlow()

    init {
        tabReselectBus.observeTab(
            tab = MainTab.PROFILE,
            scope = viewModelScope,
            onScrollToTop = { _scrollToTopRequest.update { current -> current + 1 } }
        )
    }

    private val adultActivityOptions =
        combine(appSettings.showAdultContent, appSettings.othersAdultActivity, ::Pair)

    private val recapProgress = MutableStateFlow<com.anisync.android.presentation.recap.RecapProgress?>(null)
    private val recapYear = MutableStateFlow<com.anisync.android.presentation.recap.RecapRunningYear?>(null)
    private val recapBuild = MutableStateFlow<com.anisync.android.presentation.recap.RecapBuild?>(null)
    private var recapsLoaded = false

    /** Recaps belong to the viewer, so another member's profile never shows any. */
    private val recapsState: kotlinx.coroutines.flow.Flow<com.anisync.android.presentation.recap.RecapsUiModel> =
        if (targetUsername.isNullOrBlank()) {
            combine(recapEntries.entries(), recapProgress, recapYear, recapBuild) { entries, progress, year, build ->
                com.anisync.android.presentation.recap.RecapsUiModel(entries, progress, year, build = build.takeIf { entries.isEmpty() })
            }.catch { e ->
                // A recap row Room cannot read must not take the whole profile down with it.
                android.util.Log.w("ProfileViewModel", "Recaps could not be read", e)
                emit(com.anisync.android.presentation.recap.RecapsUiModel())
            }
        } else {
            kotlinx.coroutines.flow.flowOf(com.anisync.android.presentation.recap.RecapsUiModel())
        }

    private val listTools = MutableStateFlow(ProfileListTools())

    private val viewerLibrary: StateFlow<Map<Int, LibraryEntry>> =
        if (targetUsername.isNullOrBlank()) {
            MutableStateFlow(emptyMap())
        } else {
            accountManager.activeAccount
                .map { it?.name }
                .distinctUntilChanged()
                .flatMapLatest { name ->
                    if (name.isNullOrBlank()) {
                        flowOf(emptyMap())
                    } else {
                        // Room re-runs both queries on any library write, the unchanged type included.
                        combine(
                            libraryRepository.observeLibrary(name, MediaType.ANIME).distinctUntilChanged(),
                            libraryRepository.observeLibrary(name, MediaType.MANGA).distinctUntilChanged()
                        ) { anime, manga -> (anime + manga).associateBy { it.mediaId } }
                    }
                }
                .catch { emit(emptyMap()) }
                .flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
        }

    private data class ListSlice(
        val tab: ProfileTab,
        val animeStatus: LibraryStatus?,
        val mangaStatus: LibraryStatus?,
        val compareType: MediaType
    )

    /** The owner's lists with what is worked out from them, in one emission so the two never disagree. */
    private class ListSnapshot(val lists: MediaListState, val derived: ProfileListsDerived)

    private val listDeriver = ProfileListDeriver(comparesWithViewer = !targetUsername.isNullOrBlank())

    private val listSnapshot = combine(
        mediaListState,
        localState.map { ListSlice(it.selectedTab, it.selectedAnimeStatus, it.selectedMangaStatus, it.compareType) }.distinctUntilChanged(),
        listTools,
        viewerLibrary,
        combine(appSettings.titleLanguage, appSettings.userScoreFormat, ::Pair)
    ) { lists, slice, tools, viewer, (language, yourFormat) ->
        ListSnapshot(
            lists = lists,
            derived = listDeriver.derive(
                anime = lists.userAnimeList,
                manga = lists.userMangaList,
                tab = slice.tab,
                animeStatus = slice.animeStatus,
                mangaStatus = slice.mangaStatus,
                compareType = slice.compareType,
                tools = tools,
                viewer = viewer,
                language = language,
                yourFormat = yourFormat
            )
        )
    }.flowOn(Dispatchers.Default)

    private class ListParts(
        val tools: ProfileListTools,
        val snapshot: ListSnapshot,
        val viewer: Map<Int, LibraryEntry>,
        val viewerScoreFormat: com.anisync.android.domain.ScoreFormat,
        val titleLanguage: com.anisync.android.data.TitleLanguage,
    )

    private val listParts = combine(
        listTools,
        listSnapshot,
        viewerLibrary,
        appSettings.userScoreFormat,
        appSettings.titleLanguage,
        ::ListParts,
    )

    /** The tabs' own states, below the header. */
    private class Sections(
        val social: SocialState,
        val reviews: ReviewsState,
        val stats: StatsState,
    )

    /** Edits made here, laid over AniList's activity feed until the server agrees. */
    private class FeedOverlays(
        val subscriptions: Map<Int, Boolean>,
        val likes: Map<Int, Pair<Boolean, Int>>,
        val deleted: Set<Int>,
        val edited: Map<Int, com.anisync.android.domain.UserActivity>,
        val appended: List<com.anisync.android.domain.UserActivity>,
    )

    /** What depends on who is looking rather than on whose profile it is. */
    private class ViewerParts(
        val viewerId: Int?,
        val unreadCount: Int,
        val recaps: com.anisync.android.presentation.recap.RecapsUiModel,
        val avatarUrl: String?,
    )

    private val sections = combine(socialState, reviewsState, statsState, ::Sections)

    private val sectionsAndLists = combine(sections, listParts, ::Pair)

    /** Older pages and the filters' own pages, which join the profile's feed the same way. */
    private val laterActivities = combine(
        activityPaginationState.map { it.appended }.distinctUntilChanged { old, new -> old === new },
        extraActivities.map { it.activities }.distinctUntilChanged { old, new -> old === new },
    ) { appended, extra -> if (extra.isEmpty()) appended else appended + extra }

    private val feedOverlays = combine(
        activitySubscriptionOverrides,
        activityLikeOverrides,
        deletedActivityIds,
        editedActivities,
        laterActivities,
        ::FeedOverlays,
    )

    /**
     * The profile as it shows: older activity pages folded in, edits made here laid over, other
     * people's 18+ updates dropped and the full favourites swapped in. Only these inputs rework it,
     * so a keystroke in the list search or a tab switch leaves the activities alone.
     */
    private val shownProfile = combine(
        profileState,
        feedOverlays,
        adultActivityOptions,
        viewerIdFlow,
        favoritesState,
    ) { remote, overlays, (showAdultContent, showOthersAdultActivity), viewerId, favoritesOverlay ->
        val subOverrides = overlays.subscriptions
        val likeOverrides = overlays.likes
        val deletedIds = overlays.deleted
        val edited = overlays.edited

        // Fold lazily-loaded older activity pages into the profile's initial feed
        // (deduped, newest-first) before overlays apply, so a like/subscribe/delete
        // also patches an appended item. No-op until the user paginates.
        val mergedRemote = if (remote.profile != null && overlays.appended.isNotEmpty()) {
            val p = remote.profile
            val merged = (p.activities + overlays.appended)
                .distinctBy { it.id }
                .sortedWith(
                    compareByDescending<com.anisync.android.domain.UserActivity> { it.isPinned }
                        .thenByDescending { it.timestamp }
                )
            remote.copy(profile = p.copy(activities = merged))
        } else {
            remote
        }

        val needsOverlay = mergedRemote.profile != null &&
            (subOverrides.isNotEmpty() || likeOverrides.isNotEmpty() || deletedIds.isNotEmpty() ||
                edited.isNotEmpty())
        val remoteWithOverrides = if (!needsOverlay) {
            mergedRemote
        } else {
            val profile = mergedRemote.profile!!
            val patched = profile.activities
                .asSequence()
                .filterNot { deletedIds.contains(it.id) }
                .map { a ->
                    var next = a
                    edited[a.id]?.let { e -> next = next.copy(text = e.text, bodyMarkdown = e.bodyMarkdown) }
                    subOverrides[a.id]?.let { sub -> next = next.copy(isSubscribed = sub) }
                    likeOverrides[a.id]?.let { (liked, count) ->
                        next = next.copy(isLiked = liked, likeCount = count)
                    }
                    next
                }
                .toList()
            mergedRemote.copy(profile = profile.copy(activities = patched))
        }

        // AniList leaves the 18+ activity options to each app, so other people's 18+ list updates
        // are dropped here, where a change to the setting applies without a refetch.
        val visible = remoteWithOverrides.profile?.let { p ->
            remoteWithOverrides.copy(
                profile = p.copy(
                    activities = p.activities.filterAdultActivities(
                        showAdultContent = showAdultContent,
                        showOthersAdultActivity = showOthersAdultActivity,
                        viewerId = viewerId,
                    )
                )
            )
        } ?: remoteWithOverrides

        // Swap in the lazily-loaded full favourite-anime list once available; until then the page-1
        // preview carried by the profile fetch stands.
        visible.profile
            ?.takeIf { favoritesOverlay.fullAnime != null || favoritesOverlay.kinds.isNotEmpty() }
            ?.let { p ->
                val kinds = favoritesOverlay.kinds
                visible.copy(
                    profile = p.copy(
                        favoriteAnime = favoritesOverlay.fullAnime ?: p.favoriteAnime,
                        favoriteMangaOverview = kinds[FavoriteKind.MANGA]?.manga ?: p.favoriteMangaOverview,
                        favoriteCharactersOverview = kinds[FavoriteKind.CHARACTERS]?.characters ?: p.favoriteCharactersOverview,
                        favoriteStaffOverview = kinds[FavoriteKind.STAFF]?.staff ?: p.favoriteStaffOverview,
                        favoriteStudiosOverview = kinds[FavoriteKind.STUDIOS]?.studios ?: p.favoriteStudiosOverview
                    )
                )
            } ?: visible
    }

    private val viewerParts = combine(
        viewerIdFlow,
        notificationBadgeStore.unreadCount,
        recapsState,
        accountManager.activeAccount.map { it?.avatarUrl }.distinctUntilChanged(),
        ::ViewerParts
    )

    private val activityStreams = combine(activityPaginationState, extraActivities, ::Pair)

    val uiState: StateFlow<ProfileUiState> = combine(
        shownProfile,
        localState,
        sectionsAndLists,
        activityStreams,
        viewerParts,
    ) { shown, local, partsAndLists, (pagination, extra), viewer ->
        val (parts, lists) = partsAndLists
        val social = parts.social
        val reviews = parts.reviews
        val stats = parts.stats
        val mediaLists = lists.snapshot.lists
        val derived = lists.snapshot.derived

        shown.copy(
            isRefreshing = local.isRefreshing,
            dataFetchedAt = local.dataFetchedAt,
            isFollowingUser = local.isFollowingUser,
            isFollowerOfViewer = local.isFollowerOfViewer,
            isFollowLoading = local.isFollowLoading,
            isFollowRequested = local.isFollowRequested,
            takesFollowRequests = local.takesFollowRequests,
            isCancelRequestConfirmVisible = local.isCancelRequestConfirmVisible,
            selectedTab = local.selectedTab,
            lastListTab = local.lastListTab,
            selectedActivityFilter = local.selectedActivityFilter,
            selectedFavoritesFilter = local.selectedFavoritesFilter,
            selectedAnimeStatus = local.selectedAnimeStatus,
            selectedMangaStatus = local.selectedMangaStatus,
            selectedSocialTab = local.selectedSocialTab,
            peopleOrder = local.peopleOrder,
            isStatusComposerVisible = local.isStatusComposerVisible,
            compareType = local.compareType,
            compareExpanded = local.compareExpanded,
            isPostingStatus = local.isPostingStatus,
            selectedStatsType = local.selectedStatsType,
            selectedStatsView = local.selectedStatsView,
            genreSort = local.genreSort,
            peopleSorts = local.peopleSorts,
            peopleExpanded = local.peopleExpanded,
            peopleFetched = local.peopleFetched,
            isEditProfileDialogVisible = local.isEditProfileDialogVisible,
            isBiographySheetVisible = local.isBiographySheetVisible,
            isActivityFailed = local.activitiesFailed,
            targetName = targetUsername,
            selectedReview = local.selectedReview,
            isMessageComposerVisible = local.isMessageComposerVisible,
            isSendingMessage = local.isSendingMessage,
            messageSendError = local.messageSendError,
            messageSentEvent = local.messageSentEvent,
            editingActivity = local.editingActivity,
            isSavingActivityEdit = local.isSavingActivityEdit,
            followerToRemove = local.followerToRemove,
            isSavingAbout = local.isSavingAbout,
            isUnfollowConfirmVisible = local.isUnfollowConfirmVisible,
            listSheet = local.listSheet,
            listTools = lists.tools,
            listResults = derived.results,
            listSettling = local.selectedTab.isList && derived.resultsTab != local.selectedTab,
            comparison = derived.comparison,
            watching = derived.watching,
            viewerEntries = lists.viewer,
            viewerScoreFormat = lists.viewerScoreFormat,
            titleLanguage = lists.titleLanguage,
            isAnimeListFailed = mediaLists.animeListFailed,
            isMangaListFailed = mediaLists.mangaListFailed,
            socialFollowing = social.socialFollowing,
            socialFollowers = social.socialFollowers,
            socialMutuals = social.socialMutuals,
            socialThreads = social.socialThreads,
            socialComments = social.socialComments,
            isSocialLoading = social.isSocialLoading,
            socialErrorMessage = social.socialErrorMessage,
            followingTotal = social.followingTotal,
            followersTotal = social.followersTotal,
            mutualsTotal = social.mutualsTotal,
            followingHasNextPage = social.followingHasNextPage,
            followersHasNextPage = social.followersHasNextPage,
            mutualsHasNextPage = social.mutualsHasNextPage,
            threadsHasNextPage = social.threadsHasNextPage,
            commentsHasNextPage = social.commentsHasNextPage,
            isSocialPaginating = social.isSocialPaginating,
            followRequests = social.followRequests,
            followRequestsHasNextPage = social.followRequestsHasNextPage,
            isFollowRequestsLoading = social.isFollowRequestsLoading,
            answeringFollowRequests = social.answeringFollowRequests,
            reviews = reviews.reviews,
            isReviewsLoading = reviews.isReviewsLoading,
            reviewsErrorMessage = reviews.reviewsErrorMessage,
            reviewsHasNextPage = reviews.reviewsHasNextPage,
            isReviewsPaginating = reviews.isReviewsPaginating,
            statsData = stats.statsData,
            uncountedAnime = stats.uncountedAnime,
            uncountedManga = stats.uncountedManga,
            isStatsLoading = stats.isStatsLoading,
            statsErrorMessage = stats.statsErrorMessage,
            statsRateLimited = stats.statsRateLimited,
            userAnimeList = mediaLists.userAnimeList,
            animeStatusCounts = mediaLists.animeStatusCounts,
            isUserAnimeListLoading = mediaLists.isUserAnimeListLoading,
            userMangaList = mediaLists.userMangaList,
            mangaStatusCounts = mediaLists.mangaStatusCounts,
            isUserMangaListLoading = mediaLists.isUserMangaListLoading,
            viewerId = viewer.viewerId,
            unreadNotificationCount = viewer.unreadCount,
            recaps = viewer.recaps,
            viewerAvatarUrl = viewer.avatarUrl,
            activitiesHasNextPage = pagination.hasNextPage,
            isActivitiesPaginating = pagination.isPaginating,
            isActivityKindLoading = local.selectedActivityFilter in extra.loading,
            isActivityKindFailed = local.selectedActivityFilter in extra.failed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Lazily,
        initialValue = ProfileUiState(
            isLoading = rememberedProfile == null,
            profile = rememberedProfile,
            targetName = targetUsername,
            titleLanguage = appSettings.titleLanguage.value
        )
    )

    init {
        observeTargetProfileForFollowState()
        openLinkedTab()
        // The line under the header says how old the shown profile is. A load records its time before
        // the profile arrives, and the version moves for one that finished without this screen asking.
        combine(freshness.version, uiState.map { it.profile?.id }.distinctUntilChanged()) { _, id -> id }
            .onEach { id ->
                val fetchedAt = id?.let { freshness.fetchedAt(FreshnessKey.profile(it)) }
                localState.update { if (it.dataFetchedAt == fetchedAt) it else it.copy(dataFetchedAt = fetchedAt) }
            }
            .launchIn(viewModelScope)
        loadPeopleCounts(refresh = false)
        // Overview shows what they are watching and, on someone else's profile, how their list
        // compares, so the anime list loads with the profile. The latest review is asked for when
        // the Overview reaches its card (LoadOverviewReviews), it is the last block on a phone.
        viewModelScope.launch {
            uiState.first { it.profile != null }
            fetchUserAnimeList()
        }

        if (targetUsername.isNullOrBlank()) {
            // A recap story's last page asks for Statistics through the launcher.
            viewModelScope.launch {
                statsLauncher.pending.collect { pending ->
                    if (!pending) return@collect
                    statsLauncher.consume()
                    localState.update { it.copy(selectedTab = ProfileTab.STATS, selectedStatsView = StatsView.OVERVIEW) }
                    _dockRequest.update { it + 1 }
                    if (!statsState.value.hasFetchedStats) fetchStats()
                    loadRecaps(refresh = false)
                }
            }
            // The month in progress and the year so far come from what the first build stores. A failed
            // build waits for Retry instead of looping, and one this screen never saw running stays hidden.
            viewModelScope.launch {
                var wasRunning = false
                recapEntries.firstBuild().collect { build ->
                    recapBuild.value = build.takeUnless { it == com.anisync.android.presentation.recap.RecapBuild.Failed && !wasRunning }
                    if (wasRunning && build == null) loadRecaps(refresh = false, force = true)
                    wasRunning = build is com.anisync.android.presentation.recap.RecapBuild.Running
                }
            }
        }

        viewModelScope.launch {
            viewerIdFlow.value = activityRepository.getViewerId()
        }

        // The cached profile paints first, the Apollo cache for another user and Room for your own.
        // One older than its lifetime is then loaded from the network once, which is what keeps a
        // revisited profile from looking inactive (#88). One inside its lifetime is left alone.
        viewModelScope.launch {
            delay(500)
            val profileId = uiState.first { it.profile != null }.profile?.id ?: return@launch
            // Queue behind a load already on its way. Cancelling it would still be paid for.
            while (refreshMutex.isLocked || targetLoading) delay(250)
            if (!freshness.isFresh(FreshnessKey.profile(profileId), Lifetimes.PROFILE)) {
                refresh(forceNetwork = true, revalidating = true)
            }
        }
    }

    /** AniList keeps this profile's lists, activity and people from the viewer, so none is asked for. */
    private fun profileIsLocked(): Boolean = uiState.value.profile?.isLocked == true

    /** Pulls the current `Viewer.unreadNotificationCount`; called on screen resume. */
    fun refreshNotificationBadge() {
        if (!targetUsername.isNullOrBlank()) return
        viewModelScope.launch { notificationBadgeStore.refresh() }
    }

    fun onAction(action: ProfileAction) {
        when (action) {
            is ProfileAction.Refresh -> refresh(forceNetwork = action.forceNetwork)
            ProfileAction.PullRefresh -> {
                // A profile that just came back whole has nothing newer, and a pull asks for all of it again.
                val id = uiState.value.profile?.id
                if (id == null || !freshness.isFresh(FreshnessKey.profile(id), Lifetimes.PULL_COOLDOWN)) {
                    refresh(forceNetwork = true)
                }
            }
            ProfileAction.RetryStats -> fetchStats(forceRefresh = true)
            ProfileAction.RetryRecaps -> loadRecaps(refresh = false, force = true)
            is ProfileAction.ToggleFollow -> when {
                localState.value.isFollowingUser -> localState.update { it.copy(isUnfollowConfirmVisible = true) }
                localState.value.isFollowRequested -> localState.update { it.copy(isCancelRequestConfirmVisible = true) }
                else -> toggleFollow()
            }
            ProfileAction.ConfirmCancelFollowRequest -> {
                localState.update { it.copy(isCancelRequestConfirmVisible = false) }
                cancelFollowRequest()
            }
            ProfileAction.DismissCancelFollowRequest ->
                localState.update { it.copy(isCancelRequestConfirmVisible = false) }
            ProfileAction.ConfirmUnfollow -> {
                localState.update { it.copy(isUnfollowConfirmVisible = false) }
                toggleFollow()
            }
            ProfileAction.DismissUnfollow -> localState.update { it.copy(isUnfollowConfirmVisible = false) }
            is ProfileAction.UpdateAbout -> updateAbout(action.about)
            is ProfileAction.SelectTab -> {
                localState.update {
                    it.copy(
                        selectedTab = action.tab,
                        pageReturnTab = if (action.tab.isPage && !it.selectedTab.isPage) it.selectedTab else it.pageReturnTab,
                        lastListTab = if (action.tab.isList) action.tab else it.lastListTab,
                        selectedSocialTab = socialTabFor(action.tab, it.selectedActivityFilter, it.selectedSocialTab)
                    )
                }
                if (action.tab == ProfileTab.STATS) loadRecaps(refresh = false)
                if (action.tab == ProfileTab.SOCIAL) {
                    fetchSocialData(lists = SocialList.PEOPLE)
                } else if (action.tab == ProfileTab.COMPARE) {
                    fetchListToCompare(localState.value.compareType)
                } else if (action.tab == ProfileTab.ACTIVITY) {
                    fetchActivityKind(localState.value.selectedActivityFilter)
                } else if ((action.tab == ProfileTab.STATS || action.tab == ProfileTab.OVERVIEW) &&
                    !statsState.value.hasFetchedStats
                ) {
                    // Overview shows the activity heatmap, which rides on the stats payload, so
                    // it warms the same cache the Stats tab reuses.
                    fetchStats()
                } else if (action.tab == ProfileTab.FAVORITES) {
                    if (!favoritesState.value.animeFetched) fetchFullFavoriteAnime()
                    localState.value.selectedFavoritesFilter.kind()?.let { fetchFavoritesOfKind(it) }
                } else if (action.tab == ProfileTab.ANIME &&
                    shouldRefreshAnimeList() &&
                    !mediaListState.value.isUserAnimeListLoading
                ) {
                    fetchUserAnimeList(forceRefresh = true)
                } else if (action.tab == ProfileTab.MANGA &&
                    shouldRefreshMangaList() &&
                    !mediaListState.value.isUserMangaListLoading
                ) {
                    fetchUserMangaList(forceRefresh = true)
                }
            }

            is ProfileAction.AddToPlanning -> addToPlanning(action.media)
            is ProfileAction.SelectPeopleOrder -> {
                localState.update { it.copy(peopleOrder = action.order) }
                fetchSocialData(forceRefresh = true, lists = SocialList.PEOPLE)
            }
            is ProfileAction.TogglePersonFollow -> togglePersonFollow(action.user)
            ProfileAction.ClosePage -> {
                val local = localState.value
                if (local.selectedTab.isPage) onAction(ProfileAction.SelectTab(local.pageReturnTab))
            }

            is ProfileAction.SelectStatsType -> {
                localState.update {
                    it.copy(selectedStatsType = action.type)
                }
            }

            is ProfileAction.SelectStatsView -> localState.update { it.copy(selectedStatsView = action.view) }

            is ProfileAction.SelectGenreSort -> localState.update { it.copy(genreSort = action.sort) }
            is ProfileAction.SelectPeopleSort -> {
                localState.update { it.copy(peopleSorts = it.peopleSorts + (action.list to action.sort)) }
                if (action.sort != PeopleSort.COUNT || action.list in localState.value.peopleExpanded) {
                    fetchPeople(action.list, action.sort)
                }
            }
            is ProfileAction.TogglePeopleExpanded -> {
                val expanding = action.list !in localState.value.peopleExpanded
                localState.update {
                    it.copy(peopleExpanded = if (expanding) it.peopleExpanded + action.list else it.peopleExpanded - action.list)
                }
                if (expanding) fetchPeople(action.list, localState.value.peopleSorts[action.list] ?: PeopleSort.COUNT)
            }

            is ProfileAction.SelectActivityFilter -> {
                if (localState.value.selectedActivityFilter != action.filter) {
                    localState.update {
                        it.copy(
                            selectedActivityFilter = action.filter,
                            selectedSocialTab = socialTabFor(it.selectedTab, action.filter, it.selectedSocialTab)
                        )
                    }
                    // Server-side per-type pagination: a new filter is a new stream, so drop
                    // the previous filter's appended pages and re-seed. Otherwise its
                    // hasNextPage/page counter would carry over and the footer loader would
                    // page the wrong (or an exhausted) stream.
                    if (action.filter.isFeed) seedActivityPagination(action.filter)
                }
                fetchActivityKind(action.filter)
            }

            is ProfileAction.SelectFavoritesFilter -> {
                localState.update {
                    it.copy(selectedFavoritesFilter = action.filter)
                }
                action.filter.kind()?.let { fetchFavoritesOfKind(it) }
            }

            is ProfileAction.SelectAnimeStatus -> {
                localState.update {
                    it.copy(selectedAnimeStatus = action.status)
                }
            }

            is ProfileAction.SelectMangaStatus -> {
                localState.update {
                    it.copy(selectedMangaStatus = action.status)
                }
            }

            is ProfileAction.SetListQuery -> listTools.update {
                val fresh = it.query.isBlank() || action.query.isBlank()
                it.copy(query = action.query, searchStatus = if (fresh) null else it.searchStatus)
            }
            is ProfileAction.SetListSearchStatus -> listTools.update { it.copy(searchStatus = action.status) }
            is ProfileAction.SetListSort -> listTools.update { it.copy(sort = action.sort, ascending = action.ascending) }
            is ProfileAction.SetListFilters -> listTools.update { it.copy(filters = action.filters) }
            ProfileAction.ClearListFilters -> listTools.update { it.copy(filters = ProfileListFilters()) }
            ProfileAction.ToggleListView -> listTools.update {
                it.copy(view = if (it.view == ProfileListView.LIST) ProfileListView.GRID else ProfileListView.LIST)
            }
            is ProfileAction.OpenListSheet -> localState.update { it.copy(listSheet = action.sheet) }
            ProfileAction.RetryList -> when (localState.value.selectedTab) {
                ProfileTab.MANGA -> fetchUserMangaList(forceRefresh = true)
                else -> fetchUserAnimeList(forceRefresh = true)
            }

            is ProfileAction.SelectSocialTab -> {
                localState.update {
                    it.copy(selectedSocialTab = action.tab)
                }
                if (action.tab == ProfileSocialTab.REQUESTS && !socialState.value.hasFetchedFollowRequests) {
                    fetchFollowRequests()
                }
            }
            is ProfileAction.AnswerFollowRequest -> answerFollowRequest(action.user, action.accept)

            is ProfileAction.SetEditProfileDialogVisible -> {
                localState.update {
                    it.copy(isEditProfileDialogVisible = action.visible)
                }
            }

            is ProfileAction.SetBiographySheetVisible -> {
                localState.update {
                    it.copy(isBiographySheetVisible = action.visible)
                }
            }

            is ProfileAction.SelectReview -> {
                localState.update {
                    it.copy(selectedReview = action.review)
                }
            }

            is ProfileAction.RateReview -> rateReview(action.reviewId, action.rating)

            is ProfileAction.ShowMessageComposer -> {
                localState.update {
                    it.copy(
                        isMessageComposerVisible = true,
                        messageSendError = null
                    )
                }
            }

            is ProfileAction.HideMessageComposer -> {
                localState.update {
                    it.copy(
                        isMessageComposerVisible = false,
                        messageSendError = null
                    )
                }
            }

            is ProfileAction.SendMessage -> sendMessage(action.text, action.isPrivate)

            is ProfileAction.ConsumeMessageSentEvent -> {
                localState.update { it.copy(messageSentEvent = null) }
            }

            is ProfileAction.LoadMoreActivities -> loadMoreActivities()
            is ProfileAction.LoadMoreSocial -> loadMoreSocial()
            is ProfileAction.AskToRemoveFollower ->
                localState.update { it.copy(followerToRemove = action.follower) }
            is ProfileAction.DismissRemoveFollower ->
                localState.update { it.copy(followerToRemove = null) }
            is ProfileAction.ConfirmRemoveFollower -> removeFollower()
            is ProfileAction.LoadMoreReviews -> loadMoreReviews()
            is ProfileAction.ToggleActivitySubscription -> toggleActivitySubscription(action.activityId)
            is ProfileAction.ToggleActivityLike -> toggleActivityLike(action.activityId)
            is ProfileAction.DeleteActivity -> deleteActivity(action.activityId)
            is ProfileAction.EditActivity -> openActivityEdit(action.activityId)
            is ProfileAction.DismissActivityEdit -> {
                if (!localState.value.isSavingActivityEdit) {
                    localState.update { it.copy(editingActivity = null) }
                }
            }
            is ProfileAction.SubmitActivityEdit -> submitActivityEdit(action.text)
            is ProfileAction.SetStatusComposerVisible ->
                localState.update { it.copy(isStatusComposerVisible = action.visible) }
            is ProfileAction.PostStatus -> postStatus(action.text)
            ProfileAction.ConfirmPrivatePost -> confirmPrivatePost()
            ProfileAction.DismissPrivatePost -> privateGate.dismiss()
            ProfileAction.RetrySocial -> fetchSocialData(forceRefresh = true, lists = visibleSocialLists())
            is ProfileAction.ExpandCompareSection ->
                localState.update { it.copy(compareExpanded = it.compareExpanded + action.key) }
            ProfileAction.RetryReviews -> fetchReviews(forceRefresh = true)
            // A failed first ask is not repeated by scrolling back to the card, the Reviews filter has Retry.
            ProfileAction.LoadOverviewReviews -> if (reviewsState.value.reviewsErrorMessage == null) fetchReviews()
            ProfileAction.RetryActivities ->
                fetchExtraActivities(localState.value.selectedActivityFilter, forceRefresh = true)
            is ProfileAction.SelectCompareType -> {
                localState.update { it.copy(compareType = action.type) }
                fetchListToCompare(action.type)
            }
            is ProfileAction.ConsumeActivitySnackbar -> Unit
        }
    }

    private fun openActivityEdit(activityId: Int) {
        val target = uiState.value.profile?.activities?.firstOrNull { it.id == activityId } ?: return
        localState.update { it.copy(editingActivity = target) }
    }

    private fun fetchListToCompare(type: MediaType) {
        if (profileIsLocked()) return
        if (type == MediaType.MANGA) fetchUserMangaList() else fetchUserAnimeList()
    }

    private fun postStatus(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || localState.value.isPostingStatus) return
        localState.update { it.copy(isPostingStatus = true) }
        viewModelScope.launch {
            if (privateGate.admits(trimmed)) {
                saveStatus(trimmed)
            } else {
                localState.update { it.copy(isPostingStatus = false) }
            }
        }
    }

    private fun confirmPrivatePost() {
        val text = privateGate.confirm() ?: return
        localState.update { it.copy(isPostingStatus = true) }
        viewModelScope.launch { saveStatus(text) }
    }

    private suspend fun saveStatus(text: String) {
        when (val result = activityRepository.saveTextActivity(text)) {
            is Result.Success -> {
                toastManager.showToast(ToastType.SUCCESS, R.string.status_posted)
                localState.update { it.copy(isPostingStatus = false, isStatusComposerVisible = false) }
                activityPaginationState.update { it.copy(appended = listOf(result.data) + it.appended) }
            }
            is Result.Error -> {
                localState.update { it.copy(isPostingStatus = false) }
                toastManager.showResultError(result)
            }
        }
    }

    private fun submitActivityEdit(text: String) {
        val target = localState.value.editingActivity ?: return
        if (localState.value.isSavingActivityEdit) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        localState.update { it.copy(isSavingActivityEdit = true) }
        viewModelScope.launch {
            val result = when (target.type) {
                com.anisync.android.domain.ActivityType.TEXT ->
                    activityRepository.saveTextActivity(trimmed, id = target.id)
                com.anisync.android.domain.ActivityType.MESSAGE -> {
                    val recipientId = target.recipientId
                    if (recipientId == null) {
                        Result.Error(AppLocale.wrap(context).getString(R.string.missing_recipient))
                    } else {
                        activityRepository.saveMessageActivity(
                            id = target.id,
                            recipientId = recipientId,
                            message = trimmed,
                            isPrivate = target.isPrivate
                        )
                    }
                }
                else -> Result.Error(AppLocale.wrap(context).getString(R.string.cannot_edit_activity_type))
            }
            when (result) {
                is Result.Success -> {
                    toastManager.showToast(ToastType.SUCCESS, R.string.activity_updated)
                    localState.update {
                        it.copy(isSavingActivityEdit = false, editingActivity = null)
                    }
                    // Patched in place. A refresh for it cut the activity list back to its first
                    // batch, and the edited activity went with it when it sat further down.
                    editedActivities.update { it + (result.data.id to result.data) }
                }
                is Result.Error -> {
                    localState.update { it.copy(isSavingActivityEdit = false) }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    private fun toggleActivityLike(activityId: Int) {
        val current = uiState.value.profile?.activities?.firstOrNull { it.id == activityId } ?: return
        val wasLiked = current.isLiked
        // Baseline = server-side liked state (recorded once); each tap flips the
        // optimistic override and the coalescer sends only the settled result.
        activityLikeCoalescer.seed(activityId, wasLiked)
        val nextLiked = !wasLiked
        val nextCount = (current.likeCount + if (wasLiked) -1 else 1).coerceAtLeast(0)
        activityLikeOverrides.update { it + (activityId to (nextLiked to nextCount)) }
        activityLikeCoalescer.submit(activityId, nextLiked)
    }

    private fun deleteActivity(activityId: Int) {
        if (deletedActivityIds.value.contains(activityId)) return
        deletedActivityIds.update { it + activityId }

        viewModelScope.launch {
            when (val result = activityRepository.deleteActivity(activityId)) {
                is Result.Success -> {
                    toastManager.showToast(ToastType.SUCCESS, R.string.activity_deleted)
                }
                is Result.Error -> {
                    deletedActivityIds.update { it - activityId }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    private fun toggleActivitySubscription(activityId: Int) {
        val current = uiState.value.profile?.activities?.firstOrNull { it.id == activityId } ?: return
        val next = !current.isSubscribed
        activitySubscriptionOverrides.update { it + (activityId to next) }
        viewModelScope.launch {
            when (activityRepository.toggleSubscription(activityId, next)) {
                is Result.Success -> Unit
                is Result.Error -> {
                    activitySubscriptionOverrides.update { it + (activityId to current.isSubscribed) }
                }
            }
        }
    }

    private fun sendMessage(text: String, isPrivate: Boolean) {
        val recipientId = uiState.value.profile?.id ?: return
        viewModelScope.launch {
            localState.update {
                it.copy(isSendingMessage = true, messageSendError = null)
            }
            when (val result = profileRepository.sendMessageActivity(
                recipientId = recipientId,
                message = text,
                isPrivate = isPrivate
            )) {
                is Result.Success -> {
                    localState.update {
                        it.copy(
                            isSendingMessage = false,
                            isMessageComposerVisible = false,
                            messageSendError = null,
                            messageSentEvent = System.currentTimeMillis()
                        )
                    }
                    toastManager.showToast(ToastType.SUCCESS, R.string.message_sent)
                }
                is Result.Error -> {
                    localState.update {
                        it.copy(
                            isSendingMessage = false,
                            messageSendError = result.message
                        )
                    }
                }
            }
        }
    }

    /**
     * The month in progress and the running year for the viewer's own Statistics, and the first
     * build when nothing is stored yet. Loaded once when Statistics opens, again on a pull.
     */
    private fun loadRecaps(refresh: Boolean, force: Boolean = false) {
        if (!targetUsername.isNullOrBlank()) return
        if (recapsLoaded && !refresh && !force) return
        recapsLoaded = true
        viewModelScope.launch {
            // The first build stores the month and the year too, building them here would fetch them twice.
            if (recapEntries.buildIfEmpty()) return@launch
            launch { recapEntries.prefetchSongs() }
            recapProgress.value = recapEntries.inProgress(refresh)
            recapYear.value = recapEntries.runningYear(refresh)
        }
    }

    /**
     * @param revalidating the open found the profile older than its lifetime. Only the profile and its
     *   feed are loaded again: the soft refresh that opened the screen has loaded the open tab already,
     *   and the follow state and the People lists have been asked for once.
     */
    /**
     * The follower and following totals for the header. Opening the page keeps a total a list page
     * already brought and takes what is remembered, a pull asks again and shows the answer.
     */
    private fun loadPeopleCounts(refresh: Boolean) {
        viewModelScope.launch(requestSource("profile.counts")) {
            val profile = uiState.first { it.profile != null }.profile ?: return@launch
            if (profile.isLocked) return@launch
            val result = profileRepository.getPeopleCounts(profile.id, refresh)
            if (result is Result.Success) {
                val (following, followers) = result.data
                socialState.update {
                    if (refresh) {
                        it.copy(
                            followingTotal = following ?: it.followingTotal,
                            followersTotal = followers ?: it.followersTotal
                        )
                    } else {
                        it.copy(
                            followingTotal = it.followingTotal ?: following,
                            followersTotal = it.followersTotal ?: followers
                        )
                    }
                }
            }
        }
    }

    private fun refresh(forceNetwork: Boolean = true, revalidating: Boolean = false) {
        if (forceNetwork && !revalidating && localState.value.selectedTab == ProfileTab.STATS) {
            loadRecaps(refresh = true)
            refreshPeople()
        }
        // Synchronous early-return so a second pull-to-refresh while the first
        // is still in flight is dropped, not stacked. The 429 toast gate only
        // fires AFTER a rate limit happens; this prevents the burst from
        // queuing in the first place.
        if (!refreshMutex.tryLock()) return
        if (forceNetwork && !revalidating) loadPeopleCounts(refresh = true)
        localState.update { it.copy(isRefreshing = true) }
        // A refresh replaces the activity seed with a fresh page 1, so drop any
        // lazily-loaded older pages — they'd misalign or duplicate atop the new seed.
        // Keep the active filter so pagination keeps paging that type's stream.
        // The soft refresh on resume keeps them. It reads back the cached seed they
        // follow, and the reader it lands under may be pages deep (#164).
        if (forceNetwork) {
            seedActivityPagination(localState.value.selectedActivityFilter.takeIf { it.isFeed } ?: ProfileActivityFilter.ALL)
            extraActivities.update { it.cleared() }
        }

        viewModelScope.launch(requestSource("profile.open")) {
            Trace.beginSection("AniSync.Profile.Refresh.Total")
            val totalStart = SystemClock.elapsedRealtime()
            val selectedTab = localState.value.selectedTab

            var profileTimings: com.anisync.android.domain.ProfileRefreshTimings? = null
            var refreshJobMs = 0L

            try {
                val refreshJob = launch {
                    Trace.beginSection("AniSync.Profile.Refresh.RefreshJob")
                    val s = SystemClock.elapsedRealtime()
                    try {
                        if (targetUsername.isNullOrBlank()) {
                            profileTimings = loadOwnProfile(forceNetwork)
                        } else if (forceNetwork || !targetLoading) {
                            // A soft refresh landing on a load that is still on its way would cancel it, and
                            // the request it already sent is paid for either way.
                            targetRefreshSignal.tryEmit(forceNetwork)
                        }
                    } finally {
                        refreshJobMs = SystemClock.elapsedRealtime() - s
                        Trace.endSection()
                    }
                }

                var activeTabMs = 0L
                val activeTabJob = launch {
                    Trace.beginSection("AniSync.Profile.Refresh.ActiveTabJob.$selectedTab")
                    val s = SystemClock.elapsedRealtime()
                    try {
                        if (!revalidating) when (selectedTab) {
                            // Social and reviews come in pages, and reloading one cuts it back to
                            // page 1. A soft refresh only fills in a list that has not loaded (#164).
                            ProfileTab.SOCIAL -> {
                                fetchSocialData(forceRefresh = forceNetwork, lists = SocialList.PEOPLE)
                                if (localState.value.selectedSocialTab == ProfileSocialTab.REQUESTS) {
                                    fetchFollowRequests()
                                }
                            }
                            ProfileTab.ACTIVITY -> when (localState.value.selectedActivityFilter) {
                                ProfileActivityFilter.REVIEWS -> fetchReviews(forceRefresh = forceNetwork)
                                ProfileActivityFilter.THREADS, ProfileActivityFilter.COMMENTS ->
                                    fetchSocialData(forceRefresh = forceNetwork, lists = SocialList.POSTS)
                                ProfileActivityFilter.STATUS, ProfileActivityFilter.MESSAGES ->
                                    fetchExtraActivities(localState.value.selectedActivityFilter, forceRefresh = forceNetwork)
                                else -> Unit
                            }
                            ProfileTab.STATS -> fetchStats(forceRefresh = true)
                            // The heatmap rides the stats payload. An explicit pull forces the
                            // network (like the other tabs); a soft refresh stays network-first
                            // with a cache fallback so the heatmap still revalidates (#88).
                            ProfileTab.OVERVIEW -> fetchStats(forceRefresh = forceNetwork)
                            ProfileTab.FAVORITES -> {
                                fetchFullFavoriteAnime(forceRefresh = true)
                                localState.value.selectedFavoritesFilter.kind()?.let {
                                    fetchFavoritesOfKind(it, forceRefresh = true)
                                }
                            }
                            ProfileTab.ANIME -> fetchUserAnimeList(forceRefresh = shouldRefreshAnimeList())
                            ProfileTab.MANGA -> fetchUserMangaList(forceRefresh = shouldRefreshMangaList())
                            else -> Unit
                        }
                    } finally {
                        activeTabMs = SystemClock.elapsedRealtime() - s
                        Trace.endSection()
                    }
                }

                // Follow-state is fired via the tick instead of an inline job — the
                // observer combine() below picks up the tick and runs fetchFollowState.
                // Only tick on user-initiated (forceNetwork=true) so cold-open doesn't
                // double-fire follow-state alongside the observer's initial emission.
                if (!targetUsername.isNullOrBlank() && forceNetwork && !revalidating) {
                    followStateTick.value = SystemClock.elapsedRealtime()
                }

                refreshJob.join()
                activeTabJob.join()

                val totalMs = SystemClock.elapsedRealtime() - totalStart
                Log.i(
                    "AniSyncPerf",
                    "profile.refresh own=${targetUsername.isNullOrBlank()} tab=$selectedTab " +
                        "total=${totalMs}ms refreshJob=${refreshJobMs}ms " +
                        "profileQuery=${profileTimings?.profileQueryMs ?: -1}ms " +
                        "activities=${profileTimings?.activitiesQueryMs ?: -1}ms " +
                        "favoritesTotal=${profileTimings?.favoritesTotalMs ?: -1}ms " +
                        "favoritesFirstPage=${profileTimings?.favoritesFirstPageMs ?: -1}ms " +
                        "favoritesRest=${profileTimings?.favoritesRestMs ?: -1}ms " +
                        "favoritesPages=${profileTimings?.favoritesPageCount ?: -1} " +
                        "activeTab=${activeTabMs}ms followState=async " +
                        "forceNetwork=$forceNetwork revalidating=$revalidating"
                )
            } finally {
                localState.update { it.copy(isRefreshing = false) }
                Trace.endSection()
                refreshMutex.unlock()
            }
        }
    }

    /**
     * Fetches the own profile, surfacing a failure while Room holds nothing for the active account.
     *
     * Adding or switching an account clears the caches, so a newly activated account has no cached
     * row and its profile flow can only emit null until a fetch lands. Swallowing the failure there
     * left the screen spinning forever with nothing to retry from. A failure with a profile already
     * on screen stays silent, as before.
     *
     * There is no retry loop here any more. The network layer owns retries now, and a loop at this
     * level multiplied against it: three attempts here over two requests each, times the transport's
     * own attempts, spent a whole minute's budget on one failing profile load.
     */
    private suspend fun loadOwnProfile(
        forceNetwork: Boolean
    ): com.anisync.android.domain.ProfileRefreshTimings? {
        ownProfileFailed.value = false
        return when (val result = profileRepository.refreshProfileTimed("", forceNetwork = forceNetwork)) {
            is Result.Success -> {
                localState.update { it.copy(activitiesFailed = result.data.activitiesFailed) }
                result.data.timings
            }
            is Result.Error -> {
                Log.w("AniSyncPerf", "profile.load failed code=${result.code} msg=${result.message}")
                // A rate limit is not an error screen. The block ends by itself, RateLimitNotice
                // carries the countdown, and the skeleton stays until the retry lands, the same way
                // the details screen waits one out.
                if (!hasCachedOwnProfile && result.code != 429) ownProfileFailed.value = true
                null
            }
        }
    }

    private fun observeTargetProfileForFollowState() {
        if (targetUsername.isNullOrBlank()) return

        viewModelScope.launch {
            // Combine: re-emits when EITHER the profile id changes OR the
            // followStateTick fires. Initial emission uses the default (cache-friendly)
            // policy; pull-to-refresh ticks force a fresh network query.
            combine(
                uiState.map { it.profile?.id }.filterNotNull().distinctUntilChanged(),
                followStateTick
            ) { id, tick -> id to tick }
                .collect { (userId, tick) ->
                    fetchFollowState(
                        userId = userId,
                        // First emission (tick==0L) is cold-open: prefer cache fallback;
                        // subsequent ticks are user-initiated refresh: force network.
                        policy = if (tick == 0L) CachePolicy.NetworkFirst else CachePolicy.NetworkOnly
                    )
                }
        }
    }

    private fun fetchFollowState(userId: Int, policy: CachePolicy = CachePolicy.NetworkFirst) {
        viewModelScope.launch(requestSource("profile.follow")) {
            localState.update { it.copy(isFollowLoading = true) }
            when (val result = profileRepository.getFollowState(userId, policy)) {
                is Result.Success -> {
                    localState.update {
                        it.copy(
                            isFollowingUser = result.data.isFollowing,
                            isFollowerOfViewer = result.data.isFollower,
                            isFollowRequested = result.data.isRequested,
                            takesFollowRequests = result.data.takesRequests,
                            isFollowLoading = false
                        )
                    }
                }

                is Result.Error -> {
                    localState.update { it.copy(isFollowLoading = false) }
                }
            }
        }
    }

    private fun toggleFollow() {
        if (targetUsername.isNullOrBlank()) return

        viewModelScope.launch {
            val userId = uiState.value.profile?.id ?: return@launch
            localState.update { it.copy(isFollowLoading = true) }
            when (val result = profileRepository.toggleFollow(userId)) {
                is Result.Success -> {
                    localState.update {
                        it.copy(
                            isFollowingUser = result.data.isFollowing,
                            isFollowRequested = result.data.isRequested,
                            isFollowLoading = false
                        )
                    }
                    if (result.data.isRequested && !result.data.isFollowing) {
                        toastManager.showToast(ToastType.SUCCESS, R.string.profile_follow_request_sent)
                    }
                }

                is Result.Error -> {
                    localState.update { it.copy(isFollowLoading = false) }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    private fun cancelFollowRequest() {
        viewModelScope.launch {
            val userId = uiState.value.profile?.id ?: return@launch
            localState.update { it.copy(isFollowLoading = true) }
            when (val result = followRequests.cancel(userId)) {
                is Result.Success -> {
                    localState.update { it.copy(isFollowRequested = false, isFollowLoading = false) }
                    toastManager.showToast(ToastType.SUCCESS, R.string.profile_follow_request_cancelled)
                }
                is Result.Error -> {
                    localState.update { it.copy(isFollowLoading = false) }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    private fun fetchReviews(forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        if (reviewsState.value.isReviewsLoading) return
        if (!forceRefresh && reviewsState.value.hasFetchedReviews) return

        viewModelScope.launch(requestSource("profile.reviews")) {
            reviewsState.update { it.copy(isReviewsLoading = true, reviewsErrorMessage = null) }
            val userId = uiState.value.profile?.id
            if (userId == null) {
                reviewsState.update { it.copy(isReviewsLoading = false) }
                return@launch
            }

            val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.NetworkFirst
            when (val result = profileRepository.getUserReviews(userId, page = 1, policy = policy)) {
                is Result.Success -> {
                    reviewsState.update {
                        it.copy(
                            isReviewsLoading = false,
                            reviews = result.data.reviews,
                            hasFetchedReviews = true,
                            reviewsPage = 1,
                            reviewsHasNextPage = result.data.hasNextPage
                        )
                    }
                }
                is Result.Error -> {
                    reviewsState.update {
                        it.copy(
                            isReviewsLoading = false,
                            reviewsErrorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    private fun loadMoreReviews() {
        val current = reviewsState.value
        if (current.isReviewsLoading || current.isReviewsPaginating || !current.reviewsHasNextPage) return

        viewModelScope.launch(requestSource("profile.reviews")) {
            reviewsState.update { it.copy(isReviewsPaginating = true) }
            val userId = uiState.value.profile?.id
            if (userId == null) {
                reviewsState.update { it.copy(isReviewsPaginating = false) }
                return@launch
            }
            val nextPage = current.reviewsPage + 1
            when (val result = profileRepository.getUserReviews(userId, page = nextPage)) {
                is Result.Success -> {
                    reviewsState.update {
                        it.copy(
                            isReviewsPaginating = false,
                            reviewsPage = nextPage,
                            // Dedupe by id so a review carried over between pages doesn't crash
                            // the list with a duplicate key.
                            reviews = (it.reviews + result.data.reviews).distinctBy { r -> r.id },
                            reviewsHasNextPage = result.data.hasNextPage
                        )
                    }
                }
                is Result.Error -> {
                    reviewsState.update { it.copy(isReviewsPaginating = false) }
                }
            }
        }
    }

    /**
     * Loads the next older page of the user's activity feed and appends it. Triggered by
     * the Activity tab's infinite scroll. The combine merges/dedupes the appended pages
     * into the profile feed, so this only tracks the cursor and in-flight/has-more flags.
     */
    private fun loadMoreActivities() {
        val current = activityPaginationState.value
        if (current.isPaginating || !current.hasNextPage) return
        val userId = uiState.value.profile?.id?.takeIf { it > 0 } ?: return

        viewModelScope.launch(requestSource("profile.activities")) {
            activityPaginationState.update { it.copy(isPaginating = true) }
            val nextPage = current.page + 1
            val types = activityTypesFor(current.filter)
            if (types.isEmpty()) {
                activityPaginationState.update { it.copy(isPaginating = false) }
                return@launch
            }
            when (val result = profileRepository.getUserActivitiesPage(userId, nextPage, types)) {
                is Result.Success -> activityPaginationState.update {
                    it.copy(
                        isPaginating = false,
                        page = nextPage,
                        appended = it.appended + result.data.activities,
                        hasNextPage = result.data.hasNextPage
                    )
                }
                is Result.Error -> {
                    // The activities already appended stay put. Only the toast marks the page that
                    // did not arrive, and offers it again.
                    activityPaginationState.update { it.copy(isPaginating = false) }
                    toastManager.showResultError(result, toastManager.retryAction { loadMoreActivities() })
                }
            }
        }
    }

    /**
     * Reset activity pagination to a fresh stream for [filter]. ALL treats the profile's
     * initial batch as page 1 and pages onward from page 2; a narrower filter seeds page 0 so
     * its first load-more re-fetches page 1 of that type's stream (the initial batch drew that
     * type from a different, shorter query, so its page-1 overlap is deduped rather than skipped).
     */
    private fun seedActivityPagination(filter: ProfileActivityFilter) {
        activityPaginationState.value = ActivityPaginationState(
            filter = filter,
            page = if (filter == ProfileActivityFilter.ALL) 1 else 0
        )
    }

    private fun activityTypesFor(
        filter: ProfileActivityFilter
    ): List<com.anisync.android.domain.ActivityType> = when (filter) {
        ProfileActivityFilter.ALL -> listOf(
            com.anisync.android.domain.ActivityType.TEXT,
            com.anisync.android.domain.ActivityType.MESSAGE,
            com.anisync.android.domain.ActivityType.MEDIA_LIST
        )
        ProfileActivityFilter.STATUS -> listOf(com.anisync.android.domain.ActivityType.TEXT)
        ProfileActivityFilter.MESSAGES -> listOf(com.anisync.android.domain.ActivityType.MESSAGE)
        ProfileActivityFilter.LISTS -> listOf(com.anisync.android.domain.ActivityType.MEDIA_LIST)
        ProfileActivityFilter.REVIEWS, ProfileActivityFilter.THREADS, ProfileActivityFilter.COMMENTS -> emptyList()
    }

    /** anilist.co/user/name/animelist and its siblings open the matching tab once the profile is in. */
    private fun openLinkedTab() {
        val (tab, filter) = when (linkTab?.lowercase()) {
            "animelist" -> ProfileTab.ANIME to null
            "mangalist" -> ProfileTab.MANGA to null
            "stats" -> ProfileTab.STATS to null
            "favorites" -> ProfileTab.FAVORITES to null
            "social" -> ProfileTab.SOCIAL to null
            "reviews" -> ProfileTab.ACTIVITY to ProfileActivityFilter.REVIEWS
            else -> return
        }
        val status = when (Uri.decode(linkSection.orEmpty()).lowercase()) {
            "watching", "reading" -> LibraryStatus.CURRENT
            "rewatching", "rereading" -> LibraryStatus.REPEATING
            "completed" -> LibraryStatus.COMPLETED
            "paused" -> LibraryStatus.PAUSED
            "dropped" -> LibraryStatus.DROPPED
            "planning" -> LibraryStatus.PLANNING
            else -> null
        }
        viewModelScope.launch {
            uiState.first { it.profile != null }
            if (status != null) {
                onAction(if (tab == ProfileTab.MANGA) ProfileAction.SelectMangaStatus(status) else ProfileAction.SelectAnimeStatus(status))
            }
            onAction(ProfileAction.SelectTab(tab))
            filter?.let { onAction(ProfileAction.SelectActivityFilter(it)) }
            if (!tab.isPage) _dockRequest.update { it + 1 }
        }
    }

    /**
     * The Library row the mutation writes through to is what turns the row's You line on. The list
     * row gives it its title half, so the save needs no details fetch.
     */
    private fun addToPlanning(media: LibraryEntry) {
        viewModelScope.launch {
            val result = detailsRepository.updateMediaListEntry(media.mediaId, LibraryStatus.PLANNING, card = media)
            if (result is Result.Error) toastManager.showResultError(result)
        }
    }

    private fun fetchActivityKind(filter: ProfileActivityFilter) {
        if (profileIsLocked()) return
        when (filter) {
            ProfileActivityFilter.REVIEWS -> fetchReviews()
            ProfileActivityFilter.THREADS, ProfileActivityFilter.COMMENTS -> fetchSocialData(lists = SocialList.POSTS)
            ProfileActivityFilter.STATUS, ProfileActivityFilter.MESSAGES -> fetchExtraActivities(filter)
            else -> Unit
        }
    }

    /**
     * Asks for the activity pages [filter] lists beyond the profile's own feed. AniList charges for
     * each page, so the profile load leaves them out and the filter asks when it first opens. An
     * answer is kept until a pull, unless [forceRefresh].
     */
    private fun fetchExtraActivities(filter: ProfileActivityFilter, forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        val userId = uiState.value.profile?.id?.takeIf { it > 0 } ?: return
        val roots = filter.extraRoots(own = userId == ownerId())
        if (roots.isEmpty() || !extraActivities.value.shouldAsk(filter, forceRefresh)) return

        extraActivities.update { it.asking(filter) }
        val epoch = extraActivities.value.epoch
        viewModelScope.launch(requestSource("profile.activities")) {
            val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.NetworkFirst
            when (val result = profileRepository.getUserActivityRoots(userId, roots, policy)) {
                is Result.Success -> extraActivities.update { it.answered(filter, result.data, epoch) }
                is Result.Error -> extraActivities.update { it.failed(filter, epoch) }
            }
        }
    }

    /** Forum threads and comments page through the social lists, so their chip picks the social tab. */
    private fun socialTabFor(
        tab: ProfileTab,
        filter: ProfileActivityFilter,
        current: ProfileSocialTab
    ): ProfileSocialTab = when {
        tab == ProfileTab.SOCIAL && current.isForum -> ProfileSocialTab.FOLLOWING
        tab == ProfileTab.ACTIVITY && filter == ProfileActivityFilter.THREADS -> ProfileSocialTab.FORUM_THREADS
        tab == ProfileTab.ACTIVITY && filter == ProfileActivityFilter.COMMENTS -> ProfileSocialTab.FORUM_COMMENTS
        else -> current
    }

    /**
     * Up/down-vote the review currently open in the detail sheet. Applies an optimistic count
     * update to both the open sheet and the underlying reviews list, then reconciles with the
     * authoritative counts the mutation returns (or rolls back on failure).
     */
    private fun rateReview(reviewId: Int, rating: com.anisync.android.type.ReviewRating) {
        val current = localState.value.selectedReview?.takeIf { it.id == reviewId } ?: return

        val oldRating = current.userRating
        val newRatingStr = if (rating == com.anisync.android.type.ReviewRating.NO_VOTE) null else rating.name

        var updatedRating = current.rating
        var updatedAmount = current.ratingAmount
        when (oldRating) {
            "UP_VOTE" -> updatedRating -= 1
            "DOWN_VOTE" -> updatedRating += 1
        }
        if (oldRating != null && newRatingStr == null) updatedAmount -= 1
        if (oldRating == null && newRatingStr != null) updatedAmount += 1
        when (newRatingStr) {
            "UP_VOTE" -> updatedRating += 1
            "DOWN_VOTE" -> updatedRating -= 1
        }

        val optimistic = current.copy(
            userRating = newRatingStr,
            rating = updatedRating,
            ratingAmount = updatedAmount
        )
        applyReviewUpdate(reviewId, optimistic)

        viewModelScope.launch {
            when (val result = detailsRepository.rateReview(reviewId, rating)) {
                is Result.Success -> {
                    val server = result.data
                    applyReviewPatch(reviewId) {
                        it.copy(
                            rating = server.rating,
                            ratingAmount = server.ratingAmount,
                            userRating = server.userRating
                        )
                    }
                }
                is Result.Error -> applyReviewUpdate(reviewId, current) // roll back
            }
        }
    }

    /** Replaces the review wherever it currently lives (open sheet + reviews list). */
    private fun applyReviewUpdate(
        reviewId: Int,
        updated: com.anisync.android.domain.MediaReview
    ) {
        localState.update {
            if (it.selectedReview?.id == reviewId) it.copy(selectedReview = updated) else it
        }
        reviewsState.update { st ->
            st.copy(reviews = st.reviews.map { if (it.id == reviewId) updated else it })
        }
    }

    private inline fun applyReviewPatch(
        reviewId: Int,
        patch: (com.anisync.android.domain.MediaReview) -> com.anisync.android.domain.MediaReview
    ) {
        localState.update {
            val r = it.selectedReview
            if (r?.id == reviewId) it.copy(selectedReview = patch(r)) else it
        }
        reviewsState.update { st ->
            st.copy(reviews = st.reviews.map { if (it.id == reviewId) patch(it) else it })
        }
    }

    private fun ProfileFavoritesFilter.kind(): FavoriteKind? = when (this) {
        ProfileFavoritesFilter.ANIME -> null
        ProfileFavoritesFilter.MANGA -> FavoriteKind.MANGA
        ProfileFavoritesFilter.CHARACTERS -> FavoriteKind.CHARACTERS
        ProfileFavoritesFilter.STAFF -> FavoriteKind.STAFF
        ProfileFavoritesFilter.STUDIOS -> FavoriteKind.STUDIOS
    }

    /** The profile carries one page of 25, so only a full page can hide more. */
    private fun fetchFavoritesOfKind(kind: FavoriteKind, forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        val state = favoritesState.value
        if (kind in state.loadingKinds) return
        if (!forceRefresh && kind in state.kinds) return
        viewModelScope.launch(requestSource("profile.favourites")) {
            val profile = uiState.value.profile ?: uiState.map { it.profile }.filterNotNull().first()
            val shown = when (kind) {
                FavoriteKind.MANGA -> profile.favoriteMangaOverview.size
                FavoriteKind.CHARACTERS -> profile.favoriteCharactersOverview.size
                FavoriteKind.STAFF -> profile.favoriteStaffOverview.size
                FavoriteKind.STUDIOS -> profile.favoriteStudiosOverview.size
            }
            if (!forceRefresh && shown < FAVORITES_PAGE_SIZE) return@launch
            favoritesState.update { it.copy(loadingKinds = it.loadingKinds + kind) }
            val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.NetworkFirst
            val result = profileRepository.getFavoritesOfKind(profile.id, kind, policy)
            favoritesState.update {
                it.copy(
                    kinds = if (result is Result.Success) it.kinds + (kind to result.data) else it.kinds,
                    loadingKinds = it.loadingKinds - kind
                )
            }
        }
    }

    /** Waits out each rate limit AniList names and asks again, at most [MAX_RATE_LIMIT_WAITS] times. */
    private suspend fun <T> retryAfterRateLimit(
        shouldWait: () -> Boolean = { true },
        call: suspend () -> Result<T>
    ): Result<T> {
        var result = call()
        repeat(MAX_RATE_LIMIT_WAITS) {
            if (!shouldWait()) return@repeat
            val countdown = (result as? Result.Error)?.countdownSeconds ?: return@repeat
            delay((countdown + 1) * 1_000L)
            result = call()
        }
        return result
    }

    /**
     * Loads the full favourite-anime list (all pages) on demand, when the Favorites tab opens or on
     * a pull to refresh while it is open. The profile fetch only carries page 1.
     */
    private fun fetchFullFavoriteAnime(forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        if (favoritesState.value.isAnimeLoading) return
        if (!forceRefresh && favoritesState.value.animeFetched) return

        viewModelScope.launch(requestSource("profile.favourites")) {
            val userId = uiState.value.profile?.id?.takeIf { it > 0 } ?: return@launch
            favoritesState.update { it.copy(isAnimeLoading = true) }
            val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.NetworkFirst
            val result = profileRepository.getFavoriteAnime(userId, policy)
            favoritesState.update {
                it.copy(
                    fullAnime = (result as? Result.Success)?.data ?: it.fullAnime,
                    isAnimeLoading = false,
                    animeFetched = true
                )
            }
        }
    }

    private fun fetchStats(forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        if (statsState.value.isStatsLoading) return
        if (!forceRefresh && statsState.value.hasFetchedStats) return

        viewModelScope.launch(requestSource("profile.stats")) {
            statsState.update { it.copy(isStatsLoading = true, statsErrorMessage = null) }
            // The Overview tab's cold-open auto-refresh fires this before the profile is
            // necessarily in uiState (the stats fetch races the profile load). Bailing on a
            // null id left the activity-history heatmap empty until a manual pull-to-refresh;
            // instead, await the first non-null id so it populates on its own.
            val userId = uiState.value.profile?.id
                ?: uiState.map { it.profile?.id }.filterNotNull().first()

            // An explicit refresh goes to the network. Otherwise a page fetched inside its lifetime is
            // read from the cache and an older one comes from the network with the cache as its
            // fallback. A cache first default with no lifetime froze the activity heatmap (#88).
            val policy = when {
                forceRefresh -> CachePolicy.NetworkOnly
                freshness.isFresh(FreshnessKey.stats(userId), Lifetimes.PROFILE) -> CachePolicy.CacheFirst
                else -> CachePolicy.NetworkFirst
            }
            // A rate limit keeps the loader up and asks again once it is over, as the media page does.
            val fetched = retryAfterRateLimit { statisticsRepository.getUserStatistics(userId, policy) }
            when (val result = fetched) {
                is Result.Success -> {
                    // Process data on default dispatcher
                    val processedData = kotlinx.coroutines.withContext(Dispatchers.Default) {
                        val showAdult = appSettings.showAdultContent.value
                        val animeUi = processAnimeStats(result.data.animeStats, showAdult)
                        val mangaUi = result.data.mangaStats?.let { processMangaStats(it, showAdult) }
                        StatisticsUiModel(
                            animeUi,
                            mangaUi,
                            activityHistory = result.data.activityHistory,
                            activityInsights = activityInsights(
                                bucketActivityDays(result.data.activityHistory).mapValues { it.value.amount }
                            )
                        )
                    }

                    val uncounted = if (userId == viewerIdFlow.value) uncountedOnLists(processedData) else 0 to 0
                    statsState.update {
                        it.copy(
                            isStatsLoading = false,
                            statsData = processedData,
                            statsRateLimited = false,
                            hasFetchedStats = true,
                            uncountedAnime = uncounted.first,
                            uncountedManga = uncounted.second
                        )
                    }
                }
                is Result.Error -> {
                    statsState.update {
                        it.copy(
                            isStatsLoading = false,
                            statsErrorMessage = result.message,
                            statsRateLimited = result.countdownSeconds != null
                        )
                    }
                }
            }
        }
    }

    private fun processAnimeStats(stats: AnimeStatistics, showAdult: Boolean): AnimeStatisticsUi {
        val buckets = scoreBuckets(stats.scoreDistribution)

        val maxLengthCount = stats.lengthDistribution.maxOfOrNull { it.count } ?: 1
        val lengthsUi = stats.lengthDistribution.map {
            LengthUiModel(it.length, it.count, it.count.toFloat() / maxLengthCount.coerceAtLeast(1), it.meanScore)
        }

        val statusesUi = stats.statusDistribution.toStatusUi()

        return AnimeStatisticsUi(
            totalCount = stats.totalCount,
            daysWatched = stats.daysWatched.toDouble(),
            meanScore = stats.meanScore.toDouble(),
            standardDeviation = stats.standardDeviation.toDouble(),
            episodesWatched = stats.episodesWatched,
            minutesWatched = stats.minutesWatched,
            statusDistribution = statusesUi,
            scoreDistribution = scoreUi(buckets),
            genreDistribution = stats.genreDistribution.filterAdultGenres(showAdult).take(20),
            tagDistribution = stats.tagDistribution.filter { showAdult || !it.isAdult }.take(25),
            formatDistribution = stats.formatDistribution,
            lengthDistribution = lengthsUi,
            studioDistribution = stats.studioDistribution.take(20),
            voiceActorDistribution = stats.voiceActorDistribution.take(10),
            staffDistribution = stats.staffDistribution.take(10),
            countryDistribution = stats.countryDistribution,
            scoreSummary = summarizeScores(buckets.associate { it.score to it.count }),
            eras = eras(
                releaseYears = stats.releaseYearDistribution.associate { it.year to it.count },
                startYears = stats.startYearDistribution.associate { it.year to it.count },
                releaseMeans = stats.releaseYearDistribution.associate { it.year to it.meanScore.toDouble() }
            )
        )
    }

    private fun processMangaStats(stats: MangaStatistics, showAdult: Boolean): MangaStatisticsUi {
        val buckets = scoreBuckets(stats.scoreDistribution)

        val maxLengthCount = stats.lengthDistribution.maxOfOrNull { it.count } ?: 1
        val lengthsUi = stats.lengthDistribution.map {
            LengthUiModel(it.length, it.count, it.count.toFloat() / maxLengthCount.coerceAtLeast(1), it.meanScore)
        }

        val statusesUi = stats.statusDistribution.toStatusUi()

        return MangaStatisticsUi(
            totalCount = stats.totalCount,
            chaptersRead = stats.chaptersRead,
            volumesRead = stats.volumesRead,
            meanScore = stats.meanScore.toDouble(),
            standardDeviation = stats.standardDeviation.toDouble(),
            statusDistribution = statusesUi,
            scoreDistribution = scoreUi(buckets),
            genreDistribution = stats.genreDistribution.filterAdultGenres(showAdult).take(20),
            tagDistribution = stats.tagDistribution.filter { showAdult || !it.isAdult }.take(25),
            formatDistribution = stats.formatDistribution,
            lengthDistribution = lengthsUi,
            staffDistribution = stats.staffDistribution.take(10),
            countryDistribution = stats.countryDistribution,
            scoreSummary = summarizeScores(buckets.associate { it.score to it.count }),
            eras = eras(
                releaseYears = stats.releaseYearDistribution.associate { it.year to it.count },
                startYears = stats.startYearDistribution.associate { it.year to it.count },
                releaseMeans = stats.releaseYearDistribution.associate { it.year to it.meanScore.toDouble() }
            )
        )
    }

    /** People lists asked for and not answered yet, so a second tap does not ask again. */
    private val peopleInFlight = HashSet<Pair<PeopleList, PeopleSort>>()

    /**
     * Loads one People list in one order, up to AniList's hundred entries, once per list and order
     * unless [force]d. The rows already shown stay until it lands, and stay if it fails.
     */
    private fun fetchPeople(list: PeopleList, sort: PeopleSort, force: Boolean = false) {
        if (!force && localState.value.peopleFetched[list]?.containsKey(sort) == true) return
        val userId = uiState.value.profile?.id ?: return
        if (!peopleInFlight.add(list to sort)) return
        viewModelScope.launch(requestSource("profile.stats")) {
            try {
                val result = retryAfterRateLimit { statisticsRepository.getPeopleStatistics(userId, list, sort) }
                val people = (result as? Result.Success)?.data ?: return@launch
                localState.update { state ->
                    val forList = state.peopleFetched[list].orEmpty() + (sort to people)
                    state.copy(peopleFetched = state.peopleFetched + (list to forList))
                }
            } finally {
                peopleInFlight.remove(list to sort)
            }
        }
    }

    /** Asks again for every People list already loaded, keeping their rows until the answers land. */
    private fun refreshPeople() {
        localState.value.peopleFetched.forEach { (list, sorts) -> sorts.keys.forEach { fetchPeople(list, it, force = true) } }
    }

    /**
     * Changes on the viewer's own anime and manga lists that AniList's statistics have not counted
     * yet, read from the library rows in Room.
     */
    private suspend fun uncountedOnLists(stats: StatisticsUiModel): Pair<Int, Int> {
        fun Map<LibraryStatus, Int>.byStatus() = filterKeys { it != LibraryStatus.UNKNOWN }.mapKeys { it.key.name }
        fun List<StatusUiModel>.byStatus() = associate { it.status to it.count }
        val anime = libraryRepository.countByStatus(MediaType.ANIME)
        val manga = libraryRepository.countByStatus(MediaType.MANGA)
        return uncountedChanges(anime.byStatus(), stats.animeStats.statusDistribution.byStatus()) to
            (stats.mangaStats?.let { uncountedChanges(manga.byStatus(), it.statusDistribution.byStatus()) } ?: 0)
    }

    /** Each step the list was counted in, scaled to the most given one. */
    private fun scoreUi(buckets: List<ScoreBucket>): List<ScoreUiModel> {
        val max = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
        return buckets.map { bucket ->
            ScoreUiModel(
                score = bucket.score,
                label = bucket.score.toString(),
                normalizedScore = bucket.score / 100f,
                count = bucket.count,
                heightFraction = bucket.count.toFloat() / max
            )
        }
    }

    /** Hentai is AniList's one adult genre, and it follows the adult content setting. */
    private fun List<GenreStat>.filterAdultGenres(showAdult: Boolean): List<GenreStat> =
        if (showAdult) this else filterNot { it.genre in ADULT_GENRES }

    private fun List<com.anisync.android.domain.StatusStat>.toStatusUi(): List<StatusUiModel> {
        val total = sumOf { it.count }.coerceAtLeast(1)
        // Stable color role per status for theme-driven palette
        val statusOrder = listOf("CURRENT", "COMPLETED", "PLANNING", "PAUSED", "DROPPED", "REPEATING")
        return sortedBy { statusOrder.indexOf(it.status).let { idx -> if (idx < 0) Int.MAX_VALUE else idx } }
            .mapIndexed { index, stat ->
                StatusUiModel(
                    status = stat.status,
                    count = stat.count,
                    fraction = stat.count.toFloat() / total,
                    colorRoleIndex = index % 5
                )
            }
    }

    /**
     * Your own list is in Room already, kept current by the Library and by every edit, so it is read
     * from there and costs nothing. Someone else's list, and your own before the Library has synced
     * it, comes from AniList.
     */
    private suspend fun loadList(type: MediaType, username: String): Result<List<LibraryEntry>> {
        if (targetUsername.isNullOrBlank()) {
            val rows = libraryRepository.observeLibrary(username, type).first()
            if (rows.isNotEmpty()) return Result.Success(rows.withScoreFormat(appSettings.userScoreFormat.value))
        }
        return if (type == MediaType.MANGA) {
            profileRepository.getUserMangaList(username)
        } else {
            profileRepository.getUserAnimeList(username)
        }
    }

    private fun fetchUserAnimeList(forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        if (mediaListState.value.isUserAnimeListLoading) return
        if (!forceRefresh && mediaListState.value.hasFetchedAnimeList) return

        viewModelScope.launch(requestSource("profile.list")) {
            mediaListState.update { it.copy(isUserAnimeListLoading = true, animeListFailed = false) }
            val username = uiState.value.profile?.name
            if (username.isNullOrBlank()) {
                mediaListState.update { it.copy(isUserAnimeListLoading = false) }
                return@launch
            }

            when (val result = loadList(MediaType.ANIME, username)) {
                is Result.Success -> {
                    val counts = statusCounts(result.data)
                    mediaListState.update {
                        it.copy(
                            isUserAnimeListLoading = false,
                            userAnimeList = result.data,
                            animeStatusCounts = counts,
                            hasFetchedAnimeList = true,
                            lastAnimeListFetchAtMs = System.currentTimeMillis()
                        )
                    }
                }
                is Result.Error -> {
                    mediaListState.update { it.copy(isUserAnimeListLoading = false, animeListFailed = true) }
                }
            }
        }
    }

    private fun fetchUserMangaList(forceRefresh: Boolean = false) {
        if (profileIsLocked()) return
        if (mediaListState.value.isUserMangaListLoading) return
        if (!forceRefresh && mediaListState.value.hasFetchedMangaList) return

        viewModelScope.launch(requestSource("profile.list")) {
            mediaListState.update { it.copy(isUserMangaListLoading = true, mangaListFailed = false) }
            val username = uiState.value.profile?.name
            if (username.isNullOrBlank()) {
                mediaListState.update { it.copy(isUserMangaListLoading = false) }
                return@launch
            }

            when (val result = loadList(MediaType.MANGA, username)) {
                is Result.Success -> {
                    val counts = statusCounts(result.data)
                    mediaListState.update {
                        it.copy(
                            isUserMangaListLoading = false,
                            userMangaList = result.data,
                            mangaStatusCounts = counts,
                            hasFetchedMangaList = true,
                            lastMangaListFetchAtMs = System.currentTimeMillis()
                        )
                    }
                }
                is Result.Error -> {
                    mediaListState.update { it.copy(isUserMangaListLoading = false, mangaListFailed = true) }
                }
            }
        }
    }

    /**
     * Loads the first page of [lists]. Each list is a request of its own on AniList's limit, so the
     * People page and the forum posts each ask only for theirs, and a list already loaded is kept
     * unless [forceRefresh].
     */
    private fun fetchSocialData(forceRefresh: Boolean = false, lists: Set<SocialList>) {
        if (profileIsLocked()) return
        if (socialState.value.isSocialLoading) return
        val wanted = if (forceRefresh) lists else lists - socialState.value.fetchedSocial
        if (wanted.isEmpty()) return

        viewModelScope.launch(requestSource("profile.social")) {
            socialState.update { it.copy(isSocialLoading = true, socialErrorMessage = null) }
            val userId = uiState.value.profile?.id
            if (userId == null) {
                socialState.update { it.copy(isSocialLoading = false) }
                return@launch
            }

            val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.NetworkFirst
            val sort = localState.value.peopleOrder.sort
            when (val result = profileRepository.getSocialData(userId, page = 1, policy = policy, sort = sort, lists = wanted)) {
                is Result.Success -> {
                    socialState.update {
                        it.withSocialPage(result.data, wanted, append = false).copy(
                            isSocialLoading = false,
                            fetchedSocial = it.fetchedSocial + wanted,
                            socialPages = it.socialPages + wanted.associateWith { 1 }
                        )
                    }
                    // A page opened while this one was loading asked for nothing, so it asks now.
                    fetchSocialData(lists = visibleSocialLists())
                }
                is Result.Error -> {
                    socialState.update {
                        it.copy(
                            isSocialLoading = false,
                            socialErrorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    /** The lists the open page shows: the people page, or the Activity tab's forum chips. */
    private fun visibleSocialLists(): Set<SocialList> {
        val local = localState.value
        return when {
            local.selectedTab == ProfileTab.SOCIAL -> SocialList.PEOPLE
            local.selectedTab == ProfileTab.ACTIVITY && (
                local.selectedActivityFilter == ProfileActivityFilter.THREADS ||
                    local.selectedActivityFilter == ProfileActivityFilter.COMMENTS
                ) -> SocialList.POSTS
            else -> emptySet()
        }
    }

    private fun SocialState.withSocialPage(
        page: com.anisync.android.domain.UserSocialPage,
        lists: Set<SocialList>,
        append: Boolean
    ): SocialState {
        // Dedupe by id: threads/comments are keyed by id in the list, so a carried-over item would
        // crash with a duplicate key; users render in index-keyed rows but are deduped too.
        fun <T> merge(old: List<T>, new: List<T>, id: (T) -> Int) = if (append) (old + new).distinctBy(id) else new
        var next = this
        if (SocialList.FOLLOWING in lists) next = next.copy(
            socialFollowing = merge(next.socialFollowing, page.data.following) { it.id },
            followingTotal = page.followingTotal ?: next.followingTotal,
            followingHasNextPage = page.followingHasNextPage
        )
        if (SocialList.FOLLOWERS in lists) next = next.copy(
            socialFollowers = merge(next.socialFollowers, page.data.followers) { it.id },
            followersTotal = page.followersTotal ?: next.followersTotal,
            followersHasNextPage = page.followersHasNextPage
        )
        if (SocialList.MUTUALS in lists) next = next.copy(
            socialMutuals = merge(next.socialMutuals, page.data.mutuals) { it.id },
            mutualsTotal = page.mutualsTotal ?: next.mutualsTotal,
            mutualsHasNextPage = page.mutualsHasNextPage
        )
        if (SocialList.THREADS in lists) next = next.copy(
            socialThreads = merge(next.socialThreads, page.data.threads) { it.id },
            threadsHasNextPage = page.threadsHasNextPage
        )
        if (SocialList.COMMENTS in lists) next = next.copy(
            socialComments = merge(next.socialComments, page.data.comments) { it.id },
            commentsHasNextPage = page.commentsHasNextPage
        )
        return next
    }

    private fun loadMoreSocial() {
        if (profileIsLocked()) return
        val current = socialState.value
        if (current.isSocialLoading || current.isSocialPaginating) return
        val activeTab = localState.value.selectedSocialTab
        val list = when (activeTab) {
            ProfileSocialTab.FOLLOWING -> SocialList.FOLLOWING
            ProfileSocialTab.FOLLOWERS -> SocialList.FOLLOWERS
            ProfileSocialTab.MUTUALS -> SocialList.MUTUALS
            ProfileSocialTab.FORUM_THREADS -> SocialList.THREADS
            ProfileSocialTab.FORUM_COMMENTS -> SocialList.COMMENTS
            ProfileSocialTab.REQUESTS -> null
        }
        val hasNext = when (list) {
            SocialList.FOLLOWING -> current.followingHasNextPage
            SocialList.FOLLOWERS -> current.followersHasNextPage
            SocialList.MUTUALS -> current.mutualsHasNextPage
            SocialList.THREADS -> current.threadsHasNextPage
            SocialList.COMMENTS -> current.commentsHasNextPage
            null -> current.followRequestsHasNextPage
        }
        if (!hasNext) return
        if (list == null) {
            fetchFollowRequests(more = true)
            return
        }

        viewModelScope.launch(requestSource("profile.social")) {
            socialState.update { it.copy(isSocialPaginating = true) }
            val userId = uiState.value.profile?.id
            if (userId == null) {
                socialState.update { it.copy(isSocialPaginating = false) }
                return@launch
            }

            // Only the list being scrolled, the others page on their own when they are.
            val nextPage = (current.socialPages[list] ?: 1) + 1
            val sort = localState.value.peopleOrder.sort
            when (val result = profileRepository.getSocialData(userId, page = nextPage, sort = sort, lists = setOf(list))) {
                is Result.Success -> socialState.update {
                    it.withSocialPage(result.data, setOf(list), append = true).copy(
                        isSocialPaginating = false,
                        socialPages = it.socialPages + (list to nextPage)
                    )
                }
                is Result.Error -> {
                    socialState.update { it.copy(isSocialPaginating = false) }
                }
            }
        }
    }

    private fun togglePersonFollow(user: com.anisync.android.domain.SocialUser) {
        viewModelScope.launch {
            val result = if (user.isFollowRequested) {
                followRequests.cancel(user.id).map { com.anisync.android.domain.FollowChange(isFollowing = false, isRequested = false) }
            } else {
                profileRepository.toggleFollow(user.id)
            }
            when (result) {
                is Result.Success -> {
                    val change = result.data
                    fun List<com.anisync.android.domain.SocialUser>.flipped() = map {
                        if (it.id == user.id) it.copy(isFollowing = change.isFollowing, isFollowRequested = change.isRequested) else it
                    }
                    when {
                        user.isFollowRequested ->
                            toastManager.showToast(ToastType.SUCCESS, R.string.profile_follow_request_cancelled)
                        change.isRequested && !change.isFollowing ->
                            toastManager.showToast(ToastType.SUCCESS, R.string.profile_follow_request_sent)
                    }
                    socialState.update {
                        it.copy(
                            socialFollowing = it.socialFollowing.flipped(),
                            socialFollowers = it.socialFollowers.flipped(),
                            socialMutuals = it.socialMutuals.flipped()
                        )
                    }
                }
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    /**
     * People asking to follow the viewer. Answering one takes it off AniList's list, so the next page
     * starts where the rows that are left end rather than at a page number that has moved.
     */
    private fun fetchFollowRequests(more: Boolean = false) {
        val current = socialState.value
        if (current.isFollowRequestsLoading) return
        val loaded = if (more) current.followRequests else emptyList()
        val page = loaded.size / com.anisync.android.domain.FollowRequestRepository.PER_PAGE + 1
        socialState.update { it.copy(isFollowRequestsLoading = true) }
        viewModelScope.launch(requestSource("profile.social")) {
            when (val result = followRequests.received(page)) {
                is Result.Success -> socialState.update {
                    it.copy(
                        followRequests = (loaded + result.data.users).distinctBy { user -> user.id },
                        followRequestsHasNextPage = result.data.hasNextPage,
                        hasFetchedFollowRequests = true,
                        isFollowRequestsLoading = false
                    )
                }
                is Result.Error -> {
                    socialState.update { it.copy(isFollowRequestsLoading = false) }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    private fun answerFollowRequest(user: com.anisync.android.domain.SocialUser, accept: Boolean) {
        if (user.id in socialState.value.answeringFollowRequests) return
        socialState.update { it.copy(answeringFollowRequests = it.answeringFollowRequests + user.id) }
        viewModelScope.launch {
            val result = if (accept) followRequests.approve(user.id) else followRequests.decline(user.id)
            socialState.update { it.copy(answeringFollowRequests = it.answeringFollowRequests - user.id) }
            when (result) {
                is Result.Success -> {
                    socialState.update {
                        it.copy(
                            followRequests = it.followRequests.filterNot { request -> request.id == user.id },
                            followersTotal = if (accept) it.followersTotal?.plus(1) else it.followersTotal
                        )
                    }
                    toastManager.showToast(
                        ToastType.SUCCESS,
                        if (accept) R.string.follow_request_accepted_toast else R.string.follow_request_declined_toast,
                        user.name
                    )
                }
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    private fun removeFollower() {
        val follower = localState.value.followerToRemove ?: return
        localState.update { it.copy(followerToRemove = null) }
        viewModelScope.launch {
            when (val result = profileRepository.removeFollower(follower.id)) {
                is Result.Success -> socialState.update { social ->
                    val wasMutual = social.socialMutuals.any { it.id == follower.id }
                    social.copy(
                        socialFollowers = social.socialFollowers.filterNot { it.id == follower.id },
                        socialMutuals = social.socialMutuals.filterNot { it.id == follower.id },
                        followersTotal = social.followersTotal?.minus(1)?.coerceAtLeast(0),
                        mutualsTotal = if (wasMutual) {
                            social.mutualsTotal?.minus(1)?.coerceAtLeast(0)
                        } else {
                            social.mutualsTotal
                        }
                    )
                }
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    private fun updateAbout(about: String) {
        if (localState.value.isSavingAbout) return
        localState.update { it.copy(isSavingAbout = true) }
        viewModelScope.launch {
            when (val result = profileRepository.updateAbout(about)) {
                is Result.Success -> {
                    localState.update { it.copy(isSavingAbout = false, isEditProfileDialogVisible = false) }
                    toastManager.showToast(ToastType.SUCCESS, R.string.profile_about_saved)
                }
                is Result.Error -> {
                    localState.update { it.copy(isSavingAbout = false) }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    fun logout(onComplete: () -> Unit) {
        viewModelScope.launch {
            accountManager.logoutActive()
            onComplete()
        }
    }

    /** Every status once the list has loaded, Unknown only when something has it. */
    private fun statusCounts(entries: List<LibraryEntry>): Map<LibraryStatus, Int> {
        val counts = entries.groupingBy { it.status }.eachCount()
        val ordered = LinkedHashMap<LibraryStatus, Int>(LIBRARY_STATUS_DISPLAY_ORDER.size + 1)
        for (status in LIBRARY_STATUS_DISPLAY_ORDER) ordered[status] = counts[status] ?: 0
        counts[LibraryStatus.UNKNOWN]?.let { ordered[LibraryStatus.UNKNOWN] = it }
        return ordered
    }

    private fun shouldRefreshAnimeList(): Boolean {
        val state = mediaListState.value
        if (!state.hasFetchedAnimeList) return true
        return System.currentTimeMillis() - state.lastAnimeListFetchAtMs >= LIST_REFRESH_INTERVAL_MS
    }

    private fun shouldRefreshMangaList(): Boolean {
        val state = mediaListState.value
        if (!state.hasFetchedMangaList) return true
        return System.currentTimeMillis() - state.lastMangaListFetchAtMs >= LIST_REFRESH_INTERVAL_MS
    }
}

private const val FAVORITES_PAGE_SIZE = 25
