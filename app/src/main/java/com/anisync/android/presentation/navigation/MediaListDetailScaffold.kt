package com.anisync.android.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.PaneExpansionState
import androidx.compose.material3.adaptive.layout.PaneExpansionStateKey
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldScope
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.anisync.android.R
import com.anisync.android.presentation.activity.ActivityDetailScreen
import com.anisync.android.presentation.components.MediaArtworkThemeOverride
import com.anisync.android.presentation.components.ProfileColorThemeOverride
import com.anisync.android.presentation.details.CharacterDetailsScreen
import com.anisync.android.presentation.details.CharacterMediaGridScreen
import com.anisync.android.presentation.details.MediaDetailsScreen
import com.anisync.android.presentation.details.MediaRecommendationsGridScreen
import com.anisync.android.presentation.details.MediaRelationsGridScreen
import com.anisync.android.presentation.details.MediaThemesScreen
import com.anisync.android.presentation.details.StaffDetailsScreen
import com.anisync.android.presentation.details.StaffMediaGridScreen
import com.anisync.android.presentation.details.StaffProductionMediaGridScreen
import com.anisync.android.presentation.details.StudioDetailsScreen
import com.anisync.android.presentation.details.StudioMediaGridScreen
import com.anisync.android.presentation.forum.ThreadDetailScreen
import com.anisync.android.presentation.review.ReviewDetailScreen
import com.anisync.android.presentation.share.studio.ShareStudioSubject
import com.anisync.android.presentation.util.ContainerAdaptiveScope
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.LocalPaneIsRoot
import com.anisync.android.presentation.util.PaneSheetHost
import com.anisync.android.presentation.util.TwoPaneDefaults
import kotlinx.coroutines.launch
import kotlin.math.abs

// Shared-element source tag for detail screens hosted in a two-pane detail slot. No cross-pane
// morph partner exists under this tag, so pane-hosted details open cleanly in place.
internal const val LIST_DETAIL_PANE_SOURCE = "list_detail_pane"

private const val DEFAULT_LIST_FRACTION = 1f / 3f
private const val COLLAPSE_THRESHOLD = 0.04f

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal val COLLAPSED_PANE_ANCHOR = PaneExpansionAnchor.Proportion(0f)

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal val LIST_OPEN_ANCHORS = listOf(
    PaneExpansionAnchor.Proportion(1f / 3f),
    PaneExpansionAnchor.Proportion(0.5f),
    PaneExpansionAnchor.Proportion(2f / 3f),
)

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal val LIST_EXPANSION_ANCHORS = listOf(COLLAPSED_PANE_ANCHOR) + LIST_OPEN_ANCHORS

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun closestOpenAnchorIndex(fraction: Float, anchors: List<PaneExpansionAnchor.Proportion>): Int {
    var bestIndex = 0
    var bestDist = Float.MAX_VALUE
    anchors.forEachIndexed { index, anchor ->
        val dist = abs(anchor.proportion - fraction)
        if (dist < bestDist) {
            bestDist = dist
            bestIndex = index
        }
    }
    return bestIndex
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun nextOpenAnchor(
    current: PaneExpansionAnchor?,
    openAnchors: List<PaneExpansionAnchor.Proportion>,
): PaneExpansionAnchor.Proportion {
    val currentProportion = (current as? PaneExpansionAnchor.Proportion)?.proportion ?: return openAnchors.first()
    return openAnchors.firstOrNull { it.proportion > currentProportion + 0.01f } ?: openAnchors.first()
}

/**
 * Computes an M3 [PaneScaffoldDirective] from the current [LocalAdaptiveInfo], preserving foldable
 * vertical hinge bounds while matching AniSync's pane gap and requested partition limit.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun rememberAniSyncPaneDirective(maxHorizontalPartitions: Int = 2): PaneScaffoldDirective {
    val adaptive = LocalAdaptiveInfo.current
    val base = adaptive.windowAdaptiveInfo?.let { calculatePaneScaffoldDirective(it) }
        ?: PaneScaffoldDirective.Default
    return remember(base, maxHorizontalPartitions) {
        PaneScaffoldDirective(
            maxHorizontalPartitions = maxHorizontalPartitions,
            horizontalPartitionSpacerSize = TwoPaneDefaults.PaneGap,
            maxVerticalPartitions = base.maxVerticalPartitions,
            verticalPartitionSpacerSize = base.verticalPartitionSpacerSize,
            defaultPanePreferredWidth = base.defaultPanePreferredWidth,
            defaultPanePreferredHeight = base.defaultPanePreferredHeight,
            excludedBounds = base.excludedBounds,
            shouldAutoFocusCurrentDestination = false,
        )
    }
}

/**
 * Shared M3 Adaptive drag handle for [ListDetailPaneScaffold] panes: drag to snap across anchors,
 * tap to cycle open splits, and optionally long-press to collapse or expand the leading pane.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ThreePaneScaffoldScope.AdaptivePaneDragHandle(
    state: PaneExpansionState,
    openAnchors: List<PaneExpansionAnchor.Proportion>,
    savedFraction: () -> Float,
    allowCollapse: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val resizeLabel = stringResource(R.string.pane_resize_handle)
    val cycleLabel = stringResource(R.string.pane_resize_cycle)
    val toggleLabel = stringResource(R.string.pane_resize_toggle)
    val collapsed = state.currentAnchor == COLLAPSED_PANE_ANCHOR

    Box(
        modifier = Modifier
            .paneExpansionDraggable(
                state = state,
                minTouchTargetSize = LocalMinimumInteractiveComponentSize.current,
                interactionSource = interactionSource,
            )
            .width(TwoPaneDefaults.PaneGap)
            .fillMaxHeight()
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = cycleLabel,
                onLongClickLabel = if (allowCollapse) toggleLabel else null,
                onClick = {
                    val target = if (collapsed) {
                        openAnchors[closestOpenAnchorIndex(savedFraction(), openAnchors)]
                    } else {
                        nextOpenAnchor(state.currentAnchor, openAnchors)
                    }
                    scope.launch { state.animateTo(target) }
                },
                onLongClick = if (allowCollapse) {
                    {
                        val target = if (collapsed) {
                            openAnchors[closestOpenAnchorIndex(savedFraction(), openAnchors)]
                        } else {
                            COLLAPSED_PANE_ANCHOR
                        }
                        scope.launch { state.animateTo(target) }
                    }
                } else {
                    null
                },
            )
            .systemGestureExclusion(),
        contentAlignment = Alignment.Center,
    ) {
        VerticalDragHandle(
            interactionSource = interactionSource,
            modifier = Modifier.semantics { contentDescription = resizeLabel },
        )
    }
}

/**
 * Reusable Material 3 list-detail container built on official [ListDetailPaneScaffold],
 * [AnimatedPane], and [PaneExpansionState]. Keeps selection internally via [rememberSaveable].
 */
@Composable
fun <T : Any> TwoPaneListDetailScaffold(
    modifier: Modifier = Modifier,
    selectionSaver: Saver<T?, out Any> = autoSaver(),
    gutterPadding: PaddingValues = TwoPaneDefaults.GutterPadding,
    placeholderPane: (@Composable () -> Unit)? = null,
    listPane: @Composable (selected: T?, onItemClick: (T) -> Unit) -> Unit,
    detailPane: @Composable (selected: T, onClose: () -> Unit) -> Unit,
) {
    var selected by rememberSaveable(stateSaver = selectionSaver) { mutableStateOf<T?>(null) }
    TwoPaneListDetailScaffold(
        selected = selected,
        onSelectedChange = { selected = it },
        modifier = modifier,
        gutterPadding = gutterPadding,
        placeholderPane = placeholderPane,
        listPane = listPane,
        detailPane = detailPane,
    )
}

/**
 * Hoisted-selection overload of [TwoPaneListDetailScaffold] so callers can preserve the active
 * selection across window-size breakpoint transitions.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun <T : Any> TwoPaneListDetailScaffold(
    selected: T?,
    onSelectedChange: (T?) -> Unit,
    modifier: Modifier = Modifier,
    gutterPadding: PaddingValues = TwoPaneDefaults.GutterPadding,
    placeholderPane: (@Composable () -> Unit)? = null,
    listPane: @Composable (selected: T?, onItemClick: (T) -> Unit) -> Unit,
    detailPane: @Composable (selected: T, onClose: () -> Unit) -> Unit,
) {
    val appSettings = LocalAppSettings.current
    val directive = rememberAniSyncPaneDirective(maxHorizontalPartitions = 2)

    val hasDetail = selected != null
    val showPlaceholder = !hasDetail && placeholderPane != null
    val twoPane = hasDetail || showPlaceholder

    // Retain the last non-null item while AnimatedPane runs its exit transition so the closing
    // detail pane does not flash blank before leaving.
    var lastSelected by remember { mutableStateOf(selected) }
    if (selected != null) lastSelected = selected

    val scaffoldValue = ThreePaneScaffoldValue(
        primary = if (twoPane) PaneAdaptedValue.Expanded else PaneAdaptedValue.Hidden,
        secondary = PaneAdaptedValue.Expanded,
        tertiary = PaneAdaptedValue.Hidden,
    )

    val initialOpenIndex = remember(directive.excludedBounds) {
        if (directive.excludedBounds.isNotEmpty()) {
            -1
        } else {
            1 + closestOpenAnchorIndex(appSettings.paneListFraction.value, LIST_OPEN_ANCHORS)
        }
    }
    val paneExpansionState = rememberPaneExpansionState(
        key = PaneExpansionStateKey.Default,
        anchors = LIST_EXPANSION_ANCHORS,
        initialAnchoredIndex = initialOpenIndex,
        anchoringAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )

    LaunchedEffect(paneExpansionState) {
        snapshotFlow { paneExpansionState.currentAnchor }
            .collect { anchor ->
                val proportion = (anchor as? PaneExpansionAnchor.Proportion)?.proportion
                if (proportion != null && proportion > COLLAPSE_THRESHOLD) {
                    appSettings.setPaneListFraction(proportion)
                }
            }
    }

    fun restoreSplitIfCollapsed() {
        val saved = appSettings.paneListFraction.value
        val restored = if (saved > COLLAPSE_THRESHOLD) saved else DEFAULT_LIST_FRACTION
        if (paneExpansionState.currentAnchor == COLLAPSED_PANE_ANCHOR ||
            (directive.excludedBounds.isEmpty() && paneExpansionState.isUnspecified())
        ) {
            paneExpansionState.setFirstPaneProportion(restored)
        }
    }

    fun closeDetail() {
        restoreSplitIfCollapsed()
        onSelectedChange(null)
    }

    LaunchedEffect(twoPane, directive.excludedBounds) {
        if (twoPane) restoreSplitIfCollapsed()
    }

    BackHandler(enabled = hasDetail) { closeDetail() }

    val listCorner by animateDpAsState(
        targetValue = if (twoPane) 24.dp else 0.dp,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "ListPaneCorner",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (twoPane) {
                    Modifier
                        .background(TwoPaneDefaults.gutterColor)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(gutterPadding)
                } else {
                    Modifier
                }
            ),
    ) {
        ListDetailPaneScaffold(
            directive = directive,
            value = scaffoldValue,
            paneExpansionState = paneExpansionState,
            paneExpansionDragHandle = if (hasDetail) {
                { state ->
                    AdaptivePaneDragHandle(
                        state = state,
                        openAnchors = LIST_OPEN_ANCHORS,
                        savedFraction = { appSettings.paneListFraction.value },
                    )
                }
            } else {
                null
            },
            listPane = {
                AnimatedPane(modifier = Modifier.preferredWidth(360.dp)) {
                    val listSurfaceColor = if (twoPane) {
                        TwoPaneDefaults.paneColor
                    } else {
                        MaterialTheme.colorScheme.background
                    }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(listCorner.coerceAtLeast(0.dp)),
                        color = listSurfaceColor,
                    ) {
                        PaneSheetHost {
                            // List panes never participate in the outer NavHost's shared-element
                            // morph overlay.
                            CompositionLocalProvider(
                                LocalNavSharedScope provides null,
                                LocalNavAnimatedScope provides null,
                            ) {
                                listPane(selected) { item -> onSelectedChange(item) }
                            }
                        }
                    }
                }
            },
            detailPane = {
                AnimatedPane {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = TwoPaneDefaults.PaneShape,
                        color = TwoPaneDefaults.paneColor,
                    ) {
                        val activeDetail = selected ?: lastSelected
                        if (hasDetail && activeDetail != null) {
                            PaneSheetHost {
                                ContainerAdaptiveScope {
                                    detailPane(activeDetail) { closeDetail() }
                                }
                            }
                        } else if (showPlaceholder) {
                            placeholderPane()
                        } else if (activeDetail != null) {
                            PaneSheetHost {
                                ContainerAdaptiveScope {
                                    detailPane(activeDetail) { closeDetail() }
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}

/**
 * Media specialization of [TwoPaneListDetailScaffold]: hosts [MediaDetailsScreen] inside
 * [PaneDetailHost] with full in-pane drilling for media, cast, staff, studios, reviews, and threads.
 */
@Composable
fun MediaListDetailScaffold(
    navController: NavHostController,
    listIcon: ImageVector,
    @StringRes listLabel: Int,
    modifier: Modifier = Modifier,
    selectedMediaId: Int? = null,
    onSelectedMediaIdChange: ((Int?) -> Unit)? = null,
    gutterPadding: PaddingValues = TwoPaneDefaults.GutterPadding,
    placeholderPane: (@Composable () -> Unit)? = null,
    listPane: @Composable (selectedMediaId: Int?, onMediaClick: (Int) -> Unit) -> Unit,
) {
    if (onSelectedMediaIdChange != null) {
        TwoPaneListDetailScaffold(
            selected = selectedMediaId,
            onSelectedChange = onSelectedMediaIdChange,
            modifier = modifier,
            gutterPadding = gutterPadding,
            placeholderPane = placeholderPane,
            listPane = listPane,
            detailPane = { id, onClose ->
                PaneDetailHost(
                    startRoute = MediaDetails(id, LIST_DETAIL_PANE_SOURCE),
                    navController = navController,
                    onClose = onClose,
                    listIcon = listIcon,
                    listLabel = listLabel,
                )
            },
        )
    } else {
        TwoPaneListDetailScaffold(
            modifier = modifier,
            gutterPadding = gutterPadding,
            placeholderPane = placeholderPane,
            listPane = listPane,
            detailPane = { id, onClose ->
                PaneDetailHost(
                    startRoute = MediaDetails(id, LIST_DETAIL_PANE_SOURCE),
                    navController = navController,
                    onClose = onClose,
                    listIcon = listIcon,
                    listLabel = listLabel,
                )
            },
        )
    }
}

/**
 * Hosts a detail [startRoute] inside a multi-pane detail slot as a self-contained nested [NavHost].
 * Drilling within the pane uses directional slide transitions, while switching the selected root
 * item from the list pane uses a Material 3 fade-through without a directional push.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun PaneDetailHost(
    startRoute: Any,
    navController: NavHostController,
    onClose: () -> Unit,
    listIcon: ImageVector,
    @StringRes listLabel: Int,
    extraGraph: NavGraphBuilder.(
        paneNav: NavHostController,
        sharedScope: SharedTransitionScope,
        transitions: AppTransitions,
    ) -> Unit = { _, _, _ -> },
) {
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        val paneNav = rememberNavController()
        val currentOnClose by rememberUpdatedState(onClose)
        val listRow = remember(listIcon, listLabel) {
            TrailListRow(listIcon, listLabel) { currentOnClose() }
        }
        val backTrailHost = rememberBackTrailHost(paneNav, listRow)

        val currentPaneEntry by paneNav.currentBackStackEntryAsState()
        val paneIsRoot = currentPaneEntry == null || paneNav.previousBackStackEntry == null

        BackHandler(enabled = true) {
            if (!paneNav.popBackStack()) currentOnClose()
        }

        DisposableEffect(paneNav) {
            val listener = NavController.OnDestinationChangedListener { _, _, _ -> Morphs.clear() }
            paneNav.addOnDestinationChangedListener(listener)
            onDispose { paneNav.removeOnDestinationChangedListener(listener) }
        }

        var isFirstSelection by remember { mutableStateOf(true) }
        LaunchedEffect(startRoute) {
            if (isFirstSelection) {
                isFirstSelection = false
            } else {
                paneNav.navigate(startRoute) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }

        val motionScheme = MaterialTheme.motionScheme
        val transitions = remember(motionScheme, paneNav) {
            AppTransitions(motionScheme, currentEntryId = { paneNav.currentBackStackEntry?.id })
        }

        CompositionLocalProvider(
            LocalPaneIsRoot provides paneIsRoot,
            LocalBackTrailHost provides backTrailHost,
            LocalNavSharedScope provides null,
            LocalNavAnimatedScope provides null,
        ) {
            NavHost(
                navController = paneNav,
                startDestination = remember { startRoute },
                enterTransition = {
                    with(transitions) {
                        if (paneNav.previousBackStackEntry == null) peerEnter() else enter()
                    }
                },
                exitTransition = {
                    with(transitions) {
                        if (paneNav.previousBackStackEntry == null) peerExit() else exit()
                    }
                },
                popEnterTransition = { with(transitions) { popEnter() } },
                popExitTransition = { with(transitions) { popExit() } },
            ) {
                mediaPaneGraph(
                    paneNav = paneNav,
                    navController = navController,
                    sharedScope = this@SharedTransitionLayout,
                    transitions = transitions,
                    onClose = { currentOnClose() },
                )
                socialPaneGraph(
                    paneNav = paneNav,
                    navController = navController,
                    sharedScope = this@SharedTransitionLayout,
                    transitions = transitions,
                    onClose = { currentOnClose() },
                )
                extraGraph(paneNav, this@SharedTransitionLayout, transitions)
            }
        }
    }
}

/**
 * Shared media, character, staff, studio, and grid destinations for [PaneDetailHost].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun NavGraphBuilder.mediaPaneGraph(
    paneNav: NavHostController,
    navController: NavHostController,
    sharedScope: SharedTransitionScope,
    transitions: AppTransitions,
    onClose: () -> Unit,
) {
    paneComposable<MediaDetails>(transitions) { backStackEntry ->
        val route: MediaDetails = backStackEntry.toRoute()
        MediaDetailsScreen(
            mediaId = route.mediaId,
            sourceScreen = route.sourceScreen,
            onBackClick = { if (!paneNav.popBackStack()) onClose() },
            onRelationClick = { relId -> paneNav.navigate(MediaDetails(relId, LIST_DETAIL_PANE_SOURCE)) },
            onRecommendationClick = { recId -> paneNav.navigate(MediaDetails(recId, LIST_DETAIL_PANE_SOURCE)) },
            onCharacterClick = { paneNav.navigate(CharacterDetails(it)) },
            onStaffClick = { paneNav.navigate(StaffDetails(it)) },
            onStudioClick = { paneNav.navigate(StudioDetails(it)) },
            onRelatedSeeAllClick = { mId, t, color -> paneNav.navigate(MediaRelationsGrid(mId, t, color)) },
            onRecommendationsSeeAllClick = { mId, t, color ->
                paneNav.navigate(MediaRecommendationsGrid(mId, t, color))
            },
            onThemesSeeAllClick = { mId, t, episodes, cover, color ->
                paneNav.navigate(MediaThemes(mId, t, episodes, cover, color))
            },
            onWriteReviewClick = { mId, t, color -> navController.navigate(WriteReview(mId, t, color)) },
            onReviewClick = { rId, color ->
                paneNav.navigate(ReviewDetail(rId, sourceScreen = LIST_DETAIL_PANE_SOURCE, coverColor = color))
            },
            onDiscussionClick = { tId, tt, color ->
                paneNav.navigate(ForumThreadDetail(tId, tt, coverColor = color))
            },
            onViewAllDiscussions = { mId, t, color ->
                navController.navigate(ForumMediaThreads(mId, t, color))
            },
            onStartDiscussion = { mId, t, cover, color ->
                navController.navigate(CreateThread(mId, t, cover.orEmpty(), color))
            },
            onUserClick = { navController.navigateSafely(UserProfile(it)) },
            onShareCard = { id, color ->
                navController.navigate(ShareStudio(ShareStudioSubject.MEDIA.name, id, coverColor = color))
            },
            onOpenSearch = { navController.navigateSafely(it) },
            onTrailLabel = backStackEntry::recordTrailLabel,
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<CharacterDetails>(transitions) { backStackEntry ->
        val route: CharacterDetails = backStackEntry.toRoute()
        CharacterDetailsScreen(
            characterId = route.characterId,
            onBackClick = { if (!paneNav.popBackStack()) onClose() },
            onShareCard = { id -> navController.navigate(ShareStudio(ShareStudioSubject.CHARACTER.name, id)) },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            onStaffClick = { paneNav.navigate(StaffDetails(it)) },
            onTrailLabel = backStackEntry::recordTrailLabel,
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<StaffDetails>(transitions) { backStackEntry ->
        val route: StaffDetails = backStackEntry.toRoute()
        StaffDetailsScreen(
            staffId = route.staffId,
            onBackClick = { if (!paneNav.popBackStack()) onClose() },
            onShareCard = { id -> navController.navigate(ShareStudio(ShareStudioSubject.STAFF.name, id)) },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            onCharacterClick = { paneNav.navigate(CharacterDetails(it)) },
            onTrailLabel = backStackEntry::recordTrailLabel,
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<StudioDetails>(transitions) { backStackEntry ->
        val route: StudioDetails = backStackEntry.toRoute()
        StudioDetailsScreen(
            studioId = route.studioId,
            onBackClick = { if (!paneNav.popBackStack()) onClose() },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            onTrailLabel = backStackEntry::recordTrailLabel,
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<MediaThemes>(transitions) { backStackEntry ->
        val route: MediaThemes = backStackEntry.toRoute()
        MediaArtworkThemeOverride(route.coverColor) {
            MediaThemesScreen(
                mediaTitle = route.mediaTitle,
                totalEpisodes = route.totalEpisodes,
                coverUrl = route.coverUrl,
                onBackClick = { if (!paneNav.popBackStack()) onClose() },
                forceSinglePane = true,
            )
        }
    }

    paneComposable<MediaRelationsGrid>(transitions) { backStackEntry ->
        val route: MediaRelationsGrid = backStackEntry.toRoute()
        MediaArtworkThemeOverride(route.coverColor) {
            MediaRelationsGridScreen(
                mediaId = route.mediaId,
                mediaTitle = route.mediaTitle,
                onBackClick = { paneNav.popBackStack() },
                onRelationClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
                sharedTransitionScope = sharedScope,
                animatedVisibilityScope = this,
            )
        }
    }

    paneComposable<MediaRecommendationsGrid>(transitions) { backStackEntry ->
        val route: MediaRecommendationsGrid = backStackEntry.toRoute()
        MediaArtworkThemeOverride(route.coverColor) {
            MediaRecommendationsGridScreen(
                mediaId = route.mediaId,
                mediaTitle = route.mediaTitle,
                onBackClick = { paneNav.popBackStack() },
                onRecommendationClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
                sharedTransitionScope = sharedScope,
                animatedVisibilityScope = this,
            )
        }
    }

    paneComposable<CharacterMediaGrid>(transitions) { backStackEntry ->
        val route: CharacterMediaGrid = backStackEntry.toRoute()
        CharacterMediaGridScreen(
            characterId = route.characterId,
            characterName = route.characterName,
            onBackClick = { paneNav.popBackStack() },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<StaffMediaGrid>(transitions) { backStackEntry ->
        val route: StaffMediaGrid = backStackEntry.toRoute()
        StaffMediaGridScreen(
            staffId = route.staffId,
            staffName = route.staffName,
            onBackClick = { paneNav.popBackStack() },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            onCharacterClick = { paneNav.navigate(CharacterDetails(it)) },
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<StaffProductionMediaGrid>(transitions) { backStackEntry ->
        val route: StaffProductionMediaGrid = backStackEntry.toRoute()
        StaffProductionMediaGridScreen(
            staffId = route.staffId,
            staffName = route.staffName,
            onBackClick = { paneNav.popBackStack() },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }

    paneComposable<StudioMediaGrid>(transitions) { backStackEntry ->
        val route: StudioMediaGrid = backStackEntry.toRoute()
        StudioMediaGridScreen(
            studioId = route.studioId,
            studioName = route.studioName,
            onBackClick = { paneNav.popBackStack() },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }
}

/**
 * Shared activity, forum thread, and review destinations for [PaneDetailHost].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun NavGraphBuilder.socialPaneGraph(
    paneNav: NavHostController,
    navController: NavHostController,
    sharedScope: SharedTransitionScope,
    transitions: AppTransitions,
    onClose: () -> Unit,
) {
    paneComposable<ActivityDetail>(transitions) { backStackEntry ->
        val route: ActivityDetail = backStackEntry.toRoute()
        ProfileColorThemeOverride(route.profileColor) {
            ActivityDetailScreen(
                activityId = route.activityId,
                targetReplyId = route.targetReplyId.takeIf { it != 0 },
                onBackClick = { if (!paneNav.popBackStack()) onClose() },
                onUserClick = { navController.navigateSafely(UserProfile(it)) },
                onEditActivity = { navController.navigate(EditActivity(it, profileColor = route.profileColor)) },
            )
        }
    }

    paneComposable<ForumThreadDetail>(transitions) { backStackEntry ->
        val route: ForumThreadDetail = backStackEntry.toRoute()
        MediaArtworkThemeOverride(route.coverColor) {
            ProfileColorThemeOverride(route.profileColor) {
                ThreadDetailScreen(
                    threadId = route.threadId,
                    threadTitle = route.threadTitle,
                    targetCommentId = route.commentId.takeIf { it != 0 },
                    onBackClick = { if (!paneNav.popBackStack()) onClose() },
                    onUserClick = { navController.navigateSafely(UserProfile(it)) },
                    onEditThread = {
                        navController.navigate(EditThreadBody(it, route.coverColor, route.profileColor))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    capContentWidth = false,
                )
            }
        }
    }

    paneComposable<ReviewDetail>(transitions) { backStackEntry ->
        val route: ReviewDetail = backStackEntry.toRoute()
        ReviewDetailScreen(
            reviewId = route.reviewId,
            sourceScreen = route.sourceScreen,
            coverColor = route.coverColor,
            onBackClick = { if (!paneNav.popBackStack()) onClose() },
            onUserClick = { navController.navigateSafely(UserProfile(it)) },
            onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
            onShareCard = { id, color ->
                navController.navigate(ShareStudio(ShareStudioSubject.REVIEW.name, id, coverColor = color))
            },
            sharedTransitionScope = sharedScope,
            animatedVisibilityScope = this,
        )
    }
}

/**
 * Empty state shown in a two-pane detail slot before any item is selected.
 */
@Composable
fun DetailPanePlaceholder(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A pane destination, which takes no more touches once the pane has moved past it. */
internal inline fun <reified T : Any> NavGraphBuilder.paneComposable(
    transitions: AppTransitions,
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        Box(Modifier.fillMaxSize().ignoresTouchesOncePassed(entry.id, transitions)) {
            CompositionLocalProvider(
                LocalNavEntryId provides entry.id,
                LocalAppTransitions provides transitions,
            ) {
                content(entry)
            }
        }
    }
}
