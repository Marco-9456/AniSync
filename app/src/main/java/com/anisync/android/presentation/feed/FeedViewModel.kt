package com.anisync.android.presentation.feed

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.account.AccountManager
import com.anisync.android.data.util.AppLocale
import com.anisync.android.domain.ActivityEventBus
import com.anisync.android.domain.ActivityRepository
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.ActivityUpdate
import com.anisync.android.domain.FeedFilter
import com.anisync.android.domain.FeedPage
import com.anisync.android.domain.FeedRepository
import com.anisync.android.domain.FeedScope
import com.anisync.android.domain.MainTab
import com.anisync.android.domain.Result
import com.anisync.android.domain.TabReselectBus
import com.anisync.android.domain.observeTab
import com.anisync.android.domain.UserOptionsRepository
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PAGE_SIZE = 25

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val feedRepository: FeedRepository,
    private val activityRepository: ActivityRepository,
    private val activityEventBus: ActivityEventBus,
    private val accountManager: AccountManager,
    private val appSettings: AppSettings,
    private val userOptionsRepository: UserOptionsRepository,
    private val toastManager: ToastManager,
    @ApplicationContext private val context: Context,
    tabReselectBus: TabReselectBus
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        FeedUiState(
            viewerId = accountManager.activeAccount.value?.id,
            scope = appSettings.lastFeedScope.value,
            filter = appSettings.feedFilter.value,
            mediaType = appSettings.feedMediaType.value,
            groupListUpdates = appSettings.groupFeedListUpdates.value
        )
    )
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    init {
        tabReselectBus.observeTab(
            tab = MainTab.FEED,
            scope = viewModelScope,
            onScrollToTop = { _uiState.update { it.copy(scrollToTopRequest = it.scrollToTopRequest + 1) } }
        )
    }

    private val _actions = Channel<FeedAction>(Channel.BUFFERED)
    val actions: Flow<FeedAction> = _actions.receiveAsFlow()

    private var hasLoadedInitially = false
    private var loadJob: Job? = null

    init {
        // Which cards offer edit and delete follows the signed-in account, which switching accounts
        // changes under us.
        viewModelScope.launch {
            accountManager.activeAccount.collect { account ->
                _uiState.update { it.copy(viewerId = account?.id) }
            }
        }

        // The account's merge window is the server-side half of grouping, so the feed menu shows
        // whatever the options screen last synced rather than asking AniList again.
        viewModelScope.launch {
            userOptionsRepository.cachedOptions.collect { options ->
                _uiState.update { it.copy(activityMergeMinutes = options?.activityMergeTime) }
            }
        }

        // Reflect like / subscribe / reply / delete made on the activity detail
        // screen (or elsewhere) back onto the cached feed items without a refetch.
        viewModelScope.launch {
            activityEventBus.events.collect { u ->
                if (u.created) {
                    // A new status was posted from the full-screen composer; the feed has no
                    // item to patch, so reload page 1 to pull it in.
                    load(page = 1, replaceExisting = true)
                    return@collect
                }
                _uiState.update { state ->
                    if (u.deleted) {
                        state.copy(items = state.items.filterNot { it.id == u.id }
                            .toPersistentList())
                    } else {
                        state.copy(
                            items = state.items.map { item ->
                                if (item.id == u.id) {
                                    item.copy(
                                        isLiked = u.isLiked ?: item.isLiked,
                                        likeCount = u.likeCount ?: item.likeCount,
                                        isSubscribed = u.isSubscribed ?: item.isSubscribed,
                                        replyCount = u.replyCount ?: item.replyCount
                                    )
                                } else {
                                    item
                                }
                            }.toPersistentList()
                        )
                    }
                }
            }
        }
    }

    fun onScreenVisible() {
        if (hasLoadedInitially) {
            // Coming back to a feed that is already drawn: refresh underneath it and let the reader
            // decide when to jump, rather than reshuffling what they are in the middle of reading.
            // A load already on its way owns the screen — cancelling it for this one would strand
            // the spinner it put up.
            val state = _uiState.value
            if (state.isLoading || state.isRefreshing || state.isPaginating) return
            load(page = 1, replaceExisting = true, silent = true)
            return
        }
        hasLoadedInitially = true
        load(page = 1)
    }

    fun onAction(action: FeedAction) {
        when (action) {
            is FeedAction.Refresh -> {
                _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
                load(page = 1, replaceExisting = true)
            }

            is FeedAction.LoadMore -> {
                val s = _uiState.value
                if (!s.hasNextPage || s.isLoading || s.isPaginating) return
                _uiState.update { it.copy(isPaginating = true) }
                load(page = s.currentPage + 1)
            }

            is FeedAction.OnFilterChange -> {
                if (_uiState.value.filter == action.filter) return
                appSettings.setFeedFilter(action.filter)
                _uiState.update {
                    it.copy(
                        filter = action.filter,
                        items = persistentListOf(),
                        hasNextPage = false,
                        currentPage = 1,
                        isLoading = true,
                        isRefreshing = false,
                        isPaginating = false,
                        errorMessage = null
                    )
                }
                load(page = 1, replaceExisting = true)
            }

            is FeedAction.OnScopeChange -> {
                if (_uiState.value.scope == action.scope) return
                appSettings.setLastFeedScope(action.scope)
                _uiState.update {
                    it.copy(
                        scope = action.scope,
                        items = persistentListOf(),
                        hasNextPage = false,
                        currentPage = 1,
                        isLoading = true,
                        isRefreshing = false,
                        isPaginating = false,
                        errorMessage = null
                    )
                }
                load(page = 1, replaceExisting = true)
            }

            is FeedAction.OnListTypeChange -> {
                val current = _uiState.value
                if (current.filter == FeedFilter.LIST && current.mediaType == action.mediaType) return
                appSettings.setFeedFilter(FeedFilter.LIST)
                appSettings.setFeedMediaType(action.mediaType)
                _uiState.update {
                    it.copy(
                        filter = FeedFilter.LIST,
                        mediaType = action.mediaType,
                        items = persistentListOf(),
                        hasNextPage = false,
                        currentPage = 1,
                        isLoading = true,
                        isRefreshing = false,
                        isPaginating = false,
                        errorMessage = null
                    )
                }
                load(page = 1, replaceExisting = true)
            }

            is FeedAction.DismissNewActivity -> {
                val state = _uiState.value
                // Reaching the top only answers the pill when the new activity is up there.
                if (state.newActivityCount == 0 || state.newActivityNeedsReload) return
                _uiState.update { it.copy(newActivityCount = 0) }
            }

            is FeedAction.ShowNewActivity -> {
                if (!_uiState.value.newActivityNeedsReload) {
                    onAction(FeedAction.DismissNewActivity)
                    return
                }
                _uiState.update { it.copy(newActivityCount = 0, newActivityNeedsReload = false) }
                onAction(FeedAction.Refresh)
            }

            is FeedAction.ToggleGroupListUpdates -> {
                val grouped = !_uiState.value.groupListUpdates
                appSettings.setGroupFeedListUpdates(grouped)
                _uiState.update { it.copy(groupListUpdates = grouped) }
            }

            is FeedAction.ToggleSubscribe -> toggleSubscribe(action.activityId)

            is FeedAction.ToggleLike -> toggleLike(action.activityId)

            is FeedAction.ToggleReplies -> toggleReplies(action.activityId)

            is FeedAction.RetryReplies -> loadInlineReplies(action.activityId)

            is FeedAction.UpdateReplyDraft -> _uiState.update { state ->
                state.copy(replyDrafts = state.replyDrafts + (action.activityId to action.text))
            }

            is FeedAction.SubmitInlineReply -> submitInlineReply(action.activityId)

            is FeedAction.ToggleReplyLike -> toggleReplyLike(action.activityId, action.replyId)

            is FeedAction.DeleteActivity -> deleteActivity(action.activityId)

            is FeedAction.EditActivity -> {
                val target = _uiState.value.items.firstOrNull { it.id == action.activityId } ?: return
                _uiState.update { it.copy(editingActivity = target) }
            }

            is FeedAction.DismissEdit -> {
                if (_uiState.value.isSavingEdit) return
                _uiState.update { it.copy(editingActivity = null) }
            }

            is FeedAction.SubmitEdit -> submitEdit(action.text)
        }
    }


    private fun toggleReplies(activityId: Int) {
        val current = _uiState.value
        if (current.expandedRepliesActivityId == activityId) {
            _uiState.update { it.copy(expandedRepliesActivityId = null) }
            return
        }
        _uiState.update { it.copy(expandedRepliesActivityId = activityId) }
        val latest = _uiState.value
        if (activityId !in latest.replyDetails && activityId !in latest.loadingReplyIds) {
            loadInlineReplies(activityId)
        }
    }

    private fun loadInlineReplies(activityId: Int) {
        _uiState.update { state ->
            state.copy(
                loadingReplyIds = state.loadingReplyIds + activityId,
                replyLoadErrors = state.replyLoadErrors - activityId
            )
        }
        viewModelScope.launch {
            when (val result = activityRepository.getActivity(activityId)) {
                is Result.Success -> _uiState.update { state ->
                    state.copy(
                        replyDetails = state.replyDetails + (activityId to result.data),
                        loadingReplyIds = state.loadingReplyIds - activityId,
                        replyLoadErrors = state.replyLoadErrors - activityId
                    )
                }
                is Result.Error -> _uiState.update { state ->
                    state.copy(
                        loadingReplyIds = state.loadingReplyIds - activityId,
                        replyLoadErrors = state.replyLoadErrors + (activityId to result.message)
                    )
                }
            }
        }
    }

    private fun submitInlineReply(activityId: Int) {
        val state = _uiState.value
        val text = state.replyDrafts[activityId].orEmpty().trim()
        if (text.isEmpty() || activityId in state.submittingReplyIds) return
        if (activityId !in state.replyDetails) return

        _uiState.update { it.copy(submittingReplyIds = it.submittingReplyIds + activityId) }
        viewModelScope.launch {
            when (val result = activityRepository.sendReply(activityId, text)) {
                is Result.Success -> {
                    _uiState.update { current ->
                        val detail = current.replyDetails[activityId] ?: return@update current
                        val updatedDetail = detail.copy(
                            replies = detail.replies + result.data,
                            replyCount = detail.replyCount + 1
                        )
                        current.copy(
                            replyDetails = current.replyDetails + (activityId to updatedDetail),
                            replyDrafts = current.replyDrafts + (activityId to ""),
                            submittingReplyIds = current.submittingReplyIds - activityId,
                            items = current.items.map { item ->
                                if (item.id == activityId) item.copy(
                                    replyCount = updatedDetail.replyCount,
                                    replyUserName = result.data.authorName,
                                    replyUserAvatarUrl = result.data.authorAvatarUrl,
                                    lastReplyId = result.data.id,
                                    repliedAt = result.data.createdAt
                                ) else item
                            }.toPersistentList()
                        )
                    }
                    activityEventBus.publish(
                        ActivityUpdate(
                            id = activityId,
                            replyCount = _uiState.value.replyDetails[activityId]?.replyCount
                        )
                    )
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(submittingReplyIds = it.submittingReplyIds - activityId)
                    }
                    showResultError(result)
                }
            }
        }
    }

    private fun toggleReplyLike(activityId: Int, replyId: Int) {
        val state = _uiState.value
        val detail = state.replyDetails[activityId] ?: return
        val reply = detail.replies.firstOrNull { it.id == replyId } ?: return
        if (replyId in state.pendingReplyLikeIds) return

        val wasLiked = reply.isLiked
        val optimisticCount = (reply.likeCount + if (wasLiked) -1 else 1).coerceAtLeast(0)
        _uiState.update { current ->
            val currentDetail = current.replyDetails[activityId] ?: return@update current
            current.copy(
                replyDetails = current.replyDetails + (
                    activityId to currentDetail.copy(
                        replies = currentDetail.replies.map {
                            if (it.id == replyId) it.copy(isLiked = !wasLiked, likeCount = optimisticCount) else it
                        }
                    )
                ),
                pendingReplyLikeIds = (current.pendingReplyLikeIds + replyId).toPersistentSet()
            )
        }

        viewModelScope.launch {
            val result = activityRepository.toggleReplyLike(replyId)
            _uiState.update { current ->
                val currentDetail = current.replyDetails[activityId]
                val pending = (current.pendingReplyLikeIds - replyId).toPersistentSet()
                when (result) {
                    is Result.Success -> {
                        val server = result.data
                        current.copy(
                            replyDetails = if (currentDetail == null) current.replyDetails else
                                current.replyDetails + (
                                    activityId to currentDetail.copy(
                                        replies = currentDetail.replies.map {
                                            if (it.id == replyId) it.copy(
                                                isLiked = server.isLiked,
                                                likeCount = server.likeCount
                                            ) else it
                                        }
                                    )
                                ),
                            pendingReplyLikeIds = pending
                        )
                    }
                    is Result.Error -> current.copy(
                        replyDetails = if (currentDetail == null) current.replyDetails else
                            current.replyDetails + (
                                activityId to currentDetail.copy(
                                    replies = currentDetail.replies.map {
                                        if (it.id == replyId) it.copy(isLiked = wasLiked, likeCount = reply.likeCount) else it
                                    }
                                )
                            ),
                        pendingReplyLikeIds = pending
                    )
                }
            }
            if (result is Result.Error) showResultError(result)
        }
    }

    private fun submitEdit(text: String) {
        val target = _uiState.value.editingActivity ?: return
        if (_uiState.value.isSavingEdit) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        _uiState.update { it.copy(isSavingEdit = true) }
        viewModelScope.launch {
            val result = when (target.type) {
                ActivityType.TEXT ->
                    activityRepository.saveTextActivity(trimmed, id = target.id)
                ActivityType.MESSAGE -> {
                    val recipientId = target.recipientId
                    if (recipientId == null) {
                        Result.Error(AppLocale.wrap(context).getString(R.string.missing_recipient))
                    } else {
                        activityRepository.saveMessageActivity(
                            id = target.id,
                            recipientId = recipientId,
                            message = trimmed,
                            isPrivate = target.isPrivate
                        )
                    }
                }
                else -> Result.Error(AppLocale.wrap(context).getString(R.string.cannot_edit_activity_type))
            }
            when (result) {
                is Result.Success -> {
                    toastManager.showToast(ToastType.SUCCESS, R.string.activity_updated)
                    // The saved copy goes where the old one was. Reloading page 1 for it dropped
                    // the pages below, and the edited activity with them when it sat that deep.
                    val saved = result.data
                    _uiState.update { state ->
                        state.copy(
                            isSavingEdit = false,
                            editingActivity = null,
                            items = state.items.map { if (it.id == saved.id) saved else it }
                                .toPersistentList()
                        )
                    }
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isSavingEdit = false) }
                    showResultError(result)
                }
            }
        }
    }

    private fun toggleLike(activityId: Int) {
        val current = _uiState.value.items.firstOrNull { it.id == activityId } ?: return
        if (_uiState.value.pendingLikeIds.contains(activityId)) return
        val wasLiked = current.isLiked

        _uiState.update { state ->
            state.copy(
                items = state.items.map {
                    if (it.id == activityId) {
                        it.copy(
                            isLiked = !wasLiked,
                            likeCount = (it.likeCount + if (wasLiked) -1 else 1).coerceAtLeast(0)
                        )
                    } else it
                }.toPersistentList(),
                pendingLikeIds = (state.pendingLikeIds + activityId).toPersistentSet()
            )
        }
        activityEventBus.publish(
            ActivityUpdate(
                id = activityId,
                isLiked = !wasLiked,
                likeCount = (current.likeCount + if (wasLiked) -1 else 1).coerceAtLeast(0)
            )
        )

        viewModelScope.launch {
            val result = activityRepository.toggleActivityLike(activityId)
            _uiState.update { state ->
                val pending = (state.pendingLikeIds - activityId).toPersistentSet()
                when (result) {
                    is Result.Success -> {
                        val server = result.data
                        state.copy(
                            items = state.items.map {
                                if (it.id == activityId) {
                                    it.copy(isLiked = server.isLiked, likeCount = server.likeCount)
                                } else it
                            }.toPersistentList(),
                            pendingLikeIds = pending
                        )
                    }
                    is Result.Error -> state.copy(
                        items = state.items.map {
                            if (it.id == activityId) {
                                it.copy(
                                    isLiked = wasLiked,
                                    likeCount = current.likeCount
                                )
                            } else it
                        }.toPersistentList(),
                        pendingLikeIds = pending
                    )
                }
            }
            when (result) {
                is Result.Success -> activityEventBus.publish(
                    ActivityUpdate(
                        activityId,
                        isLiked = result.data.isLiked,
                        likeCount = result.data.likeCount
                    )
                )

                is Result.Error -> {
                    activityEventBus.publish(
                        ActivityUpdate(
                            activityId,
                            isLiked = wasLiked,
                            likeCount = current.likeCount
                        )
                    )
                    showResultError(result)
                }
            }
        }
    }

    private fun deleteActivity(activityId: Int) {
        if (_uiState.value.pendingDeleteIds.contains(activityId)) return
        val snapshot = _uiState.value.items
        val target = snapshot.firstOrNull { it.id == activityId } ?: return

        _uiState.update { state ->
            state.copy(
                items = state.items.filterNot { it.id == activityId }.toPersistentList(),
                pendingDeleteIds = (state.pendingDeleteIds + activityId).toPersistentSet()
            )
        }

        viewModelScope.launch {
            val result = activityRepository.deleteActivity(activityId)
            _uiState.update { state ->
                state.copy(pendingDeleteIds = (state.pendingDeleteIds - activityId).toPersistentSet())
            }
            when (result) {
                is Result.Success -> {
                    activityEventBus.publish(ActivityUpdate(activityId, deleted = true))
                    toastManager.showToast(ToastType.SUCCESS, R.string.activity_deleted)
                }
                is Result.Error -> {
                    // Restore the activity at its previous index
                    _uiState.update { state ->
                        val restored = state.items.toMutableList()
                        val originalIndex = snapshot.indexOfFirst { it.id == activityId }
                        if (originalIndex >= 0 && restored.none { it.id == activityId }) {
                            restored.add(originalIndex.coerceAtMost(restored.size), target)
                        }
                        state.copy(items = restored.toPersistentList())
                    }
                    showResultError(result)
                }
            }
        }
    }

    private fun toggleSubscribe(activityId: Int) {
        val current = _uiState.value.items.firstOrNull { it.id == activityId } ?: return
        val wasSubscribed = current.isSubscribed

        _uiState.update { state ->
            state.copy(
                items = state.items.map {
                    if (it.id == activityId) it.copy(isSubscribed = !wasSubscribed) else it
                }.toPersistentList()
            )
        }
        activityEventBus.publish(ActivityUpdate(activityId, isSubscribed = !wasSubscribed))

        viewModelScope.launch {
            val result = activityRepository.toggleSubscription(activityId, !wasSubscribed)
            if (result is Result.Error) {
                _uiState.update { state ->
                    state.copy(
                        items = state.items.map {
                            if (it.id == activityId) it.copy(isSubscribed = wasSubscribed) else it
                        }.toPersistentList()
                    )
                }
                activityEventBus.publish(ActivityUpdate(activityId, isSubscribed = wasSubscribed))
                showResultError(result)
            }
        }
    }

    /**
     * [silent] loads page 1 without the spinner and lays it over what is on screen rather than
     * replacing it. What it adds on top is what the "new activity" pill offers to scroll to.
     */
    private fun load(page: Int, replaceExisting: Boolean = false, silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (page == 1 && !silent && !_uiState.value.isRefreshing && !_uiState.value.isLoading) {
                _uiState.update { it.copy(isLoading = true) }
            }

            val state = _uiState.value

            // Signed out is a local fact, not a question for AniList: asking the network who the
            // viewer is turned every rate limit into "you follow nobody", because the lookup
            // answers null for a failed request and for a missing account alike.
            if (state.scope == FeedScope.FOLLOWING && accountManager.activeAccount.value == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isPaginating = false,
                        isAuthenticated = false,
                        items = persistentListOf(),
                        hasNextPage = false,
                        currentPage = 1,
                        errorMessage = null
                    )
                }
                return@launch
            }

            when (val result = feedRepository.getFeed(
                page = page,
                perPage = PAGE_SIZE,
                filter = state.filter,
                scope = state.scope,
                mediaType = state.mediaType
            )) {
                is Result.Success -> {
                    val data = result.data
                    _uiState.update { current ->
                        if (silent && current.items.isNotEmpty()) {
                            return@update current.withFirstPage(data)
                        }
                        val merged = if (replaceExisting || page == 1) {
                            data.items
                        } else {
                            (current.items + data.items).distinctBy { it.id }
                        }
                        current.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isPaginating = false,
                            isAuthenticated = true,
                            items = merged.toPersistentList(),
                            hasNextPage = data.hasNextPage,
                            currentPage = data.currentPage,
                            // Paging on down leaves the pill's offer standing.
                            newActivityCount = if (page == 1) 0 else current.newActivityCount,
                            newActivityNeedsReload = page != 1 && current.newActivityNeedsReload,
                            errorMessage = null,
                            errorCode = null
                        )
                    }
                }

                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isPaginating = false,
                            // A refresh that failed under a drawn feed keeps what is on screen;
                            // with nothing drawn there is nothing to protect, and silence would
                            // read as "no activity" rather than "this did not load".
                            errorMessage = if (silent && it.items.isNotEmpty()) {
                                it.errorMessage
                            } else {
                                result.message
                            },
                            errorCode = if (silent && it.items.isNotEmpty()) {
                                it.errorCode
                            } else {
                                result.code
                            }
                        )
                    }
                }
            }
        }
    }

    /**
     * A silent page 1 under a feed the reader may be pages into. Swapping the feed for page 1 threw
     * away every page below it, and the activity the reader had scrolled to went with them (#164).
     * The pages below keep their cursor. A page that cannot join leaves the feed as it is and has
     * the pill offer a reload.
     */
    private fun FeedUiState.withFirstPage(data: FeedPage): FeedUiState {
        val merged = mergeFirstPage(items, data.items)
            ?: return copy(newActivityCount = data.items.size, newActivityNeedsReload = true)
        val known = items.mapTo(mutableSetOf()) { it.id }
        return copy(
            isAuthenticated = true,
            items = merged.toPersistentList(),
            newActivityCount = merged.count { it.id !in known },
            newActivityNeedsReload = false,
            errorMessage = null,
            errorCode = null
        )
    }

    private fun showResultError(result: Result.Error) {
        toastManager.showResultError(result)
    }
}
