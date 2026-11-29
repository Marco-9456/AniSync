package com.anisync.android.presentation.discover

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.anisync.android.R
import com.anisync.android.presentation.components.KeepBackFromCovered
import com.anisync.android.presentation.components.SearchBarAnchor
import com.anisync.android.presentation.components.coveredBySearch
import com.anisync.android.presentation.navigation.Calendar
import com.anisync.android.presentation.navigation.CharacterDetails
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.MediaDetails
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
import com.anisync.android.presentation.review.ReviewDetailScreen
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.TransitionKeys

/**
 * What a tapped Discover feed item opens in the wide detail pane. The feed carries two selectable
 * item kinds: media cards (all carousels) and recent-review cards. Per the Material 3 list-detail
 * guidance both open in the detail pane — a review is a list item like any other, not a
 * full-screen escalation.
 */
sealed interface DiscoverTarget {
    data class Media(val id: Int) : DiscoverTarget
    data class Review(val id: Int) : DiscoverTarget
}

private fun DiscoverTarget.toPaneRoute(): Any = when (this) {
    is DiscoverTarget.Media -> MediaDetails(id, LIST_DETAIL_PANE_SOURCE)
    is DiscoverTarget.Review -> ReviewDetail(id, sourceScreen = LIST_DETAIL_PANE_SOURCE)
}

/** Persists the open target across configuration changes (for the scaffold's selection). */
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
 * The Discover tab. Compact/medium widths show the plain [DiscoverScreen] and push the full-screen
 * detail. Expanded widths use the shared two-pane [TwoPaneListDetailScaffold] — the discover feed as
 * the permanent list pane, the selected media's or review's detail in the on-demand resizable pane.
 */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DiscoverListDetail(
    navController: NavHostController,
    // sourceSection = the TransitionKeys.DISCOVER_* prefix of the tapped section; becomes
    // MediaDetails.sourceScreen so the return morph targets the exact card tapped.
    onMediaClickFullScreen: (mediaId: Int, sourceSection: String) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    // A media detail can leave an older Discover destination alive underneath it.
    // Only the RESUMED destination may consume a preset, otherwise that hidden instance
    // steals the request before the newly opened search page can apply its filters.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.pendingSearchLaunches.collect { request ->
                if (request != null) viewModel.applySearchLaunchRequest(request)
            }
        }
    }

    // Held here rather than in the feed: on expanded widths the search covers both panes.
    val searchBarState = rememberSearchBarState()
    val searchAnchor = remember { SearchBarAnchor() }
    // If this Discover page was pushed from a media detail, Back from its preset
    // search should pop Discover itself rather than only collapsing the search.
    val shouldReturnToPreviousMediaDetailsOnBack =
        navController.previousBackStackEntry?.destination?.route
            ?.startsWith(MediaDetails::class.qualifiedName.orEmpty()) == true
    val initialQuery = rememberSaveable { viewModel.uiState.value.searchQuery }
    val textFieldState = rememberTextFieldState(initialText = initialQuery)

    val feed: @Composable (
        onMediaClick: (Int, String) -> Unit,
        onReviewClick: (Int) -> Unit,
    ) -> Unit = { onMediaClick, onReviewClick ->
        DiscoverScreen(
            searchBarState = searchBarState,
            shouldReturnToPreviousMediaDetailsOnBack = shouldReturnToPreviousMediaDetailsOnBack,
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
            viewModel = viewModel,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().coveredBySearch(searchBarState)) {
            KeepBackFromCovered(searchBarState) {
                if (LocalAdaptiveInfo.current.supportsTwoPane) {
                    DiscoverTwoPane(navController = navController, feed = feed)
                } else {
                    feed(
                        onMediaClickFullScreen,
                        { navController.navigate(ReviewDetail(it, sourceScreen = "discover")) },
                    )
                }
            }
        }

        DiscoverSearch(
            viewModel = viewModel,
            searchBarState = searchBarState,
            textFieldState = textFieldState,
            searchAnchor = searchAnchor,
            navController = navController,
            shouldReturnToPreviousMediaDetailsOnBack = shouldReturnToPreviousMediaDetailsOnBack,
            onMediaClick = { onMediaClickFullScreen(it, TransitionKeys.DISCOVER) },
            onCharacterClick = { navController.navigate(CharacterDetails(it)) },
            onStaffClick = { navController.navigate(StaffDetails(it)) },
            onStudioClick = { navController.navigate(StudioDetails(it)) },
            onUserClick = { navController.navigateSafely(UserProfile(it)) },
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun DiscoverTwoPane(
    navController: NavHostController,
    feed: @Composable (onMediaClick: (Int, String) -> Unit, onReviewClick: (Int) -> Unit) -> Unit,
) {
    // Discover section items don't show a selected state, so the pane's selected id is ignored here.
    // The pane detail uses its own LIST_DETAIL_PANE_SOURCE prefix (no cross-pane morph), so the
    // tapped section is dropped.
    TwoPaneListDetailScaffold(
        selectionSaver = DiscoverTargetSaver,
        listPane = { _, onItemClick ->
            feed(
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
                extraGraph = { paneNav, sharedScope ->
                    // Reviews are a Discover list item, so their detail lives in the pane too. The
                    // review's media banner drills to the media WITHIN the pane; users escalate.
                    composable<ReviewDetail> { backStackEntry ->
                        val route: ReviewDetail = backStackEntry.toRoute()
                        ReviewDetailScreen(
                            reviewId = route.reviewId,
                            sourceScreen = route.sourceScreen,
                            onBackClick = { if (!paneNav.popBackStack()) onClose() },
                            onUserClick = { navController.navigateSafely(UserProfile(it)) },
                            onMediaClick = {
                                paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE))
                            },
                            sharedTransitionScope = sharedScope,
                            animatedVisibilityScope = this,
                        )
                    }
                },
            )
        },
    )
}
