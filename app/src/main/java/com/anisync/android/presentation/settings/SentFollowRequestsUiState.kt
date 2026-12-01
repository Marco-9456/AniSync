package com.anisync.android.presentation.settings

import com.anisync.android.domain.SocialUser

data class SentFollowRequestsUiState(
    val users: List<SocialUser> = emptyList(),
    val hasNextPage: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val loadFailed: Boolean = false,
    /** Requests being withdrawn, so their buttons wait. */
    val cancelling: Set<Int> = emptySet()
)

sealed interface SentFollowRequestsAction {
    data object Retry : SentFollowRequestsAction
    data object LoadMore : SentFollowRequestsAction
    data class Cancel(val user: SocialUser) : SentFollowRequestsAction
}
