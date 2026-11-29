package com.anisync.android.presentation.discover

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.components.KeepBackFromCovered
import com.anisync.android.presentation.components.SearchBarAnchor
import com.anisync.android.presentation.components.coveredBySearch
import com.anisync.android.presentation.components.rememberAppSearchBarState
import com.anisync.android.presentation.navigation.Calendar
import com.anisync.android.presentation.navigation.CharacterDetails
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.MediaDetails
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.PaneDetailHost
import com.anisync.android.presentation.navigation.RecentReviews
import com.anisync.android.presentation.navigation.ReviewDetail
import com.anisync.android.presentation.navigation.SectionGrid
import com.anisync.android.presentation.navigation.Settings
import com.anisync.android.presentation.navigation.StaffDetails
import com.anisync.android.presentation.navigation.StudioDetails
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.navigation.UserProfile
import com.anisync.android.presentation.navigation.navigateSafely
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.SearchShortcutTarget
import com.anisync.android.presentation.util.TransitionKeys
import kotlinx.coroutines.launch

/**
 * What a tapped Discover feed item opens in the wide detail pane: media cards and recent reviews.
 */
sealed interface DiscoverTarget {
    data class Media(val id: Int) : DiscoverTarget
    data class Review(val id: Int) : DiscoverTarget
}

private fun DiscoverTarget.toPaneRoute(): Any = when (this) {
    is DiscoverTarget.Media -> MediaDetails(id, LIST_DETAIL_PANE_SOURCE)
    is DiscoverTarget.Review -> ReviewDetail(id, sourceScreen = LIST_DETAIL_PANE_SOURCE)
}

private val DiscoverTargetSaver = listSaver<DiscoverTarget?, Any>(
    save = { target ->
        when (target) {
            is DiscoverTarget.Media -> listOf("media", target.id)
            is DiscoverTarget.Review -> listOf("review", target.id)
            null -> emptyList()
        }
    },
    restore = { saved ->
        when (saved.getOrNull(0)) {
            "media" -> DiscoverTarget.Media(saved[1] as Int)
            "review" -> DiscoverTarget.Review(saved[1] as Int)
            else -> null
        }
    },
)

/**
 * The Discover tab. Compact and medium widths push full-screen details, while expanded and wider
 * windows host media and reviews inside [TwoPaneListDetailScaffold].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DiscoverListDetail(
    navController: NavHostController,
    onMediaClickFullScreen: (mediaId: Int, sourceSection: String) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    viewModel: DiscoverViewModel = hiltViewModel(),
    searchViewModel: DiscoverSearchViewModel = hiltViewModel(),
) {
    val searchBarState = rememberAppSearchBarState()
    val searchAnchor = remember { SearchBarAnchor() }
    val shortcutScope = rememberCoroutineScope()
    SearchShortcutTarget { shortcutScope.launch { searchBarState.animateToExpanded() } }
    val initialQuery = rememberSaveable { searchViewModel.uiState.value.searchQuery }
    val textFieldState = rememberTextFieldState(initialText = initialQuery)
    val discoverState = viewModel.uiState.collectAsStateWithLifecycle()
    val mediaType by remember { derivedStateOf { discoverState.value.mediaType } }

    var selectedTarget by rememberSaveable(stateSaver = DiscoverTargetSaver) {
        mutableStateOf<DiscoverTarget?>(null)
    }

    val feed: @Composable (
        twoPane: Boolean,
        onMediaClick: (Int, String) -> Unit,
        onReviewClick: (Int) -> Unit,
    ) -> Unit = { twoPane, onMediaClick, onReviewClick ->
        DiscoverScreen(
            searchBarState = searchBarState,
            textFieldState = textFieldState,
            searchAnchor = searchAnchor,
            onMediaClick = onMediaClick,
            onSectionSeeAllClick = { title, sectionType, mediaType ->
                navController.navigate(SectionGrid(title, sectionType, mediaType.name))
            },
            onReviewClick = onReviewClick,
            onRecentReviewsSeeAllClick = { mediaType ->
                navController.navigate(RecentReviews(mediaType.name))
            },
            onNavigateToCalendar = { navController.navigate(Calendar) },
            onNavigateToSettings = { navController.navigate(Settings) },
            onSearchAction = searchViewModel::onAction,
            viewModel = viewModel,
            sharedTransitionScope = if (twoPane) null else sharedTransitionScope,
            animatedVisibilityScope = if (twoPane) null else animatedVisibilityScope,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().coveredBySearch(searchBarState)) {
            KeepBackFromCovered(searchBarState) {
                if (LocalAdaptiveInfo.current.supportsTwoPane) {
                    TwoPaneListDetailScaffold(
                        selected = selectedTarget,
                        onSelectedChange = { selectedTarget = it },
                        listPane = { _, onItemClick ->
                            feed(
                                true,
                                { mediaId, _ -> onItemClick(DiscoverTarget.Media(mediaId)) },
                                { reviewId -> onItemClick(DiscoverTarget.Review(reviewId)) },
                            )
                        },
                        detailPane = { target, onClose ->
                            PaneDetailHost(
                                startRoute = target.toPaneRoute(),
                                navController = navController,
                                onClose = onClose,
                                listIcon = Icons.Outlined.Explore,
                                listLabel = R.string.nav_discover,
                            )
                        },
                    )
                } else {
                    feed(
                        false,
                        onMediaClickFullScreen,
                        { navController.navigate(Morphs.claim(ReviewDetail(it, sourceScreen = "discover"))) },
                    )
                }
            }
        }

        DiscoverSearch(
            viewModel = searchViewModel,
            mediaType = mediaType,
            searchBarState = searchBarState,
            textFieldState = textFieldState,
            searchAnchor = searchAnchor,
            navController = navController,
            onMediaClick = { onMediaClickFullScreen(it, TransitionKeys.DISCOVER) },
            onCharacterClick = { navController.navigate(Morphs.claim(CharacterDetails(it))) },
            onStaffClick = { navController.navigate(Morphs.claim(StaffDetails(it))) },
            onStudioClick = { navController.navigate(Morphs.claim(StudioDetails(it))) },
            onUserClick = { navController.navigateSafely(Morphs.claim(UserProfile(it))) },
        )
    }
}
