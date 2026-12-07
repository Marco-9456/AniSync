package com.anisync.android.presentation.discover

import android.util.Log
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AppBarWithSearch
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarScrollBehavior
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.presentation.components.AppPullToRefreshBox
import com.anisync.android.presentation.components.EmbeddedFullScreenSearchBar
import com.anisync.android.presentation.components.HideKeyboardOnCollapse
import com.anisync.android.presentation.components.RecentSearches
import com.anisync.android.presentation.components.SearchBarAnchor
import com.anisync.android.presentation.components.searchBarAnchor
import com.anisync.android.presentation.components.rememberSearchFieldCollapse
import com.anisync.android.presentation.components.alert.rememberRateLimitedRefresh
import com.anisync.android.presentation.discover.components.AiringTimeline
import com.anisync.android.presentation.discover.components.BrowseChip
import com.anisync.android.presentation.discover.components.DiscoverAllHiddenState
import com.anisync.android.presentation.discover.components.DiscoverBrowseRail
import com.anisync.android.presentation.discover.components.DiscoverNoResultsState
import com.anisync.android.presentation.discover.components.DiscoverOfflineState
import com.anisync.android.presentation.discover.components.DiscoverOverflowMenu
import com.anisync.android.presentation.discover.components.DiscoverSectionHeader
import com.anisync.android.presentation.discover.components.DiscoverSpotlight
import com.anisync.android.presentation.discover.components.MediaMarkerRail
import com.anisync.android.presentation.discover.components.ReorderSectionsSheet
import com.anisync.android.presentation.discover.components.SectionErrorCard
import com.anisync.android.presentation.discover.components.SectionSkeletonRail
import com.anisync.android.presentation.discover.components.TrendingRankRail
import com.anisync.android.presentation.discover.components.titleRes
import com.anisync.android.presentation.discover.components.DiscoverShimmer
import com.anisync.android.presentation.discover.components.HorizontalMediaList
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.discover.components.RecentReviewsRow
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.util.LocalLibraryStatuses
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalMainNavBarInset
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.anisync.android.presentation.components.ScrollToTopOnRequest
import androidx.compose.foundation.layout.Row
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.domain.ResultCategory
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.components.WhatsNewDot
import com.anisync.android.presentation.components.rememberActiveWhatsNew
import com.anisync.android.presentation.discover.components.FilterId
import com.anisync.android.presentation.discover.components.SearchFilterChipBar
import com.anisync.android.presentation.discover.components.SearchFilterSheetHost
import com.anisync.android.presentation.discover.components.SearchResultActions
import com.anisync.android.presentation.discover.components.beforeEach
import com.anisync.android.presentation.discover.components.SearchResultsRail
import com.anisync.android.presentation.settings.components.InfoNotice

private const val TAG = "DiscoverScreen"


@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
    FlowPreview::class
)
@Composable
fun DiscoverScreen(
    // The expanded search is drawn by DiscoverListDetail, over both panes on expanded widths. The
    // feed keeps the collapsed bar it grows from.
    searchBarState: SearchBarState,
    textFieldState: TextFieldState,
    searchAnchor: SearchBarAnchor,
    shouldReturnToPreviousMediaDetailsOnBack: Boolean = false,
    // sourceSection = TransitionKeys.DISCOVER_* prefix of the section the tap came from; must
    // reach MediaDetails.sourceScreen so the return morph targets the exact card tapped (the
    // same media can sit in several Discover sections at once).
    onMediaClick: (mediaId: Int, sourceSection: String) -> Unit,
    onSectionSeeAllClick: (title: String, sectionType: String, mediaType: MediaType) -> Unit,
    onReviewClick: (Int) -> Unit = {},
    onRecentReviewsSeeAllClick: (MediaType) -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: DiscoverViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    DisposableEffect(Unit) {
        val startTime = System.currentTimeMillis()
        Log.d(TAG, "DiscoverScreen: Composition started")
        onDispose {
            Log.d(TAG, "DiscoverScreen: Disposed after ${System.currentTimeMillis() - startTime}ms")
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val titleLanguage by viewModel.titleLanguage.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val scrollBehavior = SearchBarDefaults.enterAlwaysSearchBarScrollBehavior()

    val currentMediaType = uiState.mediaType

    // Separate scroll state memory for Anime vs Manga tabs
    val mainListState =
        rememberSaveable(currentMediaType, saver = LazyListState.Saver) { LazyListState() }


    ScrollToTopOnRequest(uiState.scrollToTopRequest, mainListState)

    var shouldKeepTopBarOverlayForReturn by rememberSaveable { mutableStateOf(false) }
    var hasObservedDiscoverReEnter by rememberSaveable { mutableStateOf(false) }

    val navigateToMediaDetails: (Int, String) -> Unit = remember(onMediaClick) {
        { mediaId, sourceSection ->
            shouldKeepTopBarOverlayForReturn = true
            hasObservedDiscoverReEnter = false
            onMediaClick(mediaId, sourceSection)
        }
    }

    val isDiscoverEnteringFromBackStack by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.currentState == EnterExitState.PreEnter &&
                animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isDiscoverTargetingVisible by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isDiscoverFullyVisible by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.currentState == EnterExitState.Visible &&
                animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isSharedTransitionRunning by remember {
        derivedStateOf { sharedTransitionScope.isTransitionActive }
    }
    // Never while the search is open: the overlay layer would draw the bar over the results.
    val shouldRenderTopBarInOverlay by remember {
        derivedStateOf {
            shouldKeepTopBarOverlayForReturn &&
                isDiscoverTargetingVisible &&
                searchBarState.currentValue == SearchBarValue.Collapsed &&
                searchBarState.targetValue == SearchBarValue.Collapsed &&
                (
                    isDiscoverEnteringFromBackStack ||
                        (hasObservedDiscoverReEnter && isSharedTransitionRunning)
                    )
        }
    }
    val topBarOverlayAlpha by animatedVisibilityScope.transition.animateFloat(label = "DiscoverTopBarOverlayAlpha") { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }

    LaunchedEffect(shouldKeepTopBarOverlayForReturn, isDiscoverEnteringFromBackStack) {
        if (shouldKeepTopBarOverlayForReturn && isDiscoverEnteringFromBackStack) {
            hasObservedDiscoverReEnter = true
        }
    }

    LaunchedEffect(
        shouldKeepTopBarOverlayForReturn,
        hasObservedDiscoverReEnter,
        isDiscoverFullyVisible,
        isSharedTransitionRunning
    ) {
        if (
            shouldKeepTopBarOverlayForReturn &&
            hasObservedDiscoverReEnter &&
            isDiscoverFullyVisible &&
            !isSharedTransitionRunning
        ) {
            shouldKeepTopBarOverlayForReturn = false
            hasObservedDiscoverReEnter = false
        }
    }

    var showOverflow by remember { mutableStateOf(false) }
    var showReorderSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { viewModel.onAction(DiscoverAction.OnSearchQueryChange(it)) }
    }

    // External preset-filter search request (ranking cards, genre/tag chips on media
    // details): the viewmodel has already applied the filters; clear the query field
    // and open the overlay so the filtered results are what the user lands on.
    // The expand animation can be cancelled while the tab-switch transition is still
    // settling (the effect often fires on the destination's very first frame), so
    // keep nudging until the bar actually reports Expanded.
    // The request counter lives in the ViewModel and survives tab switches, while this
    // composition (and its LaunchedEffect) is recreated on every return to Discover —
    // so remember the last consumed request in saveable state, or the relaunched effect
    // would keep re-opening the overlay on every re-entry for as long as the ViewModel lives.
    val searchOverlayRequest = uiState.searchOverlayRequest
    var consumedSearchOverlayRequest by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(searchOverlayRequest) {
        if (searchOverlayRequest > consumedSearchOverlayRequest) {
            consumedSearchOverlayRequest = searchOverlayRequest
            textFieldState.clearText()
            var attempts = 0
            while (searchBarState.currentValue != SearchBarValue.Expanded && attempts < 10) {
                runCatching { searchBarState.animateToExpanded() }
                attempts++
                if (searchBarState.currentValue != SearchBarValue.Expanded) delay(100)
            }
        }
    }

    val onRefresh: () -> Unit =
        rememberRateLimitedRefresh { viewModel.onAction(DiscoverAction.Refresh) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            with(sharedTransitionScope) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = 1f,
                            renderInOverlay = { shouldRenderTopBarInOverlay }
                        )
                        .graphicsLayer {
                            alpha = if (shouldRenderTopBarInOverlay) topBarOverlayAlpha else 1f
                        },
                    color = MaterialTheme.colorScheme.background
                ) {
                    DiscoverTopBar(
                        scrollBehavior = scrollBehavior,
                        searchBarState = searchBarState,
                        searchAnchor = searchAnchor,
                        textFieldState = textFieldState,
                        mediaType = currentMediaType,
                        coroutineScope = coroutineScope,
                        overflowExpanded = showOverflow,
                        onSearch = { viewModel.onAction(DiscoverAction.OnSearch(textFieldState.text.toString())) },
                        onMediaTypeChange = { viewModel.onAction(DiscoverAction.OnMediaTypeChange(it)) },
                        onOverflowClick = { showOverflow = true },
                        onOverflowDismiss = { showOverflow = false },
                        onReorderSections = { showReorderSheet = true },
                        onOpenCalendar = onNavigateToCalendar,
                        onRefresh = onRefresh,
                        onOpenSettings = onNavigateToSettings,
                        onBrowseChip = { chip ->
                            if (chip == BrowseChip.SCHEDULE) onNavigateToCalendar()
                            else viewModel.onAction(DiscoverAction.OnBrowseChip(chip))
                        }
                    )
                }
            }
        }
    ) { paddingValues ->
        DiscoverContent(
            state = uiState,
            titleLanguage = titleLanguage,
            mainListState = mainListState,
            paddingValues = PaddingValues(top = paddingValues.calculateTopPadding()),
            onRefresh = onRefresh,
            onMediaClick = navigateToMediaDetails,
            onSectionSeeAllClick = onSectionSeeAllClick,
            onReviewClick = onReviewClick,
            onRecentReviewsSeeAllClick = onRecentReviewsSeeAllClick,
            onOpenCalendar = onNavigateToCalendar,
            onAddToPlanning = { viewModel.onAction(DiscoverAction.AddToPlanning(it)) },
            onRetrySection = { viewModel.onAction(DiscoverAction.RetrySection(it)) },
            onLoadMoreSection = { viewModel.onAction(DiscoverAction.LoadMoreSection(it)) },
            onReorderSections = { showReorderSheet = true },
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope
        )
    }

    ReorderSectionsSheet(
        visible = showReorderSheet,
        sections = remember(uiState.sectionOrder, uiState.hiddenSections, uiState.mediaType) {
            viewModel.sectionsForReorder()
        },
        hiddenSections = uiState.hiddenSections,
        onDismiss = { showReorderSheet = false },
        onReorder = { viewModel.onAction(DiscoverAction.ReorderSections(it)) },
        onVisibilityChanged = { section, visible ->
            viewModel.onAction(DiscoverAction.SetSectionVisible(section, visible))
        },
        onReset = { viewModel.onAction(DiscoverAction.ResetSectionOrder) }
    )
}

/**
 * The expanded search, kept open while a result is on screen so back returns to it. A result opens
 * over it the way any page opens over the screen it came from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoverSearch(
    viewModel: DiscoverViewModel,
    searchBarState: SearchBarState,
    textFieldState: TextFieldState,
    searchAnchor: SearchBarAnchor,
    navController: NavHostController,
    shouldReturnToPreviousMediaDetailsOnBack: Boolean = false,
    onMediaClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onStaffClick: (Int) -> Unit,
    onStudioClick: (Int) -> Unit,
    onUserClick: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val titleLanguage by viewModel.titleLanguage.collectAsStateWithLifecycle()
    val taxonomy by viewModel.taxonomy.collectAsStateWithLifecycle()
    val showAdultContent by viewModel.showAdultContent.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // Dropping focus first keeps the keyboard closed when the search comes back.
    val open: (() -> Unit) -> Unit = { navigate ->
        focusManager.clearFocus()
        navigate()
    }

    DiscoverSearchOverlay(
        state = uiState,
        searchBarState = searchBarState,
        searchAnchor = searchAnchor,
        textFieldState = textFieldState,
        titleLanguage = titleLanguage,
        taxonomy = taxonomy,
        showAdultContent = showAdultContent,
        coroutineScope = coroutineScope,
        navController = navController,
        shouldReturnToPreviousMediaDetailsOnBack = shouldReturnToPreviousMediaDetailsOnBack,
        onAction = viewModel::onAction,
        actions = SearchResultActions(
            onMedia = { id -> open { onMediaClick(id) } },
            onAddToList = { viewModel.onAction(DiscoverAction.AddToPlanning(it)) },
            onCharacter = { id -> open { onCharacterClick(id) } },
            onStaff = { id -> open { onStaffClick(id) } },
            onStudio = { id -> open { onStudioClick(id) } },
            onUser = { name -> open { onUserClick(name) } }
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverTopBar(
    scrollBehavior: SearchBarScrollBehavior?,
    searchBarState: SearchBarState,
    searchAnchor: SearchBarAnchor,
    textFieldState: TextFieldState,
    mediaType: MediaType,
    coroutineScope: CoroutineScope,
    overflowExpanded: Boolean,
    onSearch: () -> Unit,
    onMediaTypeChange: (MediaType) -> Unit,
    onOverflowClick: () -> Unit,
    onOverflowDismiss: () -> Unit,
    onReorderSections: () -> Unit,
    onOpenCalendar: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onBrowseChip: (BrowseChip) -> Unit
) {
    val inputModeManager = LocalInputModeManager.current
    Column(
        modifier = Modifier.statusBarsPadding()
    ) {
        // Keep the collapsed search field unfocusable in touch mode: M3 expands the bar
        // whenever the field gains focus, and old devices (API 26 / EMUI 8, issue #51)
        // spuriously re-focus it as the expanded search closes, popping the bar back open
        // (and again on tab switches while the stale focus lingers). Tap-to-open still
        // works via the press path, and the expanded field is a separate node, unaffected.
        // Keyboard-mode focus stays allowed, since expansion there is key-driven, not focus-driven.
        AppBarWithSearch(
            modifier = Modifier.focusProperties {
                canFocus = inputModeManager.inputMode == InputMode.Keyboard
            },
            scrollBehavior = scrollBehavior,
            state = searchBarState,
            inputField = {
                Box(
                    modifier = Modifier.searchBarAnchor(searchAnchor),
                    propagateMinConstraints = true
                ) {
                    SearchInputField(
                        searchBarState = searchBarState,
                        textFieldState = textFieldState,
                        mediaType = mediaType,
                        coroutineScope = coroutineScope,
                        onSearch = onSearch,
                        collapsedTrailing = {
                            Box {
                                IconButton(onClick = onOverflowClick) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = stringResource(R.string.more)
                                    )
                                }
                                DiscoverOverflowMenu(
                                    expanded = overflowExpanded,
                                    mediaType = mediaType,
                                    onDismiss = onOverflowDismiss,
                                    onReorderSections = onReorderSections,
                                    onOpenCalendar = onOpenCalendar,
                                    onRefresh = onRefresh,
                                    onOpenSettings = onOpenSettings
                                )
                            }
                        }
                    )
                }
            },
            colors = SearchBarDefaults.appBarWithSearchColors(
                appBarContainerColor = Color.Transparent,
                scrolledAppBarContainerColor = Color.Transparent
            )
        )

        // One 34dp rail carries the media-type switch and every browse entry point, in place of
        // the full-width segmented control that used to own a row on its own.
        DiscoverBrowseRail(
            mediaType = mediaType,
            onMediaTypeChange = onMediaTypeChange,
            onChipClick = onBrowseChip,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchInputField(
    searchBarState: SearchBarState,
    textFieldState: TextFieldState,
    mediaType: MediaType,
    coroutineScope: CoroutineScope,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    collapsedTrailing: (@Composable () -> Unit)? = null
) {
    val isExpanded = searchBarState.currentValue == SearchBarValue.Expanded
    val hasText by remember { derivedStateOf { textFieldState.text.isNotEmpty() } }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // The overlay searches characters, staff and users too, so the placeholder says so rather
    // than promising only titles. Studios are an anime-side entity, so the manga wording drops them.
    val placeholderTextRes by remember(mediaType) {
        derivedStateOf {
            if (mediaType == MediaType.ANIME) {
                R.string.discover_search_placeholder_anime
            } else {
                R.string.discover_search_placeholder_manga
            }
        }
    }

    SearchBarDefaults.InputField(
        // Without this the collapsed bar is sized by whatever it happens to contain, so Discover
        // (leading icon, longer placeholder) sat at the cap while Library sat under it and the two
        // screens showed visibly different bars. Both fill the width instead.
        modifier = if (isExpanded) modifier else modifier.fillMaxWidth(),
        searchBarState = searchBarState,
        textFieldState = textFieldState,
        onSearch = {
            onSearch()
            keyboardController?.hide()
        },
        // One line always: at a raised font scale the placeholder wrapped and took the whole
        // search bar with it, so the bar's height depended on the wording.
        placeholder = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(placeholderTextRes),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!isExpanded && WhatsNewItem.DISCOVER_SEARCH_FILTERS in rememberActiveWhatsNew()) {
                    WhatsNewDot()
                }
            }
        },
        leadingIcon = {
            if (isExpanded) {
                IconButton(onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    coroutineScope.launch { searchBarState.animateToCollapsed() }
                }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
            } else {
                Icon(Icons.Default.Search, contentDescription = null)
            }
        },
        trailingIcon = {
            if (isExpanded) {
                SearchTrailingIcons(
                    hasText = hasText,
                    onClearText = { textFieldState.edit { replace(0, length, "") } }
                )
            } else {
                collapsedTrailing?.invoke()
            }
        }
    )
}

@Composable
private fun SearchTrailingIcons(
    hasText: Boolean,
    onClearText: () -> Unit
) {
    if (hasText) {
        IconButton(onClick = onClearText) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.clear)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun DiscoverContent(
    state: DiscoverUiState,
    titleLanguage: com.anisync.android.data.TitleLanguage,
    mainListState: LazyListState,
    paddingValues: PaddingValues,
    onRefresh: () -> Unit,
    onMediaClick: (mediaId: Int, sourceSection: String) -> Unit,
    onSectionSeeAllClick: (title: String, sectionType: String, mediaType: MediaType) -> Unit,
    onReviewClick: (Int) -> Unit,
    onRecentReviewsSeeAllClick: (MediaType) -> Unit,
    onOpenCalendar: () -> Unit,
    onAddToPlanning: (Int) -> Unit,
    onRetrySection: (DiscoverSection) -> Unit,
    onLoadMoreSection: (DiscoverSection) -> Unit,
    onReorderSections: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    AppPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
    ) {
        LazyColumn(
            state = mainListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp + LocalMainNavBarInset.current)
        ) {
            if (state.feeds.isInitialLoad) {
                item(key = "shimmer", contentType = "shimmer") { DiscoverShimmer() }
                return@LazyColumn
            }
            // Two ways to end up with an empty feed, and they need different answers: every
            // request failed, or the viewer switched every rail off.
            if (state.sectionOrder.isEmpty()) {
                item(key = "all_hidden", contentType = "empty_state") {
                    DiscoverAllHiddenState(
                        onReorder = onReorderSections,
                        modifier = Modifier.fillParentMaxHeight()
                    )
                }
                return@LazyColumn
            }
            if (state.hasNothingToShow) {
                item(key = "offline", contentType = "empty_state") {
                    DiscoverOfflineState(
                        onRetry = onRefresh,
                        modifier = Modifier.fillParentMaxHeight()
                    )
                }
                return@LazyColumn
            }
            state.sectionOrder.forEach { section ->
                discoverSection(
                    section = section,
                    state = state,
                    titleLanguage = titleLanguage,
                    onMediaClick = onMediaClick,
                    onSectionSeeAllClick = onSectionSeeAllClick,
                    onReviewClick = onReviewClick,
                    onRecentReviewsSeeAllClick = onRecentReviewsSeeAllClick,
                    onOpenCalendar = onOpenCalendar,
                    onAddToPlanning = onAddToPlanning,
                    onRetrySection = onRetrySection,
                    onLoadMoreSection = onLoadMoreSection,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope
                )
            }
        }
    }
}

/**
 * One rail, header included.
 *
 * A rail that failed or came back empty emits nothing at all. That is the point of giving every
 * section its own [SectionFeed]: the screen used to be replaced wholesale by a single centred
 * error whenever any one of five requests failed.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
private fun LazyListScope.discoverSection(
    section: DiscoverSection,
    state: DiscoverUiState,
    titleLanguage: com.anisync.android.data.TitleLanguage,
    onMediaClick: (mediaId: Int, sourceSection: String) -> Unit,
    onSectionSeeAllClick: (title: String, sectionType: String, mediaType: MediaType) -> Unit,
    onReviewClick: (Int) -> Unit,
    onRecentReviewsSeeAllClick: (MediaType) -> Unit,
    onOpenCalendar: () -> Unit,
    onAddToPlanning: (Int) -> Unit,
    onRetrySection: (DiscoverSection) -> Unit,
    onLoadMoreSection: (DiscoverSection) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val feeds = state.feeds
    val mediaType = state.mediaType
    val hasContent = when (section) {
        DiscoverSection.TRENDING -> feeds.trending.items.isNotEmpty()
        DiscoverSection.AIRING_TODAY -> feeds.airingToday.items.isNotEmpty()
        DiscoverSection.RELEASING_NOW -> feeds.releasing.items.isNotEmpty()
        DiscoverSection.POPULAR -> feeds.popular.items.isNotEmpty()
        DiscoverSection.NOT_YET_RELEASED -> feeds.notYetReleased.items.isNotEmpty()
        DiscoverSection.NEWLY_ADDED -> feeds.newlyAdded.items.isNotEmpty()
        DiscoverSection.REVIEWS -> feeds.reviews.items.isNotEmpty()
    }
    // A rail that failed keeps its header and says so; one that is simply empty says nothing,
    // because an empty schedule is not a problem to report. A rail still waiting on a retry keeps
    // its place too, or tapping Retry would look like it had deleted the section.
    val feed = feeds.of(section)
    val failed = feed.hasFailed
    val reloading = feed.isLoading && !hasContent
    if (!hasContent && !failed && !reloading) return

    item(key = "${section.id}_header", contentType = "section_header") {
        val title = stringResource(section.titleRes())
        Spacer(Modifier.height(32.dp))
        DiscoverSectionHeader(
            title = title,
            actionLabel = if (section == DiscoverSection.AIRING_TODAY) {
                stringResource(R.string.discover_browse_schedule)
            } else {
                null
            },
            onActionClick = {
                when (section) {
                    DiscoverSection.AIRING_TODAY -> onOpenCalendar()
                    DiscoverSection.REVIEWS -> onRecentReviewsSeeAllClick(mediaType)
                    else -> onSectionSeeAllClick(title, section.gridSectionType(), mediaType)
                }
            }
        )
        Spacer(Modifier.height(12.dp))
    }

    if (failed) {
        item(key = "${section.id}_error", contentType = "section_error") {
            SectionErrorCard(onRetry = { onRetrySection(section) })
        }
        return
    }

    if (reloading) {
        item(key = "${section.id}_skeleton", contentType = "section_skeleton") {
            SectionSkeletonRail(cardWidth = section.skeletonCardWidth())
        }
        return
    }

    when (section) {
        DiscoverSection.TRENDING -> {
            val items = feeds.trending.items
            item(key = "trending_spotlight", contentType = "spotlight") {
                DiscoverSpotlight(
                    item = items.first(),
                    onClick = {
                        onMediaClick(items.first().mediaId, TransitionKeys.DISCOVER_SPOTLIGHT)
                    },
                    onAddClick = { onAddToPlanning(items.first().mediaId) },
                    titleLanguage = titleLanguage,
                    modifier = Modifier.padding(horizontal = 24.dp),
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope
                )
            }
            if (items.size > 1) {
                item(key = "trending_rank_rail", contentType = "rank_rail") {
                    Spacer(Modifier.height(12.dp))
                    TrendingRankRail(
                        items = items.drop(1),
                        startRank = 2,
                        titleLanguage = titleLanguage,
                        onItemClick = { onMediaClick(it, TransitionKeys.DISCOVER_TRENDING) },
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        hasNextPage = feeds.trending.hasNextPage,
                        isLoadingMore = feeds.trending.isLoadingMore,
                        onLoadMore = { onLoadMoreSection(DiscoverSection.TRENDING) }
                    )
                }
            }
        }

        DiscoverSection.AIRING_TODAY -> item(key = "airing_timeline", contentType = "timeline") {
            AiringTimeline(
                episodes = feeds.airingToday.items,
                titleLanguage = titleLanguage,
                onItemClick = { onMediaClick(it, TransitionKeys.DISCOVER_AIRING) },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope
            )
        }

        DiscoverSection.RELEASING_NOW -> item(key = "releasing_rail", contentType = "media_rail") {
            MediaMarkerRail(
                items = feeds.releasing.items,
                cardWidth = 132.dp,
                transitionPrefix = TransitionKeys.DISCOVER_RELEASING,
                titleLanguage = titleLanguage,
                onItemClick = { onMediaClick(it, TransitionKeys.DISCOVER_RELEASING) },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                hasNextPage = feeds.releasing.hasNextPage,
                isLoadingMore = feeds.releasing.isLoadingMore,
                onLoadMore = { onLoadMoreSection(DiscoverSection.RELEASING_NOW) }
            )
        }

        DiscoverSection.POPULAR -> item(key = "popular_rail", contentType = "media_list") {
            HorizontalMediaList(
                items = feeds.popular.items,
                onItemClick = { onMediaClick(it, TransitionKeys.DISCOVER_POPULAR) },
                titleLanguage = titleLanguage,
                transitionPrefix = TransitionKeys.DISCOVER_POPULAR,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                cardWidth = 148.dp,
                hasNextPage = feeds.popular.hasNextPage,
                isLoadingMore = feeds.popular.isLoadingMore,
                onLoadMore = { onLoadMoreSection(DiscoverSection.POPULAR) }
            )
        }

        DiscoverSection.NOT_YET_RELEASED -> item(
            key = "not_yet_released_rail",
            contentType = "media_rail"
        ) {
            val tba = stringResource(R.string.discover_tba_marker)
            val seasonLabels = seasonLabels()
            MediaMarkerRail(
                items = feeds.notYetReleased.items,
                cardWidth = 148.dp,
                transitionPrefix = TransitionKeys.DISCOVER_UPCOMING,
                titleLanguage = titleLanguage,
                onItemClick = { onMediaClick(it, TransitionKeys.DISCOVER_UPCOMING) },
                marker = { entry -> entry.releaseMarker(seasonLabels, tba) },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                hasNextPage = feeds.notYetReleased.hasNextPage,
                isLoadingMore = feeds.notYetReleased.isLoadingMore,
                onLoadMore = { onLoadMoreSection(DiscoverSection.NOT_YET_RELEASED) }
            )
        }

        DiscoverSection.NEWLY_ADDED -> item(key = "newly_added_rail", contentType = "media_rail") {
            MediaMarkerRail(
                items = feeds.newlyAdded.items,
                cardWidth = 148.dp,
                transitionPrefix = TransitionKeys.DISCOVER_NEWLY_ADDED,
                titleLanguage = titleLanguage,
                onItemClick = { onMediaClick(it, TransitionKeys.DISCOVER_NEWLY_ADDED) },
                marker = { entry -> entry.catalogueMarker() },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                hasNextPage = feeds.newlyAdded.hasNextPage,
                isLoadingMore = feeds.newlyAdded.isLoadingMore,
                onLoadMore = { onLoadMoreSection(DiscoverSection.NEWLY_ADDED) }
            )
        }

        DiscoverSection.REVIEWS -> item(key = "reviews_rail", contentType = "review_row") {
            RecentReviewsRow(
                reviews = feeds.reviews.items.take(10),
                onReviewClick = onReviewClick,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope
            )
        }
    }
}

/** The card width a rail's placeholder should reserve, so the layout does not jump on reload. */
private fun DiscoverSection.skeletonCardWidth(): Dp = when (this) {
    DiscoverSection.TRENDING -> 112.dp
    DiscoverSection.AIRING_TODAY, DiscoverSection.RELEASING_NOW -> 132.dp
    DiscoverSection.POPULAR -> 148.dp
    DiscoverSection.NOT_YET_RELEASED, DiscoverSection.NEWLY_ADDED -> 148.dp
    DiscoverSection.REVIEWS -> 310.dp
}

/** Which paginated grid a rail's See all opens. */
private fun DiscoverSection.gridSectionType(): String = when (this) {
    DiscoverSection.TRENDING -> "trending"
    DiscoverSection.POPULAR -> "latest"
    DiscoverSection.NOT_YET_RELEASED -> "not_yet_released"
    DiscoverSection.NEWLY_ADDED -> "newly_added"
    DiscoverSection.RELEASING_NOW -> "releasing"
    // Neither of these reaches the grid: the timeline opens the calendar and reviews have a
    // screen of their own.
    DiscoverSection.AIRING_TODAY, DiscoverSection.REVIEWS -> "trending"
}

@Composable
private fun seasonLabels(): Map<MediaSeason, String> = mapOf(
    MediaSeason.WINTER to stringResource(R.string.season_winter),
    MediaSeason.SPRING to stringResource(R.string.season_spring),
    MediaSeason.SUMMER to stringResource(R.string.season_summer),
    MediaSeason.FALL to stringResource(R.string.season_fall)
)

/**
 * "Spring 2026" when AniList gave the entry a season, TBA when it did not.
 *
 * Manga almost never carries a season, so on that tab this is TBA nearly every time, which is the
 * honest reading of a NOT_YET_RELEASED manga rather than a date the API never returned.
 */
private fun LibraryEntry.releaseMarker(seasonLabels: Map<MediaSeason, String>, tba: String): String {
    val season = season?.let { seasonLabels[it] } ?: return tba
    return seasonYear?.let { "$season $it" } ?: season
}

/**
 * Format, plus the length or the year. ID_DESC returns entries somebody catalogued today, so
 * `averageScore` is usually null on them and no star is drawn at all rather than an empty one.
 */
@Composable
private fun LibraryEntry.catalogueMarker(): String? {
    val format = format?.toLabel()
    val detail = totalChapters?.let { "$it ch" } ?: seasonYear?.toString()
    return listOfNotNull(format, detail).joinToString(" · ").ifEmpty { null }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverSearchOverlay(
    state: DiscoverUiState,
    searchBarState: SearchBarState,
    searchAnchor: SearchBarAnchor,
    textFieldState: TextFieldState,
    titleLanguage: com.anisync.android.data.TitleLanguage,
    taxonomy: SearchTaxonomy,
    showAdultContent: Boolean,
    coroutineScope: CoroutineScope,
    navController: NavHostController?,
    shouldReturnToPreviousMediaDetailsOnBack: Boolean = false,
    onAction: (DiscoverAction) -> Unit,
    actions: SearchResultActions
) {
    var openedFilter by remember { mutableStateOf<FilterId?>(null) }
    var draftFilters by remember { mutableStateOf(state.searchFilters) }
    var scrollFilterToBottom by remember { mutableStateOf(false) }
    var consumedGenreFilterRequest by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(state.openGenreFilterRequest) {
        if (state.openGenreFilterRequest > consumedGenreFilterRequest) {
            consumedGenreFilterRequest = state.openGenreFilterRequest
            onAction(DiscoverAction.LoadTaxonomy)
            draftFilters = state.searchFilters
            scrollFilterToBottom = true
            openedFilter = FilterId.ALL
        }
    }
    LaunchedEffect(searchBarState.currentValue) {
        onAction(
            DiscoverAction.OnSearchActiveChange(
                searchBarState.currentValue == androidx.compose.material3.SearchBarValue.Expanded
            )
        )
    }
    val category = state.activeCategory
    val focusManager = LocalFocusManager.current
    val fieldCollapse = rememberSearchFieldCollapse(searchBarState)
    // A spinner, an error or an empty result has nothing to scroll, so nothing else could bring
    // the field back.
    val hasResultList = state.hasSearchResults && !state.isSearching && state.searchError == null
    LaunchedEffect(fieldCollapse, hasResultList) {
        if (!hasResultList) fieldCollapse.expand()
    }

    EmbeddedFullScreenSearchBar(
        state = searchBarState,
        anchor = searchAnchor,
        collapseOnBack = !shouldReturnToPreviousMediaDetailsOnBack,
        inputField = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchInputField(
                    searchBarState = searchBarState,
                    textFieldState = textFieldState,
                    mediaType = state.mediaType,
                    coroutineScope = coroutineScope,
                    onSearch = { onAction(DiscoverAction.OnSearch(textFieldState.text.toString())) },
                    modifier = fieldCollapse.field.weight(1f)
                )
                if (category != ResultCategory.ALL) {
                    IconButton(
                        onClick = {
                            val next = if (state.viewMode == com.anisync.android.data.DiscoverViewMode.GRID)
                                com.anisync.android.data.DiscoverViewMode.LIST
                            else com.anisync.android.data.DiscoverViewMode.GRID
                            onAction(DiscoverAction.OnViewModeChange(next))
                        }
                    ) {
                        Icon(
                            imageVector = if (state.viewMode == com.anisync.android.data.DiscoverViewMode.GRID)
                                Icons.Outlined.ViewAgenda else Icons.Outlined.GridView,
                            contentDescription = if (state.viewMode == com.anisync.android.data.DiscoverViewMode.GRID)
                                "Ubah ke tampilan daftar" else "Ubah ke tampilan grid"
                        )
                    }
                }
                if (category.hasMediaFilters()) {
                    IconButton(
                        onClick = {
                            onAction(DiscoverAction.LoadTaxonomy)
                            draftFilters = state.searchFilters
                            scrollFilterToBottom = false
                            openedFilter = FilterId.ALL
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Filter pencarian"
                        )
                    }
                }
            }
        }
    ) {
        HideKeyboardOnCollapse(fieldCollapse)
        val topInset = WindowInsets.safeDrawing.getTop(LocalDensity.current)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(fieldCollapse.content(topInset, SearchBarDefaults.colors().containerColor))
        ) {
            // Characters, staff, users and studios are found by name alone, so the media
            // filters would have nothing to narrow there.
            if (category.hasMediaFilters()) {
                SearchFilterChipBar(
                    filters = state.searchFilters,
                    onFiltersChange = { onAction(DiscoverAction.UpdateFilters(it)) }
                )
            }
            if (WhatsNewItem.DISCOVER_SEARCH_FILTERS in rememberActiveWhatsNew()) {
                val whatsNewStore = LocalWhatsNew.current
                InfoNotice(
                    text = stringResource(R.string.whats_new_discover_filters),
                    onDismiss = { whatsNewStore.markSeen(WhatsNewItem.DISCOVER_SEARCH_FILTERS) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            SearchResultsContent(
                state = state,
                navController = navController,
                titleLanguage = titleLanguage,
                onAction = onAction,
                actions = actions,
                onRecentSearch = { query ->
                    textFieldState.setTextAndPlaceCursorAtEnd(query)
                    focusManager.clearFocus()
                    onAction(DiscoverAction.OnSearch(query))
                },
                resultsModifier = Modifier.nestedScroll(fieldCollapse.nestedScrollConnection)
            )
        }
    }

    // The filter sheets scope to the whole search overlay, which covers both panes on expanded
    // widths. Never anchor them to the feed pane hidden behind it.
    com.anisync.android.presentation.util.WindowModalSheetScope {
        SearchFilterSheetHost(
            openedFilter = openedFilter,
            scrollToBottomOnOpen = scrollFilterToBottom,
            filters = draftFilters,
            category = category,
            hasQuery = state.searchQuery.isNotBlank(),
            matchingTitles = state.matchingTitles,
            genres = taxonomy.genres,
            tags = taxonomy.tags,
            showAdultContent = showAdultContent,
            onFiltersChange = { draftFilters = it },
            onApply = {
                onAction(DiscoverAction.UpdateFilters(draftFilters))
                openedFilter = null
                scrollFilterToBottom = false
            },
            onDismiss = {
                openedFilter = null
                scrollFilterToBottom = false
            }
        )
    }
}

private fun ResultCategory.hasMediaFilters(): Boolean =
    this == ResultCategory.ANIME || this == ResultCategory.MANGA

@Composable
private fun SearchResultsContent(
    state: DiscoverUiState,
    navController: NavHostController?,
    titleLanguage: com.anisync.android.data.TitleLanguage,
    onAction: (DiscoverAction) -> Unit,
    actions: SearchResultActions,
    onRecentSearch: (String) -> Unit,
    resultsModifier: Modifier = Modifier
) {
    val category = state.activeCategory
    val isGrid = category != ResultCategory.ALL &&
        state.viewMode == com.anisync.android.data.DiscoverViewMode.GRID
    Column(modifier = Modifier.fillMaxSize()) {
        SearchResultsRail(
                // Keep a consistent breathing space between the search field and category tabs.
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                categories = state.railCategories,
                activeCategory = category,
                onCategoryChange = { onAction(DiscoverAction.OnCategoryChange(it)) }
            )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isSearching -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AppCircularProgressIndicator()
                }

                state.searchError != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.error_failed_to_load),
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = state.searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                !state.hasSearchResults -> when {
                    state.searchQuery.isNotEmpty() || state.searchFilters.hasActiveFilters ->
                        DiscoverNoResultsState(
                            hasFilters = state.searchFilters.hasNarrowingFilters,
                            onClearFilters = { onAction(DiscoverAction.ClearFilters) }
                        )

                    state.recentSearches.isNotEmpty() -> RecentSearches(
                        searches = state.recentSearches,
                        onSearch = onRecentSearch,
                        onRemove = { onAction(DiscoverAction.RemoveRecentSearch(it)) },
                        onClearAll = { onAction(DiscoverAction.ClearRecentSearches) }
                    )
                }

                // Expanded widths open a result in a detail pane beside the list, compact and
                // medium push it full screen.
                LocalAdaptiveInfo.current.supportsTwoPane && navController != null ->
                    TwoPaneListDetailScaffold(
                        selectionSaver = SearchTargetSaver,
                        gutterPadding = PaddingValues(16.dp),
                        listPane = { selected, onSelect ->
                            SearchResults(
                                state = state,
                                titleLanguage = titleLanguage,
                                isGrid = isGrid,
                                modifier = resultsModifier,
                                // Users open full screen, everything else in the pane.
                                actions = SearchResultActions(
                                    onMedia = { onSelect(SearchTarget.Media(it)) },
                                    onAddToList = actions.onAddToList,
                                    onCharacter = { onSelect(SearchTarget.Character(it)) },
                                    onStaff = { onSelect(SearchTarget.Staff(it)) },
                                    onStudio = { onSelect(SearchTarget.Studio(it)) },
                                    onUser = actions.onUser
                                ),
                                onAction = onAction,
                                selected = selected
                            )
                        },
                        detailPane = { target, onClose ->
                            SearchDetailPane(
                                target = target,
                                navController = navController,
                                onClose = onClose
                            )
                        }
                    )

                else -> SearchResults(
                    state = state,
                    titleLanguage = titleLanguage,
                    isGrid = isGrid,
                    actions = actions,
                    onAction = onAction,
                    modifier = resultsModifier
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    state: DiscoverUiState,
    titleLanguage: com.anisync.android.data.TitleLanguage,
    isGrid: Boolean,
    actions: SearchResultActions,
    onAction: (DiscoverAction) -> Unit,
    modifier: Modifier = Modifier,
    selected: SearchTarget? = null
) {
    val query = state.searchQuery
    com.anisync.android.presentation.discover.components.SearchResults(
        activeCategory = state.activeCategory,
        isGrid = isGrid,
        anime = state.searchAnime,
        manga = state.searchManga,
        grouped = state.groupedResults,
        paging = state.searchPaging,
        titleLanguage = titleLanguage,
        actions = actions.beforeEach { onAction(DiscoverAction.SaveRecentSearch(query)) },
        onShowAll = { onAction(DiscoverAction.OnCategoryChange(it)) },
        onLoadMore = { onAction(DiscoverAction.LoadMoreResults) },
        modifier = modifier,
        selected = selected
    )
}
