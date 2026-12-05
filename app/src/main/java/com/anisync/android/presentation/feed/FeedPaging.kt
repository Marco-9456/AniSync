package com.anisync.android.presentation.feed

/** How many items from the end the list starts asking for the next page. */
internal const val LOAD_AHEAD = 4

/**
 * Whether the item at [index] of [size] is close enough to the end to ask for the next page. A page
 * that failed is not asked for again until the reader scrolls, see [FeedAction.RetryLoadMore].
 */
internal fun FeedUiState.wantsNextPage(index: Int, size: Int): Boolean =
    index >= size - LOAD_AHEAD && hasNextPage && !isLoading && !isPaginating && !paginationFailed

/**
 * The state after a request for [step] failed. A later page that failed holds paging, so a list that
 * still shows its last items does not ask again on its own every time it recomposes. A silent refresh
 * of a drawn feed fails quietly and leaves the error it already had.
 */
internal fun FeedUiState.afterFailedLoad(
    step: Int,
    silent: Boolean,
    message: String?,
    code: Int?,
): FeedUiState {
    val quiet = silent && items.isNotEmpty()
    return copy(
        isLoading = false,
        isRefreshing = false,
        isPaginating = false,
        errorMessage = if (quiet) errorMessage else message,
        errorCode = if (quiet) errorCode else code,
        paginationFailed = paginationFailed || step > 1,
    )
}
