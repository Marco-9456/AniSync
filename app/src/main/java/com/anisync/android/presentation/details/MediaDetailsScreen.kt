package com.anisync.android.presentation.details

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.withoutVisualEffect
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.presentation.components.toAniListCoverColor
import com.anisync.android.presentation.components.rememberAutoTranslatedText
import com.anisync.android.presentation.forum.components.ForumThreadCard
import com.anisync.android.presentation.components.ScoreStar
import com.anisync.android.presentation.components.communityScoreTint
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.coverageEpisodeCount
import com.anisync.android.domain.MediaFollowingEntry
import com.anisync.android.domain.url
import com.anisync.android.presentation.components.AnimatedFavoriteButton
import com.anisync.android.presentation.components.AppPullToRefreshBox
import com.anisync.android.presentation.components.bannerChromeColors
import com.anisync.android.presentation.components.bannerChromeContainer
import com.anisync.android.presentation.components.bannerChromeTint
import com.anisync.android.presentation.components.bannerScrimBrush
import com.anisync.android.presentation.components.bannerScrimHeight
import com.anisync.android.presentation.components.hiddenWhilePulled
import com.anisync.android.presentation.components.shownWhilePulled
import com.anisync.android.presentation.components.alert.rememberRateLimitedRefresh
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.components.HeaderLevel
import com.anisync.android.presentation.components.ImageViewerDialog
import com.anisync.android.presentation.components.YouTubePlayerDialog
import com.anisync.android.presentation.components.MediaArtworkThemeOverride
import com.anisync.android.presentation.components.ReviewCard
import com.anisync.android.presentation.components.SectionHeader
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.components.navigation.BackTrailButton
import com.anisync.android.presentation.details.components.CharacterItem
import com.anisync.android.presentation.details.components.ContentMetadataSection
import com.anisync.android.presentation.details.components.DetailsSkeletonBanner
import com.anisync.android.presentation.details.components.DetailsSkeletonContent
import com.anisync.android.presentation.details.components.ExpandableSynopsis
import com.anisync.android.presentation.details.components.ExternalLinksSection
import com.anisync.android.presentation.details.components.MediaThemesSection
import com.anisync.android.presentation.details.components.ThemeSheet
import com.anisync.android.presentation.details.components.FollowingListSheet
import com.anisync.android.presentation.settings.components.SettingsPickerSheet
import com.anisync.android.presentation.details.components.FollowingRow
import com.anisync.android.presentation.details.components.UserNotesCard
import com.anisync.android.presentation.details.components.RecommendMediaSheet
import com.anisync.android.presentation.details.components.MediaInformationSection
import com.anisync.android.presentation.details.components.MediaTitlesSheet
import com.anisync.android.presentation.details.components.NextEpisodeStrip
import com.anisync.android.presentation.details.components.TrackingCard
import com.anisync.android.presentation.details.components.WatchOnRow
import com.anisync.android.presentation.details.components.RecommendationItem
import com.anisync.android.presentation.details.components.RelationItem
import com.anisync.android.presentation.details.components.ReviewsListSheet
import com.anisync.android.presentation.details.components.ScoreInfoSheet
import com.anisync.android.presentation.details.components.WEIGHTED_SCORE_THREAD_ID
import com.anisync.android.presentation.details.components.WEIGHTED_SCORE_THREAD_TITLE
import com.anisync.android.presentation.details.components.StaffItem
import com.anisync.android.presentation.details.components.mediaStatsTabContent
import com.anisync.android.presentation.library.components.ScoreOnCompleteSheet
import com.anisync.android.presentation.navigation.TrailKind
import com.anisync.android.presentation.navigation.TrailLabel
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalPaneIsRoot
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.copyOnLongPress
import com.anisync.android.presentation.util.formatAsTitle
import com.anisync.android.presentation.util.rememberHapticFeedback
import com.anisync.android.presentation.util.toIcon
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.util.getTitle


@OptIn(
    ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun MediaDetailsScreen(
    mediaId: Int,
    sourceScreen: String = "unknown",
    onBackClick: () -> Unit,
    onRelationClick: (Int) -> Unit = {},
    onCharacterClick: (Int) -> Unit = {},
    onStaffClick: (Int) -> Unit = {},
    onStudioClick: (Int) -> Unit = {},
    onRelatedSeeAllClick: (mediaId: Int, mediaTitle: String, coverColor: String?) -> Unit,
    onRecommendationsSeeAllClick: (mediaId: Int, mediaTitle: String, coverColor: String?) -> Unit,
    onThemesSeeAllClick: (
        mediaId: Int,
        mediaTitle: String,
        totalEpisodes: Int?,
        coverUrl: String?,
        coverColor: String?,
    ) -> Unit,
    onWriteReviewClick: (mediaId: Int, mediaTitle: String, coverColor: String?) -> Unit,
    onReviewClick: (reviewId: Int, coverColor: String?) -> Unit,
    onDiscussionClick: (threadId: Int, threadTitle: String, coverColor: String?) -> Unit,
    onViewAllDiscussions: (mediaId: Int, mediaTitle: String, coverColor: String?) -> Unit,
    onStartDiscussion: (mediaId: Int, title: String, coverUrl: String?, coverColor: String?) -> Unit,
    onUserClick: (String) -> Unit = {},
    onShareCard: (mediaId: Int, coverColor: String?) -> Unit = { _, _ -> },
    onTrailLabel: (TrailLabel) -> Unit = {},
    navigationIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    viewModel: MediaDetailsViewModel = hiltViewModel(),
    themesViewModel: MediaThemesViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val malAnimeStats by viewModel.malAnimeStats.collectAsStateWithLifecycle()
    // Start MAL lookup as soon as the actual media identity is available, just like Themes.
    // Keying by ID/type avoids restarting or clearing the request for unrelated uiState updates
    // (and, importantly, does not cancel it during a transient Loading emission).
    val malMediaDetails = (uiState as? DetailsUiState.Success)?.details
    LaunchedEffect(malMediaDetails?.idMal, malMediaDetails?.type) {
        if (malMediaDetails != null) {
            viewModel.loadMalStats(malMediaDetails.idMal, malMediaDetails.type)
        }
    }
    val titleLanguage by viewModel.titleLanguage.collectAsStateWithLifecycle()
    val showEditSheet by viewModel.showEditSheet.collectAsStateWithLifecycle()
    val draftEntry by viewModel.draftEntry.collectAsStateWithLifecycle()
    val scorePromptEntry by viewModel.scorePromptEntry.collectAsStateWithLifecycle()
    val userScoreFormat by viewModel.userScoreFormat.collectAsStateWithLifecycle()
    val animeCustomLists by viewModel.animeCustomLists.collectAsStateWithLifecycle()
    val animeAdvancedScoring by viewModel.animeAdvancedScoring.collectAsStateWithLifecycle()
    val mangaAdvancedScoring by viewModel.mangaAdvancedScoring.collectAsStateWithLifecycle()
    val mangaCustomLists by viewModel.mangaCustomLists.collectAsStateWithLifecycle()
    val following by viewModel.following.collectAsStateWithLifecycle()
    val hasMoreFollowing by viewModel.hasMoreFollowing.collectAsStateWithLifecycle()
    val discussions by viewModel.discussions.collectAsStateWithLifecycle()
    val themesState by themesViewModel.state.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val cast by viewModel.cast.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val mediaStats by viewModel.stats.collectAsStateWithLifecycle()
    val malStatusDistribution by viewModel.malStatusDistribution.collectAsStateWithLifecycle()

    // AnimeThemes only carries anime, so the lookup waits until the page says which it is.
    val isAnime = (uiState as? DetailsUiState.Success)?.details?.type == com.anisync.android.type.MediaType.ANIME
    LaunchedEffect(isAnime) { themesViewModel.start(isAnime) }

    val trailLabel = (uiState as? DetailsUiState.Success)?.details?.let { details ->
        TrailLabel(
            title = details.getTitle(titleLanguage),
            kind = if (details.type == com.anisync.android.type.MediaType.MANGA) TrailKind.MANGA else TrailKind.ANIME,
            format = details.format,
            year = details.year ?: details.seasonYear,
        )
    }
    LaunchedEffect(trailLabel) { trailLabel?.let(onTrailLabel) }

    val spatialSpec = AppMotion.rememberSpatialSpec()
    val containerKey = TransitionKeys.container(sourceScreen, mediaId)
    var overlappedFraction by remember { mutableFloatStateOf(0f) }
    // Hoisted to the screen (alongside listState) so the selected tab survives a character/staff
    // round-trip and anything that rebuilds the Success subtree, which would reset state kept inside
    // it to OVERVIEW.
    var selectedTab by rememberSaveable { mutableStateOf(DetailsTab.OVERVIEW) }

    var shouldKeepChromeOverlayForReturn by rememberSaveable { mutableStateOf(false) }
    var hasObservedDetailsReEnter by rememberSaveable { mutableStateOf(false) }

    val navigateToRelationDetails: (Int) -> Unit = remember(onRelationClick) {
        { relationMediaId ->
            shouldKeepChromeOverlayForReturn = true
            hasObservedDetailsReEnter = false
            onRelationClick(relationMediaId)
        }
    }

    val navigateToCharacterDetails: (Int) -> Unit = remember(onCharacterClick) {
        { characterId ->
            shouldKeepChromeOverlayForReturn = true
            hasObservedDetailsReEnter = false
            onCharacterClick(characterId)
        }
    }

    val navigateToStaffDetails: (Int) -> Unit = remember(onStaffClick) {
        { staffId ->
            shouldKeepChromeOverlayForReturn = true
            hasObservedDetailsReEnter = false
            onStaffClick(staffId)
        }
    }

    // How far the content has scrolled under the (pinned) app bar (0 = at rest, 1 = fully
    // under), ramping over the bar height. Drives the status-bar scrim fade, the app bar
    // container color and the title cross-fade. Measured from the list's own geometry —
    // the previous pinnedScrollBehavior bookkeeping also reacted to pull-to-refresh drag
    // deltas, so any pull surfaced the opaque app bar over the PTR indicator while the
    // list was still at rest at the top. Real positions can't lie about overlap.
    val isScrolled by remember { derivedStateOf { overlappedFraction > 0.01f } }

    // While the banner is showing behind a transparent app bar (Loading/Success, unscrolled), the
    // status-bar icons must stay white over the dark scrim regardless of theme — like the Play
    // Store. Once the app bar fades in (scrolled) or on an error page, revert to the theme default.
    // A title with neither artwork nor a trailer draws no banner at all, so there is nothing for
    // the scrim to sit over and nothing for the chrome to sit on.
    val bannerVisible = when (val state = uiState) {
        is DetailsUiState.Success -> state.details.headerBanner != null
        is DetailsUiState.Error -> false
        DetailsUiState.Loading -> true
    }
    // No per-screen bar-appearance override: the icons follow the app theme, and recent platform
    // builds pick them from the content behind the bar anyway. Legibility is the scrim's job.

    val isDetailsEnteringFromBackStack by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.currentState == EnterExitState.PreEnter &&
                animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isDetailsTargetingVisible by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isDetailsFullyVisible by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.currentState == EnterExitState.Visible &&
                animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isSharedTransitionRunning by remember {
        derivedStateOf { sharedTransitionScope.isTransitionActive }
    }
    val shouldRenderChromeInOverlay by remember {
        derivedStateOf {
            shouldKeepChromeOverlayForReturn &&
                isDetailsTargetingVisible &&
                (
                    isDetailsEnteringFromBackStack ||
                        (hasObservedDetailsReEnter && isSharedTransitionRunning)
                    )
        }
    }
    val chromeOverlayAlpha by animatedVisibilityScope.transition.animateFloat(label = "DetailsChromeOverlayAlpha") { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }

    LaunchedEffect(shouldKeepChromeOverlayForReturn, isDetailsEnteringFromBackStack) {
        if (shouldKeepChromeOverlayForReturn && isDetailsEnteringFromBackStack) {
            hasObservedDetailsReEnter = true
        }
    }

    LaunchedEffect(
        shouldKeepChromeOverlayForReturn,
        hasObservedDetailsReEnter,
        isDetailsFullyVisible,
        isSharedTransitionRunning
    ) {
        if (
            shouldKeepChromeOverlayForReturn &&
            hasObservedDetailsReEnter &&
            isDetailsFullyVisible &&
            !isSharedTransitionRunning
        ) {
            shouldKeepChromeOverlayForReturn = false
            hasObservedDetailsReEnter = false
        }
    }

    // Everything the page draws sits inside the override: chrome, banner blend, tabs and sheets.
    MediaArtworkThemeOverride(
        coverColor = (uiState as? DetailsUiState.Success)?.details?.coverColor
    ) {
        with(sharedTransitionScope) {
            // The Library card morphs into the whole page, app bar and status bar scrim included. During
            // the morph the container draws in the shared transition overlay, above anything left outside.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(key = containerKey),
                        animatedVisibilityScope = animatedVisibilityScope,
                        boundsTransform = { _, _ -> spatialSpec },
                        clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(0.dp))
                    )
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
                    topBar = {
                        val state = uiState

                        val appBarTitle = remember(state, titleLanguage) {
                            (state as? DetailsUiState.Success)?.details?.getTitle(titleLanguage) ?: ""
                        }

                        val overBanner = !isScrolled && bannerVisible
                        val chromeTint = bannerChromeTint(overBanner)
                        val chromeColors = bannerChromeColors(overBanner)

                        with(sharedTransitionScope) {
                            TopAppBar(
                                modifier = Modifier
                                    .renderInSharedTransitionScopeOverlay(
                                        zIndexInOverlay = 1f,
                                        renderInOverlay = { shouldRenderChromeInOverlay }
                                    )
                                    .graphicsLayer {
                                        alpha =
                                            if (shouldRenderChromeInOverlay) chromeOverlayAlpha else 1f
                                    },
                                title = {
                                    AnimatedVisibility(
                                        visible = isScrolled,
                                        enter = fadeIn(),
                                        exit = fadeOut()
                                    ) {
                                        Text(
                                            text = appBarTitle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.titleLarge,
                                            modifier = Modifier.copyOnLongPress(
                                                appBarTitle,
                                                stringResource(R.string.clip_label_title),
                                                stringResource(R.string.copied_title)
                                            )
                                        )
                                    }
                                },
                                navigationIcon = {
                                    if (!LocalPaneIsRoot.current) {
                                        BackTrailButton(
                                            onClick = onBackClick,
                                            icon = navigationIcon,
                                            colors = chromeColors
                                        )
                                    }
                                },
                                actions = {
                                    // Favourite and share live here now. They used to be the two
                                    // loudest controls on the page — a filled 56dp button and a
                                    // full-width pill — above a page whose job is tracking.
                                    (state as? DetailsUiState.Success)?.details?.let { details ->
                                        AnimatedFavoriteButton(
                                            isFavorite = details.isFavourite,
                                            onClick = viewModel::toggleFavourite,
                                            inactiveColor = chromeTint,
                                            containerColor = bannerChromeContainer(overBanner),
                                            boxSize = 40.dp
                                        )
                                        IconButton(
                                            onClick = { onShareCard(details.id, details.coverColor) },
                                            colors = chromeColors
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Share,
                                                contentDescription = stringResource(R.string.action_share),
                                                tint = chromeTint
                                            )
                                        }
                                    }

                                    // At a two-pane detail root the close (✕) sits on the trailing edge
                                    // (easy right-thumb reach) instead of a leading back arrow.
                                    if (LocalPaneIsRoot.current) {
                                        IconButton(onClick = onBackClick, colors = chromeColors) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = stringResource(R.string.pane_close),
                                                tint = chromeTint
                                            )
                                        }
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    // Animated by real scroll overlap (see overlappedFraction); no
                                    // scrollBehavior, whose nested-scroll bookkeeping surfaced the
                                    // bar during pull-to-refresh.
                                    containerColor = animateColorAsState(
                                        if (isScrolled) MaterialTheme.colorScheme.surfaceContainer
                                        else Color.Transparent,
                                        label = "DetailsAppBarContainer"
                                    ).value,
                                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                ) { paddingValues ->
                    // One request feeds the banner in the list and the copy a pull holds still behind it.
                    val bannerPainter = rememberAsyncImagePainter(
                        model = (uiState as? DetailsUiState.Success)?.details?.headerBanner,
                        contentScale = ContentScale.Crop
                    )
                    AppPullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = rememberRateLimitedRefresh { viewModel.refresh() },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = paddingValues.calculateBottomPadding()),
                        topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding(),
                        backdrop = {
                            when (val state = uiState) {
                                is DetailsUiState.Loading -> DetailsSkeletonBanner(Modifier.shownWhilePulled())
                                is DetailsUiState.Success -> HeaderBanner(
                                    details = state.details,
                                    painter = bannerPainter,
                                    modifier = Modifier.shownWhilePulled()
                                )
                                is DetailsUiState.Error -> Unit
                            }
                        }
                    ) {
                        // Note: We intentionally IGNORE top padding here to let the content
                        // (specifically the header image) draw behind the transparent status bar.
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (val state = uiState) {
                                is DetailsUiState.Loading -> DetailsSkeletonContent(onBackClick = onBackClick)
                            is DetailsUiState.Success -> {
                                val context = LocalContext.current
                                DetailsPageContent(
                                    details = state.details,
                                    bannerPainter = bannerPainter,
                                    sourceScreen = sourceScreen,
                                    onScrollFractionChanged = { overlappedFraction = it },
                                    selectedTab = selectedTab,
                                    onTabSelected = { selectedTab = it },
                                    following = following,
                                    hasMoreFollowing = hasMoreFollowing,
                                    cast = cast,
                                    staff = staff,
                                    onEnsureCastLoaded = viewModel::ensureCastLoaded,
                                    onLoadMoreCast = viewModel::loadMoreCast,
                                    onCastSortChange = viewModel::setCastSort,
                                    onEnsureStaffLoaded = viewModel::ensureStaffLoaded,
                                    onLoadMoreStaff = viewModel::loadMoreStaff,
                                    onStaffSortChange = viewModel::setStaffSort,
                                    mediaStats = mediaStats,
                                    malStatusDistribution = malStatusDistribution,
                                    malAnimeStats = malAnimeStats,
                                    onEnsureStatsLoaded = { viewModel.ensureStatsLoaded(state.details.idMal, state.details.type) },
                                    onRetryStats = viewModel::retryStats,
                                    onRankingClick = { ranking ->
                                        viewModel.openDiscoverSearch(
                                            rankingSearchFilters(ranking),
                                            state.details.type
                                        )
                                    },
                                    onInfoFilterClick = { filters ->
                                        viewModel.openDiscoverSearch(filters, state.details.type)
                                    },
                                    onHeaderMetadataFilterClick = { filters ->
                                        viewModel.openDiscoverSearch(filters, state.details.type)
                                    },
                                    onEnglishTitleClick = { title ->
                                        viewModel.openDiscoverSearch(
                                            com.anisync.android.domain.SearchFilters(),
                                            state.details.type,
                                            query = title
                                        )
                                    },
                                    onGenreClick = { genre ->
                                        viewModel.openDiscoverSearch(
                                            com.anisync.android.domain.SearchFilters(genresIncluded = setOf(genre)),
                                            state.details.type
                                        )
                                    },
                                    onTagClick = { tag ->
                                        viewModel.openDiscoverSearch(
                                            com.anisync.android.domain.SearchFilters(tagsIncluded = setOf(tag.name)),
                                            state.details.type
                                        )
                                    },
                                    onRelationClick = navigateToRelationDetails,
                                    onCharacterClick = navigateToCharacterDetails,
                                    onStaffClick = navigateToStaffDetails,
                                    onVoiceActorClick = navigateToStaffDetails,
                                    onStudioClick = onStudioClick,
                                    onRelatedSeeAllClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onRelatedSeeAllClick(
                                            state.details.id,
                                            state.details.getTitle(titleLanguage),
                                            state.details.coverColor
                                        )
                                    },
                                    onRecommendationsSeeAllClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onRecommendationsSeeAllClick(
                                            state.details.id,
                                            state.details.getTitle(titleLanguage),
                                            state.details.coverColor
                                        )
                                    },
                                    onThemesSeeAllClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onThemesSeeAllClick(
                                            state.details.id,
                                            state.details.getTitle(titleLanguage),
                                            state.details.coverageEpisodeCount,
                                            state.details.bannerUrl ?: state.details.coverUrl,
                                            state.details.coverColor
                                        )
                                    },
                                    themesState = themesState,
                                    onRetryThemes = themesViewModel::retry,
                                    onWriteReviewClick = {
                                        onWriteReviewClick(
                                            state.details.id,
                                            state.details.getTitle(titleLanguage),
                                            state.details.coverColor
                                        )
                                    },
                                    onReviewClick = { reviewId ->
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onReviewClick(reviewId, state.details.coverColor)
                                    },
                                    onEditNotes = viewModel::openEditSheet,
                                    discussions = discussions,
                                    onDiscussionClick = { threadId, threadTitle ->
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onDiscussionClick(threadId, threadTitle, state.details.coverColor)
                                    },
                                    onViewAllDiscussions = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onViewAllDiscussions(
                                            state.details.id,
                                            state.details.getTitle(titleLanguage),
                                            state.details.coverColor
                                        )
                                    },
                                    onStartDiscussion = {
                                        onStartDiscussion(
                                            state.details.id,
                                            state.details.getTitle(titleLanguage),
                                            state.details.coverUrl,
                                            state.details.coverColor
                                        )
                                    },
                                    onScoreExplanationClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        // A site announcement, not this title's thread, so it keeps
                                        // the app's own colours.
                                        onDiscussionClick(
                                            WEIGHTED_SCORE_THREAD_ID,
                                            WEIGHTED_SCORE_THREAD_TITLE,
                                            null
                                        )
                                    },
                                    onRecommendMedia = viewModel::recommendMedia,
                                    onUserClick = onUserClick,
                                    onStatusSelect = viewModel::saveMediaListEntry,
                                    onProgressChange = { progress ->
                                        viewModel.updateProgress(progress.coerceAtLeast(0))
                                    },
                                    onEditEntry = viewModel::openEditSheet,
                                    onRemoveEntry = viewModel::deleteMediaListEntry,
                                    onRateRecommendation = viewModel::rateRecommendation,
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    titleLanguage = titleLanguage,
                                    topBarHeight = paddingValues.calculateTopPadding()
                                )
                            }

                            is DetailsUiState.Error -> ErrorStateContent(
                                message = state.message,
                                onBackClick = onBackClick
                            )
                            }
                        }
                    }
                }

                // Play-Store-style scrim behind the transparent status bar so the system clock /
                // battery / back arrow stay legible over a bright banner. Fades out as the opaque
                // app bar scrolls in, and is suppressed on the error page (no banner there).
                if (bannerVisible) {
                    StatusBarScrim(
                        alpha = 1f - overlappedFraction,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }

            if (showEditSheet) {
                draftEntry?.let { entry ->
                    val details = (uiState as? DetailsUiState.Success)?.details
                    val mediaType = details?.type ?: entry.type
                    val availableLists = when (mediaType) {
                        com.anisync.android.type.MediaType.ANIME -> animeCustomLists
                        com.anisync.android.type.MediaType.MANGA -> mangaCustomLists
                        else -> emptyList()
                    }
                
                    com.anisync.android.presentation.library.components.EditLibraryEntrySheet(
                        entry = entry,
                        titleLanguage = titleLanguage,
                        scoreFormat = userScoreFormat,
                        availableCustomLists = availableLists,
                        advancedScoringCategories = if (mediaType == com.anisync.android.type.MediaType.MANGA) {
                            mangaAdvancedScoring
                        } else {
                            animeAdvancedScoring
                        },
                        onDismiss = viewModel::closeEditSheet,
                        onSave = viewModel::saveLibraryEntry,
                        onDelete = {
                            viewModel.deleteMediaListEntry()
                            viewModel.closeEditSheet()
                        }
                    )
                }
            }

            scorePromptEntry?.let { entry ->
                ScoreOnCompleteSheet(
                    entry = entry,
                    titleLanguage = titleLanguage,
                    scoreFormat = userScoreFormat,
                    advancedScoringCategories = if (entry.type == com.anisync.android.type.MediaType.MANGA) {
                        mangaAdvancedScoring
                    } else {
                        animeAdvancedScoring
                    },
                    onDismiss = viewModel::dismissCompletionScore,
                    onSave = viewModel::saveCompletionScore
                )
            }

        }
    }
}

@Composable
fun ErrorStateContent(message: String, onBackClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(dimensionResource(R.dimen.spacing_large))
        ) {
            Icon(
                Icons.Outlined.ErrorOutline,
                null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                stringResource(R.string.error_something_went_wrong),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            OutlinedButton(onClick = onBackClick) { Text(stringResource(R.string.action_go_back)) }
        }
    }
}

/**
 * Top-level grouping of the media-detail page. The header (cover/banner/title) and the
 * favorite/share row sit above the tab bar; everything else lives under one of these tabs so the
 * page reads as a few focused screens instead of one long scroll.
 */
/**
 * Four sections, down from five: Characters and Staff are both "who made this", so they share the
 * Cast tab behind an inner switch. Four labels fit the width, which is what lets the strip stop
 * scrolling — Stats and Social used to sit off screen on arrival.
 */
enum class DetailsTab(@StringRes val titleRes: Int) {
    OVERVIEW(R.string.details_tab_overview),
    CAST(R.string.details_tab_cast),
    STATS(R.string.details_tab_stats),
    SOCIAL(R.string.details_tab_social),
    WATCH(R.string.details_tab_watch)
}

/** The two halves of the Cast tab. */
enum class CastSection(@StringRes val titleRes: Int) {
    CHARACTERS(R.string.details_tab_characters),
    STAFF(R.string.details_tab_staff)
}

private fun detailsTabIcon(tab: DetailsTab): ImageVector = when (tab) {
    DetailsTab.OVERVIEW -> Icons.Outlined.Info
    DetailsTab.CAST -> Icons.Default.Group
    DetailsTab.STATS -> Icons.Default.BarChart
    DetailsTab.SOCIAL -> Icons.Default.Forum
    DetailsTab.WATCH -> Icons.Default.PlayArrow
}

private fun castSectionIcon(section: CastSection): ImageVector = when (section) {
    CastSection.CHARACTERS -> Icons.Default.Group
    CastSection.STAFF -> Icons.Default.Badge
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailsTabsButtonGroup(
    tabs: List<DetailsTab>,
    selectedTab: DetailsTab,
    onTabSelected: (DetailsTab) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState
) {
    SegmentedTabGroup(
        options = tabs,
        selected = selectedTab,
        onSelect = onTabSelected,
        label = { stringResource(it.titleRes) },
        modifier = modifier.padding(vertical = 8.dp),
        icon = ::detailsTabIcon,
        scrollState = scrollState
    )
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailsPageContent(
    details: MediaDetails,
    bannerPainter: Painter,
    sourceScreen: String,
    onScrollFractionChanged: (Float) -> Unit,
    selectedTab: DetailsTab,
    onTabSelected: (DetailsTab) -> Unit,
    following: List<MediaFollowingEntry>,
    hasMoreFollowing: Boolean,
    cast: PagedPeople<com.anisync.android.domain.CharacterInfo>,
    staff: PagedPeople<com.anisync.android.domain.StaffInfo>,
    onEnsureCastLoaded: () -> Unit,
    onLoadMoreCast: () -> Unit,
    onCastSortChange: (List<com.anisync.android.type.CharacterSort>?) -> Unit,
    onEnsureStaffLoaded: () -> Unit,
    onLoadMoreStaff: () -> Unit,
    onStaffSortChange: (List<com.anisync.android.type.StaffSort>?) -> Unit,
    mediaStats: MediaStatsState,
    malStatusDistribution: com.anisync.android.domain.MalMediaStatusDistribution?,
    malAnimeStats: com.anisync.android.domain.MalAnimeStats?,
    onEnsureStatsLoaded: () -> Unit,
    onRetryStats: () -> Unit,
    onRankingClick: (com.anisync.android.domain.MediaRanking) -> Unit,
    onInfoFilterClick: (com.anisync.android.domain.SearchFilters) -> Unit,
    onHeaderMetadataFilterClick: (com.anisync.android.domain.SearchFilters) -> Unit,
    onEnglishTitleClick: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onTagClick: (com.anisync.android.domain.Tag) -> Unit,
    onRelationClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onStaffClick: (Int) -> Unit,
    onVoiceActorClick: (Int) -> Unit,
    onStudioClick: (Int) -> Unit,
    onRelatedSeeAllClick: () -> Unit,
    onRecommendationsSeeAllClick: () -> Unit,
    onThemesSeeAllClick: () -> Unit,
    themesState: MediaThemesState,
    onRetryThemes: () -> Unit,
    onWriteReviewClick: () -> Unit,
    onReviewClick: (Int) -> Unit,
    onEditNotes: () -> Unit,
    discussions: List<ForumThread>,
    onDiscussionClick: (Int, String) -> Unit,
    onViewAllDiscussions: () -> Unit,
    onStartDiscussion: () -> Unit,
    onScoreExplanationClick: () -> Unit,
    onRecommendMedia: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    onStatusSelect: (LibraryStatus) -> Unit,
    onProgressChange: (Int) -> Unit,
    onEditEntry: () -> Unit,
    onRemoveEntry: () -> Unit,
    onRateRecommendation: (Int, com.anisync.android.type.RecommendationRating) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    titleLanguage: TitleLanguage,
    /** Height of the page's top app bar, which is where the sticky tab strip docks. */
    topBarHeight: Dp
) {
    var showTitlesSheet by remember(details.id) { mutableStateOf(false) }

    val displayCharacters = remember(details.characters, titleLanguage) {
        details.characters.distinctBy { it.id }.take(10).map { character ->
            character.copy(
                nameUserPreferred = when (titleLanguage) {
                    TitleLanguage.ROMAJI -> character.nameUserPreferred
                    TitleLanguage.ENGLISH -> character.nameUserPreferred
                    TitleLanguage.NATIVE -> character.nameNative ?: character.nameUserPreferred
                }
            )
        }
    }

    val displayRelations = remember(details.relations, titleLanguage) {
        details.relations.take(10)
            .distinctBy { "${it.id}_${it.relationType}" }
            .map { relation -> relation.copy(titleUserPreferred = relation.getTitle(titleLanguage)) }
    }

    val displayRecommendations = remember(details.recommendations) {
        details.recommendations.filter { it.rating > 0 }.distinctBy { it.id }.take(10)
    }

    val displayReviews = remember(details.reviews) {
        details.reviews.distinctBy { it.id }.take(5)
    }

    // ImageViewerDialog state for cover/banner image; it opens on whichever was tapped.
    var showImageViewer by rememberSaveable { mutableStateOf(false) }
    var youtubeVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var showScoreInfo by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableIntStateOf(0) }
    val initialCoverUrl = details.cover.url() ?: details.coverUrl
    var viewerImages by remember(details.id, initialCoverUrl, details.bannerUrl) {
        mutableStateOf(listOfNotNull(initialCoverUrl, details.bannerUrl).distinct())
    }

    // Add AniZip artwork and the TMDB poster after the AniList images are ready.
    // Provider failures are independent and leave the original gallery untouched.
    LaunchedEffect(details.id, details.idMal, details.type) {
        if (details.type == com.anisync.android.type.MediaType.ANIME) {
            val extraArtwork = loadAdditionalAnimeArtwork(details.id, details.idMal)
            viewerImages = (viewerImages + extraArtwork).distinct()
        }
    }

    var showAllReviewsSheet by remember { mutableStateOf(false) }
    var showAllFollowingSheet by remember { mutableStateOf(false) }
    var openThemeSheet by remember { mutableStateOf<com.anisync.android.domain.MediaTheme?>(null) }
    var showRecommendSheet by remember { mutableStateOf(false) }

    val displayStaff = remember(details.staff) {
        details.staff.distinctBy { it.id }.take(10)
    }

    // Only surface tabs that have something to show. Overview is always present; Stats loads
    // lazily (so its emptiness isn't knowable up front) and Social always offers the "start
    // discussion" affordance, so none of those ever collapses.
    val availableTabs = remember(displayCharacters, displayStaff, details.type) {
        buildList {
            add(DetailsTab.OVERVIEW)
            if (details.type == com.anisync.android.type.MediaType.ANIME) add(DetailsTab.WATCH)
            if (displayCharacters.isNotEmpty() || displayStaff.isNotEmpty()) add(DetailsTab.CAST)
            add(DetailsTab.STATS)
            add(DetailsTab.SOCIAL)
        }
    }

    // Which half of the Cast tab is showing. A manga with no voiced cast still has staff, so the
    // switch starts on whichever side actually has people.
    val castSections = remember(displayCharacters, displayStaff) {
        buildList {
            if (displayCharacters.isNotEmpty()) add(CastSection.CHARACTERS)
            if (displayStaff.isNotEmpty()) add(CastSection.STAFF)
        }
    }
    var castSection by rememberSaveable { mutableStateOf(CastSection.CHARACTERS) }
    val effectiveCastSection = if (castSection in castSections) castSection
    else castSections.firstOrNull() ?: CastSection.CHARACTERS

    val scrollOverlapRampPx = with(LocalDensity.current) { 64.dp.toPx() }
    // Each tab is a real page in a horizontal pager. The page contains its own vertical list,
    // so the adjacent tab is composed beside it and is visible continuously during a finger drag.
    val initialPagerPage = availableTabs.indexOf(selectedTab).takeIf { it >= 0 } ?: 0
    val pagerState = rememberPagerState(initialPage = initialPagerPage, pageCount = { availableTabs.size })
    val effectiveTab = availableTabs.getOrNull(pagerState.currentPage) ?: DetailsTab.OVERVIEW
    val pageListStates = remember(availableTabs) {
        availableTabs.associateWith { LazyListState() }
    }
    // The inline strip and its pinned overlay are two renderings of one logical control.
    // Sharing this state keeps their horizontal offset identical across page swipes.
    val tabsScrollState = rememberScrollState()

    // Each page's LazyColumn reports vertical edge events to one shared effect. Drawing that
    // effect around the pager stretches the complete page (including the neighboring page),
    // instead of stretching only the currently touched LazyColumn.
    val pageOverscrollEffect = rememberOverscrollEffect()
    val pageOverscrollWithoutVisual = remember(pageOverscrollEffect) {
        pageOverscrollEffect?.withoutVisualEffect()
    }
    val pageOverscrollModifier = pageOverscrollEffect?.let { Modifier.overscroll(it) } ?: Modifier
    val activeListState = pageListStates[effectiveTab] ?: pageListStates.values.first()
    val pagerScope = rememberCoroutineScope()
    val isSwipeTransitioning = pagerState.isScrollInProgress
    val selectPagerTab: (DetailsTab) -> Unit = { tab ->
        val targetPage = availableTabs.indexOf(tab)
        if (targetPage >= 0) pagerScope.launch { pagerState.animateScrollToPage(targetPage) }
    }
    LaunchedEffect(selectedTab, availableTabs) {
        val targetPage = availableTabs.indexOf(selectedTab).takeIf { it >= 0 } ?: 0
        if (pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(targetPage)
        }
    }
    LaunchedEffect(pagerState, availableTabs) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            availableTabs.getOrNull(page)?.let(onTabSelected)
        }
    }
    // Keep the shared header/tracker/tab-strip prefix aligned across pages, but do not
    // synchronize the actual tab content. Once the active page has scrolled past the tabs
    // (item 2), park the other pages at the tabs' top edge. Further scrolling then belongs
    // exclusively to the active page, so switching tabs never inherits another tab's deep
    // content offset.
    LaunchedEffect(activeListState, pageListStates) {
        snapshotFlow {
            val index = activeListState.firstVisibleItemIndex
            val offset = activeListState.firstVisibleItemScrollOffset
            if (index > 2) 2 to 0 else index to offset
        }.collect { (index, offset) ->
            pageListStates.values
                .filter { it !== activeListState }
                .forEach { state -> state.scrollToItem(index, offset) }
        }
    }

    LaunchedEffect(activeListState, effectiveTab) {
        snapshotFlow {
            if (activeListState.firstVisibleItemIndex > 0) 1f
            else (activeListState.firstVisibleItemScrollOffset / scrollOverlapRampPx).coerceIn(0f, 1f)
        }.collect(onScrollFractionChanged)
    }

    // ---- Characters / Staff tab: view mode, filters, sort, language ----
    // Default to the denser LIST layout (name + role + VA on one row) rather than the poster GRID.
    var peopleViewMode by rememberSaveable { mutableStateOf(PeopleViewMode.LIST) }
    var characterSort by rememberSaveable { mutableStateOf(CharacterSortOption.RELEVANCE) }
    var characterRole by rememberSaveable { mutableStateOf(CharacterRoleFilter.ALL) }
    var characterLanguage by rememberSaveable { mutableStateOf<String?>(null) }
    var staffSort by rememberSaveable { mutableStateOf(StaffSortOption.RELEVANCE) }
    var showCharSortSheet by remember { mutableStateOf(false) }
    var showCharRoleSheet by remember { mutableStateOf(false) }
    var showCharLanguageSheet by remember { mutableStateOf(false) }
    var showStaffSortSheet by remember { mutableStateOf(false) }

    val peopleColumns = com.anisync.android.presentation.util.profileGridColumns(
        baseMinSize = 110.dp, compactColumns = 3, railWidth = 0.dp
    )

    // Cast seeds from the cached preview (no VAs) for an instant first paint, then the paged fetch
    // (with VAs) takes over. Languages + the displayed/sorted list derive from whichever is current.
    val castSource = if (cast.items.isNotEmpty()) cast.items else details.characters
    val voiceLanguages = remember(cast.items) { availableVoiceActorLanguages(cast.items) }
    val effectiveLanguage = characterLanguage ?: voiceLanguages.firstOrNull()
    val displayedCast = remember(castSource, characterRole) {
        castSource.applyCharacterRole(characterRole)
    }
    // Staff sort is server-side (see StaffSortOption), so the loaded list is already ordered.
    val displayedStaff = if (staff.items.isNotEmpty()) staff.items else details.staff

    // Kick off the data for every tab as soon as the detail page is ready. The ViewModel
    // marks these requests as Prefetch priority, so they run in the background while Overview
    // remains immediately interactive.
    LaunchedEffect(details.id) {
        onEnsureCastLoaded()
        onEnsureStaffLoaded()
        onEnsureStatsLoaded()
    }

    // A prefetch may be deferred while AniList is rate-limited. Request again when the
    // viewer actually opens Stats so the request is promoted to the interactive path.
    LaunchedEffect(effectiveTab, details.id) {
        if (effectiveTab == DetailsTab.STATS) onEnsureStatsLoaded()
    }

    // Sticky tabs. The strip is a real in-list item that rides with the scroll, so it can never
    // desync from the content — the old overlay tracked listState item offsets and drifted while the
    // two-pane splitter was being dragged (a continuous resize), pinning the strip mid-content. A
    // second, *pinned* copy is drawn under the app bar and shown only once the in-list strip's
    // measured top reaches the dock line; by then the in-list copy has scrolled under the (opaque)
    // app bar, so the two never read as duplicates. Both positions come from real measurements, not
    // a scroll-offset lookup, so a resize can't make them drift.
    val density = LocalDensity.current
    // The dock line is the app bar's measured height, which the Scaffold hands down. It cannot be
    // rebuilt from the status bar inset, because the bar only draws under the status bar when the
    // page fills the window: in a two-pane detail pane the pane already starts below it, and adding
    // the inset again parked the pinned strip a status bar below the app bar with content showing
    // through the gap (issue #145).
    val dockPx = with(density) { topBarHeight.roundToPx() }.toFloat()
    var contentTopWindow by remember { mutableFloatStateOf(0f) }
    var inlineTabsTopWindow by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    // Coming back to the page below the tabs never lays the in-list strip out, so its top is never
    // measured and the pinned copy goes by the list's position instead. The tabs are item 2.
    val tabsDocked by remember(activeListState) {
        derivedStateOf {
            activeListState.firstVisibleItemIndex > 2 || inlineTabsTopWindow <= contentTopWindow + dockPx
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(pageOverscrollModifier)
            .onGloballyPositioned {
                contentTopWindow = it.boundsInWindow().top
            }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            pageSpacing = 0.dp,
            // Keep every tab page composed from entry, so each tab can initialize in the
            // background instead of waiting for the user to swipe to it.
            beyondViewportPageCount = (availableTabs.size - 1).coerceAtLeast(0)
        ) { page ->
            val pageTab = availableTabs[page]
            // Each tab gets only the extra scroll range it needs to move the page header
            // completely above the pinned app bar. Estimate the full content end from measured
            // LazyColumn items so short tabs do not inherit a whole-screen blank spacer.
            val tabScrollSpacePx = remember(pageTab) { mutableIntStateOf(0) }
            val watchViewportTopInWindow = remember(pageTab) { mutableFloatStateOf(0f) }
            val listState = pageListStates.getValue(pageTab)
            val bottomContentPaddingPx = with(density) {
                dimensionResource(R.dimen.spacing_extra_large).roundToPx()
            }
            LaunchedEffect(listState, dockPx, bottomContentPaddingPx) {
                snapshotFlow {
                    val info = listState.layoutInfo
                    if (listState.firstVisibleItemIndex != 0 ||
                        listState.firstVisibleItemScrollOffset != 0
                    ) {
                        return@snapshotFlow null
                    }
                    val visibleItems = info.visibleItemsInfo
                    val tabsItem = visibleItems.firstOrNull { it.key == "tabs" }
                        ?: return@snapshotFlow null
                    // The final item is this shared footer; the item before it is the last
                    // real item emitted by the active tab (or the tabs row for an empty tab).
                    val lastContentIndex = info.totalItemsCount - 2
                    if (lastContentIndex < 2) return@snapshotFlow null
                    val contentItems = visibleItems.filter { it.index in 2..lastContentIndex }
                    val lastVisibleContent = contentItems.maxByOrNull { it.index }
                        ?: return@snapshotFlow null
                    val averageItemHeight = contentItems
                        .filter { it.index > 2 && it.size > 0 }
                        .map { it.size }
                        .average()
                        .takeIf { it.isFinite() && it > 0.0 }
                        ?.toInt()
                        ?: with(density) { 120.dp.roundToPx() }
                    val estimatedContentEnd = if (lastVisibleContent.index == lastContentIndex) {
                        lastVisibleContent.offset + lastVisibleContent.size
                    } else {
                        lastVisibleContent.offset + lastVisibleContent.size +
                            (lastContentIndex - lastVisibleContent.index) * averageItemHeight
                    }
                    val viewportEnd = info.viewportEndOffset
                    val existingScrollRange = (
                        estimatedContentEnd + bottomContentPaddingPx - viewportEnd
                    ).coerceAtLeast(0)
                    val scrollNeededToDockTabs = (tabsItem.offset - dockPx.toInt()).coerceAtLeast(0)
                    (scrollNeededToDockTabs - existingScrollRange).coerceAtLeast(0)
                }.collect { requiredSpace ->
                    if (requiredSpace != null && requiredSpace != tabScrollSpacePx.intValue) {
                        tabScrollSpacePx.intValue = requiredSpace
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().onGloballyPositioned {
                    watchViewportTopInWindow.floatValue = it.boundsInWindow().top
                },
                overscrollEffect = pageOverscrollWithoutVisual,
                // No floating action button to clear any more: the tracker took its job.
                contentPadding = PaddingValues(bottom = dimensionResource(R.dimen.spacing_extra_large))
            ) {
            // Header (Cover, Banner, Title) — always visible above the tabs
            item(key = "header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = -pagerState.getOffsetDistanceInPages(page) * size.width
                        }
                ) {
                PageHeaderSection(
                    details = details,
                    bannerPainter = bannerPainter,
                    sourceScreen = sourceScreen,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    titleLanguage = titleLanguage,
                    enableSharedTransitions = page == initialPagerPage,
                    onTrailerClick = { videoId -> youtubeVideoId = videoId },
                    onCoverClick = {
                        viewerIndex = 0
                        showImageViewer = true
                    },
                    onBannerClick = {
                        viewerIndex = viewerImages.indexOf(details.bannerUrl).coerceAtLeast(0)
                        showImageViewer = true
                    },
                    onScoreClick = { showScoreInfo = true },
                    onTitleClick = {
                        showTitlesSheet = true
                    },
                    onMetadataFilterClick = onHeaderMetadataFilterClick,
                    onEnglishTitleClick = {
                        showTitlesSheet = true
                    },
                    onStudioClick = onStudioClick
                )
                }
            }

            // The tracker, the countdown and the streaming links: everything a viewer acts on,
            // above the tabs and above the fold.
            item(key = "tracking") {
                Column(
                    modifier = Modifier.graphicsLayer {
                        translationX = -pagerState.getOffsetDistanceInPages(page) * size.width
                    }
                ) {
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                    TrackingCard(
                        details = details,
                        onStatusSelect = onStatusSelect,
                        onProgressChange = onProgressChange,
                        onEditClick = onEditEntry,
                        onRemoveClick = onRemoveEntry,
                        modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))
                    )
                    // The viewer's own note rides with the tracker rather than sitting in the
                    // Overview tab: it is their data about this entry, like status and progress,
                    // so it should not be behind a tab.
                    val viewerNotes = details.listNotes
                    if (!viewerNotes.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_normal)))
                        UserNotesCard(
                            notes = viewerNotes,
                            onEditClick = onEditNotes,
                            modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))
                        )
                    }
                    if (details.nextAiringEpisode != null) {
                        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_normal)))
                        NextEpisodeStrip(
                            details = details,
                            modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))
                        )
                    }
                    if (details.externalLinks.any { it.type == com.anisync.android.domain.ExternalLinkType.STREAMING }) {
                        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                        WatchOnRow(
                            externalLinks = details.externalLinks,
                            mediaType = details.type
                        )
                    }
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                }
            }

            // Section selector — a real in-list item so it rides with the scroll exactly (no offset
            // tracking that could desync). It reports its window top so the pinned copy below knows
            // when it has reached the dock line. Opaque page background so content doesn't show
            // through it at rest.
            item(key = "tabs") {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            if (page == pagerState.currentPage) {
                                inlineTabsTopWindow = it.boundsInWindow().top
                            }
                        }
                        .graphicsLayer {
                            translationX = -pagerState.getOffsetDistanceInPages(page) * size.width
                        }
                ) {
                    DetailsTabsButtonGroup(
                        tabs = availableTabs,
                        selectedTab = effectiveTab,
                        onTabSelected = selectPagerTab,
                        scrollState = tabsScrollState
                    )
                }
            }

            when (pageTab) {
                DetailsTab.OVERVIEW -> {
                    // Synopsis leads the tab. It is what most viewers open the page for, and it
                    // used to sit under a carousel of trivia.
                    item(key = "synopsis") {
                        Column(modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))) {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            ExpandableSynopsis(details.description.orEmpty())
                        }
                    }

                    // Information
                    item(key = "info_cards") {
                        Column {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            MediaInformationSection(
                                details = details,
                                onStudioClick = onStudioClick,
                                onRankingClick = onRankingClick,
                                onStatusClick = {
                                    com.anisync.android.type.MediaStatus.entries
                                        .firstOrNull { it.name.equals(details.status, ignoreCase = true) }
                                        ?.let { status ->
                                            onInfoFilterClick(
                                                com.anisync.android.domain.SearchFilters(statuses = setOf(status))
                                            )
                                        }
                                },
                                onEpisodesClick = {
                                    val count = if (details.type == com.anisync.android.type.MediaType.MANGA) {
                                        details.chapters
                                    } else {
                                        details.episodes ?: details.nextAiringEpisode?.episode?.minus(1)
                                    }
                                    count?.takeIf { it > 0 }?.let { episodes ->
                                        onInfoFilterClick(
                                            if (details.type == com.anisync.android.type.MediaType.MANGA) {
                                                com.anisync.android.domain.SearchFilters(
                                                    chapters = com.anisync.android.domain.IntComparatorFilter(
                                                        mode = com.anisync.android.domain.ComparatorMode.EXACTLY,
                                                        value = episodes
                                                    )
                                                )
                                            } else {
                                                com.anisync.android.domain.SearchFilters(
                                                    episodes = com.anisync.android.domain.IntComparatorFilter(
                                                        mode = com.anisync.android.domain.ComparatorMode.EXACTLY,
                                                        value = episodes
                                                    )
                                                )
                                            }
                                        )
                                    }
                                },
                                onSeasonClick = {
                                    val season = com.anisync.android.type.MediaSeason.entries
                                        .firstOrNull { it.name.equals(details.season, ignoreCase = true) }
                                    if (season != null) {
                                        onInfoFilterClick(
                                            com.anisync.android.domain.SearchFilters(
                                                season = season,
                                                yearRange = com.anisync.android.domain.IntRangeFilter(
                                                    min = details.seasonYear,
                                                    max = details.seasonYear
                                                )
                                            )
                                        )
                                    }
                                },
                                onSourceClick = {
                                    com.anisync.android.type.MediaSource.entries
                                        .firstOrNull { it.name.equals(details.source, ignoreCase = true) }
                                        ?.let { source ->
                                            onInfoFilterClick(
                                                com.anisync.android.domain.SearchFilters(sources = setOf(source))
                                            )
                                        }
                                }
                            )
                        }
                    }

                    // Categories (Genres & Tags)
                    item(key = "metadata") {
                        if (details.tags.isNotEmpty() || details.genres.isNotEmpty()) {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                                ContentMetadataSection(
                                    genres = details.genres,
                                    tags = details.tags,
                                    onGenreClick = onGenreClick,
                                    onTagClick = onTagClick
                                )
                            }
                        }
                    }

                    // External links. Streaming is not repeated here: it sits above the fold in
                    // the Watch On row now.
                    item(key = "external_links") {
                        if (details.externalLinks.any { it.type != com.anisync.android.domain.ExternalLinkType.STREAMING }) {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                                ExternalLinksSection(
                                    externalLinks = details.externalLinks,
                                    mediaType = details.type,
                                    showStreaming = false
                                )
                            }
                        }
                    }

                    // Openings & Endings (AnimeThemes)
                    item(key = "media_themes") {
                        // Anime only, and the skeleton holds the space until the lookup answers so
                        // the sections below it do not jump once it does.
                        val awaitingThemes = !themesState.hasLoaded &&
                            details.type == com.anisync.android.type.MediaType.ANIME
                        if (themesState.themes.isNotEmpty() || awaitingThemes || themesState.errorMessage != null) {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                                MediaThemesSection(
                                    themes = themesState.themes,
                                    isLoading = themesState.isLoading || awaitingThemes,
                                    errorMessage = themesState.errorMessage,
                                    retryAfterSeconds = themesState.retryAfterSeconds,
                                    coverUrl = details.bannerUrl ?: details.coverUrl,
                                    totalEpisodes = details.coverageEpisodeCount,
                                    onSeeAllClick = onThemesSeeAllClick,
                                    onThemeClick = { openThemeSheet = it },
                                    onRetryClick = onRetryThemes
                                )
                            }
                        }
                    }

                    // Related (Relations)
                    if (displayRelations.isNotEmpty()) {
                        item(key = "relations") {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
                                SectionHeader(
                                    title = stringResource(R.string.section_related),
                                    level = HeaderLevel.Section,
                                    onActionClick = if (details.relations.size > 10) onRelatedSeeAllClick else null
                                )
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.spacing_large)),
                                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_normal)),
                                    modifier = Modifier.height(dimensionResource(R.dimen.character_item_height))
                                ) {
                                    items(
                                        items = displayRelations,
                                        key = { "${it.id}_${it.relationType}" }) { relation ->
                                        RelationItem(
                                            relation = relation,
                                            onClick = { onRelationClick(relation.id) },
                                            transitionPrefix = TransitionKeys.MEDIA_DETAILS,
                                            modifier = Modifier.animateItem(), // Expressive motion
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Recommendations — omit the entire section when AniList has no entries.
                    if (displayRecommendations.isNotEmpty()) {
                        item(key = "recommendations") {
                            val canRecommend = details.isRecommendationBlocked != true
                            val hasMoreRecommendations = remember(details.recommendations) {
                                details.recommendations.distinctBy { it.id }.size > 10
                            }
                            Column {
                                Spacer(modifier = Modifier.height(3.dp))
                                SectionHeader(
                                    title = stringResource(R.string.section_recommendations),
                                    level = HeaderLevel.Section,
                                    onActionClick = if (hasMoreRecommendations) onRecommendationsSeeAllClick else null,
                                    trailingContent = if (canRecommend) {
                                        {
                                            IconButton(onClick = { showRecommendSheet = true }) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = stringResource(R.string.cd_add_recommendation),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    } else null
                                )
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.spacing_large)),
                                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_normal)),
                                    modifier = Modifier.height(240.dp)
                                ) {
                                    items(
                                        items = displayRecommendations,
                                        key = { "rec_${it.id}" }
                                    ) { recommendation ->
                                        RecommendationItem(
                                            recommendation = recommendation,
                                            onClick = { onRelationClick(recommendation.id) },
                                            onRate = { isUpvote ->
                                                val rating = when {
                                                    isUpvote && recommendation.userRating == "RATE_UP" ->
                                                        com.anisync.android.type.RecommendationRating.NO_RATING
                                                    isUpvote ->
                                                        com.anisync.android.type.RecommendationRating.RATE_UP
                                                    !isUpvote && recommendation.userRating == "RATE_DOWN" ->
                                                        com.anisync.android.type.RecommendationRating.NO_RATING
                                                    else ->
                                                        com.anisync.android.type.RecommendationRating.RATE_DOWN
                                                }
                                                onRateRecommendation(recommendation.id, rating)
                                            },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                DetailsTab.CAST -> {
                    if (castSections.size > 1) {
                        item(key = "cast_switch") {
                            SegmentedTabGroup(
                                options = castSections,
                                selected = effectiveCastSection,
                                onSelect = { castSection = it },
                                label = { stringResource(it.titleRes) },
                                icon = ::castSectionIcon,
                                fillEqually = true,
                                modifier = Modifier
                                    .padding(horizontal = dimensionResource(R.dimen.spacing_large))
                                    .padding(top = dimensionResource(R.dimen.spacing_small))
                            )
                        }
                    }

                    if (effectiveCastSection == CastSection.CHARACTERS) {
                        castTabContent(
                        characters = displayedCast,
                        columns = peopleColumns,
                        viewMode = peopleViewMode,
                        language = effectiveLanguage,
                        hasNextPage = cast.hasNextPage,
                        loadedCount = cast.items.size,
                        isPaginating = cast.isLoading,
                        onLoadMore = onLoadMoreCast,
                        onCharacterClick = onCharacterClick,
                        onVoiceActorClick = onVoiceActorClick,
                        filterBar = {
                            CastFilterBar(
                                viewMode = peopleViewMode,
                                sort = characterSort,
                                role = characterRole,
                                language = effectiveLanguage,
                                languageActive = characterLanguage != null,
                                onToggleView = { peopleViewMode = peopleViewMode.toggled() },
                                onSortClick = { showCharSortSheet = true },
                                onRoleClick = { showCharRoleSheet = true },
                                onLanguageClick = { showCharLanguageSheet = true }
                            )
                        },
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope
                        )
                    } else {
                        staffTabContent(
                            staff = displayedStaff,
                            columns = peopleColumns,
                            viewMode = peopleViewMode,
                            hasNextPage = staff.hasNextPage,
                            loadedCount = staff.items.size,
                            isPaginating = staff.isLoading,
                            onLoadMore = onLoadMoreStaff,
                            onStaffClick = onStaffClick,
                            filterBar = {
                                StaffFilterBar(
                                    viewMode = peopleViewMode,
                                    sort = staffSort,
                                    onToggleView = { peopleViewMode = peopleViewMode.toggled() },
                                    onSortClick = { showStaffSortSheet = true }
                                )
                            },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    }
                }

                DetailsTab.STATS -> {
                    mediaStatsTabContent(
                        state = mediaStats,
                        meanScore = details.meanScore,
                        isManga = details.type == com.anisync.android.type.MediaType.MANGA,
                        malStatusDistribution = malStatusDistribution,
                        aniListPopularity = details.popularity,
                        malAnimeStats = malAnimeStats,
                        onRetry = onRetryStats,
                        onRankingClick = onRankingClick
                    )
                }

                DetailsTab.SOCIAL -> {
                    // Following — list of followed users' status for this media
                    if (following.isNotEmpty()) {
                        item(key = "following") {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
                                SectionHeader(
                                    title = stringResource(R.string.section_following),
                                    level = HeaderLevel.Section,
                                    onActionClick = if (hasMoreFollowing) { { showAllFollowingSheet = true } } else null
                                )
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                                // Fixed row height so every page is identical — the strip never
                                // changes height as it scrolls, regardless of which rows carry a note.
                                val followingRowHeight = 104.dp
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.spacing_large)),
                                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_medium))
                                ) {
                                    // Two stacked rows per horizontal page — the row design carries more
                                    // (chips + note) than the old card, and pairing them keeps the strip
                                    // compact while the next page peeks in.
                                    items(
                                        items = following.chunked(2),
                                        key = { pair -> "follow_${pair.first().userId}" }
                                    ) { pair ->
                                        Column(
                                            modifier = Modifier
                                                .fillParentMaxWidth(0.88f)
                                                .animateItem(),
                                            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_small))
                                        ) {
                                            pair.forEach { entry ->
                                                FollowingRow(
                                                    entry = entry,
                                                    mediaType = details.type,
                                                    onClick = { onUserClick(entry.userName) },
                                                    modifier = Modifier.height(followingRowHeight)
                                                )
                                            }
                                            // Pad a lone trailing entry so its page matches the others.
                                            if (pair.size == 1) {
                                                Spacer(modifier = Modifier.height(followingRowHeight))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Reviews — omit the entire section when there are no reviews.
                    if (displayReviews.isNotEmpty()) {
                        item(key = "reviews_header") {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
                                SectionHeader(
                                    title = stringResource(R.string.section_reviews),
                                    level = HeaderLevel.Section,
                                    onActionClick = if (displayReviews.size >= 5) { { showAllReviewsSheet = true } } else null,
                                    trailingContent = if (details.isReviewBlocked != true) {
                                        {
                                            IconButton(onClick = onWriteReviewClick) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = stringResource(R.string.cd_write_review),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    } else null
                                )
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                            }
                        }
                        items(
                            items = displayReviews,
                            key = { "review_${it.id}" }
                        ) { review ->
                            ReviewCard(
                                review = review.copy(mediaCoverColor = details.coverColor),
                                onClick = { onReviewClick(review.id) },
                                onUserClick = onUserClick,
                                showBanner = false,
                                modifier = Modifier
                                    .padding(horizontal = dimensionResource(R.dimen.spacing_large))
                                    .padding(bottom = dimensionResource(R.dimen.spacing_normal))
                                    .animateItem()
                            )
                        }
                    }

                    // Discussions — omit the section when there are no threads.
                    if (discussions.isNotEmpty()) {
                        item(key = "discussions_header") {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
                                SectionHeader(
                                    title = stringResource(R.string.forum_discussions_title),
                                    level = HeaderLevel.Section,
                                    onActionClick = onViewAllDiscussions,
                                    trailingContent = {
                                        IconButton(onClick = onStartDiscussion) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = stringResource(R.string.forum_discussions_start),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                            }
                        }
                        items(items = discussions, key = { "discussion_${it.id}" }) { thread ->
                            ForumThreadCard(
                                thread = if (thread.mediaCategories.size == 1) {
                                    thread.copy(mediaCategories = emptyList())
                                } else {
                                    thread
                                },
                                onClick = { onDiscussionClick(thread.id, thread.title) },
                                modifier = Modifier
                                    .padding(horizontal = dimensionResource(R.dimen.spacing_large))
                                    .padding(bottom = dimensionResource(R.dimen.spacing_normal))
                                    .animateItem()
                            )
                        }
                    }
                }
                DetailsTab.WATCH -> {
                    item(key = "cloudstream_watch") {
                        CloudStreamWatchContent(
                            mediaId = details.id,
                            mediaTitle = details.titleUserPreferred,
                            romajiTitle = details.titleRomaji,
                            englishTitle = details.titleEnglish,
                            synonyms = details.synonyms,
                            malId = details.idMal,
                            trackedProgress = details.listProgress.takeIf { details.listEntryId != null },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimensionResource(R.dimen.spacing_large)),
                            panelViewportModifier = Modifier.fillParentMaxHeight(),
                            panelViewportTopInWindow = watchViewportTopInWindow.floatValue
                        )
                    }
                }
            }
            item(key = "tab_scroll_space") {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(with(density) { tabScrollSpacePx.intValue.toDp() })
                )
            }
            }
        }

        // Keep the tab strip stationary while the content underneath is being dragged.
        // Normally it only docks once the in-list strip reaches the app bar; during a swipe it
        // temporarily overlays the strip at its current position so the header layout is unchanged.
        if (tabsDocked || isSwipeTransitioning) {
            val overlayY = if (tabsDocked) {
                dockPx
            } else {
                (inlineTabsTopWindow - contentTopWindow).coerceAtLeast(0f)
            }
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = overlayY }
            ) {
                DetailsTabsButtonGroup(
                    tabs = availableTabs,
                    selectedTab = effectiveTab,
                    onTabSelected = selectPagerTab,
                    scrollState = tabsScrollState
                )
            }
        }
    }

    if (showCharSortSheet) {
        SettingsPickerSheet(
            title = stringResource(R.string.sort),
            items = CharacterSortOption.entries,
            selected = characterSort,
            itemLabel = { it.label },
            onSelect = { characterSort = it; onCastSortChange(it.apiSort); showCharSortSheet = false },
            onDismiss = { showCharSortSheet = false }
        )
    }
    if (showCharRoleSheet) {
        SettingsPickerSheet(
            title = stringResource(R.string.details_filter_role),
            items = CharacterRoleFilter.entries,
            selected = characterRole,
            itemLabel = { it.label },
            onSelect = { characterRole = it; showCharRoleSheet = false },
            onDismiss = { showCharRoleSheet = false }
        )
    }
    if (showCharLanguageSheet && voiceLanguages.isNotEmpty()) {
        SettingsPickerSheet(
            title = stringResource(R.string.details_filter_language),
            items = voiceLanguages,
            selected = effectiveLanguage,
            itemLabel = { it },
            onSelect = { characterLanguage = it; showCharLanguageSheet = false },
            onDismiss = { showCharLanguageSheet = false }
        )
    }
    if (showStaffSortSheet) {
        SettingsPickerSheet(
            title = stringResource(R.string.sort),
            items = StaffSortOption.entries,
            selected = staffSort,
            itemLabel = { it.label },
            onSelect = { staffSort = it; onStaffSortChange(it.apiSort); showStaffSortSheet = false },
            onDismiss = { showStaffSortSheet = false }
        )
    }

    openThemeSheet?.let { theme ->
        ThemeSheet(
            theme = theme,
            totalEpisodes = details.coverageEpisodeCount,
            animeSlug = themesState.animeSlug,
            coverUrl = details.bannerUrl ?: details.coverUrl,
            onDismiss = { openThemeSheet = null }
        )
    }

    if (showAllReviewsSheet) {
        ReviewsListSheet(
            mediaId = details.id,
            onDismiss = { showAllReviewsSheet = false },
            onReviewClick = {
                showAllReviewsSheet = false
                onReviewClick(it.id)
            },
            onUserClick = onUserClick
        )
    }

    if (showAllFollowingSheet) {
        FollowingListSheet(
            mediaId = details.id,
            mediaType = details.type,
            onDismiss = { showAllFollowingSheet = false },
            onUserClick = { username ->
                showAllFollowingSheet = false
                onUserClick(username)
            }
        )
    }

    if (showImageViewer) {
        ImageViewerDialog(
            imageUrls = viewerImages,
            initialIndex = viewerIndex,
            onDismiss = { showImageViewer = false }
        )
    }

    youtubeVideoId?.let { videoId ->
        YouTubePlayerDialog(
            videoId = videoId,
            title = details.getTitle(titleLanguage),
            onDismiss = { youtubeVideoId = null }
        )
    }

    val weightedScore = details.score
    if (showScoreInfo && weightedScore != null) {
        ScoreInfoSheet(
            title = details.getTitle(titleLanguage),
            weightedScore = weightedScore.asTenPointScore(),
            meanScore = details.meanScore?.asTenPointScore(),
            onReadMore = {
                showScoreInfo = false
                onScoreExplanationClick()
            },
            onDismiss = { showScoreInfo = false }
        )
    }

    if (showRecommendSheet) {
        details.type?.let { mediaType ->
            RecommendMediaSheet(
                mediaType = mediaType,
                sourceMediaId = details.id,
                onRecommend = onRecommendMedia,
                onDismiss = { showRecommendSheet = false }
            )
        }
    }

    if (showTitlesSheet) {
        MediaTitlesSheet(details = details, onDismiss = { showTitlesSheet = false })
    }
}

/**
 * What the header banner draws, or null when the title has neither artwork nor a trailer. Artwork
 * wins: it is made for the series, and at roughly 1900x400 it carries far more detail than the
 * 480x360 YouTube thumbnail that stands in for it.
 */
private val MediaDetails.headerBanner: String?
    get() = bannerUrl ?: trailer?.thumbnail

/** Banner artwork height below the status bar; the bleed is added on top. */
private val BannerHeight = 220.dp

/** Zero inside a two-pane detail pane, where the host has already cleared the bar. */
@Composable
private fun statusBarInset(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PageHeaderSection(
    details: MediaDetails,
    bannerPainter: Painter,
    sourceScreen: String,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    titleLanguage: TitleLanguage,
    enableSharedTransitions: Boolean = true,
    onTrailerClick: (String) -> Unit = {},
    onCoverClick: () -> Unit = {},
    onBannerClick: () -> Unit = {},
    onScoreClick: () -> Unit = {},
    onTitleClick: () -> Unit = {},
    onMetadataFilterClick: (com.anisync.android.domain.SearchFilters) -> Unit = {},
    onEnglishTitleClick: (String) -> Unit = {},
    onStudioClick: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // --- Transition Keys ---
    val coverKey = remember(details.id) { TransitionKeys.cover(sourceScreen, details.id) }
    val titleKey = remember(details.id) { TransitionKeys.title(sourceScreen, details.id) }
    val coverQuality = com.anisync.android.domain.LocalCoverQuality.current
    val headerCoverData = details.cover.url() ?: details.coverUrl
    val cacheKey = remember(details.id, coverQuality, headerCoverData) {
        TransitionKeys.imageCacheKey(sourceScreen, details.id) + "-" + coverQuality.name +
            TransitionKeys.coverVersion(headerCoverData)
    }

    // --- UI Constants ---
    val spatialSpec = AppMotion.rememberSpatialSpec()
    val coverShape = RoundedCornerShape(dimensionResource(R.dimen.corner_radius_large))

    // --- Data Preparation ---
    val displayTitle = remember(details, titleLanguage) { details.getTitle(titleLanguage) }
    val formattedScore = remember(details.score) { details.score?.asTenPointScore() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight(details))
    ) {
        HeaderBanner(
            details = details,
            painter = bannerPainter,
            modifier = Modifier.hiddenWhilePulled(),
            onBannerClick = onBannerClick,
            onTrailerClick = { details.trailer?.id?.let(onTrailerClick) }
        )

        // Content Row (Cover + Title + Metadata)
        ContentRow(
            details = details,
            displayTitle = displayTitle,
            formattedScore = formattedScore,
            coverKey = coverKey,
            titleKey = titleKey,
            cacheKey = cacheKey,
            enableSharedTransitions = enableSharedTransitions,
            coverShape = coverShape,
            spatialSpec = spatialSpec,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            onCoverClick = onCoverClick,
            onScoreClick = onScoreClick,
            onTitleClick = onTitleClick,
            onMetadataFilterClick = onMetadataFilterClick,
            onEnglishTitleClick = onEnglishTitleClick,
            onStudioClick = onStudioClick,
            titleLanguage = titleLanguage,
        )
    }
}

/**
 * Nothing to show means no banner rather than the cover stretched across the top as a stand-in, so
 * the header shrinks to the cover and the title. It carries the status-bar height so the artwork
 * fills it and the rest stays put.
 */
@Composable
private fun headerHeight(details: MediaDetails): Dp =
    statusBarInset() + if (details.headerBanner != null) 330.dp else 250.dp

/** What the header draws behind the cover and the title: the banner, its trailer chip and its fade. */
@Composable
private fun HeaderBanner(
    details: MediaDetails,
    painter: Painter,
    modifier: Modifier = Modifier,
    onBannerClick: (() -> Unit)? = null,
    onTrailerClick: (() -> Unit)? = null
) {
    val themeBackground = MaterialTheme.colorScheme.background
    val bannerModel = remember(details) { details.headerBanner }

    // Calculate if we need a custom crop ratio
    // Standard YouTube thumbnails (hqdefault) usually have black letterbox bars for 16:9 content.
    val needsZoom = remember(details, bannerModel) {
        bannerModel != null && bannerModel == details.trailer?.thumbnail
    }

    val topInset = statusBarInset()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight(details))
    ) {
        // 1. Banner Image Layer. Only real artwork opens the viewer: the trailer thumbnail that
        // stands in for a missing banner isn't in the viewer's list.
        if (bannerModel != null) {
            val isArtwork = details.bannerUrl != null
            BannerImage(
                painter = painter,
                needsZoom = needsZoom,
                contentDescription = if (isArtwork) stringResource(R.string.cd_media_banner)
                else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topInset + BannerHeight)
                    .then(
                        if (isArtwork && onBannerClick != null) Modifier.clickable(onClick = onBannerClick)
                        else Modifier
                    )
            )
        }

        // 2. Trailer affordance. A labelled chip rather than the unlabelled circle that used to
        // float mid-banner, where it read as "play the show" instead of "play the trailer".
        if (details.trailer?.site == "youtube" && details.trailer.id != null) {
            TrailerChip(
                onClick = { onTrailerClick?.invoke() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        end = dimensionResource(R.dimen.spacing_medium),
                        top = topInset + 104.dp
                    )
            )
        }

        // 3. Gradient Overlays (Visual integration)
        if (bannerModel != null) {
            BannerGradients(themeBackground = themeBackground)
        }
    }
}

/** AniList's 100-point score the way the page writes it, 82 as 8.2. */
private fun Int.asTenPointScore(): String = String.format(Locale.US, "%.1f", this / 10f)

@Composable
private fun BannerImage(
    painter: Painter,
    needsZoom: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val contentScale = remember(needsZoom) {
        if (needsZoom) {
            object : ContentScale {
                override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
                    if (srcSize.width == 0f || srcSize.height == 0f) return ScaleFactor(1f, 1f)
                    // YouTube standard thumbnails (hqdefault.jpg) are 4:3 with 16:9 content letterboxed (black bars).
                    // We calculate the exact mathematical scale needed to fit the 16:9 content cleanly
                    // into the destination bounds, completely avoiding arbitrary zooming or stretching.
                    val contentHeight = srcSize.width * (9f / 16f)
                    val widthScale = dstSize.width / srcSize.width
                    val heightScale = dstSize.height / contentHeight

                    // Use maxOf to ensure it fills the space completely, exactly like ContentScale.Crop
                    val scale = maxOf(widthScale, heightScale)
                    return ScaleFactor(scale, scale)
                }
            }
        } else {
            ContentScale.Crop
        }
    }

    Box(modifier = modifier.clip(RectangleShape)) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

@Composable
private fun BannerGradients(themeBackground: Color) {
    val bottomGradient = remember(themeBackground) {
        Brush.verticalGradient(colors = listOf(Color.Transparent, themeBackground))
    }

    Box(
        modifier = Modifier
            .fillMaxSize() // Fill the 330dp container to align relative to it
    ) {
        // Gradient transitioning from image to solid background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp) // Starts fading before the solid block
                .background(bottomGradient)
        )
        // Solid background block for the text area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.BottomCenter)
                .background(themeBackground)
        )
    }
}

/**
 * Dark top-to-transparent gradient over the status bar, mirroring the Google Play Store detail page.
 * Keeps the system icons (and the back arrow) readable over a bright banner while the app bar is
 * transparent; [alpha] is driven to 0 as the opaque app bar scrolls in.
 */
@Composable
private fun StatusBarScrim(alpha: Float, modifier: Modifier = Modifier) {
    val scrimHeight = bannerScrimHeight()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(scrimHeight)
            .graphicsLayer { this.alpha = alpha }
            .background(bannerScrimBrush(scrimHeight))
    )
}

/**
 * Trailer entry point on the banner. Labelled, because an unlabelled play circle over cover art
 * reads as "watch the episode" and this opens YouTube.
 */
@Composable
private fun TrailerChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.details_trailer),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ContentRow(
    details: MediaDetails,
    displayTitle: String?,
    formattedScore: String?,
    coverKey: Any,
    titleKey: Any,
    cacheKey: Any,
    enableSharedTransitions: Boolean,
    coverShape: RoundedCornerShape,
    spatialSpec: FiniteAnimationSpec<Rect>,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onCoverClick: () -> Unit = {},
    onScoreClick: () -> Unit = {},
    onTitleClick: () -> Unit = {},
    onMetadataFilterClick: (com.anisync.android.domain.SearchFilters) -> Unit = {},
    onEnglishTitleClick: (String) -> Unit = {},
    onStudioClick: (Int) -> Unit = {},
    titleLanguage: TitleLanguage,
) {
    val context = LocalContext.current
    val coverData = details.cover.url() ?: details.coverUrl
    val coverImageRequest = remember(coverData, cacheKey) {
        ImageRequest.Builder(context)
            .data(coverData)
            .crossfade(true)
            // cacheKey carries a cover-URL token (TransitionKeys.coverVersion), so it matches the
            // source card's key for the shared-element morph yet changes when AniList swaps the
            // cover — busting the old bitmap instead of leaving it pinned under the media-id key.
            .placeholderMemoryCacheKey(cacheKey.toString())
            .memoryCacheKey(cacheKey.toString())
            .build()
    }
    val titleClipLabel = stringResource(R.string.clip_label_title)
    val copiedTitleMessage = stringResource(R.string.copied_title)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimensionResource(R.dimen.spacing_large)),
        verticalAlignment = Alignment.Bottom
    ) {
        // Cover Image with Shared Transition
        with(sharedTransitionScope) {
            Card(
                modifier = Modifier
                    .width(120.dp)
                    .height(180.dp)
                    // sharedBounds (not sharedElement) to match the library card's cover, which
                    // also uses sharedBounds for this key — mixing the two APIs on one key made the
                    // cover mis-size mid-flight.
                    .then(
                        if (enableSharedTransitions) {
                            Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(key = coverKey),
                                animatedVisibilityScope = animatedVisibilityScope,
                                boundsTransform = { _, _ -> spatialSpec },
                                clipInOverlayDuringTransition = OverlayClip(coverShape)
                            )
                        } else Modifier
                    ),
                shape = coverShape,
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                AsyncImage(
                    model = coverImageRequest,
                    contentDescription = stringResource(R.string.content_description_cover),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(details.coverColor.toAniListCoverColor() ?: Color.Transparent)
                        .clickable { onCoverClick() }
                )
            }
        }

        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.spacing_medium)))

        // Title and Metadata
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 6.dp)
        ) {
            with(sharedTransitionScope) {
                Text(
                    text = displayTitle.orEmpty(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .then(
                            if (enableSharedTransitions) {
                                Modifier.sharedBounds(
                                    sharedContentState = rememberSharedContentState(key = titleKey),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = { _, _ -> spatialSpec },
                                    resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds()
                                )
                            } else Modifier
                        )
                        .copyOnLongPress(
                            displayTitle.orEmpty(), titleClipLabel, copiedTitleMessage,
                            onClick = {
                                onTitleClick()
                            }
                        )
                )
            }

            // Show the English title beneath the primary title, as in the original media header.
            details.titleEnglish
                ?.takeIf { it.isNotBlank() && !it.equals(displayTitle, ignoreCase = true) }
                ?.let { englishTitle ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = englishTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onEnglishTitleClick(englishTitle) }
                    )
                }

            Spacer(modifier = Modifier.height(8.dp))

            // Row 1: Format · Season Year · Duration
            MetadataTags(details, onMetadataFilterClick)

            Spacer(modifier = Modifier.height(6.dp))
            // Keep AniList score and popularity together directly below the title.
            ScoreLine(details = details, formattedScore = formattedScore, onClick = onScoreClick)
        }
    }
}

@Composable
private fun MetadataTags(details: MediaDetails, onFilterClick: (com.anisync.android.domain.SearchFilters) -> Unit) {
    data class MetadataPart(val text: String, val filters: com.anisync.android.domain.SearchFilters?)
    val parts = buildList {
        details.format?.let { raw ->
            com.anisync.android.type.MediaFormat.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let { format ->
                add(MetadataPart(raw.formatAsTitle() ?: raw, com.anisync.android.domain.SearchFilters(formats = setOf(format))))
            }
        }
        details.seasonYear?.let { year ->
            val season = details.season?.let { raw ->
                com.anisync.android.type.MediaSeason.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            }
            add(MetadataPart(
                season?.let { "${it.name.lowercase().replaceFirstChar { ch -> ch.uppercase() }} $year" } ?: year.toString(),
                com.anisync.android.domain.SearchFilters(
                    season = season,
                    yearRange = com.anisync.android.domain.IntRangeFilter(min = year, max = year)
                )
            ))
        }
        val format = details.format?.uppercase()
        val isMovieOrMusic = format == "MOVIE" || format == "MUSIC"
        if (details.type == com.anisync.android.type.MediaType.ANIME && !isMovieOrMusic) {
            details.episodes?.let { count ->
                add(MetadataPart(stringResource(R.string.details_episode_count, count), com.anisync.android.domain.SearchFilters(
                    episodes = com.anisync.android.domain.IntComparatorFilter(
                        mode = com.anisync.android.domain.ComparatorMode.EXACTLY, value = count
                    )
                )))
            }
        } else {
            details.duration?.let { duration ->
                val durationLabel = when {
                    duration >= 60 && duration % 60 == 0 ->
                        stringResource(R.string.details_duration_hours, duration / 60)
                    duration >= 60 ->
                        stringResource(R.string.details_duration_hours_minutes, duration / 60, duration % 60)
                    else -> stringResource(R.string.details_duration_minutes, duration)
                }
                add(MetadataPart(durationLabel, null))
            }
        }
    }
    if (parts.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.forEachIndexed { index, part ->
            if (index > 0) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(modifier = if (part.filters != null) Modifier.clickable { onFilterClick(part.filters) } else Modifier) {
                Text(
                    text = part.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * AniList score and popularity, shown with the same star and eye indicators as before.
 */
@Composable
private fun ScoreLine(details: MediaDetails, formattedScore: String?, onClick: () -> Unit) {
    val scoreValue = details.score?.toDouble() ?: 0.0
    val scoreTint = communityScoreTint(scoreValue)
    val numberFormat = remember { NumberFormat.getIntegerInstance(Locale("id", "ID")) }

    Row(
        modifier = Modifier.clickable(
            onClickLabel = stringResource(R.string.a11y_score_info),
            role = Role.Button,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ScoreStar(
            score = scoreValue,
            tint = if (formattedScore != null) scoreTint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = formattedScore ?: "—",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (formattedScore != null) scoreTint else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = Icons.Rounded.Visibility,
            contentDescription = "Popularitas",
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = details.popularity?.let(numberFormat::format) ?: "—",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
/**
 * Filters matching what AniList's site opens when a ranking card is clicked:
 * the ranking's sort (score/popularity), plus the season/year for seasonal and
 * yearly ranks. The title's own type picks the category it opens on.
 */
private fun rankingSearchFilters(
    ranking: com.anisync.android.domain.MediaRanking
): com.anisync.android.domain.SearchFilters = com.anisync.android.domain.SearchFilters(
    sort = com.anisync.android.domain.SearchSort(
        when (ranking.type) {
            com.anisync.android.domain.MediaRankingType.RATED ->
                com.anisync.android.domain.SearchSortColumn.SCORE
            com.anisync.android.domain.MediaRankingType.POPULAR ->
                com.anisync.android.domain.SearchSortColumn.POPULARITY
        }
    ),
    yearRange = if (!ranking.allTime && ranking.year != null) {
        com.anisync.android.domain.IntRangeFilter(min = ranking.year, max = ranking.year)
    } else {
        com.anisync.android.domain.IntRangeFilter()
    },
    season = if (!ranking.allTime) {
        ranking.season?.let { name ->
            com.anisync.android.type.MediaSeason.knownEntries.firstOrNull { it.name == name }
        }
    } else null
)
