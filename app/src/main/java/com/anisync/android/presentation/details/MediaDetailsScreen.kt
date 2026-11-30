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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.ExternalLinkType
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaFollowingEntry
import com.anisync.android.domain.MediaRanking
import com.anisync.android.domain.MediaRankingType
import com.anisync.android.domain.SearchSortColumn
import com.anisync.android.domain.coverageEpisodeCount
import com.anisync.android.domain.url
import com.anisync.android.presentation.components.AnimatedFavoriteButton
import com.anisync.android.presentation.components.AppPullToRefreshBox
import com.anisync.android.presentation.components.HeaderLevel
import com.anisync.android.presentation.components.IconTooltip
import com.anisync.android.presentation.components.ImageViewerDialog
import com.anisync.android.presentation.components.MediaArtworkThemeOverride
import com.anisync.android.presentation.components.ReviewCard
import com.anisync.android.presentation.components.SectionHeader
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.components.alert.rememberRateLimitedRefresh
import com.anisync.android.presentation.components.bannerChromeColors
import com.anisync.android.presentation.components.bannerChromeContainer
import com.anisync.android.presentation.components.bannerChromeTint
import com.anisync.android.presentation.components.bannerScrimBrush
import com.anisync.android.presentation.components.bannerScrimHeight
import com.anisync.android.presentation.components.hiddenWhilePulled
import com.anisync.android.presentation.components.navigation.BackTrailButton
import com.anisync.android.presentation.components.shownWhilePulled
import com.anisync.android.presentation.details.components.CategoriesPlaceholder
import com.anisync.android.presentation.details.components.CharacterItem
import com.anisync.android.presentation.details.components.ContentMetadataSection
import com.anisync.android.presentation.details.components.ExpandableSynopsis
import com.anisync.android.presentation.details.components.ExternalLinksSection
import com.anisync.android.presentation.details.components.FollowingListSheet
import com.anisync.android.presentation.details.components.FollowingRow
import com.anisync.android.presentation.details.components.HeaderContentPlaceholder
import com.anisync.android.presentation.details.components.InformationPlaceholder
import com.anisync.android.presentation.details.components.MediaInformationSection
import com.anisync.android.presentation.details.components.MediaThemesSection
import com.anisync.android.presentation.details.components.NextEpisodeStrip
import com.anisync.android.presentation.details.components.PendingLine
import com.anisync.android.presentation.details.components.RecommendMediaSheet
import com.anisync.android.presentation.details.components.RecommendationItem
import com.anisync.android.presentation.details.components.RelationItem
import com.anisync.android.presentation.details.components.ReviewsListSheet
import com.anisync.android.presentation.details.components.ScoreInfoSheet
import com.anisync.android.presentation.details.components.StaffItem
import com.anisync.android.presentation.details.components.SynopsisPlaceholder
import com.anisync.android.presentation.details.components.ThemeSheet
import com.anisync.android.presentation.details.components.TrackingCard
import com.anisync.android.presentation.details.components.TrackingCardPlaceholder
import com.anisync.android.presentation.details.components.UserNotesCard
import com.anisync.android.presentation.details.components.WEIGHTED_SCORE_THREAD_ID
import com.anisync.android.presentation.details.components.WEIGHTED_SCORE_THREAD_TITLE
import com.anisync.android.presentation.details.components.WatchOnRow
import com.anisync.android.presentation.details.components.WatchOnRowPlaceholder
import com.anisync.android.presentation.details.components.mediaStatsTabContent
import com.anisync.android.presentation.forum.ThreadHandoffs
import com.anisync.android.presentation.library.components.ScoreOnCompleteSheet
import com.anisync.android.presentation.navigation.LocalNavAnimatedScope
import com.anisync.android.presentation.navigation.LocalNavSharedScope
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.PresetSearch
import com.anisync.android.presentation.navigation.TrailKind
import com.anisync.android.presentation.navigation.TrailLabel
import com.anisync.android.presentation.navigation.coverFlight
import com.anisync.android.presentation.navigation.morphCard
import com.anisync.android.presentation.navigation.rememberCoverState
import com.anisync.android.presentation.navigation.rememberJoinsMove
import com.anisync.android.presentation.navigation.rememberMorphSource
import com.anisync.android.presentation.profile.ProfileHandoffs
import com.anisync.android.presentation.review.ReviewHandoffs
import com.anisync.android.presentation.review.withTitle
import com.anisync.android.presentation.settings.components.SettingsPickerSheet
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalPaneIsRoot
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.copyOnLongPress
import com.anisync.android.presentation.util.coverCacheKey
import com.anisync.android.presentation.util.formatAsTitle
import com.anisync.android.presentation.util.rememberHapticFeedback
import com.anisync.android.presentation.util.toIcon
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaType
import com.anisync.android.util.getTitle


@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MediaDetailsScreen(
    mediaId: Int,
    sourceScreen: String = "unknown",
    onBackClick: () -> Unit,
    onRelationClick: (Int) -> Unit = {},
    /** A recommended title, which opens from its own card apart from a related one, see [Morphs]. */
    onRecommendationClick: (Int) -> Unit = onRelationClick,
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
    onOpenSearch: (PresetSearch) -> Unit = {},
    onTrailLabel: (TrailLabel) -> Unit = {},
    navigationIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    viewModel: MediaDetailsViewModel = hiltViewModel(),
    themesViewModel: MediaThemesViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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

    // Loading, partial and complete pages are one tree, so data arriving fills sections in place
    // instead of swapping the page. A link with nothing known draws placeholders in every slot.
    val blankDetails = remember(mediaId) { blankMediaDetails(mediaId) }
    val shownDetails = when (val state = uiState) {
        is DetailsUiState.Success -> state.details
        is DetailsUiState.Partial -> state.details
        DetailsUiState.Loading -> blankDetails
        is DetailsUiState.Error -> null
    }
    val known = when (val state = uiState) {
        is DetailsUiState.Partial -> state.known
        DetailsUiState.Loading -> KnownParts.Nothing
        else -> null
    }
    val headerKnown = known?.header != false
    val completeDetails = (uiState as? DetailsUiState.Success)?.details

    // AnimeThemes only carries anime, so the lookup waits until the page says which it is.
    val isAnime = headerKnown && shownDetails?.type == MediaType.ANIME
    LaunchedEffect(isAnime) { themesViewModel.start(isAnime) }

    val trailLabel = shownDetails?.takeIf { headerKnown }?.let { details ->
        TrailLabel(
            title = details.getTitle(titleLanguage),
            kind = if (details.type == com.anisync.android.type.MediaType.MANGA) TrailKind.MANGA else TrailKind.ANIME,
            format = details.format,
            year = details.year ?: details.seasonYear,
        )
    }
    LaunchedEffect(trailLabel) { trailLabel?.let(onTrailLabel) }

    // Only real banner artwork from the Trending spotlight flies into the details header banner.
    // The banner renders in place inside the morphing container, behind the cover and top bar.
    val bannerState = with(sharedTransitionScope) {
        rememberCoverState(key = TransitionKeys.banner(sourceScreen, mediaId), header = true)
    }
    val bannerFlies = bannerFliesFrom(sourceScreen) && shownDetails?.bannerUrl != null
    val bannerInFlight: () -> Boolean = remember(bannerState, sharedTransitionScope, bannerFlies) {
        if (bannerFlies) { -> bannerState.isMatchFound && sharedTransitionScope.isTransitionActive } else NoBannerFlight
    }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // Hoisted to the screen (alongside listState) so the selected tab survives a character or staff
    // round trip and anything that rebuilds the page's content, which would reset state kept inside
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

    val navigateToRecommendation: (Int) -> Unit = remember(onRecommendationClick) {
        { recommendedMediaId ->
            shouldKeepChromeOverlayForReturn = true
            hasObservedDetailsReEnter = false
            onRecommendationClick(recommendedMediaId)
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
    val overlapRampPx = with(LocalDensity.current) { 64.dp.toPx() }
    val overlappedFraction by remember(listState, overlapRampPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / overlapRampPx).coerceIn(0f, 1f)
        }
    }
    val isScrolled by remember { derivedStateOf { overlappedFraction > 0.01f } }

    // Whether a banner sits behind the transparent app bar, which then wears the scrim. While the
    // page does not know yet, its place is kept. A title with neither artwork nor a trailer draws no
    // banner at all, so there is nothing for the scrim to sit over and nothing for the chrome to sit on.
    val bannerVisible = when {
        shownDetails == null -> false
        known?.banner == false -> true
        else -> shownDetails.headerBanner != null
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
    val chromeOverlayAlphaState = animatedVisibilityScope.transition.animateFloat(label = "DetailsChromeOverlayAlpha") { state ->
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
    MediaArtworkThemeOverride(coverColor = shownDetails?.coverColor) {
        with(sharedTransitionScope) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
                    topBar = {
                        val appBarTitle = remember(shownDetails, headerKnown, titleLanguage) {
                            shownDetails?.takeIf { headerKnown }?.getTitle(titleLanguage) ?: ""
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
                                            if (shouldRenderChromeInOverlay) chromeOverlayAlphaState.value else 1f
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
                                    // loudest controls on the page, a filled 56dp button and a
                                    // full-width pill, above a page whose job is tracking. The
                                    // favourite state only comes with the full page.
                                    completeDetails?.let { details ->
                                        AnimatedFavoriteButton(
                                            isFavorite = details.isFavourite,
                                            onClick = viewModel::toggleFavourite,
                                            inactiveColor = chromeTint,
                                            containerColor = bannerChromeContainer(overBanner),
                                            boxSize = 40.dp
                                        )
                                    }
                                    shownDetails?.takeIf { headerKnown }?.let { details ->
                                        IconTooltip(stringResource(R.string.action_share)) {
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
                                    }

                                    // At a two-pane detail root the close (✕) sits on the trailing edge
                                    // (easy right-thumb reach) instead of a leading back arrow.
                                    if (LocalPaneIsRoot.current) {
                                        IconTooltip(stringResource(R.string.pane_close)) {
                                            IconButton(onClick = onBackClick, colors = chromeColors) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = stringResource(R.string.pane_close),
                                                    tint = chromeTint
                                                )
                                            }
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
                    val bannerModel = shownDetails?.headerBanner
                    val bannerCacheKey = shownDetails?.bannerUrl
                        ?.takeIf { it == bannerModel }
                        ?.let { coverCacheKey(sourceScreen, mediaId, it) }
                    val bannerContext = LocalContext.current
                    val bannerRequest = remember(bannerModel, bannerCacheKey) {
                        bannerModel?.let {
                            ImageRequest.Builder(bannerContext)
                                .data(it)
                                .crossfade(true)
                                .apply {
                                    if (bannerCacheKey != null) {
                                        placeholderMemoryCacheKey(bannerCacheKey)
                                        memoryCacheKey(bannerCacheKey)
                                    }
                                }
                                .build()
                        }
                    }
                    val bannerPainter = rememberAsyncImagePainter(
                        model = bannerRequest,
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
                            if (shownDetails != null) {
                                HeaderBanner(
                                    details = shownDetails,
                                    painter = bannerPainter,
                                    bannerKnown = known?.banner != false,
                                    modifier = Modifier.shownWhilePulled()
                                )
                            }
                        }
                    ) {
                        // Note: We intentionally IGNORE top padding here to let the content
                        // (specifically the header image) draw behind the transparent status bar.
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (shownDetails == null) {
                                ErrorStateContent(
                                    message = (uiState as? DetailsUiState.Error)?.message.orEmpty(),
                                    onBackClick = onBackClick
                                )
                            } else {
                                val details = shownDetails
                                DetailsPageContent(
                                    placeholderCoverKey = viewModel.handoffCoverKey,
                                    details = details,
                                    known = known,
                                    bannerPainter = bannerPainter,
                                    bannerState = bannerState,
                                    bannerInFlight = bannerInFlight,
                                    sourceScreen = sourceScreen,
                                    listState = listState,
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
                                    onEnsureStatsLoaded = viewModel::ensureStatsLoaded,
                                    onRetryStats = viewModel::retryStats,
                                    onRankingClick = { ranking ->
                                        onOpenSearch(ranking.presetSearch(details.type))
                                    },
                                    onGenreClick = { genre ->
                                        onOpenSearch(PresetSearch(searchMediaType(details.type), genre = genre))
                                    },
                                    onTagClick = { tag ->
                                        onOpenSearch(PresetSearch(searchMediaType(details.type), tag = tag.name))
                                    },
                                    onRelationClick = navigateToRelationDetails,
                                    onRecommendationClick = navigateToRecommendation,
                                    onCharacterClick = navigateToCharacterDetails,
                                    onStaffClick = navigateToStaffDetails,
                                    onVoiceActorClick = navigateToStaffDetails,
                                    onStudioClick = onStudioClick,
                                    onRelatedSeeAllClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onRelatedSeeAllClick(
                                            details.id,
                                            details.getTitle(titleLanguage),
                                            details.coverColor
                                        )
                                    },
                                    onRecommendationsSeeAllClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onRecommendationsSeeAllClick(
                                            details.id,
                                            details.getTitle(titleLanguage),
                                            details.coverColor
                                        )
                                    },
                                    onThemesSeeAllClick = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onThemesSeeAllClick(
                                            details.id,
                                            details.getTitle(titleLanguage),
                                            details.coverageEpisodeCount,
                                            details.bannerUrl ?: details.coverUrl,
                                            details.coverColor
                                        )
                                    },
                                    themesState = themesState,
                                    onRetryThemes = themesViewModel::retry,
                                    onWriteReviewClick = {
                                        onWriteReviewClick(
                                            details.id,
                                            details.getTitle(titleLanguage),
                                            details.coverColor
                                        )
                                    },
                                    onReviewClick = { reviewId ->
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onReviewClick(reviewId, details.coverColor)
                                    },
                                    onEditNotes = viewModel::openEditSheet,
                                    discussions = discussions,
                                    onDiscussionClick = { threadId, threadTitle ->
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onDiscussionClick(threadId, threadTitle, details.coverColor)
                                    },
                                    onViewAllDiscussions = {
                                        shouldKeepChromeOverlayForReturn = true
                                        hasObservedDetailsReEnter = false
                                        onViewAllDiscussions(
                                            details.id,
                                            details.getTitle(titleLanguage),
                                            details.coverColor
                                        )
                                    },
                                    onStartDiscussion = {
                                        onStartDiscussion(
                                            details.id,
                                            details.getTitle(titleLanguage),
                                            details.coverUrl,
                                            details.coverColor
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
                        }
                    }
                }

                // Play-Store-style scrim behind the transparent status bar so the system clock /
                // battery / back arrow stay legible over a bright banner. Fades out as the opaque
                // app bar scrolls in, and is suppressed on the error page (no banner there).
                if (bannerVisible) {
                    StatusBarScrim(
                        alpha = { 1f - overlappedFraction },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }

            if (showEditSheet) {
                draftEntry?.let { entry ->
                    val mediaType = shownDetails?.type ?: entry.type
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

private const val DiscussionsSource = "media_discussions"

/**
 * Compact, read-only preview row for a discussion thread in the media-detail
 * Discussions section. Full thread actions live on the dedicated media-threads
 * screen (reached via "View all").
 */
@Composable
private fun DiscussionPreviewRow(
    thread: ForumThread,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val morph = rememberMorphSource(Morphs.THREAD, thread.id, DiscussionsSource)
    MorphCardHost(modifier = modifier) {
    Card(
        onClick = {
            ThreadHandoffs.offer(thread)
            morph?.offer()
            onClick()
        },
        modifier = Modifier
            .fillMaxWidth()
            .morphCard(morph?.key, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = thread.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    UserAvatar(
                        url = thread.authorAvatarUrl,
                        contentDescription = thread.authorName,
                        size = 28.dp
                    )
                    Text(
                        text = thread.authorName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DiscussionStat(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        value = thread.replyCount
                    )
                    DiscussionStat(icon = Icons.Outlined.FavoriteBorder, value = thread.likeCount)
                }
            }
        }
    }
    }
}

@Composable
private fun DiscussionStat(icon: ImageVector, value: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
    SOCIAL(R.string.details_tab_social)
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
}

private fun castSectionIcon(section: CastSection): ImageVector = when (section) {
    CastSection.CHARACTERS -> Icons.Default.Group
    CastSection.STAFF -> Icons.Default.Badge
}

@Composable
private fun DetailsTabsButtonGroup(
    tabs: List<DetailsTab>,
    selectedTab: DetailsTab,
    onTabSelected: (DetailsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    SegmentedTabGroup(
        options = tabs,
        selected = selectedTab,
        onSelect = onTabSelected,
        label = { stringResource(it.titleRes) },
        modifier = modifier.padding(vertical = 8.dp),
        icon = ::detailsTabIcon
    )
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DetailsPageContent(
    placeholderCoverKey: String?,
    details: MediaDetails,
    /** Null once [details] is complete. Until then only these parts are drawn for real. */
    known: KnownParts?,
    bannerPainter: Painter,
    bannerState: SharedTransitionScope.SharedContentState,
    bannerInFlight: () -> Boolean,
    sourceScreen: String,
    listState: LazyListState,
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
    onEnsureStatsLoaded: () -> Unit,
    onRetryStats: () -> Unit,
    onRankingClick: (com.anisync.android.domain.MediaRanking) -> Unit,
    onGenreClick: (String) -> Unit,
    onTagClick: (com.anisync.android.domain.Tag) -> Unit,
    onRelationClick: (Int) -> Unit,
    onRecommendationClick: (Int) -> Unit,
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
    val headerKnown = known?.header != false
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

    // With the title they belong to, so a review page opened from one draws it in its header.
    val displayReviews = remember(details.reviews, details.id, details.bannerUrl, details.coverColor) {
        details.reviews.distinctBy { it.id }.take(5).map { it.withTitle(details) }
    }

    // ImageViewerDialog state for cover/banner image; it opens on whichever was tapped.
    var showImageViewer by rememberSaveable { mutableStateOf(false) }
    var showScoreInfo by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableIntStateOf(0) }
    val viewerImages = remember(details.cover.url() ?: details.coverUrl, details.bannerUrl) {
        listOfNotNull(details.coverUrl, details.bannerUrl)
    }

    var showAllReviewsSheet by remember { mutableStateOf(false) }
    var showAllFollowingSheet by remember { mutableStateOf(false) }
    var openThemeSheet by remember { mutableStateOf<com.anisync.android.domain.MediaTheme?>(null) }
    var showRecommendSheet by remember { mutableStateOf(false) }

    val displayStaff = remember(details.staff) {
        details.staff.distinctBy { it.id }.take(10)
    }

    val partial = known != null

    // Only surface tabs that have something to show. Overview is always present; Stats loads
    // lazily (so its emptiness isn't knowable up front) and Social always offers the "start
    // discussion" affordance, so none of those ever collapses. A partial page cannot tell yet,
    // and the cast is far more often there than not.
    val availableTabs = remember(displayCharacters, displayStaff, partial) {
        buildList {
            add(DetailsTab.OVERVIEW)
            if (partial || displayCharacters.isNotEmpty() || displayStaff.isNotEmpty()) add(DetailsTab.CAST)
            add(DetailsTab.STATS)
            add(DetailsTab.SOCIAL)
        }
    }

    // Which half of the Cast tab is showing. A manga with no voiced cast still has staff, so the
    // switch starts on whichever side actually has people.
    val castSections = remember(displayCharacters, displayStaff, partial) {
        buildList {
            if (partial || displayCharacters.isNotEmpty()) add(CastSection.CHARACTERS)
            if (partial || displayStaff.isNotEmpty()) add(CastSection.STAFF)
        }
    }
    var castSection by rememberSaveable { mutableStateOf(CastSection.CHARACTERS) }
    val effectiveCastSection = if (castSection in castSections) castSection
    else castSections.firstOrNull() ?: CastSection.CHARACTERS

    // The tab actually rendered this frame. [selectedTab] is the viewer's persisted choice (hoisted
    // to the screen so it survives a character/staff round-trip). If the data backing that choice is
    // momentarily unavailable we render Overview for this frame ONLY — without mutating selectedTab —
    // so the tab snaps back the instant its data returns. Resetting selectedTab itself here (the old
    // behaviour) clobbered the restored tab on re-entry.
    val effectiveTab = if (selectedTab in availableTabs) selectedTab else DetailsTab.OVERVIEW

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

    // Lazily fetch the full list the first time its tab (or, for Cast, its half) is opened.
    LaunchedEffect(effectiveTab, effectiveCastSection) {
        when (effectiveTab) {
            DetailsTab.CAST -> when (effectiveCastSection) {
                CastSection.CHARACTERS -> onEnsureCastLoaded()
                CastSection.STAFF -> onEnsureStaffLoaded()
            }
            DetailsTab.STATS -> onEnsureStatsLoaded()
            else -> {}
        }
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
    // A list at rest at its top cannot have its tabs under the bar. During the card morph the page is
    // measured while scaled, which put the in-list strip above the dock line and drew the pinned copy
    // over the banner.
    val tabsDocked by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 2 ||
                (listState.canScrollBackward && inlineTabsTopWindow <= contentTopWindow + dockPx)
        }
    }

    val adaptive = LocalAdaptiveInfo.current
    val centeredMaxWidth = if (!adaptive.isPaneScoped) adaptive.contentMaxWidth else Dp.Unspecified
    OptionalCenteredBox(
        centeredMaxWidth = centeredMaxWidth,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { contentTopWindow = it.boundsInWindow().top }
    ) { sideInset ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // No floating action button to clear any more: the tracker took its job.
            contentPadding = PaddingValues(
                start = sideInset,
                end = sideInset,
                bottom = dimensionResource(R.dimen.spacing_extra_large)
            )
        ) {
            // Header (Cover, Banner, Title) — always visible above the tabs
            item(key = "header") {
                PageHeaderSection(
                    details = details,
                    headerKnown = headerKnown,
                    factsKnown = known?.facts != false,
                    bannerKnown = known?.banner != false,
                    bannerState = bannerState,
                    bannerInFlight = bannerInFlight,
                    bannerPainter = bannerPainter,
                    sourceScreen = sourceScreen,
                    placeholderCoverKey = placeholderCoverKey,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    titleLanguage = titleLanguage,
                    onCoverClick = {
                        viewerIndex = 0
                        showImageViewer = true
                    },
                    onBannerClick = {
                        viewerIndex = viewerImages.indexOf(details.bannerUrl).coerceAtLeast(0)
                        showImageViewer = true
                    },
                    onScoreClick = { showScoreInfo = true },
                    bannerBleed = sideInset,
                )
            }

            // The tracker, the countdown and the streaming links: everything a viewer acts on,
            // above the tabs and above the fold.
            item(key = "tracking") {
                Column {
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                    if (known?.entry == false) {
                        TrackingCardPlaceholder(
                            tracked = details.listEntryId != null || details.listStatus != null,
                            modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))
                        )
                    } else {
                        TrackingCard(
                            details = details,
                            onStatusSelect = onStatusSelect,
                            onProgressChange = onProgressChange,
                            onEditClick = onEditEntry,
                            onRemoveClick = onRemoveEntry,
                            modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))
                        )
                    }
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
                    if (partial) {
                        // Most anime carry streaming links and manga do not, so the row's place is
                        // held for anime and the tabs stay where they are when the links land.
                        if (details.type == MediaType.ANIME) {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                            WatchOnRowPlaceholder()
                        }
                    } else if (details.externalLinks.any { it.type == ExternalLinkType.STREAMING }) {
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
                        .onGloballyPositioned { inlineTabsTopWindow = it.boundsInWindow().top }
                ) {
                    DetailsTabsButtonGroup(
                        tabs = availableTabs,
                        selectedTab = effectiveTab,
                        onTabSelected = onTabSelected
                    )
                }
            }

            when (effectiveTab) {
                DetailsTab.OVERVIEW -> if (partial) {
                    // The same keys as the sections they stand for, so each fills in where it is.
                    item(key = "synopsis") {
                        Column(modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))) {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            SynopsisPlaceholder()
                        }
                    }
                    item(key = "info_cards") {
                        Column {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            InformationPlaceholder()
                        }
                    }
                    item(key = "metadata") {
                        Column {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            CategoriesPlaceholder()
                        }
                    }
                } else {
                    // Synopsis leads the tab. It is what most viewers open the page for, and it
                    // used to sit under a carousel of trivia.
                    item(key = "synopsis") {
                        Column(modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))) {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            ExpandableSynopsis(details.description)
                        }
                    }

                    // Information
                    item(key = "info_cards") {
                        Column {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_large)))
                            MediaInformationSection(
                                details = details,
                                onStudioClick = onStudioClick,
                                onRankingClick = onRankingClick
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

                    // Recommendations
                    item(key = "recommendations") {
                        val canRecommend = details.isRecommendationBlocked != true
                        val hasMoreRecommendations = remember(details.recommendations) {
                            details.recommendations.distinctBy { it.id }.size > 10
                        }
                        if (displayRecommendations.isNotEmpty() || canRecommend) {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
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
                                if (displayRecommendations.isNotEmpty()) {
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
                                                onClick = { onRecommendationClick(recommendation.id) },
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
                                                    onClick = { onUserClick(ProfileHandoffs.offered(entry.userName, entry.userAvatarUrl)) },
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

                    // Reviews
                    val canReview = details.isReviewBlocked != true
                    if (!partial && (displayReviews.isNotEmpty() || canReview)) {
                        item(key = "reviews_header") {
                            Column {
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
                                SectionHeader(
                                    title = stringResource(R.string.section_reviews),
                                    level = HeaderLevel.Section,
                                    onActionClick = if (displayReviews.size >= 5) { { showAllReviewsSheet = true } } else null,
                                    trailingContent = if (canReview) {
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
                                review = review,
                                onClick = { onReviewClick(review.id) },
                                onUserClick = onUserClick,
                                showBanner = false,
                                sharedTransitionScope = LocalNavSharedScope.current,
                                animatedVisibilityScope = LocalNavAnimatedScope.current,
                                transitionPrefix = TransitionKeys.MEDIA_DETAILS,
                                modifier = Modifier
                                    .padding(horizontal = dimensionResource(R.dimen.spacing_large))
                                    .padding(bottom = dimensionResource(R.dimen.spacing_normal))
                                    .animateItem()
                            )
                        }
                    }

                    // Discussions — forum threads with this media as a mediaCategory
                    item(key = "discussions_header") {
                        Column {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_extra_large)))
                            // Both open pages that need the title and its cover, which a link has not
                            // named yet.
                            SectionHeader(
                                title = stringResource(R.string.forum_discussions_title),
                                level = HeaderLevel.Section,
                                onActionClick = if (discussions.isNotEmpty() && headerKnown) onViewAllDiscussions else null,
                                trailingContent = if (headerKnown) {
                                    {
                                        IconButton(onClick = onStartDiscussion) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = stringResource(R.string.forum_discussions_start),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                } else {
                                    null
                                }
                            )
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                            if (discussions.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.forum_discussions_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.spacing_large))
                                )
                                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
                            }
                        }
                    }
                    items(items = discussions, key = { "discussion_${it.id}" }) { thread ->
                        DiscussionPreviewRow(
                            thread = thread,
                            onClick = { onDiscussionClick(thread.id, thread.title) },
                            modifier = Modifier
                                .padding(horizontal = dimensionResource(R.dimen.spacing_large))
                                .padding(bottom = dimensionResource(R.dimen.spacing_normal))
                                .animateItem()
                        )
                    }
                }
            }
        }

        // Pinned copy of the strip, docked under the app bar. Shown only once the in-list strip has
        // reached the dock line (it is then scrolled under the opaque app bar, so they don't read as
        // two). Its position is a fixed translationY — no scroll/offset tracking — so dragging the
        // splitter to resize the pane can't make it drift.
        if (tabsDocked) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dockPx }
            ) {
                DetailsTabsButtonGroup(
                    tabs = availableTabs,
                    selectedTab = effectiveTab,
                    onTabSelected = onTabSelected,
                    modifier = Modifier.padding(horizontal = sideInset)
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
                ReviewHandoffs.offer(it.withTitle(details))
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

private fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val bleed = amount.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * bleed))
    val width = (placeable.width - 2 * bleed).coerceIn(constraints.minWidth, constraints.maxWidth)
    layout(width, placeable.height) { placeable.place(-bleed, 0) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PageHeaderSection(
    details: MediaDetails,
    bannerPainter: Painter,
    sourceScreen: String,
    placeholderCoverKey: String?,
    headerKnown: Boolean,
    factsKnown: Boolean,
    bannerKnown: Boolean,
    bannerState: SharedTransitionScope.SharedContentState,
    bannerInFlight: () -> Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    titleLanguage: TitleLanguage,
    onCoverClick: () -> Unit = {},
    onBannerClick: () -> Unit = {},
    onScoreClick: () -> Unit = {},
    bannerBleed: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // --- Transition Keys ---
    val coverKey = remember(details.id) { TransitionKeys.cover(sourceScreen, details.id) }
    val titleKey = remember(details.id) { TransitionKeys.title(sourceScreen, details.id) }
    // The same key the card that opened the page built, so the cover it drew is reused.
    val cacheKey = coverCacheKey(sourceScreen, details.id, details.cover.url() ?: details.coverUrl)

    // --- UI Constants ---
    val spatialSpec = AppMotion.rememberSlowSpatialSpec()
    val coverShape = RoundedCornerShape(dimensionResource(R.dimen.corner_radius_large))

    // --- Data Preparation ---
    val displayTitle = remember(details, titleLanguage) { details.getTitle(titleLanguage) }
    val formattedScore = remember(details.score) { details.score?.asTenPointScore() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight(details, bannerKnown))
    ) {
        val joinsMove = animatedVisibilityScope.rememberJoinsMove()
        val bannerFlies = bannerFliesFrom(sourceScreen) && details.bannerUrl != null
        HeaderBanner(
            details = details,
            painter = bannerPainter,
            bannerKnown = bannerKnown,
            modifier = Modifier
                .hiddenWhilePulled()
                .then(if (bannerBleed > 0.dp) Modifier.bleedHorizontally(bannerBleed) else Modifier),
            bannerModifier = if (joinsMove && bannerFlies) {
                Modifier.coverFlight(
                    key = bannerState.key,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    shape = RectangleShape,
                    header = true,
                    spec = spatialSpec,
                    state = bannerState,
                    renderInOverlayDuringTransition = false,
                )
            } else {
                Modifier
            },
            onBannerClick = onBannerClick,
            fadeWhileFlying = bannerInFlight.takeIf { bannerFlies },
        )

        if (headerKnown) {
            ContentRow(
                details = details,
                displayTitle = displayTitle,
                formattedScore = formattedScore,
                coverKey = coverKey,
                titleKey = titleKey,
                cacheKey = cacheKey,
                placeholderCoverKey = placeholderCoverKey,
                coverShape = coverShape,
                spatialSpec = spatialSpec,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onCoverClick = onCoverClick,
                onScoreClick = onScoreClick,
                factsKnown = factsKnown
            )
        } else {
            HeaderContentPlaceholder()
        }
    }
}

/**
 * Nothing to show means no banner rather than the cover stretched across the top as a stand-in, so
 * the header shrinks to the cover and the title. It carries the status-bar height so the artwork
 * fills it and the rest stays put. Until it is known whether there is a banner, its place is kept.
 */
@Composable
private fun headerHeight(details: MediaDetails, bannerKnown: Boolean): Dp =
    statusBarInset() + if (!bannerKnown || details.headerBanner != null) 330.dp else 250.dp

/** What the header draws behind the cover and the title: the banner, its trailer chip and its fade. */
@Composable
private fun HeaderBanner(
    details: MediaDetails,
    painter: Painter,
    modifier: Modifier = Modifier,
    bannerKnown: Boolean,
    bannerModifier: Modifier = Modifier,
    onBannerClick: (() -> Unit)? = null,
    /** Null when no banner flies into this page. */
    fadeWhileFlying: (() -> Boolean)? = null,
) {
    val uriHandler = LocalUriHandler.current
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
            .height(headerHeight(details, bannerKnown))
    ) {
        // 1. Banner Image Layer. Only real artwork opens the viewer: the trailer thumbnail that
        // stands in for a missing banner isn't in the viewer's list. An unknown banner shows the
        // same empty surface a known one shows while its image loads.
        if (!bannerKnown) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topInset + BannerHeight)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        } else if (bannerModel != null) {
            val isArtwork = details.bannerUrl != null
            BannerImage(
                painter = painter,
                needsZoom = needsZoom,
                contentDescription = if (isArtwork) stringResource(R.string.cd_media_banner)
                else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topInset + BannerHeight)
                    .then(bannerModifier)
                    .then(fadeWhileFlying?.let { Modifier.flightFade(it) } ?: Modifier)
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
                onClick = {
                    try {
                        uriHandler.openUri("https://www.youtube.com/watch?v=${details.trailer.id}")
                    } catch (_: Exception) {
                        // Handle no browser installed if necessary
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        end = dimensionResource(R.dimen.spacing_medium),
                        top = topInset + 104.dp
                    )
            )
        }

        // 3. Gradient Overlays (Visual integration). Hidden while the banner flies in place because
        // flightFade already feathers the banner's own bottom edge into the page background.
        if (bannerModel != null || !bannerKnown) {
            BannerGradients(
                themeBackground = themeBackground,
                modifier = if (fadeWhileFlying != null) {
                    Modifier.graphicsLayer { alpha = if (fadeWhileFlying()) 0f else 1f }
                } else {
                    Modifier
                }
            )
        }
    }
}

/** AniList's 100-point score the way the page writes it, 82 as 8.2. */
private fun Int.asTenPointScore(): String = String.format("%.1f", this / 10f)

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
private fun BannerGradients(themeBackground: Color, modifier: Modifier = Modifier) {
    // The fade and the solid block behind the title are one layer. As two layers meeting at an
    // edge, a scaled page (the card morph) blends both edges into one pixel row and the banner
    // shows through it as a thin line.
    val bottomFade = remember(themeBackground) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            BannerFadeLength / BannerFadeBlockHeight to themeBackground,
            1f to themeBackground
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BannerFadeBlockHeight)
                .align(Alignment.BottomCenter)
                .background(bottomFade)
        )
    }
}

/** Only the Trending spotlight's banner flies into a title page, as its own key says. */
private fun bannerFliesFrom(sourceScreen: String): Boolean = sourceScreen == TransitionKeys.DISCOVER_SPOTLIGHT

private val NoBannerFlight: () -> Boolean = { false }

/**
 * While the banner flies in the shared transition overlay it is drawn above the page's fade, so it
 * fades its own lower [BannerFadeLength] to transparent the same way and lands looking as it rests.
 * At rest it stays off, and the page's single fade layer keeps the banner's edge from showing.
 */
@Composable
private fun Modifier.flightFade(active: () -> Boolean): Modifier {
    val fadePx = with(LocalDensity.current) { BannerFadeLength.toPx() }
    // Built once and moved to the bottom edge, since the banner's size changes on every frame of
    // its flight.
    val fade = remember(fadePx) {
        Brush.verticalGradient(colors = listOf(Color.Black, Color.Transparent), startY = 0f, endY = fadePx)
    }
    return this
        .graphicsLayer {
            compositingStrategy = if (active()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()
            if (active()) {
                val top = size.height - fadePx
                translate(top = top) {
                    drawRect(brush = fade, topLeft = Offset(0f, -top), size = size, blendMode = BlendMode.DstIn)
                }
            }
        }
}

/**
 * The layer behind the cover and title is solid but for its top [BannerFadeLength], where the
 * banner fades out.
 */
private val BannerFadeBlockHeight = 240.dp
private val BannerFadeLength = 130.dp

/**
 * Dark top-to-transparent gradient over the status bar, mirroring the Google Play Store detail page.
 * Keeps the system icons (and the back arrow) readable over a bright banner while the app bar is
 * transparent; [alpha] is driven to 0 as the opaque app bar scrolls in.
 */
@Composable
private fun StatusBarScrim(alpha: () -> Float, modifier: Modifier = Modifier) {
    val scrimHeight = bannerScrimHeight()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(scrimHeight)
            .graphicsLayer { this.alpha = alpha() }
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
    placeholderCoverKey: String?,
    coverShape: RoundedCornerShape,
    spatialSpec: FiniteAnimationSpec<Rect>,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onCoverClick: () -> Unit = {},
    onScoreClick: () -> Unit = {},
    factsKnown: Boolean
) {
    val joinsMove = animatedVisibilityScope.rememberJoinsMove()
    val context = LocalContext.current
    val coverData = details.cover.url() ?: details.coverUrl
    val coverImageRequest = remember(coverData, cacheKey, placeholderCoverKey) {
        ImageRequest.Builder(context)
            .data(coverData)
            .crossfade(true)
            // cacheKey carries a cover-URL token (TransitionKeys.coverVersion), so it matches the
            // source card's key for the shared-element morph yet changes when AniList swaps the
            // cover — busting the old bitmap instead of leaving it pinned under the media-id key.
            .placeholderMemoryCacheKey(placeholderCoverKey ?: cacheKey.toString())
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
                    // also uses sharedBounds for this key. Mixing the two APIs on one key made the
                    // cover mis-size mid-flight.
                    .coverFlight(coverKey, sharedTransitionScope, animatedVisibilityScope, coverShape, header = true, spec = spatialSpec),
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
                            if (joinsMove) {
                                Modifier.sharedBounds(
                                    sharedContentState = rememberCoverState(key = titleKey, header = true),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = { _, _ -> spatialSpec },
                                    resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds()
                                )
                            } else {
                                Modifier
                            }
                        )
                        .copyOnLongPress(displayTitle.orEmpty(), titleClipLabel, copiedTitleMessage)
                )
            }

            // Native title. It was previously reachable only by opening the Titles sheet, yet it
            // is how a lot of viewers recognise a series.
            val nativeTitle = remember(details.titleNative, displayTitle) {
                details.titleNative?.takeIf { it.isNotBlank() && it != displayTitle }
            }
            if (nativeTitle != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = nativeTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.copyOnLongPress(nativeTitle, titleClipLabel, copiedTitleMessage)
                )
            } else if (!factsKnown) {
                Spacer(modifier = Modifier.height(6.dp))
                PendingLine(width = 96.dp, style = MaterialTheme.typography.labelMedium)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Row 1: Format · Season Year · Duration
            if (factsKnown) {
                MetadataTags(details)
            } else {
                PendingLine(width = 140.dp, style = MaterialTheme.typography.labelMedium)
            }

            if (formattedScore == null && !factsKnown) {
                Spacer(modifier = Modifier.height(6.dp))
                PendingLine(width = 120.dp, style = MaterialTheme.typography.titleSmall)
            }
            if (formattedScore != null) {
                Spacer(modifier = Modifier.height(6.dp))
                // Row 2: the score, said in words. Popularity and favourites move to the Stats
                // tab and the Information grid, where they can carry a label instead of an icon
                // the viewer has to decode.
                ScoreLine(details = details, formattedScore = formattedScore, onClick = onScoreClick)
            }
        }
    }
}

@Composable
private fun MetadataTags(details: MediaDetails) {
    val parts = buildList {
        details.format?.formatAsTitle()?.let { add(it) }
        details.seasonYear?.let { year ->
            val season = details.season?.lowercase()?.replaceFirstChar { it.uppercase() }
            add(if (season != null) "$season $year" else year.toString())
        }
        details.duration?.let { add(stringResource(R.string.details_duration_minutes, it)) }
    }

    if (parts.isEmpty()) return

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        parts.forEachIndexed { index, part ->
            if (index > 0) MetadataSeparator()
            MetadataText(part)
        }
    }
}

/**
 * Score, worded. The old strip put three unlabelled numbers behind a star, a trend arrow and a
 * heart, which asked the viewer to work out which was which.
 */
@Composable
private fun ScoreLine(details: MediaDetails, formattedScore: String, onClick: () -> Unit) {
    val topRank = remember(details.rankings) {
        details.rankings.firstOrNull {
            it.allTime && it.type == com.anisync.android.domain.MediaRankingType.RATED
        }
    }

    Row(
        modifier = Modifier.clickable(
            onClickLabel = stringResource(R.string.a11y_score_info),
            role = Role.Button,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = Color(0xFFFFC107),
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = formattedScore,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        ScoreLabel(
            ranked = topRank?.let { stringResource(R.string.details_score_average_ranked, it.rank) },
            plain = stringResource(R.string.details_score_average),
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
    }
}

/**
 * The words after the score. The rank goes when the line runs out of room, on a narrow phone or at a
 * large font size, so the line never ends in an ellipsis before the info mark.
 */
@Composable
private fun ScoreLabel(ranked: String?, plain: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        modifier = modifier,
        content = {
            Text(text = ranked ?: plain, style = style, color = color, maxLines = 1, softWrap = false)
            Text(text = plain, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    ) { measurables, constraints ->
        val (full, short) = measurables
        val fits = full.maxIntrinsicWidth(constraints.maxHeight) <= constraints.maxWidth
        val placeable = (if (fits) full else short).measure(constraints.copy(minWidth = 0))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

@Composable
private fun MetadataText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MetadataSeparator() {
    Text(
        text = stringResource(R.string.separator_bullet),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun OptionalCenteredBox(
    centeredMaxWidth: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(sideInset: Dp) -> Unit
) {
    if (centeredMaxWidth == Dp.Unspecified) {
        Box(modifier = modifier) { content(0.dp) }
    } else {
        BoxWithConstraints(modifier = modifier) {
            val sideInset = ((maxWidth - centeredMaxWidth) / 2).coerceAtLeast(0.dp)
            content(sideInset)
        }
    }
}

// --- Search presets ---

/** A genre, tag or ranking searches titles of the same type as the one it was tapped on. */
private fun searchMediaType(type: com.anisync.android.type.MediaType?): String =
    if (type == com.anisync.android.type.MediaType.MANGA) "MANGA" else "ANIME"

/**
 * What AniList's site opens when a ranking card is clicked: titles ordered by the ranking's column,
 * within its season and year for a seasonal or yearly rank.
 */
internal fun MediaRanking.presetSearch(mediaType: com.anisync.android.type.MediaType?): PresetSearch = PresetSearch(
    mediaType = searchMediaType(mediaType),
    sort = when (type) {
        MediaRankingType.RATED -> SearchSortColumn.SCORE
        MediaRankingType.POPULAR -> SearchSortColumn.POPULARITY
    }.name,
    season = season.takeUnless { allTime },
    year = year.takeUnless { allTime } ?: 0
)
