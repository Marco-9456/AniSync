package com.anisync.android.data.network

import com.anisync.android.AiringScheduleQuery
import com.anisync.android.GetActivityFeedQuery
import com.anisync.android.GetActivityQuery
import com.anisync.android.GetCharacterDetailsQuery
import com.anisync.android.GetForumCommentsQuery
import com.anisync.android.GetForumOverviewQuery
import com.anisync.android.GetForumThreadQuery
import com.anisync.android.GetForumThreadsQuery
import com.anisync.android.GetFullUserProfileQuery
import com.anisync.android.GetMediaBySortQuery
import com.anisync.android.GetMediaDetailsQuery
import com.anisync.android.GetMediaFollowingQuery
import com.anisync.android.GetNotificationsQuery
import com.anisync.android.GetPaginatedMediaQuery
import com.anisync.android.GetPlanningFirstEpisodesQuery
import com.anisync.android.GetPlanningPremieresQuery
import com.anisync.android.GetPlanningUpcomingEpisodesQuery
import com.anisync.android.GetRecentReviewsQuery
import com.anisync.android.GetStaffDetailsQuery
import com.anisync.android.GetStudioDetailsQuery
import com.anisync.android.GetTrendingQuery
import com.anisync.android.GetUpcomingMediaQuery
import com.anisync.android.GetUserFollowStateQuery
import com.anisync.android.GetUserLibraryQuery
import com.anisync.android.GetUserReviewsQuery
import com.anisync.android.GetUserStatisticsQuery
import com.anisync.android.GetViewerListEntryQuery
import com.anisync.android.GetViewerQuery
import com.anisync.android.CreateForumCommentMutation
import com.anisync.android.DeleteMediaListEntryMutation
import com.anisync.android.RateReviewMutation
import com.anisync.android.SaveActivityReplyMutation
import com.anisync.android.SaveMediaListEntryMutation
import com.anisync.android.SaveRecommendationMutation
import com.anisync.android.SaveTextActivityMutation
import com.anisync.android.UpdateCustomListsMutation
import com.anisync.android.ToggleFavouriteMutation
import com.anisync.android.SearchEverythingQuery
import com.anisync.android.SearchMediaQuery
import com.anisync.android.SearchUsersQuery
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.AiringWindowMemory
import com.anisync.android.data.EntityPageReads
import com.anisync.android.data.FavouriteEntity
import com.anisync.android.data.FavouriteOverrideStore
import com.anisync.android.data.BatchWindow
import com.anisync.android.data.LinkPreviewNetwork
import com.anisync.android.data.NotificationBadgeStore
import com.anisync.android.data.ThreadPageMemory
import com.anisync.android.data.activityPagesQuery
import com.anisync.android.domain.ActivityRoot
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.ForumComment
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.ListMembership
import com.anisync.android.domain.LinkPreviewProvider
import com.anisync.android.domain.PageRequest
import com.anisync.android.domain.PageSchedule
import com.anisync.android.domain.PlanningAlerts
import com.anisync.android.domain.PlanningPremiere
import com.anisync.android.domain.PremiereSnapshot
import com.anisync.android.domain.PremiereTier
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.RichTextBlock
import com.anisync.android.domain.parser.RichTextParser
import com.anisync.android.domain.PaginatedResult
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.presentation.activity.ReplyRefetch
import com.anisync.android.presentation.components.LinkPreviewMemory
import com.anisync.android.presentation.details.SocialPreviews
import com.anisync.android.presentation.feed.FeedLinkLookup
import com.anisync.android.presentation.profile.ProfileActivityFilter
import com.anisync.android.presentation.profile.ProfileExtraActivities
import com.anisync.android.presentation.profile.extraRoots
import com.anisync.android.data.ViewerSnapshot
import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.data.mediaHalfForSave
import com.anisync.android.presentation.util.RevisitCooldown
import com.anisync.android.data.ResultMemory
import com.anisync.android.data.ReviewListMemory
import com.anisync.android.domain.ReviewSortOption
import com.anisync.android.domain.UserReviewsPage
import com.anisync.android.domain.ResultCategory
import com.anisync.android.presentation.discover.SearchBuckets
import com.anisync.android.presentation.discover.SearchTiers
import com.anisync.android.presentation.util.ProgressBurst
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.presentation.discover.DiscoverRailMemory
import com.anisync.android.type.MediaListStatus
import com.anisync.android.type.MediaSort
import com.anisync.android.type.MediaStatus
import com.anisync.android.type.MediaType
import com.anisync.android.type.NotificationType
import com.anisync.android.type.RecommendationRating
import com.anisync.android.type.ReviewRating
import com.anisync.android.type.ThreadSort
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.api.Mutation
import com.apollographql.apollo.api.Query
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import com.apollographql.cache.normalized.isFromCache
import com.anisync.android.domain.Result as DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * What the app sends today for each scenario of plan section 4, scripted from the code and run on
 * the real request stack (see [ScenarioNetwork]).
 *
 * The scripts mirror the view models and workers, they do not run them: those need Android. Each
 * names the request map rows it follows, so a script that drifts from its code is found by reading
 * the rows. The fetch policies are the ones the repositories use. Page counts are the plan's
 * December estimates until a device ledger replaces them.
 *
 * They exist to be measured before a change and kept as the record of the old behaviour. Each
 * fix that follows runs the same scenario against the new code and moves the number in
 * [ScenarioBaselineTest] to its target.
 */
internal object Assumed {
    const val ME = 1
    const val OTHER_USER = 2
    const val DAY_PAGES = 1
    const val WEEK_PAGES = 3

    /** A page of 50 holds a viewer's own week unless they follow a great deal. An assumption, not a measurement. */
    const val VIEWER_WEEK_PAGES = 1
    const val WORKER_PAGES = 3
    const val ONE_DAY_SECONDS = 86_400
    const val PER_PAGE_AIRING = 50

    /** Titles a common name matches. Anything above the thin threshold behaves the same. */
    const val SEARCH_TITLES = 240
}

/**
 * A refused or deferred request ends the call, as it does in `safeApiCall`. The answer says whether
 * the request came back, which is when the app records a fetch as done.
 */
private suspend fun attempt(block: suspend () -> Boolean): Boolean = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    false
}

internal suspend fun <D : Query.Data> ScenarioNetwork.get(
    query: Query<D>,
    policy: FetchPolicy = FetchPolicy.NetworkOnly,
    store: Boolean = true,
): Boolean = attempt {
    val response = client.query(query).fetchPolicy(policy).doNotStore(!store).execute()
    response.exception == null && !response.hasErrors()
}

internal suspend fun <D : Mutation.Data> ScenarioNetwork.send(mutation: Mutation<D>): Boolean = attempt {
    val response = client.mutation(mutation).execute()
    response.exception == null && !response.hasErrors()
}

internal fun airingPage(
    page: Int,
    from: Int = 0,
    to: Int = Assumed.ONE_DAY_SECONDS,
    mediaIds: List<Int>? = null,
) = AiringScheduleQuery(
    page = Optional.present(page),
    perPage = Optional.present(Assumed.PER_PAGE_AIRING),
    airingAtGreater = Optional.present(from),
    airingAtLesser = Optional.present(to),
    mediaIds = if (mediaIds == null) Optional.absent() else Optional.present(mediaIds),
)

internal fun library(type: MediaType, owner: Int = Assumed.ME) =
    GetUserLibraryQuery(userId = Optional.present(owner), type = type)

internal fun mediaBySort(sort: MediaSort, type: MediaType) = GetMediaBySortQuery(
    sort = Optional.present(listOf(sort)),
    type = Optional.present(type),
    perPage = Optional.present(10),
)

internal fun upcoming(type: MediaType) = GetUpcomingMediaQuery(
    perPage = Optional.present(20),
    type = Optional.present(type),
    status = Optional.present(MediaStatus.NOT_YET_RELEASED),
)

internal fun recentReviews(type: MediaType) = GetRecentReviewsQuery(
    mediaType = Optional.present(type),
    page = Optional.present(1),
)

internal fun details(id: Int) = GetMediaDetailsQuery(id = Optional.present(id))

internal fun following(id: Int, perPage: Int = 8) = GetMediaFollowingQuery(mediaId = id, page = 1, perPage = perPage)

internal fun mediaThreads(id: Int) = GetForumThreadsQuery(
    page = Optional.present(1),
    perPage = Optional.present(20),
    mediaCategoryId = Optional.present(id),
    sort = Optional.present(listOf(ThreadSort.REPLIED_AT_DESC)),
)

internal fun saveEntry(id: Int, status: MediaListStatus? = null, progress: Int? = null) = SaveMediaListEntryMutation(
    mediaId = Optional.present(id),
    status = status?.let { Optional.present(it) } ?: Optional.absent(),
    progress = progress?.let { Optional.present(it) } ?: Optional.absent(),
)

internal fun searchUsers(text: String) = SearchUsersQuery(
    search = Optional.present(text),
    page = Optional.present(1),
    perPage = Optional.present(5),
)

internal fun searchTitles(text: String) = SearchMediaQuery(
    search = Optional.present(text),
    type = Optional.present(MediaType.ANIME),
    page = Optional.present(1),
    perPage = Optional.present(20),
    sort = Optional.present(listOf(MediaSort.SEARCH_MATCH)),
)

private suspend fun ScenarioNetwork.prefetch(source: String, block: suspend CoroutineScope.() -> Unit) =
    withRequestPriority(RequestPriority.Prefetch, source, block)

private suspend fun ScenarioNetwork.background(source: String, block: suspend CoroutineScope.() -> Unit) =
    withRequestPriority(RequestPriority.Background, source, block)

// --- Discover ---

/** The request a rail makes, as the repositories send it. True when it came back. */
private suspend fun ScenarioNetwork.loadRail(type: MediaType, section: DiscoverSection): Boolean = when (section) {
    DiscoverSection.TRENDING -> get(mediaBySort(MediaSort.TRENDING_DESC, type), store = false)
    DiscoverSection.POPULAR -> get(mediaBySort(MediaSort.POPULARITY_DESC, type), store = false)
    DiscoverSection.NOT_YET_RELEASED -> get(upcoming(type), store = false)
    DiscoverSection.NEWLY_ADDED -> get(mediaBySort(MediaSort.ID_DESC, type), store = false)
    DiscoverSection.REVIEWS -> get(recentReviews(type), store = false)
    DiscoverSection.AIRING_TODAY -> {
        var complete = true
        repeat(Assumed.DAY_PAGES) { complete = get(airingPage(it + 1), FetchPolicy.NetworkFirst) && complete }
        complete
    }
    DiscoverSection.RELEASING_NOW -> get(releasingNow(type), store = false)
}

private fun releasingNow(type: MediaType) = GetPaginatedMediaQuery(
    page = Optional.present(1),
    perPage = Optional.present(20),
    sort = Optional.present(listOf(MediaSort.TRENDING_DESC)),
    type = Optional.present(type),
    status = Optional.present(MediaStatus.RELEASING),
)

/**
 * DI1 to DI3. The Discover screen as `DiscoverViewModel` drives it, through the same
 * [DiscoverRailMemory]: the first three rails of the viewer's order when a tab opens, the others
 * when the list reaches them, hidden rails never, and nothing the memory already holds.
 */
internal class DiscoverScript(
    private val net: ScenarioNetwork,
    private val hidden: Set<DiscoverSection> = emptySet(),
) {
    private val memory = DiscoverRailMemory(wallClock = net.wallClock)

    private fun order(type: MediaType) = DiscoverSection.defaultOrder(type).filterNot { it in hidden }

    /** The screen opens or the tab changes. */
    suspend fun open(type: MediaType) = load(type, memory.dueOnOpen(type, order(type)))

    /** The list scrolls until these rails are on screen or next. */
    suspend fun scrollTo(type: MediaType, vararg sections: DiscoverSection) =
        load(type, memory.dueWhenSeen(type, sections.toList()))

    /** A pull to refresh. */
    suspend fun pull(type: MediaType) = load(type, memory.dueOnPull(type, order(type)))

    private suspend fun load(type: MediaType, sections: List<DiscoverSection>) =
        withRequestSource("discover.rails") {
            coroutineScope {
                for (section in sections.filter { memory.begin(type, it) }) {
                    launch { memory.end(type, section, net.loadRail(type, section)) }
                }
            }
        }
}

/** DI1. The anime tab opens. */
internal suspend fun ScenarioNetwork.openDiscoverAnime() = DiscoverScript(this).open(MediaType.ANIME)

/** S2, S3. Anime, then manga, then anime again, a few seconds apart. */
internal suspend fun ScenarioNetwork.s3DiscoverToggle() {
    val discover = DiscoverScript(this)
    discover.open(MediaType.ANIME)
    delay(5_000)
    discover.open(MediaType.MANGA)
    delay(5_000)
    discover.open(MediaType.ANIME)
}

// --- Start ---

/** LB1, ST3 and the sync worker: a list that came down inside its lifetime is not fetched again. */
private suspend fun ScenarioNetwork.refreshLibraryIfStale(type: MediaType) {
    if (freshness.isFresh(FreshnessKey.library(type), Lifetimes.LIBRARY)) return
    val owner = freshness.owner()
    if (get(library(type))) freshness.markFetched(FreshnessKey.library(type), owner)
}

/**
 * UX1. The Library pull as LibraryViewModel sends it: the whole list again, unless it came down
 * within [Lifetimes.PULL_COOLDOWN], which the view model reads from the same freshness record.
 */
internal suspend fun ScenarioNetwork.pullLibrary(type: MediaType) {
    if (freshness.isFresh(FreshnessKey.library(type), Lifetimes.PULL_COOLDOWN)) return
    val owner = freshness.owner()
    if (get(library(type))) freshness.markFetched(FreshnessKey.library(type), owner)
}

/** UX1. The Library list comes down on its first visit and is pulled [gapSeconds] later. */
internal suspend fun ScenarioNetwork.s22LibraryPull(gapSeconds: Long) {
    refreshLibraryIfStale(MediaType.ANIME)
    delay(gapSeconds * 1_000)
    pullLibrary(MediaType.ANIME)
}

/** LB10. A custom list created on the Library screen: the mutation, and no list fetch because a new list is empty. */
internal suspend fun ScenarioNetwork.lb10CreateCustomList() = withRequestSource("library.lists") {
    send(UpdateCustomListsMutation(animeCustomLists = Optional.present(listOf("Rewatch")), mangaCustomLists = Optional.absent()))
}

/**
 * S1. A process start with Library as the first tab.
 * ST1 options pull, ST2 airing worker, ST3 and LB1 both libraries, ST4 unread badge. Each fetch the
 * app can put off goes only once it is older than its lifetime, and records when it came down.
 */
internal suspend fun ScenarioNetwork.s1Start(
    airing: Boolean = true,
    onProcess: (NotificationBadgeStore) -> Unit = {},
) = coroutineScope {
    // A start is a new process, so the viewer the badge fetched and the figure it holds begin empty.
    val viewer = ViewerSnapshot(client, { Assumed.ME }, wallClock)
    val badge = NotificationBadgeStore(viewer, wallClock)
    onProcess(badge)
    launch {
        delay(2_000)
        if (!freshness.isFresh(FreshnessKey.USER_OPTIONS, Lifetimes.USER_OPTIONS)) {
            val owner = freshness.owner()
            // UserOptionsRepositoryImpl.pullIfStale: the viewer the badge fetched a moment ago holds
            // the options too, so it stands in for the pull.
            val pulled = viewer.recent(within = Lifetimes.USER_OPTIONS) != null ||
                withRequestSource("options.pull") { get(GetViewerQuery(), FetchPolicy.NetworkFirst) }
            if (pulled) freshness.markFetched(FreshnessKey.USER_OPTIONS, owner)
        }
    }
    launch {
        // Only a placed widget makes the airing schedule worth syncing, see WidgetSync.
        if (airing && !freshness.isFresh(FreshnessKey.AIRING_SCHEDULE, Lifetimes.AIRING_SCHEDULE)) runAiringWorker()
    }
    launch {
        delay(300)
        withRequestSource("library.refresh") { refreshLibraryIfStale(MediaType.ANIME) }
    }
    launch {
        delay(500)
        background("worker.library") { refreshLibraryIfStale(MediaType.ANIME) }
    }
    launch {
        delay(500)
        background("worker.library") { refreshLibraryIfStale(MediaType.MANGA) }
    }
    launch {
        delay(600)
        badge.refresh()
    }
}

/**
 * ST1, ST4 and the AniList options page. The badge fetches the viewer through the same [ViewerSnapshot]
 * the options pull reads. The page asks the way UserOptionsRepositoryImpl.pullIfStale does with its fixed
 * [Lifetimes.USER_OPTIONS_SCREEN]: nothing while its options are that fresh, else the badge's answer when
 * that is as young, else the network, and an answer from the network replaces the held one.
 */
internal class OptionsPageScript(private val net: ScenarioNetwork) {
    private val viewer = ViewerSnapshot(net.client, { Assumed.ME }, net.wallClock)
    private val badge = NotificationBadgeStore(viewer, net.wallClock)

    /** A resume of the main screen, where the badge asks for the viewer unless its figure is young. */
    suspend fun resume() = badge.refresh()

    /** The options page opened. */
    suspend fun open() = withRequestSource("options.pull") {
        val owner = net.freshness.owner()
        if (net.freshness.isFresh(FreshnessKey.USER_OPTIONS, Lifetimes.USER_OPTIONS_SCREEN)) return@withRequestSource
        val shared = viewer.recent(within = Lifetimes.USER_OPTIONS_SCREEN) != null
        val pulled = shared || net.get(GetViewerQuery(), FetchPolicy.NetworkFirst).also { if (it) viewer.clear() }
        if (pulled) net.freshness.markFetched(FreshnessKey.USER_OPTIONS, owner)
    }
}

/** The airing worker: every page of the day, and the time marked once all of them were written. */
private suspend fun ScenarioNetwork.runAiringWorker() {
    val owner = freshness.owner()
    background("worker.airing") {
        var complete = true
        repeat(Assumed.WORKER_PAGES) { complete = get(airingPage(it + 1), store = false) && complete }
        if (complete) freshness.markFetched(FreshnessKey.AIRING_SCHEDULE, owner)
    }
}

/**
 * ST4. The reader returns to the app [resumes] times, [gapSeconds] apart, and each return asks the
 * real [NotificationBadgeStore] for its figure, which answers from the last one inside its lifetime.
 */
internal suspend fun ScenarioNetwork.s21Resumes(resumes: Int = 3, gapSeconds: Long = 20) {
    val badge = NotificationBadgeStore(ViewerSnapshot(client, { Assumed.ME }, wallClock), wallClock)
    repeat(resumes) {
        badge.refresh()
        delay(gapSeconds * 1_000)
    }
}

// --- Title page ---

/**
 * DT1. One title page as MediaDetailsViewModel runs it. Opening asks for the details, and for the
 * entry only when the details came from the cache, since a details fetch carries the entry and
 * counts as a check. The Social tab's two previews wait until the tab is shown, a pull reloads them
 * only once they were asked for, and a pull seconds after one that came back is turned down.
 */
internal class TitlePage(private val net: ScenarioNetwork, private val id: Int) {
    private val social = SocialPreviews()
    private val pulled = RevisitCooldown(Lifetimes.PULL_COOLDOWN, net.wallClock)

    suspend fun open(inLibrary: Boolean, detailsCached: Boolean = false) = withRequestSource("title.open") {
        if (!detailsCached) {
            net.get(details(id))
        } else if (inLibrary) {
            net.prefetch("title.open") { net.get(GetViewerListEntryQuery(mediaId = id), store = false) }
        }
    }

    /** The Social tab is showing, which the reader asked for. */
    suspend fun showSocial() {
        if (!social.shown()) return
        withRequestSource("title.social") {
            coroutineScope {
                launch { net.get(following(id), FetchPolicy.CacheFirst) }
                launch { net.get(mediaThreads(id), FetchPolicy.CacheFirst) }
            }
        }
    }

    suspend fun pull() {
        if (!pulled.due()) return
        withRequestSource("title.pull") {
            coroutineScope {
                if (social.pulled()) {
                    launch { net.prefetch("title.pull") { net.get(following(id)) } }
                    launch { net.prefetch("title.pull") { net.get(mediaThreads(id)) } }
                }
                launch { if (net.get(details(id))) pulled.fetched() }
            }
        }
    }
}

internal suspend fun ScenarioNetwork.openTitle(id: Int, inLibrary: Boolean) = TitlePage(this, id).open(inLibrary)

/** S4. Three titles not seen before, one after the other. */
internal suspend fun ScenarioNetwork.s4ThreeTitles(inLibrary: Boolean) {
    for (id in listOf(11, 12, 13)) {
        openTitle(id, inLibrary)
        delay(8_000)
    }
}

/** DT1. A title read again after five minutes, with its details still in the cache. */
internal suspend fun ScenarioNetwork.s4eTitleRevisit() {
    TitlePage(this, 11).open(inLibrary = true)
    delay(5.minutes)
    TitlePage(this, 11).open(inLibrary = true, detailsCached = true)
}

/** DT1. A title page, its Social tab shown, the tab left and shown again, then a pull. */
internal suspend fun ScenarioNetwork.s4gSocialTab() {
    val title = TitlePage(this, 11)
    title.open(inLibrary = true)
    delay(5_000)
    title.showSocial()
    delay(5_000)
    title.showSocial()
    delay(20_000)
    title.pull()
}

/** UX1. An impatient reader pulls a title page [pulls] times, [gapSeconds] apart. */
internal suspend fun ScenarioNetwork.s4cTitlePulls(pulls: Int = 3, gapSeconds: Long = 2) {
    val title = TitlePage(this, 11)
    repeat(pulls) {
        delay(gapSeconds * 1_000)
        title.pull()
    }
}

/**
 * DT6. Ten taps on the tracker, [gapMs] apart. A run becomes one entry check and one save of the
 * count it settled on, through the same [ProgressBurst] the title page uses. There is no details
 * refetch afterwards, the page draws the library row the save wrote.
 */
internal suspend fun ScenarioNetwork.s7TenProgressTaps(gapMs: Long = 300) = withRequestSource("title.progress") {
    coroutineScope {
        val burst = ProgressBurst(this) { _, settled, _ ->
            prefetch("title.progress") { get(GetViewerListEntryQuery(mediaId = 11), store = false) }
            send(saveEntry(11, progress = settled))
            settled
        }
        var row = 0
        repeat(10) { tap ->
            burst.tap(rowProgress = row, target = tap + 1)
            delay(gapMs)
            // The row moves when a save lands, so a slow tap starts its run from the new count.
            if (burst.shown.value == null) row = tap + 1
        }
    }
}

/**
 * DT3 and DT17. Open the sheet on a title that is in the library and save. The entry check on open
 * is the only read. The save writes the library row the page draws, so nothing is refetched, and
 * the people lists and the stats tab are left as they were.
 */
internal suspend fun ScenarioNetwork.s12EditEntryOnTitlePage() = withRequestSource("title.edit") {
    prefetch("title.edit") { get(GetViewerListEntryQuery(mediaId = 11), store = false) }
    send(saveEntry(11, status = MediaListStatus.CURRENT, progress = 3))
}

/**
 * DT3 and DT16. Open the sheet on a title the library has no row for, and add it. Asking for the
 * viewer's entry on open guards a blind overwrite and writes the row if AniList already has one. A
 * new entry gets its row from the answer to the save, so nothing follows it.
 */
internal suspend fun ScenarioNetwork.s12cEditNewEntry() = withRequestSource("title.edit") {
    get(GetViewerListEntryQuery(mediaId = 11), store = false)
    send(saveEntry(11, status = MediaListStatus.PLANNING))
}

/**
 * Hold a cover of a title on no list and add it from the sheet. The sheet waits on the viewer's
 * entry, as the title page's does, and the save's answer writes the row.
 */
internal suspend fun ScenarioNetwork.s12gHoldToAdd() {
    withRequestSource("editor.open") { get(GetViewerListEntryQuery(mediaId = 21), store = false) }
    withRequestSource("editor.save") { send(saveEntry(21, status = MediaListStatus.PLANNING)) }
}

/** Hold the cover of a tracked title and change its progress. The row opens the sheet, checked first. */
internal suspend fun ScenarioNetwork.s12hHoldToEdit() {
    prefetch("editor.open") { get(GetViewerListEntryQuery(mediaId = 11), store = false) }
    withRequestSource("editor.save") { send(saveEntry(11, progress = 4)) }
}

/** DT4. Delete the entry from the title page. The row and the title's copy of it are cleared locally. */
internal suspend fun ScenarioNetwork.s12dDeleteEntry() = withRequestSource("title.edit") {
    send(DeleteMediaListEntryMutation(id = Optional.present(4711)))
}

/** DT7 and DT8. A burst of votes is one rate, whose answer is written into the cached title. */
internal suspend fun ScenarioNetwork.s12eRateReview() = withRequestSource("title.rate") {
    send(RateReviewMutation(reviewId = Optional.present(31), rating = Optional.present(ReviewRating.UP_VOTE)))
}

/** DT9. Recommend a title, then refetch the title alone, since the answer does not carry the recommended one. */
internal suspend fun ScenarioNetwork.s12fRecommendTitle() = withRequestSource("title.rate") {
    send(
        SaveRecommendationMutation(
            mediaId = Optional.present(11),
            mediaRecommendationId = Optional.present(12),
            rating = Optional.present(RecommendationRating.RATE_UP),
        ),
    )
    get(details(11))
}

/** A title as Discover and Search draw it on a card: its own half, with nothing of the viewer's. */
private fun shownCard(mediaId: Int, type: MediaType? = MediaType.ANIME) = LibraryEntry(
    id = 0,
    mediaId = mediaId,
    titleRomaji = "A title",
    titleEnglish = null,
    titleNative = null,
    titleUserPreferred = "A title",
    coverUrl = "https://img/cover.jpg",
    progress = 0,
    totalEpisodes = 12,
    totalChapters = null,
    totalVolumes = null,
    type = type,
    status = LibraryStatus.UNKNOWN,
)

/** The library's row for a title on Planning, which is what the notification's action finds. */
private fun planningRow(mediaId: Int) = LibraryEntryEntity(
    id = 4711,
    ownerId = 1,
    mediaId = mediaId,
    titleRomaji = "A title",
    titleEnglish = null,
    titleNative = null,
    titleUserPreferred = "A title",
    coverUrl = "https://img/cover.jpg",
    progress = 0,
    totalEpisodes = 12,
    totalChapters = null,
    totalVolumes = null,
    mediaType = MediaType.ANIME,
    status = LibraryStatus.PLANNING,
    nextAiringEpisode = null,
    timeUntilAiring = null,
    mediaStatus = null,
)

/**
 * DI5. Add to planning from a card. The save answers with the entry, so a title the card, the cached
 * details or the library already knows costs the save alone. The details are fetched after it only for
 * a title nothing knows, which [mediaHalfForSave] decides as the repository does.
 */
internal suspend fun ScenarioNetwork.s13AddToPlanning(card: LibraryEntry? = shownCard(21)) =
    withRequestSource("discover.planning") {
        send(saveEntry(21, status = MediaListStatus.PLANNING))
        if (mediaHalfForSave(row = null, details = null, card = card) == null) get(details(21))
    }

/** WK7. Add to Watching from the planning notification, on the active account, where the title is on Planning already. */
internal suspend fun ScenarioNetwork.s13cAddToWatchingFromNotification() =
    withRequestSource("receiver.addToWatching") {
        send(saveEntry(21, status = MediaListStatus.CURRENT))
        if (mediaHalfForSave(row = planningRow(21), details = null, card = null) == null) get(details(21))
    }

// --- Search ---

/** SE1. The combined search with the lists [buckets] asks for, each one a unit (titles) or four (people). */
internal fun everything(text: String, buckets: SearchBuckets = SearchBuckets.ALL, page: Int = 1) = SearchEverythingQuery(
    search = Optional.present(text),
    page = Optional.present(page),
    perPage = Optional.present(20),
    wantAnime = buckets.anime,
    wantManga = buckets.manga,
    wantCharacters = buckets.characters,
    wantStaff = buckets.staff,
    wantUsers = buckets.users,
    wantStudios = buckets.studios,
)

/**
 * DiscoverSearchViewModel.observeSearchQuery, through the same [ResultMemory] lifetime and
 * [SearchTiers] the repository and view model use. The fake network cannot say how many titles a
 * query matches, so [mediaTotal] stands for what the titles came back with.
 */
internal class SearchScript(private val net: ScenarioNetwork) {
    private val memory = ResultMemory<SearchEverythingQuery, Unit>(
        lifetime = Lifetimes.SEARCH_RESULT,
        capacity = 24,
        wallClock = net.wallClock,
    )

    /**
     * One submit, then the reader looks at the results for [stay] before leaving them for a title or
     * a new query. The people lists follow only if the reader is still there when they are due.
     */
    suspend fun submit(
        text: String,
        category: ResultCategory = ResultCategory.ALL,
        mediaTotal: Int = Assumed.SEARCH_TITLES,
        stay: Duration = Duration.ZERO,
    ) = withRequestSource("search.submit") {
        val first = SearchTiers.first(text, browsingStudios = false, activeCategory = category)
        ask(text, first)
        val (rest, wait) = SearchTiers.rest(first, text, mediaTotal) ?: return@withRequestSource
        if (wait > stay) return@withRequestSource
        delay(wait)
        withRequestSource("search.people") {
            if (wait > Duration.ZERO) {
                withRequestPriority(RequestPriority.Prefetch) { ask(text, rest) }
            } else {
                ask(text, rest)
            }
        }
    }

    private suspend fun ask(text: String, buckets: SearchBuckets) {
        val operation = everything(text, buckets)
        memory.load(operation) {
            if (net.get(operation, FetchPolicy.NetworkFirst)) DomainResult.Success(Unit) else DomainResult.Error("failed")
        }
    }
}

/** SE1. One submit. The reader opens a title at once, or stays on the results for [stay]. */
internal suspend fun ScenarioNetwork.s5OneSearchSubmit(
    category: ResultCategory = ResultCategory.ALL,
    mediaTotal: Int = Assumed.SEARCH_TITLES,
    stay: Duration = Duration.ZERO,
) = SearchScript(this).submit("mika", category, mediaTotal, stay)

/**
 * SE3 to SE8. The pickers that search while the reader types. A search goes out after a pause, and
 * its answer is kept for the universal search's lifetime, as SearchRepositoryImpl keeps it. The
 * author pickers ask for one list of members, the media pickers for one page of titles.
 */
internal class PickerScript(private val net: ScenarioNetwork) {
    private val authors = ResultMemory<String, Unit>(Lifetimes.SEARCH_RESULT, 24, net.wallClock)
    private val titles = ResultMemory<String, Unit>(Lifetimes.SEARCH_RESULT, 24, net.wallClock)

    suspend fun author(text: String) = withRequestSource("picker.author") {
        authors.load(text.trim().lowercase()) { answered(net.get(searchUsers(text.trim()), store = false)) }
    }

    suspend fun title(text: String) = withRequestSource("picker.media") {
        titles.load(text.trim()) { answered(net.get(searchTitles(text.trim()), store = false)) }
    }

    private fun answered(ok: Boolean): DomainResult<Unit> =
        if (ok) DomainResult.Success(Unit) else DomainResult.Error("failed")
}

/** SE3. The author picker, typed as "mi" and then "mika" with a pause after each. */
internal suspend fun ScenarioNetwork.s16AuthorPicker() {
    val picker = PickerScript(this)
    picker.author("mi")
    delay(1_500)
    picker.author("mika")
}

/** SE10. Three more pages of the characters category, each asking for that list alone. */
internal suspend fun ScenarioNetwork.s18PeoplePages() = withRequestSource("search.page") {
    val buckets = checkNotNull(SearchTiers.more(ResultCategory.CHARACTERS))
    for (page in 2..4) {
        get(everything("mika", buckets, page), store = false)
        delay(3_000)
    }
}

/** SE10. The reader opens each people chip in turn and scrolls it to a second page. */
internal suspend fun ScenarioNetwork.s18bEachPeopleCategoryOnce() = withRequestSource("search.page") {
    val people = listOf(ResultCategory.CHARACTERS, ResultCategory.STAFF, ResultCategory.USERS, ResultCategory.STUDIOS)
    for (category in people) {
        get(everything("mika", checkNotNull(SearchTiers.more(category)), 2), store = false)
        delay(3_000)
    }
}

// --- Calendar ---

/**
 * CalendarViewModel.loadWeek, through the same [AiringWindowMemory] the repository uses: a week
 * shown lately comes from memory, the viewer's list is one query on their ids and everything is the
 * whole schedule.
 */
internal class CalendarScript(
    private val net: ScenarioNetwork,
    private var mine: Boolean = true,
) {
    private val memory = AiringWindowMemory(lifetime = Lifetimes.CALENDAR, wallClock = net.wallClock)
    private val membership = ListMembership()
    private val reads = EntityPageReads(net.freshness, FavouriteOverrideStore(), membership)

    /** A title added to the list from its page: the save, and the bookkeeping once AniList accepted it. */
    suspend fun addToList(mediaId: Int) = withRequestSource("title.status") {
        val owner = reads.owner()
        if (net.send(saveEntry(mediaId, status = MediaListStatus.PLANNING))) reads.listMembershipChanged(owner)
    }

    /** The viewer's list or everything, as the toggle in the top bar chooses. */
    fun showMine(value: Boolean) {
        mine = value
    }

    /** The week [offset] weeks from this one. */
    suspend fun openWeek(offset: Int, refresh: Boolean = false) = withRequestSource("calendar.week") {
        val week = 7 * Assumed.ONE_DAY_SECONDS
        val key = AiringWindowMemory.Key(
            owner = Assumed.ME,
            mine = mine,
            showAdult = false,
            startSec = offset * week.toLong(),
            endSec = (offset + 1) * week.toLong(),
            listChanges = if (mine) membership.count.value else 0L,
        )
        memory.load(key, refresh) {
            var complete = true
            val pages = if (mine) Assumed.VIEWER_WEEK_PAGES else Assumed.WEEK_PAGES
            repeat(pages) { page ->
                val query = airingPage(page + 1, offset * week, (offset + 1) * week, if (mine) VIEWER_IDS else null)
                complete = (if (mine) net.get(query, FetchPolicy.NetworkOnly, store = false) else net.get(query, FetchPolicy.NetworkFirst)) && complete
            }
            if (complete) DomainResult.Success(emptyList()) else DomainResult.Error("failed")
        }
    }

    private companion object {
        val VIEWER_IDS = listOf(101, 102, 103, 104, 105)
    }
}

/** CalendarViewModel.loadWeek. The viewer's week, a title added to the list, the same week again. */
internal suspend fun ScenarioNetwork.s6fCalendarAfterAnAdd() {
    val calendar = CalendarScript(this)
    calendar.openWeek(0)
    delay(60_000)
    calendar.addToList(mediaId = 1535)
    delay(60_000)
    calendar.openWeek(0)
}

/** CalendarViewModel.loadWeek. Open the calendar, then step to the next week twice. */
internal suspend fun ScenarioNetwork.s6CalendarThreeWeeks(mine: Boolean = true) {
    val calendar = CalendarScript(this, mine)
    for (offset in listOf(0, 1, 2)) {
        calendar.openWeek(offset)
        delay(4_000)
    }
}

// --- Profile ---

private fun profile(own: Boolean) = GetFullUserProfileQuery(
    userId = if (own) Optional.present(Assumed.ME) else Optional.present(Assumed.OTHER_USER),
    includeViewer = Optional.present(own),
)

/** The profile load asks for the feed alone, the Status and Messages pages wait for their filter. */
private fun activities(own: Boolean) = activityPagesQuery(
    userId = if (own) Assumed.ME else Assumed.OTHER_USER,
    roots = setOf(ActivityRoot.ALL),
)

/** [get], recording the fetch under [key] when the answer came over the network, as the repositories do. */
private suspend fun <D : Query.Data> ScenarioNetwork.getRecording(
    query: Query<D>,
    policy: FetchPolicy,
    key: String,
): Boolean = attempt {
    val owner = freshness.owner()
    val response = client.query(query).fetchPolicy(policy).execute()
    val ok = response.exception == null && !response.hasErrors()
    if (ok) freshness.recordAnswer(key, response.isFromCache, owner)
    ok
}

private fun profileTarget(own: Boolean) = if (own) Assumed.ME else Assumed.OTHER_USER

/**
 * ProfileRepositoryImpl.fetchUserProfile. The profile and its feed count as fetched when both
 * answers came over the network, a cache hit or a missing feed leaves the time alone.
 */
private suspend fun ScenarioNetwork.profileLoad(own: Boolean, policy: FetchPolicy): Boolean = attempt {
    val owner = freshness.owner()
    val profileAnswer = client.query(profile(own)).fetchPolicy(policy).execute()
    val feedAnswer = client.query(activities(own)).fetchPolicy(policy).execute()
    val ok = profileAnswer.exception == null && feedAnswer.exception == null
    if (ok) {
        freshness.recordAnswer(
            FreshnessKey.profile(profileTarget(own)),
            fromCache = profileAnswer.isFromCache || feedAnswer.isFromCache,
            owner = owner,
        )
    }
    ok
}

/** ProfileViewModel.fetchStats. Inside its lifetime the cached page stands, after it the network is asked. */
private suspend fun ScenarioNetwork.statsLoad(target: Int) = withRequestSource("profile.stats") {
    val key = FreshnessKey.stats(target)
    val policy = if (freshness.isFresh(key, Lifetimes.PROFILE)) FetchPolicy.CacheFirst else FetchPolicy.NetworkFirst
    getRecording(GetUserStatisticsQuery(userId = Optional.present(target)), policy, key)
}

/** ProfileRepositoryImpl.getPeopleCounts, through the same source. An hour in memory, the network after it. */
private suspend fun ScenarioNetwork.peopleCountsLoad(target: Int, refresh: Boolean = false) =
    withRequestSource("profile.counts") {
        attempt { peopleCounts.totals(freshness.owner(), target, refresh) is DomainResult.Success }
    }

/**
 * PR1 to PR5. ProfileViewModel at open. The soft refresh at composition reads the profile and its feed
 * from the cache, or asks for them when the cache holds nothing, and the stats, the people counts and
 * the follow state go with it. Your own list comes from Room and costs nothing, another member's is
 * asked for. The latest review waits for the Overview to reach its card, [reviewsInView]. A profile
 * older than its lifetime is loaded again once, 500 ms later and behind the loads still on their way.
 *
 * @param cachedAlready the Apollo cache holds the profile from an earlier visit, so the soft load is
 *   a hit that costs nothing.
 */
internal suspend fun ScenarioNetwork.openProfile(
    own: Boolean,
    cachedAlready: Boolean,
    reviewsInView: Boolean = false,
) {
    val target = profileTarget(own)
    coroutineScope {
        val first = async {
            withRequestSource("profile.open") {
                profileLoad(own, if (cachedAlready) FetchPolicy.CacheOnly else FetchPolicy.CacheFirst)
            }
        }
        val stats = launch { statsLoad(target) }
        // Your own profile is on screen at once from Room, another member's once the first load lands.
        launch {
            if (!own) first.await()
            peopleCountsLoad(target)
        }
        launch {
            if (!own) first.await()
            if (!own) {
                withRequestSource("profile.list") {
                    get(GetUserLibraryQuery(username = Optional.present("someone"), type = MediaType.ANIME), FetchPolicy.CacheFirst)
                }
                // A profile that came over the network brought the follow state with it, one served
                // from the cache did not.
                if (cachedAlready) {
                    withRequestSource("profile.follow") { get(GetUserFollowStateQuery(userId = target), FetchPolicy.NetworkFirst) }
                }
            }
            if (reviewsInView) withRequestSource("profile.reviews") { get(GetUserReviewsQuery(userId = target)) }
        }
        launch {
            delay(500)
            if (!own) first.await()
            stats.join()
            if (!freshness.isFresh(FreshnessKey.profile(target), Lifetimes.PROFILE)) {
                withRequestSource("profile.open") { profileLoad(own, FetchPolicy.NetworkOnly) }
            }
        }
    }
}

/** S8. Your own profile, first open of the day, the Apollo cache already warm. */
internal suspend fun ScenarioNetwork.s8OwnProfile(reviewsInView: Boolean = false) =
    openProfile(own = true, cachedAlready = true, reviewsInView = reviewsInView)

/** S11. Someone else's profile, first visit. */
internal suspend fun ScenarioNetwork.s11OtherProfile() = openProfile(own = false, cachedAlready = false)

/**
 * UX1. The pull gesture on a profile as ProfileViewModel sends it: the profile, its feed and the
 * follower and following totals again,
 * unless both came over the network within [Lifetimes.PULL_COOLDOWN], which it reads from the same
 * freshness record.
 */
internal suspend fun ScenarioNetwork.pullProfile(own: Boolean) {
    if (freshness.isFresh(FreshnessKey.profile(profileTarget(own)), Lifetimes.PULL_COOLDOWN)) return
    coroutineScope {
        launch { withRequestSource("profile.open") { profileLoad(own, FetchPolicy.NetworkOnly) } }
        // The follower and following totals are asked for again with the pull, past what is remembered.
        launch { peopleCountsLoad(profileTarget(own), refresh = true) }
    }
}

/** UX1. Your own profile opens, and is pulled [gapSeconds] later. */
internal suspend fun ScenarioNetwork.s8hOwnProfileThenPull(gapSeconds: Long) {
    s8OwnProfile()
    delay(gapSeconds * 1_000)
    pullProfile(own = true)
}

/** The same visit again, with the answers the first one left in the Apollo cache. */
internal suspend fun ScenarioNetwork.openProfileAgain(own: Boolean) = openProfile(own = own, cachedAlready = true)

/**
 * PR1, the Activity tab. The reader opens [filters] in turn. Status and Messages ask for the pages
 * only they list, once, through the same [ProfileExtraActivities] and filter roots the view model uses.
 */
internal suspend fun ScenarioNetwork.profileActivityFilters(own: Boolean, filters: List<ProfileActivityFilter>) {
    val target = if (own) Assumed.ME else Assumed.OTHER_USER
    var extra = ProfileExtraActivities()
    for (filter in filters) {
        val roots = filter.extraRoots(own)
        if (roots.isNotEmpty() && extra.shouldAsk(filter)) {
            extra = extra.asking(filter)
            val answered = withRequestSource("profile.activities") {
                get(activityPagesQuery(target, roots), FetchPolicy.NetworkFirst)
            }
            extra = if (answered) extra.answered(filter, emptyList(), extra.epoch) else extra.failed(filter, extra.epoch)
        }
        delay(2_000)
    }
}

// --- Feed and notifications ---

private fun feedPage1() = GetActivityFeedQuery(page = 1, perPage = 25)

/**
 * FeedViewModel.onScreenVisible and load, through the same [RevisitCooldown] and lifetime. A return
 * inside [Lifetimes.FEED_REVISIT] of the last page 1 shows what is drawn and asks for nothing.
 */
internal class FeedScript(private val net: ScenarioNetwork) {
    private val revisit = RevisitCooldown(Lifetimes.FEED_REVISIT, net.wallClock)

    suspend fun open() = page1()

    /** The reader comes back to the Feed from a post, a profile or another tab. */
    suspend fun returns() {
        if (revisit.due()) page1()
    }

    /** The pull gesture, turned down while the page is seconds old. */
    suspend fun pull() {
        if (revisit.due(Lifetimes.PULL_COOLDOWN)) page1()
    }

    private suspend fun page1() = withRequestSource("feed.page") {
        if (net.get(feedPage1(), store = false)) revisit.fetched()
    }
}

/** FE2. Returns to the Feed [gapSeconds] apart, each one asking only once the last page 1 is old enough. */
internal suspend fun ScenarioNetwork.s9FeedReturns(feed: FeedScript, returns: Int = 5, gapSeconds: Long = 20) {
    repeat(returns) {
        delay(gapSeconds * 1_000)
        feed.returns()
    }
}

/** S14. The same, reading a post between each return. */
internal suspend fun ScenarioNetwork.s14FeedWithPosts(feed: FeedScript, posts: Int = 5) {
    repeat(posts) { index ->
        withRequestSource("activity.open") { get(GetActivityQuery(id = 100 + index), store = false) }
        delay(20_000)
        feed.returns()
    }
}

/**
 * FE9. The activity page as ActivityDetailViewModel drives it. The page is read when opened and
 * again after a saved reply only when [ReplyRefetch] says so. [subscribed] is the bell the page
 * shows for the viewer.
 */
internal class ActivityPageScript(private val net: ScenarioNetwork, private val subscribed: Boolean) {
    private val refetch = ReplyRefetch(wallClock = net.wallClock)

    suspend fun open(id: Int) {
        val came = withRequestSource("activity.open") { net.get(GetActivityQuery(id = id), store = false) }
        if (came) refetch.pageRead()
    }

    suspend fun reply(id: Int) {
        val saved = withRequestSource("activity.save") {
            net.send(SaveActivityReplyMutation(id = Optional.absent(), activityId = id, text = "a reply"))
        }
        if (saved && refetch.afterReply(subscribed)) open(id)
    }

    suspend fun editReply(id: Int, replyId: Int) {
        val saved = withRequestSource("activity.save") {
            net.send(SaveActivityReplyMutation(id = Optional.present(replyId), activityId = id, text = "an edit"))
        }
        if (saved && refetch.afterReplyEdit()) open(id)
    }
}

/** FE9. Someone else's activity, bell off: open it and reply twenty seconds later. */
internal suspend fun ScenarioNetwork.s27aReplyToSomeoneElse() {
    val page = ActivityPageScript(this, subscribed = false)
    page.open(300)
    delay(20_000)
    page.reply(300)
}

/** FE9. An activity the viewer is subscribed to: open it and reply twenty seconds later. */
internal suspend fun ScenarioNetwork.s27bReplyToASubscribedActivity() {
    val page = ActivityPageScript(this, subscribed = true)
    page.open(300)
    delay(20_000)
    page.reply(300)
}

/** FE9. Bell off, two replies twenty seconds apart. */
internal suspend fun ScenarioNetwork.s27cTwoReplies() {
    val page = ActivityPageScript(this, subscribed = false)
    page.open(300)
    delay(20_000)
    page.reply(300)
    delay(20_000)
    page.reply(300)
}

/** FE9. Open an activity and edit the viewer's own reply twenty seconds later. */
internal suspend fun ScenarioNetwork.s27dEditAReply() {
    val page = ActivityPageScript(this, subscribed = false)
    page.open(300)
    delay(20_000)
    page.editReply(300, replyId = 7)
}

/** FE9. A reply sent once the page has outlived [Lifetimes.ACTIVITY_PAGE], when others may have replied. */
internal suspend fun ScenarioNetwork.s27eReplyToAnOldPage() {
    val page = ActivityPageScript(this, subscribed = true)
    page.open(300)
    delay(Lifetimes.ACTIVITY_PAGE.inWholeMilliseconds + 60_000)
    page.reply(300)
}

/**
 * FE11. A status opened and then edited on its own screen, as EditActivityViewModel drives it. The
 * page offers its copy of the post, so the editor reads nothing, and the save's answer carries the
 * new body so nothing is read after it. [offered] is false when the offer was not there to take,
 * which sends the editor to read the post itself.
 */
internal suspend fun ScenarioNetwork.s28EditOnItsOwnScreen(offered: Boolean) {
    val id = 301
    withRequestSource("activity.open") { get(GetActivityQuery(id = id), store = false) }
    delay(20_000)
    if (!offered) withRequestSource("activity.open") { get(GetActivityQuery(id = id), store = false) }
    withRequestSource("activity.save") { send(SaveTextActivityMutation(id = Optional.present(id), text = "an edit")) }
}

/**
 * NO2. The inbox as NotificationsViewModel drives it. A chip asks for its first page the first time
 * it is tapped and shows the page it holds when tapped again inside [Lifetimes.INBOX_FILTER], through
 * the same [RevisitCooldown] per filter. A pull right after a page asks for nothing.
 */
internal class InboxScript(private val net: ScenarioNetwork) {
    private val fetched = mutableMapOf<NotificationType?, RevisitCooldown>()

    private fun cooldown(type: NotificationType?) =
        fetched.getOrPut(type) { RevisitCooldown(Lifetimes.INBOX_FILTER, net.wallClock) }

    /** The inbox opens on All. */
    suspend fun open() = page1(null)

    suspend fun tap(type: NotificationType?) {
        if (cooldown(type).due()) page1(type)
    }

    /** The pull gesture on the filter that is open. */
    suspend fun pull(type: NotificationType?) {
        if (cooldown(type).due(Lifetimes.PULL_COOLDOWN)) page1(type)
    }

    private suspend fun page1(type: NotificationType?) = withRequestSource("inbox.page") {
        val query = GetNotificationsQuery(
            page = Optional.present(1),
            perPage = Optional.present(25),
            typeIn = if (type == null) Optional.absent() else Optional.present(listOf(type)),
        )
        if (net.get(query, store = false)) cooldown(type).fetched()
    }
}

/** Five filters, each tapped for the first time, three seconds apart. */
internal suspend fun ScenarioNetwork.s15NotificationFilters(inbox: InboxScript) {
    val filters = listOf(
        NotificationType.AIRING,
        NotificationType.FOLLOWING,
        NotificationType.ACTIVITY_REPLY,
        NotificationType.ACTIVITY_LIKE,
        NotificationType.THREAD_COMMENT_REPLY,
    )
    for (filter in filters) {
        delay(3_000)
        inbox.tap(filter)
    }
}

/** NO2. Airing and All three times over, each tap a revisit but the first. */
internal suspend fun ScenarioNetwork.s15bFlipBetweenTwoFilters(inbox: InboxScript) {
    repeat(3) {
        delay(3_000)
        inbox.tap(NotificationType.AIRING)
        delay(3_000)
        inbox.tap(null)
    }
}

// --- Detail pages and forum ---

/**
 * PG1, PG3, PG5. The character, staff and studio pages as DetailsRepositoryImpl reads them, through
 * the same [EntityPageReads] rule: a first page read lately comes from the cache, and an answer from
 * the network is recorded. The fake AniList answers with no content, so a page counts as read once
 * it came back, and whether the favourite agrees with a toggle is the unit tests' business.
 */
internal class PeoplePagesScript(private val net: ScenarioNetwork) {
    private val reads = EntityPageReads(net.freshness, FavouriteOverrideStore(), ListMembership())

    suspend fun character(id: Int) = withRequestSource("character.open") {
        open(FavouriteEntity.CHARACTER, id, GetCharacterDetailsQuery(id = id, page = Optional.present(1)))
    }

    suspend fun staff(id: Int) = withRequestSource("staff.open") {
        open(
            FavouriteEntity.STAFF,
            id,
            GetStaffDetailsQuery(id = id, page = Optional.present(1), staffMediaPage = Optional.present(1)),
        )
    }

    suspend fun studio(id: Int) = withRequestSource("studio.open") {
        open(FavouriteEntity.STUDIO, id, GetStudioDetailsQuery(id = Optional.present(id), page = Optional.present(1)))
    }

    /** The heart on a character's page: the mutation, and the bookkeeping once AniList accepted it. */
    suspend fun toggleCharacter(id: Int, newState: Boolean) = withRequestSource("character.favourite") {
        val toggle = ToggleFavouriteMutation(
            animeId = Optional.absent(),
            mangaId = Optional.absent(),
            characterId = Optional.present(id),
            staffId = Optional.absent(),
            studioId = Optional.absent(),
        )
        val owner = reads.owner()
        if (net.send(toggle)) reads.toggled(FavouriteEntity.CHARACTER, id, newState, owner)
    }

    /** A title added to the list from its own page: the save, and the bookkeeping once AniList accepted it. */
    suspend fun addToList(mediaId: Int) = withRequestSource("title.status") {
        val owner = reads.owner()
        val save = SaveMediaListEntryMutation(
            mediaId = Optional.present(mediaId),
            status = Optional.present(MediaListStatus.PLANNING),
        )
        if (net.send(save)) reads.listMembershipChanged(owner)
    }

    private suspend fun <D : Query.Data> open(entity: FavouriteEntity, id: Int, query: Query<D>): Boolean = attempt {
        val owner = reads.owner()
        val policy = reads.policy(entity, id, firstPage = true, allowCached = true, owner = owner)
        val response = net.client.query(query).fetchPolicy(policy).execute()
        val ok = response.exception == null && !response.hasErrors()
        if (ok) reads.settle(entity, id, serverValue = false, fromCache = response.isFromCache, firstPage = true, owner = owner)
        ok
    }
}

/** PG1. A character opened twice in one session, a minute apart, which is inside the page's lifetime. */
internal suspend fun ScenarioNetwork.s17CharacterTwice() {
    val pages = PeoplePagesScript(this)
    pages.character(31)
    delay(60_000)
    pages.character(31)
}

/** PG1, PG3, PG5. A character, a staff member and a studio, each opened twice. */
internal suspend fun ScenarioNetwork.s17bEachKindTwice() {
    val pages = PeoplePagesScript(this)
    repeat(2) {
        pages.character(31)
        pages.staff(95)
        pages.studio(37)
        delay(60_000)
    }
}

/** PG1. The favourite is toggled on the page, so the copy in the cache is stale and the next open asks again. */
internal suspend fun ScenarioNetwork.s17cOpenToggleReopen() {
    val pages = PeoplePagesScript(this)
    pages.character(31)
    delay(60_000)
    pages.toggleCharacter(31, newState = true)
    delay(60_000)
    pages.character(31)
}

/** PG1. A title is added to the list, so the character's page marks it and has to be read again. */
internal suspend fun ScenarioNetwork.s17eOpenAddToListReopen() {
    val pages = PeoplePagesScript(this)
    pages.character(31)
    delay(60_000)
    pages.addToList(mediaId = 1535)
    delay(60_000)
    pages.character(31)
}

/** PG1. A page opened again after its lifetime asks the network. */
internal suspend fun ScenarioNetwork.s17dReopenAfterItsLifetime() {
    val pages = PeoplePagesScript(this)
    pages.character(31)
    delay(Lifetimes.ENTITY_PAGE.inWholeMilliseconds + 60_000)
    pages.character(31)
}

/**
 * FO3. A thread as ThreadDetailViewModel opens it, through the same [ThreadPageMemory] the repository
 * reads with: the thread and its first page of comments, from memory inside [Lifetimes.THREAD_PAGE].
 * A pull always asks, and a second pull inside [Lifetimes.PULL_COOLDOWN] of the last is turned down.
 * A change the viewer makes drops what is remembered of the thread, before and after the request.
 */
internal class ThreadPagesScript(private val net: ScenarioNetwork) {
    private val memory = ThreadPageMemory(net.wallClock)
    private val pulled = RevisitCooldown(Lifetimes.PULL_COOLDOWN, net.wallClock)

    suspend fun open(id: Int) = withRequestSource("thread.open") { read(id, allowCached = true) }

    suspend fun pull(id: Int) {
        if (!pulled.due()) return
        withRequestSource("thread.open") { if (read(id, allowCached = false)) pulled.fetched() }
    }

    /** A comment posted to the thread. */
    suspend fun reply(id: Int) = withRequestSource("thread.reply") {
        memory.changed(id)
        net.send(CreateForumCommentMutation(threadId = id, comment = "a reply"))
        memory.changed(id)
    }

    private suspend fun read(id: Int, allowCached: Boolean): Boolean = coroutineScope {
        val thread = async {
            memory.thread(Assumed.ME, id, allowCached) { net.answered(GetForumThreadQuery(id = id), aThread(id)) }
        }
        val comments = async {
            memory.comments(Assumed.ME, id, newestFirst = false, allowCached = allowCached) {
                net.answered(
                    GetForumCommentsQuery(threadId = id, page = Optional.present(1), perPage = Optional.present(25)),
                    aFirstPage(),
                )
            }
        }
        thread.await() is DomainResult.Success && comments.await() is DomainResult.Success
    }
}

/** The request went out and came back, which is all the memory needs to keep an answer. */
private suspend fun <D : Query.Data, V> ScenarioNetwork.answered(query: Query<D>, value: V): DomainResult<V> =
    if (get(query)) DomainResult.Success(value) else DomainResult.Error("the request did not come back")

private fun aThread(id: Int) = ForumThread(
    id = id,
    title = "thread $id",
    body = null,
    replyCount = 0,
    viewCount = 0,
    likeCount = 0,
    isLiked = false,
    isSubscribed = false,
    isLocked = false,
    authorId = 1,
    authorName = "author",
    authorAvatarUrl = null,
    categories = emptyList(),
    createdAt = 0,
    updatedAt = 0,
    siteUrl = null,
)

private fun aFirstPage() = PaginatedResult<ForumComment>(
    items = emptyList(),
    hasNextPage = false,
    currentPage = 1,
    totalPages = 1,
)

/** FO3. The same thread opened twice, half a minute apart. */
internal suspend fun ScenarioNetwork.s19ThreadTwice() {
    val thread = ThreadPagesScript(this)
    thread.open(41)
    delay(30_000)
    thread.open(41)
}

/** FO3. A reply in between makes the remembered copy out of date, so the reopen asks. */
internal suspend fun ScenarioNetwork.s19bOpenReplyReopen() {
    val thread = ThreadPagesScript(this)
    thread.open(41)
    delay(20_000)
    thread.reply(41)
    delay(20_000)
    thread.open(41)
}

/** FO3. The thread opened again once its lifetime is over. */
internal suspend fun ScenarioNetwork.s19cOpenAfterTheLifetime() {
    val thread = ThreadPagesScript(this)
    thread.open(41)
    delay(Lifetimes.THREAD_PAGE.inWholeMilliseconds + 30_000)
    thread.open(41)
}

/** UX1. An impatient reader pulls the thread page [pulls] times, [gapSeconds] apart. */
internal suspend fun ScenarioNetwork.s19dThreadPulls(pulls: Int = 3, gapSeconds: Long = 2) {
    val thread = ThreadPagesScript(this)
    thread.open(41)
    repeat(pulls) {
        delay(gapSeconds * 1_000)
        thread.pull(41)
    }
}

/**
 * FO1. The Forum hub as ForumViewModel drives its Overview: three sections, one of them usually free
 * from the cache. A return to the Overview inside [Lifetimes.FORUM_OVERVIEW] shows them as they
 * are, and a pull inside [Lifetimes.PULL_COOLDOWN] of the sections coming back is turned down.
 * The sections count as fetched only when all three came back, through the same [RevisitCooldown].
 */
internal class ForumOverviewScript(private val net: ScenarioNetwork) {
    private val fetched = RevisitCooldown(Lifetimes.FORUM_OVERVIEW, net.wallClock)

    suspend fun open() = load()

    /** The feed is switched from another one back to the Overview. */
    suspend fun switchBack() {
        if (fetched.due()) load()
    }

    suspend fun pull() {
        if (fetched.due(Lifetimes.PULL_COOLDOWN)) load()
    }

    /** Another feed of the hub, one page of threads. */
    suspend fun openRecent() = withRequestSource("forum.feed") {
        net.get(GetForumThreadsQuery(page = Optional.present(1), perPage = Optional.present(20)))
    }

    /**
     * A section came back unless its request threw, which is how the repository hands a failure to
     * the view model. Its data is not looked at: the fake answers with none, and a cache-first read
     * of that reports a miss that the repository, which reads `data`, never sees as a failure.
     */
    private suspend fun <D : Query.Data> came(query: Query<D>, policy: FetchPolicy = FetchPolicy.NetworkOnly) =
        attempt {
            net.client.query(query).fetchPolicy(policy).execute()
            true
        }

    private suspend fun load() = withRequestSource("forum.overview") {
        val allCameBack = coroutineScope {
            listOf(
                async { came(GetForumOverviewQuery(page = Optional.present(1), perPage = Optional.present(15))) },
                async {
                    came(
                        GetForumThreadsQuery(
                            page = Optional.present(1),
                            perPage = Optional.present(15),
                            categoryId = Optional.present(5),
                        ),
                        FetchPolicy.CacheFirst,
                    )
                },
                async {
                    came(
                        GetForumOverviewQuery(
                            page = Optional.present(1),
                            perPage = Optional.present(15),
                            sort = Optional.present(listOf(ThreadSort.CREATED_AT_DESC)),
                        ),
                    )
                },
            ).awaitAll().all { it }
        }
        if (allCameBack) fetched.fetched()
    }
}

/** FO1, UX1. The Overview, then a pull six seconds later. */
internal suspend fun ScenarioNetwork.s20ForumOverviewThenPull(gapMs: Long = 6_000) {
    val overview = ForumOverviewScript(this)
    overview.open()
    delay(gapMs)
    overview.pull()
}

/** FO1. The Overview, another feed, and back to the Overview half a minute later. */
internal suspend fun ScenarioNetwork.s20bOverviewFeedSwitch() {
    val overview = ForumOverviewScript(this)
    overview.open()
    delay(10_000)
    overview.openRecent()
    delay(30_000)
    overview.switchBack()
}

// --- Recent reviews ---

/**
 * RV2. The recent reviews list as Discover's rail and the Reviews screen ask for it, through the same
 * [ReviewListMemory] the repository reads with: a page of one filter and sort, from memory inside
 * [Lifetimes.REVIEW_LIST]. A pull on Discover asks again, and a vote ends what is remembered.
 */
internal class ReviewListsScript(private val net: ScenarioNetwork) {
    private val memory = ReviewListMemory(net.wallClock) { Assumed.ME }

    /** Discover's reviews rail, page 1 of one media type. [refresh] is the pull to refresh. */
    suspend fun rail(type: MediaType, refresh: Boolean = false) =
        withRequestSource("discover.rails") { read(type, ReviewSortOption.Default, refresh) }

    /** The Reviews screen on one media type and sort, page 1. */
    suspend fun screen(type: MediaType?, sort: ReviewSortOption = ReviewSortOption.Default) =
        withRequestSource("reviews.list") { read(type, sort, refresh = false) }

    /** A vote on a review, which the repository reports to the memory once the mutation is answered. */
    suspend fun vote() = withRequestSource("review.rate") {
        net.send(RateReviewMutation(reviewId = Optional.present(31), rating = Optional.present(ReviewRating.UP_VOTE)))
        memory.changed()
    }

    private suspend fun read(type: MediaType?, sort: ReviewSortOption, refresh: Boolean) =
        memory.page(type, null, null, sort, page = 1, refresh = refresh) {
            net.answered(
                GetRecentReviewsQuery(
                    mediaType = type?.let { Optional.present(it) } ?: Optional.absent(),
                    sort = Optional.present(listOf(sort.apiValue)),
                    page = Optional.present(1),
                ),
                UserReviewsPage(reviews = emptyList(), hasNextPage = true),
            )
        }
}

/** RV2. Discover's rail, See all on the same media type, then the media filter flipped back and forth. */
internal suspend fun ScenarioNetwork.rv2ReviewFilters() {
    val reviews = ReviewListsScript(this)
    reviews.rail(MediaType.ANIME)
    delay(5_000)
    reviews.screen(MediaType.ANIME)
    delay(3_000)
    reviews.screen(MediaType.MANGA)
    delay(3_000)
    reviews.screen(null)
    delay(3_000)
    reviews.screen(MediaType.ANIME)
    delay(3_000)
    reviews.screen(MediaType.MANGA)
}

/** RV2. The sort changed and changed back, which is the same page twice. */
internal suspend fun ScenarioNetwork.rv2bSortFlipped() {
    val reviews = ReviewListsScript(this)
    reviews.screen(null)
    delay(3_000)
    reviews.screen(null, ReviewSortOption.HIGHEST_SCORE)
    delay(3_000)
    reviews.screen(null)
}

/** RV2. See all opened after the rail's page has outlived [Lifetimes.REVIEW_LIST]. */
internal suspend fun ScenarioNetwork.rv2cSeeAllAfterTheLifetime() {
    val reviews = ReviewListsScript(this)
    reviews.rail(MediaType.ANIME)
    delay(Lifetimes.REVIEW_LIST.inWholeMilliseconds + 60_000)
    reviews.screen(MediaType.ANIME)
}

/** RV2. A vote between the rail and See all makes the remembered page out of date, so See all asks. */
internal suspend fun ScenarioNetwork.rv2dVoteBetween() {
    val reviews = ReviewListsScript(this)
    reviews.rail(MediaType.ANIME)
    delay(20_000)
    reviews.vote()
    delay(20_000)
    reviews.screen(MediaType.ANIME)
}

/** RV2. A pull on Discover asks for the rail again although its page is a few seconds old. */
internal suspend fun ScenarioNetwork.rv2ePullOnDiscover() {
    val reviews = ReviewListsScript(this)
    reviews.rail(MediaType.ANIME)
    delay(15_000)
    reviews.rail(MediaType.ANIME, refresh = true)
}

// --- Link previews ---

/**
 * UX2. The bodies of a thread page as LinkPreviewProviderImpl looks their links up: Room answers
 * nothing, so every link goes through the same [BatchWindow] and [LinkPreviewNetwork]. A body links
 * one title and one character, and [bodiesTogether] of them compose in the same frame.
 */
internal class LinkPreviewScript(private val net: ScenarioNetwork) {
    private val batch = BatchWindow(
        window = 100.milliseconds,
        scope = net.appScope,
        fetch = LinkPreviewNetwork(dagger.Lazy { net.client })::fetch,
    )

    /** One body composes, asking for the links it holds. */
    suspend fun body(index: Int) {
        batch.get(listOf(LinkPreviewKey("anime", 1_000 + index), LinkPreviewKey("character", 2_000 + index)))
    }

    /** [count] bodies compose in the same frame. */
    suspend fun together(count: Int, from: Int = 0) = coroutineScope {
        (from until from + count).map { async { body(it) } }.awaitAll()
    }
}

/** UX2. Twelve comments with a link each compose together, as the first screen of a thread does. */
internal suspend fun ScenarioNetwork.s26TwelveBodiesTogether() = LinkPreviewScript(this).together(12)

/** UX2. The same twelve, four at a time as the reader scrolls, two seconds apart. */
internal suspend fun ScenarioNetwork.s26bTwelveBodiesScrolled() {
    val bodies = LinkPreviewScript(this)
    for (group in 0 until 3) {
        bodies.together(4, from = group * 4)
        delay(2_000)
    }
}

/** UX2. One body that links [titles] different titles, more than a page of the query holds. */
internal suspend fun ScenarioNetwork.s26cOneBodyWithManyTitles(titles: Int) {
    val batch = BatchWindow(
        window = 100.milliseconds,
        scope = appScope,
        fetch = LinkPreviewNetwork(dagger.Lazy { client })::fetch,
    )
    batch.get((1..titles).map { LinkPreviewKey("anime", it) })
}

// --- Scrolling ---

/**
 * UX3. A list the reader scrolls down until [items] are on screen, one request after another in the
 * sizes [PageSchedule] gives, as the view models ask for them.
 */
private suspend fun ScenarioNetwork.scrollTo(
    items: Int,
    source: String,
    ask: suspend (PageRequest) -> Unit,
) {
    var covered = 0
    var step = 1
    while (covered < items) {
        val request = PageSchedule.request(step)
        withRequestSource(source) { ask(request) }
        covered = request.page * request.perPage
        step++
        delay(3_000)
    }
}

/** UX3. The Feed scrolled down to [items] posts. */
internal suspend fun ScenarioNetwork.s23FeedScroll(items: Int) =
    scrollTo(items, "feed.page") { get(GetActivityFeedQuery(page = it.page, perPage = it.perPage), store = false) }

/**
 * Link previews as LinkPreviewProviderImpl asks for them when Room knows none of the titles: every
 * key goes through one [BatchWindow] over the network half. [users] is the user previews setting,
 * which is off until the reader turns it on.
 */
private class BatchedPreviews(net: ScenarioNetwork, users: Boolean) : LinkPreviewProvider {
    private val batch = BatchWindow(
        window = 100.milliseconds,
        scope = net.appScope,
        fetch = LinkPreviewNetwork(dagger.Lazy { net.client }, lookUpUsers = { users })::fetch,
    )

    override suspend fun getPreviews(links: List<RichTextBlock.AnilistLink>): Map<LinkPreviewKey, LinkPreview> =
        batch.get(links.map { it.previewKey }.distinct())
}

/**
 * A post of the scripted Feed. Every third post links a title, every twentieth a person, and the
 * posts that link nothing are list updates, which carry no body.
 */
private fun feedPost(index: Int): UserActivity {
    val body = buildString {
        if (index % 3 == 0) append("Watching https://anilist.co/anime/${10_000 + index}/title-$index. ")
        if (index % 20 == 0) append("With https://anilist.co/user/friend$index")
    }.trim()
    return UserActivity(
        id = index + 1,
        type = if (body.isEmpty()) ActivityType.MEDIA_LIST else ActivityType.TEXT,
        text = body.ifEmpty { null },
        timestamp = 1_000L + index,
    )
}

/**
 * UX3. The Feed scrolled down to [items] posts, as [s23FeedScroll] does, with the link cards of
 * its text posts. Each page is looked up once as it arrives, through the view model's own
 * [FeedLinkLookup], so the posts that scroll in later find their cards in memory. The people the
 * posts link are looked up only when [users] is on.
 */
internal suspend fun ScenarioNetwork.s23cFeedScrollWithLinks(items: Int, users: Boolean) {
    val lookup = FeedLinkLookup(BatchedPreviews(this, users), LinkPreviewMemory(), parse = { RichTextParser.parse(it) })
    var next = 0
    scrollTo(items, "feed.page") { request ->
        get(GetActivityFeedQuery(page = request.page, perPage = request.perPage), store = false)
        lookup.lookUp(List(request.perPage) { feedPost(next++) })
    }
}

/** UX3. The inbox on All scrolled down to [items] notifications. */
internal suspend fun ScenarioNetwork.s24InboxScroll(items: Int) =
    scrollTo(items, "inbox.page") {
        get(
            GetNotificationsQuery(
                page = Optional.present(it.page),
                perPage = Optional.present(it.perPage),
                typeIn = Optional.absent(),
            ),
            store = false,
        )
    }

/** UX3. A See all grid scrolled down to [items] titles. */
internal suspend fun ScenarioNetwork.s25SeeAllScroll(items: Int) =
    scrollTo(items, "discover.grid") {
        get(
            GetPaginatedMediaQuery(
                page = Optional.present(it.page),
                perPage = Optional.present(it.perPage),
                sort = Optional.present(listOf(MediaSort.TRENDING_DESC)),
                type = Optional.present(MediaType.ANIME),
            ),
            store = false,
        )
    }

// --- Background ---

/**
 * S10. A day of background work for one signed in account.
 * WK1 notification worker every 15 minutes, WK2 airing worker every six hours and at every start,
 * WK3 trending twice, ST3 libraries and ST1 options at every start, ST4 badge at every resume.
 */
private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS

// Odd seconds keep a start or a resume off the exact tick of a worker, where a join would be luck.
private val START_TIMES_MS = listOf(
    7 * HOUR_MS + 12 * 60_000L + 41_000L,
    12 * HOUR_MS + 48 * 60_000L + 9_000L,
    19 * HOUR_MS + 31 * 60_000L + 53_000L,
    21 * HOUR_MS + 9 * 60_000L + 27_000L,
    22 * HOUR_MS + 40 * 60_000L + 5_000L,
    23 * HOUR_MS + 20 * 60_000L + 31_000L,
)

/**
 * S10. A day of background work for one signed in account. [resumes] counts every return to the
 * app and includes the [starts]. WK1 notification worker every 15 minutes, WK2 airing worker every
 * six hours, WK3 trending twice. Each start and resume asks only what its lifetime says is due,
 * through [s1Start], so the options, the libraries, the airing set and the badge answer from what
 * the day has already fetched. A return before the first start belongs to a process of the day before.
 *
 * The worker's Planning alerts follow [PlanningAlerts]: the premieres are read when the stored look
 * is missing or six hours old, and the two checks run only on a poll where one is due. [premiere]
 * is a first episode of one Planning title, airing that many milliseconds into the day, or none.
 * [widgets] is whether a widget that shows the airing schedule or the trending list is placed, and
 * without one neither sync runs.
 * [intervalMinutes] is the cadence the poll runs at, 15 by default. When it is slower than that a
 * timer runs the Planning alerts alone at the next second a premiere enters a tier, unless [timers]
 * is off. [alertTimes], when given, is filled with the day's alerts and when each was sent, in
 * milliseconds into the day.
 */
internal suspend fun ScenarioNetwork.s10BackgroundDay(
    starts: Int,
    resumes: Int,
    premiere: Long? = null,
    intervalMinutes: Int = 15,
    timers: Boolean = true,
    alertTimes: MutableMap<String, Long>? = null,
    widgets: Boolean = true,
) = coroutineScope {
    launch {
        val planning = setOf(1, 2)
        val truth = listOfNotNull(
            premiere?.let { PlanningPremiere(airingId = 500, mediaId = 1, airingAt = (ScenarioNetwork.START_OF_DAY_UTC_MS + it) / 1000) },
        )
        var look: PremiereSnapshot? = null
        var timerAtMs: Long? = null
        val notifiedMedia = mutableSetOf<Int>()
        val sentMarkers = mutableSetOf<String>()

        suspend fun planningPass() {
            val nowMs = wallClock()
            val sinceStart = nowMs - ScenarioNetwork.START_OF_DAY_UTC_MS
            if (PlanningAlerts.needsRefresh(look, planning, nowMs)) {
                get(
                    GetPlanningPremieresQuery(mediaIds = Optional.present(listOf(1, 2)), airingAfter = 0, airingBefore = 10),
                    store = false,
                )
                look = PremiereSnapshot(nowMs, planning, truth.filter { it.airingAt in PlanningAlerts.window(nowMs / 1000) })
            }
            val candidates = PlanningAlerts.candidates(look?.premieres.orEmpty(), planning, nowMs / 1000)
            val due = PlanningAlerts.due(candidates, true, true, notifiedMedia, sentMarkers)
            if (due.aired) {
                get(
                    GetPlanningFirstEpisodesQuery(mediaIds = Optional.present(listOf(1, 2)), airingBefore = 10, airingAfter = 0),
                    store = false,
                )
                candidates.filter { it.second == PremiereTier.Aired }.forEach {
                    notifiedMedia += it.first.mediaId
                    alertTimes?.put("aired_${it.first.mediaId}", sinceStart)
                }
            }
            if (due.upcoming) {
                get(GetPlanningUpcomingEpisodesQuery(mediaIds = Optional.present(listOf(1, 2)), airingBefore = 10), store = false)
                candidates.filter { it.second == PremiereTier.Advance || it.second == PremiereTier.Imminent }
                    .forEach { (p, tier) ->
                        sentMarkers += PlanningAlerts.markerKey(tier, p.airingId)
                        alertTimes?.put(PlanningAlerts.markerKey(tier, p.airingId), sinceStart)
                    }
            }
            timerAtMs = if (timers && intervalMinutes > 15) {
                PlanningAlerts.nextAlertAt(look?.premieres.orEmpty(), nowMs / 1000, true, true, notifiedMedia, sentMarkers)
                    ?.let { it * 1000 + 30_000L }
            } else {
                null
            }
        }

        launch {
            repeat(24 * 60 / intervalMinutes) {
                delay(intervalMinutes * 60_000L)
                background("worker.notifications") {
                    get(GetNotificationsQuery(page = Optional.present(1), perPage = Optional.present(20)), store = false)
                    planningPass()
                }
            }
        }
        launch {
            // The scheduler never sets a timer closer than a minute, so a minute is the finest it can be on time.
            repeat(24 * 60) {
                delay(60_000L)
                val at = timerAtMs
                if (at != null && wallClock() >= at) {
                    timerAtMs = null
                    background("worker.planning") { planningPass() }
                }
            }
        }
    }
    if (widgets) {
        launch {
            repeat(4) {
                delay(6 * HOUR_MS)
                runAiringWorker()
            }
        }
        launch {
            repeat(2) {
                delay(12 * HOUR_MS)
                background("worker.trending") { get(GetTrendingQuery(perPage = Optional.present(10)), store = false) }
            }
        }
    }
    var badge = NotificationBadgeStore(ViewerSnapshot(client, { Assumed.ME }, wallClock), wallClock)
    START_TIMES_MS.take(starts).forEach { at ->
        launch {
            delay(at)
            s1Start(airing = widgets) { badge = it }
        }
    }
    val extra = (resumes - starts).coerceAtLeast(0)
    repeat(extra) { index ->
        launch {
            delay(6 * HOUR_MS + 41 * 60_000L + 17_000L + index * (16 * HOUR_MS / extra))
            badge.refresh()
        }
    }
}

/** What [block] cost on this network, counted from the moment it starts. */
internal suspend fun ScenarioNetwork.measured(block: suspend ScenarioNetwork.() -> Unit): Measure {
    val unitsBefore = ledger.state.value.totalUnits
    val requestsBefore = ledger.state.value.totalRequests
    val sourcesBefore = ledger.state.value.bySource.associate { it.source to it.units }
    val startedAt = clock.nowMs()
    val wallStart = ScenarioNetwork.START_OF_DAY_UTC_MS + startedAt
    block()
    val state = ledger.state.value
    val entries = state.recent.filter { it.atMs >= wallStart }
    return Measure(
        units = state.totalUnits - unitsBefore,
        askedUnits = entries.sumOf { it.cost },
        requests = state.totalRequests - requestsBefore,
        rateLimited = entries.count { it.outcome == RequestOutcome.RateLimited },
        deferred = entries.count { it.outcome == RequestOutcome.Deferred || it.outcome == RequestOutcome.Refused },
        blockedSeconds = entries.sumOf { it.waitedMs } / 1000.0,
        delayedOverTwoSeconds = entries.count { it.waitedMs > 2_000 },
        elapsedSeconds = (clock.nowMs() - startedAt) / 1000.0,
        bySource = state.bySource
            .associate { it.source to it.units - (sourcesBefore[it.source] ?: 0) }
            .filterValues { it > 0 },
    )
}

internal data class Measure(
    val units: Int,
    val askedUnits: Int,
    val requests: Int,
    val rateLimited: Int,
    val deferred: Int,
    val blockedSeconds: Double,
    val delayedOverTwoSeconds: Int,
    val elapsedSeconds: Double,
    val bySource: Map<String, Int>,
)
