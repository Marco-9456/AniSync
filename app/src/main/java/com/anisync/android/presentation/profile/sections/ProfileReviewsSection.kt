package com.anisync.android.presentation.profile.sections

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.domain.MediaReview
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import com.anisync.android.presentation.components.ReviewCard
import com.anisync.android.presentation.profile.ProfileUiState
import com.anisync.android.presentation.profile.components.LoadFailedState
import com.anisync.android.presentation.util.selectedPaneItem

fun LazyListScope.profileReviewsTab(
    uiState: ProfileUiState,
    modifier: Modifier = Modifier,
    onUserClick: (String) -> Unit = {},
    onReviewClick: (MediaReview) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
    selectedReviewId: Int? = null,
) {
    if (uiState.isReviewsLoading && uiState.reviews.isEmpty()) {
        item(key = "reviews_loading") {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                AppCircularProgressIndicator()
            }
        }
        return
    }

    if (uiState.reviewsErrorMessage != null && uiState.reviews.isEmpty()) {
        item(key = "reviews_error") {
            LoadFailedState(
                title = stringResource(R.string.forum_empty_failed_title),
                description = uiState.reviewsErrorMessage,
                onRetry = onRetry
            )
        }
        return
    }

    if (uiState.reviews.isEmpty()) {
        item(key = "reviews_empty") {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.profile_placeholder_reviews),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    itemsIndexed(
        items = uiState.reviews,
        key = { _, it -> "user_review_${it.id}" }
    ) { index, review ->
        if (index >= uiState.reviews.size - 4 &&
            uiState.reviewsHasNextPage &&
            !uiState.isReviewsPaginating
        ) {
            LaunchedEffect(index) { onLoadMore() }
        }
        ReviewCard(
            review = review,
            onClick = { onReviewClick(review) },
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .selectedPaneItem(selected = review.id == selectedReviewId)
                .animateItem(),
            onUserClick = onUserClick
        )
    }

    if (uiState.isReviewsPaginating) {
        item(key = "reviews_paginating") {
            ReviewsPaginatingSpinner()
        }
    }
}

@Composable
private fun ReviewsPaginatingSpinner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        AppCircularProgressIndicator()
    }
}
