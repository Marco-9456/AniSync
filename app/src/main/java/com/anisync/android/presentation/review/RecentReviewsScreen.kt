package com.anisync.android.presentation.review

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.components.ReviewCard
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.PaneDetailHost
import com.anisync.android.presentation.navigation.ReviewDetail
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.selectedPaneItem

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RecentReviewsScreen(
    onBackClick: () -> Unit,
    onReviewClick: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    navController: NavHostController? = null,
    viewModel: RecentReviewsViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedReviewId by rememberSaveable { mutableStateOf<Int?>(null) }

    if (LocalAdaptiveInfo.current.supportsTwoPane && navController != null) {
        TwoPaneListDetailScaffold(
            selected = selectedReviewId,
            onSelectedChange = { selectedReviewId = it },
            gutterPadding = PaddingValues(16.dp),
            placeholderPane = {
                DetailPanePlaceholder(
                    icon = Icons.Outlined.RateReview,
                    text = stringResource(R.string.recent_reviews_title),
                )
            },
            listPane = { selectedId, onSelect ->
                RecentReviewsListContent(
                    uiState = uiState,
                    onAction = viewModel::onAction,
                    onBackClick = onBackClick,
                    onReviewClick = onSelect,
                    onUserClick = onUserClick,
                    selectedReviewId = selectedId,
                    sharedTransitionScope = null,
                    animatedVisibilityScope = null,
                )
            },
            detailPane = { reviewId, onClose ->
                PaneDetailHost(
                    startRoute = ReviewDetail(reviewId, sourceScreen = LIST_DETAIL_PANE_SOURCE),
                    navController = navController,
                    onClose = onClose,
                    listIcon = Icons.Outlined.RateReview,
                    listLabel = R.string.recent_reviews_title,
                )
            },
        )
        return
    }

    RecentReviewsListContent(
        uiState = uiState,
        onAction = viewModel::onAction,
        onBackClick = onBackClick,
        onReviewClick = onReviewClick,
        onUserClick = onUserClick,
        selectedReviewId = null,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RecentReviewsListContent(
    uiState: RecentReviewsUiState,
    onAction: (RecentReviewsAction) -> Unit,
    onBackClick: () -> Unit,
    onReviewClick: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    selectedReviewId: Int?,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
) {
    val adaptive = LocalAdaptiveInfo.current
    val listState = rememberLazyListState()
    var openedFilter by remember { mutableStateOf<ReviewFilterId?>(null) }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 3
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && !uiState.isLoadingMore && uiState.hasNextPage && !uiState.isLoading) {
            onAction(RecentReviewsAction.LoadNextPage)
        }
    }

    CollapsingTopBarScaffold(
        title = stringResource(R.string.recent_reviews_title),
        onBackClick = onBackClick,
        scrollableState = listState,
        scrolledContainerColor = MaterialTheme.colorScheme.background,
        belowBar = {
            ReviewSearchFilterChipBar(
                filter = uiState.filter,
                sort = uiState.sort,
                media = uiState.media,
                author = uiState.author,
                onTypeSelect = { onAction(RecentReviewsAction.SetFilter(it)) },
                onChipTap = { openedFilter = it },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) { topContentPadding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val sideInset = if (!adaptive.isPaneScoped && !adaptive.supportsTwoPane && adaptive.contentMaxWidth != Dp.Unspecified) {
                ((maxWidth - adaptive.contentMaxWidth) / 2).coerceAtLeast(0.dp)
            } else {
                0.dp
            }
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        AppCircularProgressIndicator()
                    }
                }

                uiState.errorMessage != null && uiState.reviews.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                uiState.reviews.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.recent_reviews_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp + sideInset,
                            end = 16.dp + sideInset,
                            top = topContentPadding + 8.dp,
                            bottom = WindowInsets.navigationBars.asPaddingValues()
                                .calculateBottomPadding() + 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = uiState.reviews,
                            key = { _, review -> "recent_review_${review.id}" },
                            contentType = { _, _ -> "review" }
                        ) { _, review ->
                            ReviewCard(
                                review = review,
                                onClick = { onReviewClick(review.id) },
                                onUserClick = onUserClick,
                                modifier = Modifier
                                    .selectedPaneItem(selected = review.id == selectedReviewId)
                                    .animateItem(),
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                transitionPrefix = TransitionKeys.RECENT_REVIEWS
                            )
                        }

                        if (uiState.isLoadingMore) {
                            item(key = "loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppCircularProgressIndicator(
                                        modifier = Modifier.width(24.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ReviewSearchFilterSheetHost(
        opened = openedFilter,
        sort = uiState.sort,
        media = uiState.media,
        author = uiState.author,
        mediaPickerType = uiState.mediaPickerType,
        mediaPickerQuery = uiState.mediaPickerQuery,
        mediaPickerResults = uiState.mediaPickerResults,
        isMediaPickerSearching = uiState.isMediaPickerSearching,
        authorPickerQuery = uiState.authorPickerQuery,
        authorPickerResults = uiState.authorPickerResults,
        isAuthorPickerSearching = uiState.isAuthorPickerSearching,
        pickerError = uiState.pickerError,
        onSortChange = { onAction(RecentReviewsAction.SetSort(it)) },
        onMediaPickerTypeChange = { onAction(RecentReviewsAction.OnMediaPickerTypeChange(it)) },
        onMediaPickerQueryChange = { onAction(RecentReviewsAction.OnMediaPickerQueryChange(it)) },
        onSelectMedia = { onAction(RecentReviewsAction.SelectMedia(it)) },
        onClearMedia = { onAction(RecentReviewsAction.ClearMedia) },
        onAuthorPickerQueryChange = { onAction(RecentReviewsAction.OnAuthorPickerQueryChange(it)) },
        onSelectAuthor = { onAction(RecentReviewsAction.SelectAuthor(it)) },
        onClearAuthor = { onAction(RecentReviewsAction.ClearAuthor) },
        onDismiss = { openedFilter = null }
    )
}
