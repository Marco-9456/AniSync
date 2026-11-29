package com.anisync.android.presentation.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AppBarWithSearch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryPriority
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.presentation.components.AppPullToRefreshBox
import com.anisync.android.presentation.components.EmbeddedFullScreenSearchBar
import com.anisync.android.presentation.components.ErrorState
import com.anisync.android.presentation.components.ExpandSearchOnRequest
import com.anisync.android.presentation.components.HideKeyboardOnCollapse
import com.anisync.android.presentation.components.IconTooltip
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.components.PrepareArtworkPalette
import com.anisync.android.presentation.components.ScrollToTopOnRequest
import com.anisync.android.presentation.components.SearchBarAnchor
import com.anisync.android.presentation.components.SearchPageColor
import com.anisync.android.presentation.components.WhatsNewDot
import com.anisync.android.presentation.components.alert.rememberRateLimitedRefresh
import com.anisync.android.presentation.components.coveredBySearch
import com.anisync.android.presentation.components.rememberActiveWhatsNew
import com.anisync.android.presentation.components.rememberAppSearchBarState
import com.anisync.android.presentation.components.rememberSearchFieldCollapse
import com.anisync.android.presentation.components.result.ResultGroupHeader
import com.anisync.android.presentation.components.searchBarAnchor
import com.anisync.android.presentation.details.offerAsHandoff
import com.anisync.android.presentation.discover.components.DiscoverNoResultsState
import com.anisync.android.presentation.library.components.BulkAddToListSheet
import com.anisync.android.presentation.library.components.BulkPrioritySheet
import com.anisync.android.presentation.library.components.BulkProgressDialog
import com.anisync.android.presentation.library.components.BulkScoreSheet
import com.anisync.android.presentation.library.components.BulkStatusSheet
import com.anisync.android.presentation.library.components.EditLibraryEntrySheet
import com.anisync.android.presentation.library.components.LibraryBulkActionBar
import com.anisync.android.presentation.library.components.LibraryBulkMoreMenu
import com.anisync.android.presentation.library.components.LibraryEmptyState
import com.anisync.android.presentation.library.components.LibraryFilterChipBar
import com.anisync.android.presentation.library.components.LibraryFilterId
import com.anisync.android.presentation.library.components.LibraryFilterSheetHost
import com.anisync.android.presentation.library.components.LibraryOverflowMenu
import com.anisync.android.presentation.library.components.LibraryPosterCard
import com.anisync.android.presentation.library.components.LibraryQueueRow
import com.anisync.android.presentation.library.components.LibraryRail
import com.anisync.android.presentation.library.components.LibrarySelectionTopBar
import com.anisync.android.presentation.library.components.LibrarySortSheet
import com.anisync.android.presentation.library.components.LibraryViewOptionsSheet
import com.anisync.android.presentation.library.components.ListManagementSheet
import com.anisync.android.presentation.library.components.ScoreOnCompleteSheet
import com.anisync.android.presentation.library.components.SkeletonGrid
import com.anisync.android.presentation.library.components.SkeletonList
import com.anisync.android.presentation.library.components.SortIcon
import com.anisync.android.presentation.library.components.airedCount
import com.anisync.android.presentation.navigation.coverViewport
import com.anisync.android.presentation.recap.RecapBanner
import com.anisync.android.presentation.recap.RecapEntry
import com.anisync.android.presentation.settings.components.InfoNotice
import com.anisync.android.presentation.util.LIBRARY_ALL_TAB_ID
import com.anisync.android.presentation.util.LIBRARY_FAVORITES_TAB_ID
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.LocalGridColumnCount
import com.anisync.android.presentation.util.LocalGridColumnsAuto
import com.anisync.android.presentation.util.LocalMainNavBarInset
import com.anisync.android.presentation.util.SearchShortcutTarget
import com.anisync.android.presentation.util.posterGridColumns
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaType
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

sealed class LibraryTab {
    /** Browse-all tab showing every status list merged (#91). Lives in the tab order like the rest. */
    object All : LibraryTab()
    data class Standard(val status: LibraryStatus) : LibraryTab()
    object Favorites : LibraryTab()
    data class Custom(val name: String) : LibraryTab()

    /** Canonical identifier matching the format used in tabOrder / AppSettings. */
    fun toId(): String = when (this) {
        is All -> LIBRARY_ALL_TAB_ID
        is Standard -> "status:${status.name}"
        is Favorites -> LIBRARY_FAVORITES_TAB_ID
        is Custom -> name
    }

    @Composable
    fun getLabel(mediaType: MediaType): String {
        return when (this) {
            is All -> stringResource(R.string.all)
            is Standard -> status.toLabel(mediaType)
            is Favorites -> "Favorites"
            is Custom -> name
        }
    }

    /**
     * Favorites come from the profile rather than the media list, so those rows carry no list entry
     * id and no bulk mutation can address them.
     */
    val supportsSelection: Boolean get() = this !is Favorites

    companion object {
        /** The tab an id from the tab order names, or null for a list that no longer exists. */
        fun fromId(id: String, customListNames: Collection<String>): LibraryTab? = when {
            id == LIBRARY_ALL_TAB_ID -> All
            id == LIBRARY_FAVORITES_TAB_ID -> Favorites
            id.startsWith("status:") -> {
                val statusName = id.removePrefix("status:")
                LibraryStatus.entries.find { it.name == statusName }?.let { Standard(it) }
            }
            else -> if (id in customListNames) Custom(id) else null
        }
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalSharedTransitionApi::class,
    kotlinx.coroutines.FlowPreview::class
)
@Composable
fun LibraryScreen(
    onMediaClick: (Int) -> Unit,
    onSearchResultClick: (Int) -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onBrowseDiscover: () -> Unit,
    onOpenRecap: (String) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ReportDrawnWhen { !uiState.isLoading }
    val mediaType = uiState.mediaType
    val sortOption = uiState.sortOption
    val isAscending = uiState.isAscending
    val titleLanguage = uiState.titleLanguage

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    var openedFilter by remember { mutableStateOf<LibraryFilterId?>(null) }
    var showOverflow by rememberSaveable { mutableStateOf(false) }
    var showViewOptions by rememberSaveable { mutableStateOf(false) }
    var showListManagement by remember { mutableStateOf(false) }
    var showBulkStatus by rememberSaveable { mutableStateOf(false) }
    var showBulkScore by rememberSaveable { mutableStateOf(false) }
    var showBulkAddToList by rememberSaveable { mutableStateOf(false) }
    var showBulkPriority by rememberSaveable { mutableStateOf(false) }

    val tabs = remember(uiState.tabOrder, uiState.hiddenListNames, uiState.customListNames) {
        uiState.tabOrder.mapNotNull { id ->
            if (id in uiState.hiddenListNames) null else LibraryTab.fromId(id, uiState.customListNames)
        }
    }

    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val currentTab = tabs.getOrNull(pagerState.currentPage)
    val currentTabId = currentTab?.toId() ?: LIBRARY_ALL_TAB_ID

    // The restored tab lands before the pager measures again. Applied a frame later, a switch from
    // anime to manga drew the new lists at the old page for a frame, showing the wrong list.
    val initialTabIndex = uiState.initialTabId?.let { id -> tabs.indexOfFirst { it.toId() == id } } ?: -1
    SideEffect {
        if (initialTabIndex >= 0 && initialTabIndex != pagerState.currentPage) {
            pagerState.requestScrollToPage(initialTabIndex)
        }
    }
    LaunchedEffect(uiState.initialTabId, tabs) {
        if (uiState.initialTabId == null || tabs.isEmpty()) return@LaunchedEffect
        viewModel.onAction(LibraryAction.ConsumeInitialTab)
    }

    LaunchedEffect(pagerState, tabs) {
        snapshotFlow { pagerState.currentPage }
            .collect { page ->
                if (page < tabs.size) {
                    viewModel.onAction(LibraryAction.OnTabSelected(tabs[page].toId()))
                }
            }
    }

    val searchBarState = rememberAppSearchBarState()
    val searchAnchor = remember { SearchBarAnchor() }
    val textFieldState = rememberTextFieldState()
    val coroutineScope = rememberCoroutineScope()
    SearchShortcutTarget { coroutineScope.launch { searchBarState.animateToExpanded() } }
    val scrollBehavior = SearchBarDefaults.enterAlwaysSearchBarScrollBehavior()
    val inputModeManager = LocalInputModeManager.current

    val isSearchQueryEmpty by remember { derivedStateOf { textFieldState.text.isEmpty() } }

    val handleIncrement = remember(viewModel) {
        { mediaId: Int -> viewModel.onAction(LibraryAction.IncrementProgress(mediaId)) }
    }
    val handleEdit = remember(viewModel) {
        { entry: LibraryEntry -> viewModel.onAction(LibraryAction.EditEntry(entry)) }
    }

    LaunchedEffect(Unit) { viewModel.onAction(LibraryAction.OnScreenVisible) }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .debounce(300.milliseconds)
            .collect { viewModel.onAction(LibraryAction.OnSearchQueryChange(it)) }
    }

    // Seeded once per opening. Back from a result brings the search back open, and seeding it again
    // there would drop the category the user had picked.
    var searchSeeded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(searchBarState.currentValue) {
        val expanded = searchBarState.currentValue == SearchBarValue.Expanded
        if (expanded && !searchSeeded) {
            viewModel.onAction(LibraryAction.OnSearchOpened(currentTabId))
        }
        searchSeeded = expanded
    }

    ExpandSearchOnRequest(uiState.searchOverlayRequest, searchBarState)

    // Back leaves the selection before it leaves the screen.
    BackHandler(enabled = uiState.isSelectionMode) {
        viewModel.onAction(LibraryAction.ClearSelection)
    }

    var shouldKeepTopBarOverlayForReturn by rememberSaveable { mutableStateOf(false) }
    var hasObservedLibraryReEnter by rememberSaveable { mutableStateOf(false) }

    val navigateToMediaDetails: (Int) -> Unit = remember(onMediaClick) {
        { id ->
            shouldKeepTopBarOverlayForReturn = true
            hasObservedLibraryReEnter = false
            onMediaClick(id)
        }
    }

    // The result opens over the search, which stays open for back to return to. Dropping focus
    // keeps the keyboard closed when it does.
    val openSearchResult: (Int) -> Unit = remember(onSearchResultClick, focusManager) {
        { id ->
            focusManager.clearFocus()
            onSearchResultClick(id)
        }
    }

    val isGridView = uiState.isGridView
    val compactBar = LocalAdaptiveInfo.current.isCompact

    val inputField = @Composable {
        val whatsNew = rememberActiveWhatsNew()
        LibrarySearchBarInputField(
            searchBarState = searchBarState,
            textFieldState = textFieldState,
            isSearchQueryEmpty = isSearchQueryEmpty,
            isGridView = isGridView,
            isNonDefaultSort = sortOption != LibrarySort.AIRING_SOON || !isAscending,
            showWhatsNewDot = WhatsNewItem.LIBRARY_SEARCH_FILTERS in whatsNew,
            // Phones keep two actions in the bar, as Material's search bar asks, and choose the
            // view from the overflow instead.
            showViewToggle = !compactBar,
            showOverflowDot = compactBar && WhatsNewItem.LIBRARY_VIEW_MOVED in whatsNew,
            // The arrow shows the way the list really runs, as the sort sheet's toggle does.
            isAscending = sortOption.flipDirection(isAscending),
            showListManagement = showListManagement,
            onBackClick = {
                focusManager.clearFocus()
                keyboardController?.hide()
                coroutineScope.launch { searchBarState.animateToCollapsed() }
            },
            onClearClick = { textFieldState.edit { replace(0, length, "") } },
            onSearch = { viewModel.onAction(LibraryAction.OnSearch(textFieldState.text.toString())) },
            onToggleView = {
                viewModel.onAction(LibraryAction.SetGridView(!isGridView))
            },
            onSort = { showSortSheet = true },
            onOverflow = { showOverflow = true },
            overflowMenu = {
                LibraryOverflowMenu(
                    expanded = showOverflow,
                    showPrivateEntries = uiState.showPrivateEntries,
                    onDismiss = { showOverflow = false },
                    onOpenCalendar = onNavigateToCalendar,
                    onOpenNotes = onNavigateToNotes,
                    onTogglePrivate = { viewModel.onAction(LibraryAction.TogglePrivateVisibility(it)) },
                    onManageLists = { showListManagement = true },
                    onCardOptions = { showViewOptions = true },
                    onRefresh = { viewModel.onAction(LibraryAction.Refresh) },
                    isGridView = if (compactBar) isGridView else null,
                    onSetGridView = { viewModel.onAction(LibraryAction.SetGridView(it)) }
                )
            }
        )
    }

    val isLibraryEnteringFromBackStack by remember {
        derivedStateOf {
            animatedVisibilityScope.transition.currentState == EnterExitState.PreEnter &&
                animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        }
    }
    val isLibraryTargetingVisible by remember {
        derivedStateOf { animatedVisibilityScope.transition.targetState == EnterExitState.Visible }
    }
    val isLibraryFullyVisible by remember {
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
                isLibraryTargetingVisible &&
                searchBarState.currentValue == SearchBarValue.Collapsed &&
                searchBarState.targetValue == SearchBarValue.Collapsed &&
                (isLibraryEnteringFromBackStack || (hasObservedLibraryReEnter && isSharedTransitionRunning))
        }
    }
    val topBarOverlayAlpha by animatedVisibilityScope.transition.animateFloat(label = "TopBarOverlayAlpha") { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }

    LaunchedEffect(shouldKeepTopBarOverlayForReturn, isLibraryEnteringFromBackStack) {
        if (shouldKeepTopBarOverlayForReturn && isLibraryEnteringFromBackStack) {
            hasObservedLibraryReEnter = true
        }
    }

    LaunchedEffect(
        shouldKeepTopBarOverlayForReturn,
        hasObservedLibraryReEnter,
        isLibraryFullyVisible,
        isSharedTransitionRunning
    ) {
        if (
            shouldKeepTopBarOverlayForReturn &&
            hasObservedLibraryReEnter &&
            isLibraryFullyVisible &&
            !isSharedTransitionRunning
        ) {
            shouldKeepTopBarOverlayForReturn = false
            hasObservedLibraryReEnter = false
        }
    }

    Scaffold(
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .coveredBySearch(searchBarState),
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        if (uiState.isSelectionMode) {
                            LibrarySelectionTopBar(
                                count = uiState.selectedEntryIds.size,
                                listLabel = currentTab?.getLabel(mediaType).orEmpty(),
                                mediaType = mediaType,
                                onClose = { viewModel.onAction(LibraryAction.ClearSelection) },
                                onSelectAll = {
                                    val ids = entriesForTab(uiState, currentTab).map { it.id }
                                    viewModel.onAction(LibraryAction.SelectAll(ids))
                                }
                            )
                        } else {
                            // Keep the collapsed search field unfocusable in touch mode: M3 expands
                            // the bar whenever the field gains focus, and old devices (API 26 /
                            // EMUI 8, issue #51) spuriously re-focus it as the expanded search
                            // closes.
                            AppBarWithSearch(
                                modifier = Modifier.focusProperties {
                                    canFocus = !showListManagement &&
                                        inputModeManager.inputMode == InputMode.Keyboard
                                },
                                scrollBehavior = scrollBehavior,
                                state = searchBarState,
                                inputField = {
                                    Box(
                                        modifier = Modifier.searchBarAnchor(searchAnchor),
                                        propagateMinConstraints = true
                                    ) { inputField() }
                                },
                                colors = SearchBarDefaults.appBarWithSearchColors(
                                    appBarContainerColor = Color.Transparent,
                                    scrolledAppBarContainerColor = Color.Transparent
                                )
                            )

                            Spacer(Modifier.height(4.dp))

                            LibraryRail(
                                tabs = tabs,
                                selectedIndex = pagerState.currentPage,
                                mediaType = mediaType,
                                counts = uiState.tabCounts,
                                onTabClick = { index ->
                                    coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                },
                                onMediaTypeChange = {
                                    viewModel.onAction(LibraryAction.OnMediaTypeChange(it))
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding).coverViewport { 0f }) {
            when {
                uiState.isLoading -> {
                    if (isGridView) SkeletonGrid(itemCount = 6) else SkeletonList(itemCount = 6)
                }

                uiState.errorMessage != null -> ErrorState(
                    message = uiState.errorMessage!!,
                    onRetry = { viewModel.onAction(LibraryAction.Refresh) }
                )

                else -> {
                    val motionScheme = MaterialTheme.motionScheme
                    val spatialSpec = remember(motionScheme) { motionScheme.defaultSpatialSpec<IntOffset>() }
                    val effectsSpec = remember(motionScheme) { motionScheme.defaultEffectsSpec<Float>() }
                    AppPullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = rememberRateLimitedRefresh {
                            viewModel.onAction(LibraryAction.Refresh)
                        },
                        // Pulling while ticking rows would fight the selection gesture.
                        enabled = !uiState.isSelectionMode,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            // Swiping between lists while ticking rows loses the selection.
                            userScrollEnabled = !uiState.isSelectionMode,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            if (pageIndex >= tabs.size) return@HorizontalPager
                            val tab = tabs[pageIndex]
                            val entries = entriesForTab(uiState, tab)
                            val tabId = tab.toId()
                            val tabLabel = tab.getLabel(mediaType)

                            // One state per layout. AnimatedContent composes both during the
                            // crossfade, and a LazyGridState attached to two grids at once
                            // scrambles the scroll position.
                            val gridState = rememberSaveable(
                                tabLabel, sortOption, isAscending, uiState.filters,
                                saver = LazyGridState.Saver
                            ) { LazyGridState() }
                            val rowState = rememberSaveable(
                                tabLabel, sortOption, isAscending, uiState.filters,
                                saver = LazyGridState.Saver
                            ) { LazyGridState() }

                            // Reselecting the tab scrolls the list the user is actually looking at.
                            // The pager keeps neighbouring pages composed, so the off-screen ones
                            // stay put rather than all jumping to the top behind the current page.
                            if (pageIndex == pagerState.currentPage) {
                                ScrollToTopOnRequest(
                                    uiState.scrollToTopRequest,
                                    if (isGridView) gridState else rowState
                                )
                            }

                            val hasQuickProgress = tab is LibraryTab.Standard &&
                                (tab.status == LibraryStatus.CURRENT || tab.status == LibraryStatus.REPEATING)

                            AnimatedContent(
                                targetState = isGridView,
                                transitionSpec = {
                                    (slideInVertically(spatialSpec) { if (targetState) -it / 8 else it / 8 } +
                                        fadeIn(effectsSpec)) togetherWith
                                        (slideOutVertically(spatialSpec) { if (targetState) it / 8 else -it / 8 } +
                                            fadeOut(effectsSpec))
                                },
                                label = "ViewMode"
                            ) { grid ->
                                LibraryTabContent(
                                    uiState = uiState,
                                    tab = tab,
                                    entries = entries,
                                    isGrid = grid,
                                    gridState = if (grid) gridState else rowState,
                                    hasQuickProgress = hasQuickProgress,
                                    mediaType = mediaType,
                                    titleLanguage = titleLanguage,
                                    onEntryClick = { entry ->
                                        if (uiState.isSelectionMode) {
                                            viewModel.onAction(LibraryAction.ToggleSelection(entry.id))
                                        } else {
                                            entry.offerAsHandoff(isViewerEntry = true)
                                            navigateToMediaDetails(entry.mediaId)
                                        }
                                    },
                                    onEntryLongPress = { entry ->
                                        if (uiState.isSelectionMode) {
                                            viewModel.onAction(LibraryAction.ToggleSelection(entry.id))
                                        } else {
                                            viewModel.onAction(
                                                LibraryAction.EnterSelection(entry.id, tabId)
                                            )
                                        }
                                    },
                                    onIncrement = handleIncrement,
                                    onEdit = handleEdit,
                                    onBrowseDiscover = onBrowseDiscover,
                                    recapBanner = uiState.recapBanner.takeIf { mediaType == MediaType.ANIME },
                                    onWatchRecap = onOpenRecap,
                                    onCloseRecap = { viewModel.onAction(LibraryAction.CloseRecapBanner) },
                                    onGoToTab = { targetId ->
                                        val index = tabs.indexOfFirst { it.toId() == targetId }
                                        if (index >= 0) {
                                            coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                        }
                                    },
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = uiState.isSelectionMode,
                        enter = slideInVertically(spatialSpec) { it } + fadeIn(effectsSpec),
                        exit = slideOutVertically(spatialSpec) { it } + fadeOut(effectsSpec),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        LibraryBulkActionBar(
                            onStatus = { showBulkStatus = true },
                            onScore = { showBulkScore = true },
                            onAddToList = { showBulkAddToList = true },
                            moreMenu = { expanded, dismiss ->
                                LibraryBulkMoreMenu(
                                    expanded = expanded,
                                    onDismiss = dismiss,
                                    canEditSingle = uiState.selectedEntryIds.size == 1,
                                    onEditSingle = {
                                        val id = uiState.selectedEntryIds.firstOrNull()
                                        uiState.entries.find { it.id == id }?.let { entry ->
                                            viewModel.onAction(LibraryAction.ClearSelection)
                                            handleEdit(entry)
                                        }
                                    },
                                    onSetPriority = { showBulkPriority = true },
                                    onSetPrivate = {
                                        viewModel.onAction(LibraryAction.BulkSetPrivate(it))
                                    },
                                    onRemove = { viewModel.onAction(LibraryAction.BulkRemove) }
                                )
                            },
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 20.dp + LocalMainNavBarInset.current)
                        )
                    }
                }
            }
        }
    }

    val searchView = remember(
        uiState.searchMatches,
        uiState.searchMatchesByCategory,
        uiState.tabOrder,
        uiState.hiddenListNames,
        uiState.customListNames,
        uiState.activeSearchCategory
    ) { librarySearchView(uiState) }

    val fieldCollapse = rememberSearchFieldCollapse(searchBarState)
    val hasSearchResults =
        uiState.searchMatches.isNotEmpty() && !uiState.isLoading && uiState.errorMessage == null
    LaunchedEffect(fieldCollapse, hasSearchResults) {
        if (!hasSearchResults) fieldCollapse.expand()
    }

    // On expanded widths this sits in the list pane, and a result opens in the pane beside it.
    EmbeddedFullScreenSearchBar(
        state = searchBarState,
        anchor = searchAnchor,
        fieldModifier = fieldCollapse.field,
        inputField = inputField
    ) {
        HideKeyboardOnCollapse(fieldCollapse)
        LibrarySearchOverlay(
            modifier = fieldCollapse.content(
                topInset = WindowInsets.safeDrawing.getTop(LocalDensity.current),
                background = SearchPageColor
            ),
            resultsModifier = Modifier.nestedScroll(fieldCollapse.nestedScrollConnection),
            uiState = uiState,
            view = searchView,
            isSearchQueryEmpty = isSearchQueryEmpty,
            onFilterChipTap = { openedFilter = it },
            onClearFilters = { viewModel.onAction(LibraryAction.ClearFilters) },
            onCategoryChange = { viewModel.onAction(LibraryAction.OnSearchCategoryChange(it)) },
            onGridChange = { viewModel.onAction(LibraryAction.SetGridView(it)) },
            onResultClick = openSearchResult,
            onIncrement = handleIncrement,
            onEdit = handleEdit,
            onRecentSearch = { query ->
                textFieldState.setTextAndPlaceCursorAtEnd(query)
                focusManager.clearFocus()
                viewModel.onAction(LibraryAction.OnSearch(query))
            },
            onRemoveRecentSearch = { viewModel.onAction(LibraryAction.RemoveRecentSearch(it)) },
            onClearRecentSearches = { viewModel.onAction(LibraryAction.ClearRecentSearches) }
        )
    }

    LibraryFilterSheetHost(
        openedFilter = openedFilter,
        sort = sortOption,
        isAscending = isAscending,
        filters = uiState.filters,
        mediaType = mediaType,
        matchingTitles = searchView.entries.size,
        availableGenres = uiState.availableGenres,
        availableTags = uiState.availableTags,
        availableFormats = uiState.availableFormats,
        availableAiringStatuses = uiState.availableAiringStatuses,
        showAdultContent = uiState.showAdultContent,
        onSortChange = { sort, ascending ->
            viewModel.onAction(LibraryAction.OnSortOptionChange(sort, ascending))
        },
        onFiltersChange = { viewModel.onAction(LibraryAction.SetFilters(it)) },
        onDismiss = { openedFilter = null }
    )

    LibrarySortSheet(
        visible = showSortSheet,
        sort = sortOption,
        isAscending = isAscending,
        onSortChange = { sort, ascending ->
            viewModel.onAction(LibraryAction.OnSortOptionChange(sort, ascending))
        },
        onDismiss = { showSortSheet = false }
    )

    BulkStatusSheet(
        visible = showBulkStatus,
        count = uiState.selectedEntryIds.size,
        mediaType = mediaType,
        onPick = { status ->
            showBulkStatus = false
            viewModel.onAction(LibraryAction.BulkSetStatus(status))
        },
        onDismiss = { showBulkStatus = false }
    )

    BulkScoreSheet(
        visible = showBulkScore,
        count = uiState.selectedEntryIds.size,
        format = uiState.userScoreFormat,
        onPick = { score ->
            showBulkScore = false
            viewModel.onAction(LibraryAction.BulkSetScore(score))
        },
        onDismiss = { showBulkScore = false }
    )

    BulkPrioritySheet(
        visible = showBulkPriority,
        count = uiState.selectedEntryIds.size,
        onPick = { level ->
            showBulkPriority = false
            viewModel.onAction(LibraryAction.BulkSetPriority(level))
        },
        onDismiss = { showBulkPriority = false }
    )

    BulkAddToListSheet(
        visible = showBulkAddToList,
        lists = uiState.customListNames,
        onPick = { name ->
            showBulkAddToList = false
            viewModel.onAction(LibraryAction.BulkAddToCustomList(name))
        },
        onDismiss = { showBulkAddToList = false }
    )

    uiState.bulkOperation?.let { operation ->
        BulkProgressDialog(
            operation = operation,
            onCancel = { viewModel.onAction(LibraryAction.CancelBulkOperation) }
        )
    }

    val appSettings = LocalAppSettings.current
    LibraryViewOptionsSheet(
        visible = showViewOptions,
        isGridView = isGridView,
        autoColumns = LocalGridColumnsAuto.current,
        columnCount = LocalGridColumnCount.current,
        showScore = uiState.showScoreOnCards,
        onSetGridView = { viewModel.onAction(LibraryAction.SetGridView(it)) },
        onSetAutoColumns = { appSettings.setGridColumnsAuto(it) },
        onSetColumnCount = { appSettings.setGridColumnCount(it) },
        onSetShowScore = { appSettings.setShowScoreOnCards(it) },
        onDismiss = { showViewOptions = false }
    )

    ListManagementSheet(
        visible = showListManagement,
        onDismiss = { showListManagement = false },
        tabOrder = uiState.tabOrder,
        customLists = uiState.customListNames,
        hiddenLists = uiState.hiddenListNames,
        counts = uiState.tabCounts,
        mediaType = mediaType,
        onVisibilityChanged = { name, hidden ->
            viewModel.onAction(LibraryAction.ToggleListVisibility(name, hidden))
        },
        onReorder = { viewModel.onAction(LibraryAction.ReorderTabs(it)) },
        onDeleteList = { viewModel.onAction(LibraryAction.DeleteCustomList(it)) },
        onCreateList = { listName, type ->
            viewModel.onAction(LibraryAction.CreateCustomList(listName, type))
        }
    )

    uiState.editingEntry?.let { entry ->
        EditLibraryEntrySheet(
            entry = entry,
            titleLanguage = titleLanguage,
            scoreFormat = uiState.userScoreFormat,
            availableCustomLists = uiState.customListNames,
            advancedScoringCategories = uiState.advancedScoringCategories,
            onDismiss = { viewModel.onAction(LibraryAction.DismissEditor) },
            onSave = { updatedEntry ->
                viewModel.onAction(LibraryAction.UpdateEntry(updatedEntry))
                viewModel.onAction(LibraryAction.DismissEditor)
            },
            onDelete = {
                viewModel.onAction(LibraryAction.DeleteEntry(entry.id, entry.mediaId))
                viewModel.onAction(LibraryAction.DismissEditor)
            }
        )
    }

    uiState.scorePromptEntry?.let { entry ->
        ScoreOnCompleteSheet(
            entry = entry,
            titleLanguage = titleLanguage,
            scoreFormat = uiState.userScoreFormat,
            advancedScoringCategories = uiState.advancedScoringCategories,
            onDismiss = { viewModel.onAction(LibraryAction.DismissCompletionScore) },
            onSave = { score, advancedScores, notes ->
                viewModel.onAction(LibraryAction.SaveCompletionScore(score, advancedScores, notes))
            }
        )
    }
}

/** The entries a tab shows, already sorted and filtered by the ViewModel. */
private fun entriesForTab(state: LibraryUiState, tab: LibraryTab?): List<LibraryEntry> = when (tab) {
    null -> emptyList()
    is LibraryTab.All -> state.entries
    is LibraryTab.Standard -> state.groupedEntries[tab.status] ?: emptyList()
    is LibraryTab.Favorites -> state.favoriteEntries
    is LibraryTab.Custom -> state.customListEntries[tab.name] ?: emptyList()
}

/**
 * One page of the pager.
 *
 * The sort/filter toolbar is the list's first item rather than pinned chrome, so it scrolls away
 * with the content it describes and gives the cards back the 32dp it would otherwise hold.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryTabContent(
    uiState: LibraryUiState,
    tab: LibraryTab,
    entries: List<LibraryEntry>,
    isGrid: Boolean,
    gridState: LazyGridState,
    hasQuickProgress: Boolean,
    mediaType: MediaType,
    titleLanguage: com.anisync.android.data.TitleLanguage,
    onEntryClick: (LibraryEntry) -> Unit,
    onEntryLongPress: (LibraryEntry) -> Unit,
    onIncrement: (Int) -> Unit,
    onEdit: (LibraryEntry) -> Unit,
    onBrowseDiscover: () -> Unit,
    recapBanner: RecapEntry?,
    onWatchRecap: (String) -> Unit,
    onCloseRecap: () -> Unit,
    onGoToTab: (String) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    if (entries.isEmpty()) {
        // One full-height item so the empty state still emits nested scroll, otherwise
        // pull-to-refresh cannot fire on an empty or glitched tab (#35).
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Box(modifier = Modifier.fillParentMaxSize()) {
                    LibraryEmptyState(
                        tab = tab,
                        mediaType = mediaType,
                        onBrowseDiscover = onBrowseDiscover,
                        onGoToTab = onGoToTab
                    )
                }
            }
        }
        return
    }

    val groups = remember(entries, uiState.sortOption, hasQuickProgress, mediaType) {
        buildQueueGroups(entries, uiState.sortOption, hasQuickProgress, mediaType)
    }
    val selectionMode = uiState.isSelectionMode
    val selectable = tab.supportsSelection
    // Redundant under the Priority sort: the group headers already name the level.
    val showPriority = uiState.sortOption != LibrarySort.PRIORITY

    LazyVerticalGrid(
        columns = if (isGrid) {
            posterGridColumns(baseMinSize = 150.dp)
        } else {
            GridCells.Adaptive(minSize = 360.dp)
        },
        state = gridState,
        contentPadding = PaddingValues(
            start = 24.dp,
            end = 24.dp,
            top = 12.dp,
            bottom = 24.dp + LocalMainNavBarInset.current + if (selectionMode) 96.dp else 0.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (isGrid) 20.dp else 12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (recapBanner != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "recap_banner", contentType = "recapBanner") {
                RecapBanner(
                    entry = recapBanner,
                    onWatch = { onWatchRecap(recapBanner.key) },
                    onClose = onCloseRecap,
                    modifier = Modifier
                        .animateItem()
                        .offset(y = (-4).dp)
                        .bleedHorizontally(8.dp)
                )
            }
        }
        groups.forEach { group ->
            if (group.title != null) {
                item(
                    span = { GridItemSpan(maxLineSpan) },
                    key = "header_${group.title}",
                    contentType = "header"
                ) {
                    ResultGroupHeader(title = stringResource(group.title), count = group.entries.size)
                }
            }

            items(
                items = group.entries,
                key = { "${if (isGrid) "grid" else "row"}_${tab.toId()}_${it.mediaId}" },
                contentType = { "LibraryEntry" }
            ) { entry ->
                val selected = entry.id in uiState.selectedEntryIds
                PrepareArtworkPalette(entry.coverColor)
                if (isGrid) {
                    LibraryPosterCard(
                        entry = entry,
                        mediaType = mediaType,
                        titleLanguage = titleLanguage,
                        showScore = uiState.showScoreOnCards,
                        scoreFormat = uiState.userScoreFormat,
                        showListIndicator = tab is LibraryTab.All || tab is LibraryTab.Custom,
                        showPriority = showPriority,
                        onClick = { onEntryClick(entry) },
                        onIncrement = if (hasQuickProgress) {
                            { onIncrement(entry.mediaId) }
                        } else {
                            null
                        },
                        onEdit = { onEdit(entry) },
                        onLongPress = if (selectable) {
                            { onEntryLongPress(entry) }
                        } else {
                            null
                        },
                        selectionMode = selectionMode,
                        selected = selected,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        modifier = Modifier.animateItem()
                    )
                } else {
                    LibraryQueueRow(
                        entry = entry,
                        mediaType = mediaType,
                        titleLanguage = titleLanguage,
                        showPriority = showPriority,
                        onClick = { onEntryClick(entry) },
                        onIncrement = if (hasQuickProgress) {
                            { onIncrement(entry.mediaId) }
                        } else {
                            null
                        },
                        onEdit = { onEdit(entry) },
                        onLongPress = if (selectable) {
                            { onEntryLongPress(entry) }
                        } else {
                            null
                        },
                        selectionMode = selectionMode,
                        selected = selected,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

/** Lays the content out [amount] wider on each side than the slot it was given. */
private fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val bleed = amount.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * bleed))
    val width = (placeable.width - 2 * bleed).coerceIn(constraints.minWidth, constraints.maxWidth)
    layout(width, placeable.height) { placeable.place(-bleed, 0) }
}

/** A run of entries under an optional header. */
private data class QueueGroup(val title: Int?, val entries: List<LibraryEntry>)

/**
 * Headers for the two sorts whose order means something you can name.
 *
 * Priority splits into its three levels, which is what makes the sort legible: without the headers
 * the list is just a re-order nothing on screen explains. Airing splits a watching list into what
 * you can watch now and what you are waiting for. Every other order gets one unheaded run, because
 * a header there would fight the order the user chose.
 */
private fun buildQueueGroups(
    entries: List<LibraryEntry>,
    sort: LibrarySort,
    hasQuickProgress: Boolean,
    mediaType: MediaType
): List<QueueGroup> {
    if (sort == LibrarySort.PRIORITY) return buildPriorityGroups(entries)
    if (sort != LibrarySort.AIRING_SOON || !hasQuickProgress) {
        return listOf(QueueGroup(null, entries))
    }
    val ready = ArrayList<LibraryEntry>()
    val waiting = ArrayList<LibraryEntry>()
    for (entry in entries) {
        val total = if (mediaType == MediaType.MANGA) entry.totalChapters else entry.totalEpisodes
        val aired = airedCount(entry, total)
        if (aired != null && entry.progress < aired) ready.add(entry) else waiting.add(entry)
    }
    if (ready.isEmpty() || waiting.isEmpty()) return listOf(QueueGroup(null, entries))
    return listOf(
        QueueGroup(R.string.library_group_ready, ready),
        QueueGroup(R.string.library_group_waiting, waiting)
    )
}

/**
 * One run per priority level, in the order the entries already arrived in.
 *
 * The sort put them in level order, so a single pass keeps each level's own ordering (title, or
 * whatever the direction toggle asked for) intact. Empty levels emit no header, and a list that
 * lands in one level emits none at all — a lone "Low" over every row says nothing.
 */
private fun buildPriorityGroups(entries: List<LibraryEntry>): List<QueueGroup> {
    val byLevel = entries.groupBy { it.priorityLevel }
    if (byLevel.size <= 1) return listOf(QueueGroup(null, entries))
    return entries
        .map { it.priorityLevel }
        .distinct()
        .map { level -> QueueGroup(level.titleRes(), byLevel.getValue(level)) }
}

private fun LibraryPriority.titleRes(): Int = when (this) {
    LibraryPriority.HIGH -> R.string.priority_high
    LibraryPriority.MEDIUM -> R.string.priority_medium
    LibraryPriority.LOW -> R.string.priority_low
}

/**
 * Isolated so Compose keeps the field's node state when captured values change; inlining it drops
 * focus mid-typing.
 *
 * The collapsed field carries two trailing icons rather than four. Calendar and Notes navigate away
 * from the library, so they belong in the overflow, not on the search field.
 */
@Composable
private fun LibrarySearchBarInputField(
    searchBarState: SearchBarState,
    textFieldState: TextFieldState,
    isSearchQueryEmpty: Boolean,
    isGridView: Boolean,
    isNonDefaultSort: Boolean,
    showWhatsNewDot: Boolean,
    showViewToggle: Boolean,
    showOverflowDot: Boolean,
    isAscending: Boolean,
    showListManagement: Boolean,
    onBackClick: () -> Unit,
    onClearClick: () -> Unit,
    onSearch: () -> Unit,
    onToggleView: () -> Unit,
    onSort: () -> Unit,
    onOverflow: () -> Unit,
    overflowMenu: @Composable () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    SearchBarDefaults.InputField(
        // Matches Discover: a collapsed bar sized by its content differs screen to screen.
        modifier = if (searchBarState.currentValue == SearchBarValue.Expanded) {
            Modifier
        } else {
            Modifier.fillMaxWidth()
        },
        enabled = !showListManagement,
        searchBarState = searchBarState,
        textFieldState = textFieldState,
        onSearch = {
            onSearch()
            keyboardController?.hide()
        },
        placeholder = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.search_library_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showWhatsNewDot && searchBarState.currentValue == SearchBarValue.Collapsed) {
                    WhatsNewDot()
                }
            }
        },
        leadingIcon = if (searchBarState.currentValue == SearchBarValue.Expanded) {
            {
                IconButton(onClick = onBackClick) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
            }
        } else {
            { Icon(Icons.Default.Search, contentDescription = null) }
        },
        trailingIcon = {
            if (searchBarState.currentValue == SearchBarValue.Expanded && !isSearchQueryEmpty) {
                val clearLabel = stringResource(R.string.clear)
                IconTooltip(clearLabel) {
                    IconButton(onClick = onClearClick) {
                        Icon(Icons.Default.Close, contentDescription = clearLabel)
                    }
                }
            } else if (searchBarState.currentValue == SearchBarValue.Collapsed) {
                Row {
                    if (showViewToggle) {
                        val viewLabel = stringResource(R.string.toggle_view)
                        IconTooltip(viewLabel) {
                            IconButton(onClick = onToggleView) {
                                Icon(
                                    imageVector = if (isGridView) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda,
                                    contentDescription = viewLabel
                                )
                            }
                        }
                    }
                    val sortLabel = stringResource(R.string.cd_sort_library)
                    IconTooltip(sortLabel) {
                        IconButton(
                            onClick = onSort,
                            modifier = Modifier.semantics { contentDescription = sortLabel }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .then(
                                        if (isNonDefaultSort) {
                                            Modifier.background(
                                                MaterialTheme.colorScheme.tertiaryContainer,
                                                CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                SortIcon(
                                    isAscending = isAscending,
                                    activeColor = if (isNonDefaultSort) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        val moreLabel = stringResource(R.string.more)
                        IconTooltip(moreLabel) {
                            IconButton(onClick = onOverflow, modifier = Modifier.testTag("library_overflow")) {
                                Icon(imageVector = Icons.Default.MoreVert, contentDescription = moreLabel)
                            }
                        }
                        if (showOverflowDot) {
                            WhatsNewDot(modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp))
                        }
                        overflowMenu()
                    }
                }
            }
        }
    )
}
