package com.anisync.android.presentation.profile

import com.anisync.android.domain.PeopleList
import com.anisync.android.domain.PeopleSort
import com.anisync.android.domain.PersonStat
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.anisync.android.R
import com.anisync.android.domain.ActivityHistoryDay
import com.anisync.android.domain.CountryStat
import com.anisync.android.domain.FormatStat
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.GenreStat
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.SocialThreadComment
import com.anisync.android.domain.SocialUser
import com.anisync.android.domain.StaffStat
import com.anisync.android.domain.StudioStat
import com.anisync.android.domain.TagStat
import com.anisync.android.domain.UserProfile
import com.anisync.android.domain.VoiceActorStat
import com.anisync.android.domain.stats.ActivityInsights
import com.anisync.android.domain.stats.Eras
import com.anisync.android.domain.stats.ScoreSummary
import com.anisync.android.domain.stats.summarizeScores
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.data.TitleLanguage
import com.anisync.android.presentation.profile.lists.ListComparison
import com.anisync.android.presentation.profile.lists.ProfileListFilters
import com.anisync.android.presentation.profile.lists.ProfileListResults
import com.anisync.android.presentation.profile.lists.ProfileListSheet
import com.anisync.android.presentation.profile.lists.ProfileListSort
import com.anisync.android.presentation.profile.lists.ProfileListTools
import com.anisync.android.type.MediaType
import com.anisync.android.type.UserSort

@Stable
data class ProfileUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val profile: UserProfile? = null,
    val errorMessage: String? = null,
    val loadFailure: ProfileLoadFailure? = null,
    /** The name the link asked for, shown while someone else's profile loads or fails to. */
    val targetName: String? = null,
    val isFollowingUser: Boolean = false,
    /** Whether the viewed user follows the authenticated viewer back (drives the Follows you / Mutual chip). */
    val isFollowerOfViewer: Boolean = false,
    val isFollowLoading: Boolean = false,
    /** The viewer asked to follow this user and is waiting for an answer. */
    val isFollowRequested: Boolean = false,
    /** This user only lets in followers they approve, so following them means asking. */
    val takesFollowRequests: Boolean = false,
    val isCancelRequestConfirmVisible: Boolean = false,
    val selectedTab: ProfileTab = ProfileTab.OVERVIEW,
    val lastListTab: ProfileTab = ProfileTab.ANIME,
    val selectedActivityFilter: ProfileActivityFilter = ProfileActivityFilter.ALL,
    val selectedFavoritesFilter: ProfileFavoritesFilter = ProfileFavoritesFilter.ANIME,
    /** The Anime list's chip, null for All. */
    val selectedAnimeStatus: LibraryStatus? = LibraryStatus.CURRENT,
    /** The Manga list's chip, null for All. */
    val selectedMangaStatus: LibraryStatus? = LibraryStatus.CURRENT,
    val selectedSocialTab: ProfileSocialTab = ProfileSocialTab.FOLLOWING,
    val isStatusComposerVisible: Boolean = false,
    val compareType: MediaType = MediaType.ANIME,
    val viewerAvatarUrl: String? = null,
    val compareExpanded: Set<String> = emptySet(),
    val isShowingSavedCopy: Boolean = false,
    /** When this profile last came down over the network, which the line under its header puts in words. */
    val dataFetchedAt: Long? = null,
    val isPostingStatus: Boolean = false,
    val peopleOrder: PeopleOrder = PeopleOrder.NEWEST,
    val selectedStatsType: ProfileStatsType = ProfileStatsType.ANIME,
    val selectedStatsView: StatsView = StatsView.OVERVIEW,
    val genreSort: GenreSort = GenreSort.TITLES,
    /** The order each People list is in, COUNT when it was never changed. */
    val peopleSorts: Map<PeopleList, PeopleSort> = emptyMap(),
    val peopleExpanded: Set<PeopleList> = emptySet(),
    /** Longer People lists fetched for an order or a Show more, by list and order. */
    val peopleFetched: Map<PeopleList, Map<PeopleSort, List<PersonStat>>> = emptyMap(),
    val isEditProfileDialogVisible: Boolean = false,
    val isBiographySheetVisible: Boolean = false,
    val userAnimeList: List<LibraryEntry> = emptyList(),
    val animeStatusCounts: Map<LibraryStatus, Int> = emptyMap(),
    val isUserAnimeListLoading: Boolean = false,
    val userMangaList: List<LibraryEntry> = emptyList(),
    val mangaStatusCounts: Map<LibraryStatus, Int> = emptyMap(),
    val isUserMangaListLoading: Boolean = false,
    val socialFollowing: List<SocialUser> = emptyList(),
    val socialFollowers: List<SocialUser> = emptyList(),
    val socialMutuals: List<SocialUser> = emptyList(),
    val socialThreads: List<ForumThread> = emptyList(),
    val socialComments: List<SocialThreadComment> = emptyList(),
    val isSocialLoading: Boolean = false,
    val socialErrorMessage: String? = null,
    val followingTotal: Int? = null,
    val followersTotal: Int? = null,
    val mutualsTotal: Int? = null,
    val followingHasNextPage: Boolean = false,
    val followersHasNextPage: Boolean = false,
    val mutualsHasNextPage: Boolean = false,
    val threadsHasNextPage: Boolean = false,
    val commentsHasNextPage: Boolean = false,
    val isSocialPaginating: Boolean = false,
    val followRequests: List<SocialUser> = emptyList(),
    val followRequestsHasNextPage: Boolean = false,
    val isFollowRequestsLoading: Boolean = false,
    /** Requests being answered, so their buttons wait. */
    val answeringFollowRequests: Set<Int> = emptySet(),
    val reviews: List<MediaReview> = emptyList(),
    val isReviewsLoading: Boolean = false,
    val reviewsErrorMessage: String? = null,
    val reviewsHasNextPage: Boolean = false,
    val isReviewsPaginating: Boolean = false,
    val selectedReview: MediaReview? = null,
    val isMessageComposerVisible: Boolean = false,
    val isSendingMessage: Boolean = false,
    val messageSendError: String? = null,
    val messageSentEvent: Long? = null,
    val statsData: StatisticsUiModel? = null,
    /** Changes on the viewer's own lists that AniList's statistics have not counted yet. */
    val uncountedAnime: Int = 0,
    val uncountedManga: Int = 0,
    val isStatsLoading: Boolean = false,
    val statsErrorMessage: String? = null,
    /** The failure was AniList's rate limit outlasting every wait, not the connection. */
    val statsRateLimited: Boolean = false,
    val viewerId: Int? = null,
    val unreadNotificationCount: Int = 0,
    /** Whether older activities remain to be loaded into the Activity tab. */
    val activitiesHasNextPage: Boolean = false,
    /** True while an older activity page is being fetched (drives the inline spinner). */
    val isActivitiesPaginating: Boolean = false,
    /** The open Status or Messages filter is still fetching the pages only it lists. */
    val isActivityKindLoading: Boolean = false,
    /** Those pages did not come, so the filter has nothing to show and offers another try. */
    val isActivityKindFailed: Boolean = false,
    /** Activity currently being edited via the inline compose sheet, or null if none. */
    val editingActivity: com.anisync.android.domain.UserActivity? = null,
    val isSavingActivityEdit: Boolean = false,
    /** The follower the viewer asked to remove, awaiting the confirm dialog. */
    val followerToRemove: SocialUser? = null,
    val isSavingAbout: Boolean = false,
    val isUnfollowConfirmVisible: Boolean = false,
    val listSheet: ProfileListSheet = ProfileListSheet.NONE,
    val listTools: ProfileListTools = ProfileListTools(),
    val listResults: ProfileListResults = ProfileListResults(),
    /** The rows are still being worked out for the list tab just picked, so they belong to the other one. */
    val listSettling: Boolean = false,
    /** How the owner's list meets the viewer's, on someone else's Overview and Compare. */
    val comparison: ListComparison? = null,
    /** What the owner is watching, for Overview. */
    val watching: List<LibraryEntry> = emptyList(),
    val viewerEntries: Map<Int, LibraryEntry> = emptyMap(),
    val viewerScoreFormat: ScoreFormat = ScoreFormat.POINT_100,
    val titleLanguage: TitleLanguage = TitleLanguage.ROMAJI,
    val isAnimeListFailed: Boolean = false,
    val isMangaListFailed: Boolean = false,
    /** The activities did not load, and nothing saved stands in for them. */
    val isActivityFailed: Boolean = false,
    /** The viewer's recaps for Statistics, empty on anyone else's profile. */
    val recaps: com.anisync.android.presentation.recap.RecapsUiModel = com.anisync.android.presentation.recap.RecapsUiModel()
)

/** Why a profile could not show, with nothing saved to stand in for it. */
enum class ProfileLoadFailure {
    /** AniList answers a private profile and a deleted one with the same 404. */
    UNAVAILABLE,
    /** Offline, and the profile was never opened before. */
    NEVER_SAVED
}

/** The viewer is on their own profile, also when they reached it through a link rather than the tab. */
val ProfileUiState.viewerOwnsProfile: Boolean get() = viewerId != null && viewerId == profile?.id

/** What the follow button on someone else's profile offers, the way the website words it. */
enum class FollowButton { FOLLOW, REQUEST, REQUESTED, FOLLOWING }

val ProfileUiState.followButton: FollowButton
    get() = when {
        isFollowingUser -> FollowButton.FOLLOWING
        isFollowRequested -> FollowButton.REQUESTED
        takesFollowRequests || profile?.takesFollowRequests == true -> FollowButton.REQUEST
        else -> FollowButton.FOLLOW
    }

val ProfileUiState.selectedListEntries: List<LibraryEntry>
    get() = if (selectedTab == ProfileTab.MANGA) userMangaList else userAnimeList

val ProfileUiState.selectedListStatus: LibraryStatus?
    get() = if (selectedTab == ProfileTab.MANGA) selectedMangaStatus else selectedAnimeStatus

data class StatisticsUiModel(
    val animeStats: AnimeStatisticsUi,
    val mangaStats: MangaStatisticsUi?,
    val activityHistory: List<ActivityHistoryDay> = emptyList(),
    val activityInsights: ActivityInsights? = null
)

/** What anime and manga statistics share, so a view built from either is written once. */
interface ListStatisticsUi {
    val totalCount: Int
    val meanScore: Double
    val standardDeviation: Double
    val statusDistribution: List<StatusUiModel>
    val scoreDistribution: List<ScoreUiModel>
    val genreDistribution: List<GenreStat>
    val tagDistribution: List<TagStat>
    val formatDistribution: List<FormatStat>
    val countryDistribution: List<CountryStat>
    val scoreSummary: ScoreSummary
    val eras: Eras?
}

data class AnimeStatisticsUi(
    override val totalCount: Int,
    val daysWatched: Double,
    override val meanScore: Double,
    override val standardDeviation: Double,
    val episodesWatched: Int,
    val minutesWatched: Int,
    override val statusDistribution: List<StatusUiModel>,
    override val scoreDistribution: List<ScoreUiModel>,
    override val genreDistribution: List<GenreStat>,
    override val tagDistribution: List<TagStat>,
    override val formatDistribution: List<FormatStat>,
    val lengthDistribution: List<LengthUiModel>,
    val studioDistribution: List<StudioStat>,
    val voiceActorDistribution: List<VoiceActorStat>,
    val staffDistribution: List<StaffStat>,
    override val countryDistribution: List<CountryStat>,
    override val scoreSummary: ScoreSummary = summarizeScores(emptyMap()),
    override val eras: Eras? = null
) : ListStatisticsUi

data class MangaStatisticsUi(
    override val totalCount: Int,
    val chaptersRead: Int,
    val volumesRead: Int,
    override val meanScore: Double,
    override val standardDeviation: Double,
    override val statusDistribution: List<StatusUiModel>,
    override val scoreDistribution: List<ScoreUiModel>,
    override val genreDistribution: List<GenreStat>,
    override val tagDistribution: List<TagStat>,
    override val formatDistribution: List<FormatStat>,
    val lengthDistribution: List<LengthUiModel>,
    val staffDistribution: List<StaffStat>,
    override val countryDistribution: List<CountryStat>,
    override val scoreSummary: ScoreSummary = summarizeScores(emptyMap()),
    override val eras: Eras? = null
) : ListStatisticsUi

data class ScoreUiModel(
    val score: Int,
    val label: String,
    val normalizedScore: Float,
    val count: Int,
    val heightFraction: Float
)

data class StatusUiModel(
    val status: String,
    val count: Int,
    val fraction: Float,
    /** 0..4 ordinal mapped to color roles (primary/secondary/tertiary/error/outline). */
    val colorRoleIndex: Int
)

data class LengthUiModel(
    val label: String,
    val count: Int,
    val heightFraction: Float,
    val meanScore: Float = 0f
)

@Immutable
enum class ProfileTab {
    OVERVIEW,
    STATS,
    ACTIVITY,
    ANIME,
    MANGA,
    FAVORITES,
    SOCIAL,
    COMPARE;

    val isPage: Boolean get() = this == FAVORITES || this == SOCIAL || this == COMPARE

    val isList: Boolean get() = this == ANIME || this == MANGA
}

/** The views behind the Statistics rail's chips. Recaps only exists on the viewer's own profile. */
@Immutable
enum class StatsView {
    OVERVIEW,
    RECAPS,
    ACTIVITY,
    TASTE,
    HOW_YOU_WATCH,
    ERAS,
    PEOPLE
}

/** How the Taste view orders its genres. */
@Immutable
enum class GenreSort { TITLES, HOURS, SCORE }

@Immutable
enum class ProfileFavoritesFilter(@StringRes val labelRes: Int) {
    ANIME(R.string.media_type_anime),
    MANGA(R.string.media_type_manga),
    CHARACTERS(R.string.profile_cast_characters),
    STAFF(R.string.profile_cast_staff),
    STUDIOS(R.string.profile_favorites_studios)
}

@Immutable
enum class ProfileActivityFilter(@StringRes val labelRes: Int) {
    ALL(R.string.profile_activity_all),
    LISTS(R.string.profile_activity_updates),
    STATUS(R.string.profile_activity_statuses),
    MESSAGES(R.string.profile_activity_messages),
    REVIEWS(R.string.section_reviews),
    THREADS(R.string.profile_activity_threads),
    COMMENTS(R.string.profile_activity_comments);

    /** Reviews and forum posts are not in the activity feed, they load from their own queries. */
    val isFeed: Boolean get() = this == ALL || this == STATUS || this == MESSAGES || this == LISTS
}

@Immutable
enum class ProfileSocialTab(@StringRes val labelRes: Int) {
    FOLLOWING(R.string.profile_social_following),
    FOLLOWERS(R.string.profile_social_followers),
    MUTUALS(R.string.profile_social_mutuals),
    FORUM_THREADS(R.string.profile_social_forum_threads),
    FORUM_COMMENTS(R.string.profile_social_forum_comments),

    /** People asking to follow the viewer, on their own profile while it takes requests. */
    REQUESTS(R.string.profile_social_requests);

    val isForum: Boolean get() = this == FORUM_THREADS || this == FORUM_COMMENTS
}

/** [labelRes] names the order in its menu, [phraseRes] finishes the count line under the tabs. */
@Immutable
enum class PeopleOrder(@StringRes val labelRes: Int, @StringRes val phraseRes: Int, val sort: UserSort) {
    NEWEST(R.string.profile_people_order_newest, R.string.profile_people_phrase_newest, UserSort.ID_DESC),
    OLDEST(R.string.profile_people_order_oldest, R.string.profile_people_phrase_oldest, UserSort.ID),
    NAME(R.string.profile_people_order_name, R.string.profile_people_phrase_name, UserSort.USERNAME),
    WATCHED(R.string.profile_people_order_watched, R.string.profile_people_phrase_watched, UserSort.WATCHED_TIME_DESC),
    READ(R.string.profile_people_order_read, R.string.profile_people_phrase_read, UserSort.CHAPTERS_READ_DESC)
}

@Immutable
enum class ProfileStatsType(@StringRes val labelRes: Int) {
    ANIME(R.string.statistics_anime),
    MANGA(R.string.statistics_manga)
}

sealed interface ProfileAction {
    /**
     * [forceNetwork] = true is the user-pull behavior (hit network unconditionally).
     * [forceNetwork] = false serves Apollo's normalized cache when available and
     * is used by the screen's auto-refresh on entry so cold opens render instantly.
     */
    data class Refresh(val forceNetwork: Boolean = true) : ProfileAction

    /** The pull gesture: a refresh, unless the profile came back from the network a moment ago. */
    data object PullRefresh : ProfileAction

    /** Statistics failed to load, try them again on their own. */
    data object RetryStats : ProfileAction

    /** The first recap build gave up, start it again. */
    data object RetryRecaps : ProfileAction
    data object ToggleFollow : ProfileAction
    data object ConfirmUnfollow : ProfileAction
    data object DismissUnfollow : ProfileAction
    data object ConfirmCancelFollowRequest : ProfileAction
    data class AnswerFollowRequest(val user: SocialUser, val accept: Boolean) : ProfileAction
    data object DismissCancelFollowRequest : ProfileAction
    data class UpdateAbout(val about: String) : ProfileAction
    data class SelectTab(val tab: ProfileTab) : ProfileAction
    data object ClosePage : ProfileAction
    data class AddToPlanning(val media: LibraryEntry) : ProfileAction
    data class SelectPeopleOrder(val order: PeopleOrder) : ProfileAction
    data class TogglePersonFollow(val user: SocialUser) : ProfileAction
    data class SelectActivityFilter(val filter: ProfileActivityFilter) : ProfileAction
    data class SelectFavoritesFilter(val filter: ProfileFavoritesFilter) : ProfileAction
    data class SelectAnimeStatus(val status: LibraryStatus?) : ProfileAction
    data class SelectMangaStatus(val status: LibraryStatus?) : ProfileAction
    data class SetListQuery(val query: String) : ProfileAction
    data class SetListSearchStatus(val status: LibraryStatus?) : ProfileAction
    data class SetListSort(val sort: ProfileListSort, val ascending: Boolean) : ProfileAction
    data class SetListFilters(val filters: ProfileListFilters) : ProfileAction
    data object ClearListFilters : ProfileAction
    data object ToggleListView : ProfileAction
    data class OpenListSheet(val sheet: ProfileListSheet) : ProfileAction
    data object RetryList : ProfileAction
    data class SelectSocialTab(val tab: ProfileSocialTab) : ProfileAction
    data class SelectStatsType(val type: ProfileStatsType) : ProfileAction
    data class SelectStatsView(val view: StatsView) : ProfileAction
    data class SelectGenreSort(val sort: GenreSort) : ProfileAction
    data class SelectPeopleSort(val list: PeopleList, val sort: PeopleSort) : ProfileAction
    data class TogglePeopleExpanded(val list: PeopleList) : ProfileAction
    data class SetEditProfileDialogVisible(val visible: Boolean) : ProfileAction
    data class SetBiographySheetVisible(val visible: Boolean) : ProfileAction
    data class SelectReview(val review: MediaReview?) : ProfileAction
    data class RateReview(
        val reviewId: Int,
        val rating: com.anisync.android.type.ReviewRating
    ) : ProfileAction
    data object ShowMessageComposer : ProfileAction
    data object HideMessageComposer : ProfileAction
    data class SendMessage(val text: String, val isPrivate: Boolean) : ProfileAction
    data object ConsumeMessageSentEvent : ProfileAction
    data object LoadMoreActivities : ProfileAction
    data object LoadMoreSocial : ProfileAction
    data class AskToRemoveFollower(val follower: SocialUser) : ProfileAction
    data object ConfirmRemoveFollower : ProfileAction
    data object DismissRemoveFollower : ProfileAction
    data object LoadMoreReviews : ProfileAction

    /** The Overview reached its review card, which is what asks for the latest review. */
    data object LoadOverviewReviews : ProfileAction
    data class ToggleActivitySubscription(val activityId: Int) : ProfileAction
    data class ToggleActivityLike(val activityId: Int) : ProfileAction
    data class DeleteActivity(val activityId: Int) : ProfileAction
    data class EditActivity(val activityId: Int) : ProfileAction
    data object DismissActivityEdit : ProfileAction
    data class SetStatusComposerVisible(val visible: Boolean) : ProfileAction
    data class SelectCompareType(val type: MediaType) : ProfileAction
    data object RetrySocial : ProfileAction
    data class ExpandCompareSection(val key: String) : ProfileAction
    data object RetryReviews : ProfileAction
    data object RetryActivities : ProfileAction
    data class PostStatus(val text: String) : ProfileAction
    data object ConfirmPrivatePost : ProfileAction
    data object DismissPrivatePost : ProfileAction
    data class SubmitActivityEdit(val text: String) : ProfileAction
    data object ConsumeActivitySnackbar : ProfileAction
}
