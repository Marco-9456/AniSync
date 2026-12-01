package com.anisync.android.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.domain.FollowRequestRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.SocialUser
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SentFollowRequestsViewModel @Inject constructor(
    private val followRequests: FollowRequestRepository,
    private val toastManager: ToastManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SentFollowRequestsUiState())
    val uiState: StateFlow<SentFollowRequestsUiState> = _uiState.asStateFlow()

    init {
        load(more = false)
    }

    fun onAction(action: SentFollowRequestsAction) {
        when (action) {
            SentFollowRequestsAction.Retry -> load(more = false)
            SentFollowRequestsAction.LoadMore -> load(more = true)
            is SentFollowRequestsAction.Cancel -> cancel(action.user)
        }
    }

    /** A withdrawn request leaves AniList's list, so the next page starts after the rows that are left. */
    private fun load(more: Boolean) {
        val current = _uiState.value
        if (more && (current.isLoadingMore || !current.hasNextPage)) return
        val loaded = if (more) current.users else emptyList()
        val page = loaded.size / FollowRequestRepository.PER_PAGE + 1
        _uiState.update {
            if (more) it.copy(isLoadingMore = true) else it.copy(isLoading = true, loadFailed = false)
        }
        viewModelScope.launch {
            when (val result = followRequests.sent(page)) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        users = (loaded + result.data.users).distinctBy { user -> user.id },
                        hasNextPage = result.data.hasNextPage,
                        isLoading = false,
                        isLoadingMore = false
                    )
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isLoading = false, isLoadingMore = false, loadFailed = !more) }
                    if (more) toastManager.showResultError(result)
                }
            }
        }
    }

    private fun cancel(user: SocialUser) {
        if (user.id in _uiState.value.cancelling) return
        _uiState.update { it.copy(cancelling = it.cancelling + user.id) }
        viewModelScope.launch {
            val result = followRequests.cancel(user.id)
            _uiState.update { it.copy(cancelling = it.cancelling - user.id) }
            when (result) {
                is Result.Success -> {
                    _uiState.update { state -> state.copy(users = state.users.filterNot { it.id == user.id }) }
                    toastManager.showToast(ToastType.SUCCESS, R.string.profile_follow_request_cancelled)
                }
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }
}
