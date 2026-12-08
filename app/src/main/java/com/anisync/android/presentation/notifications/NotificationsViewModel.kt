package com.anisync.android.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.NotificationBadgeStore
import com.anisync.android.data.NotificationPreferences
import com.anisync.android.data.NotificationReadStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.media.VideoThumbnailCache
import com.anisync.android.domain.FollowRequestNotification
import com.anisync.android.domain.FollowRequestRepository
import com.anisync.android.domain.GetNotificationsUseCase
import com.anisync.android.domain.Notification
import com.anisync.android.domain.NotificationFilter
import com.anisync.android.domain.NotificationReadState
import com.anisync.android.domain.Result
import com.anisync.android.domain.parser.RichTextPlainText
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.util.RevisitCooldown
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The inbox.
 *
 * Read state is not derived here. It belongs to [NotificationReadStore], which persists it per
 * account, so leaving the screen, killing the process or receiving a new notification cannot turn
 * an already-read row new again. This ViewModel only reports what the user did (opened a row,
 * marked the inbox read) and rebuilds entries whenever the stored state or grouping preference changes.
 */
@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val getNotifications: GetNotificationsUseCase,
    private val badgeStore: NotificationBadgeStore,
    private val readStore: NotificationReadStore,
    private val notificationPreferences: NotificationPreferences,
    private val followRequests: FollowRequestRepository,
    private val toastManager: ToastManager,
    /** First frames of posted videos, handed to the cards through the screen. */
    val videoThumbnails: VideoThumbnailCache
) : ViewModel() {

    /** Read state of the account active now. An account switch rebuilds this ViewModel. */
    private val readState: StateFlow<NotificationReadState> = readStore.state()

    /**
     * Rows read from inside an open card on this visit. They stay in New until the inbox is left or
     * refreshed, or their card is opened, so a card never jumps to Earlier while it is being read.
     */
    @Volatile
    private var readInPlace: Set<Int> = emptySet()

    private val _uiState = MutableStateFlow(
        NotificationsUiState(
            groupingEnabled = notificationPreferences.inboxGroupingEnabled.value,
            readTrackingEnabled = notificationPreferences.inboxReadTrackingEnabled.value
        )
    )
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    /** The next request's step in the page schedule, counting from 1. */
    private var nextStep = 1
    private var loadJob: Job? = null

    /** A filter's list kept for a return to it. Its [entries] are null once they need building again. */
    private data class FilterSnapshot(
        val items: List<Notification>,
        val entries: List<NotificationEntry>?,
        val nextStep: Int,
        val hasNextPage: Boolean
    )

    private val snapshots = mutableMapOf<NotificationFilter, FilterSnapshot>()

    /**
     * When each filter's first page last came back. A chip tapped again inside
     * [Lifetimes.INBOX_FILTER] shows the page it holds and asks for nothing, and a pull right after
     * a page has nothing newer to bring.
     */
    private val fetched = mutableMapOf<NotificationFilter, RevisitCooldown>()

    private fun fetchedFor(filter: NotificationFilter) =
        fetched.getOrPut(filter) { RevisitCooldown({ Lifetimes.INBOX_FILTER }) }

    /**
     * The unfiltered list. Placing the watermark is only ever done from this one: a filtered page
     * is a subset of the same ids, so a count taken over the whole inbox would land in the wrong
     * place on it.
     */
    private var unfiltered: List<Notification> = emptyList()
    private var unfilteredHasMore = true

    private var markedOnOpen = false

    /** With tracking off, the visit itself reads the inbox, once. */
    private var clearedOnOpen = false

    init {
        viewModelScope.launch { readState.collect { rebuildEntries() } }
        viewModelScope.launch {
            notificationPreferences.inboxGroupingEnabled.collect { enabled ->
                if (_uiState.value.groupingEnabled != enabled) {
                    _uiState.update { it.copy(groupingEnabled = enabled) }
                    rebuildEntries()
                }
            }
        }
        viewModelScope.launch {
            notificationPreferences.inboxReadTrackingEnabled.collect { enabled ->
                _uiState.update { it.copy(readTrackingEnabled = enabled) }
                // Switched on while the inbox is open: the record was dropped when it went off, so
                // it needs placing again before the list can say what is new.
                if (enabled) badgeStore.serverUnreadCount.value?.let { count -> anchor(count) }
                rebuildEntries()
            }
        }
        // An account this device has no record of needs AniList's unread count to place its first
        // watermark, and a cold open can reach the inbox before anything has fetched one.
        viewModelScope.launch {
            badgeStore.serverUnreadCount.filterNotNull().collect { anchor(it) }
        }
        if (badgeStore.serverUnreadCount.value == null) {
            viewModelScope.launch { badgeStore.refresh() }
        }
        readStore.syncBadge()
        readStore.retryPendingReset()
        load(reset = true, isInitial = true)
    }

    fun onAction(action: NotificationsAction) {
        when (action) {
            is NotificationsAction.SetFilter -> selectFilter(action.filter)
            NotificationsAction.Refresh -> {
                if (fetchedFor(_uiState.value.filter).due(Lifetimes.PULL_COOLDOWN)) {
                    releaseReadInPlace()
                    load(reset = true, isInitial = false, refreshing = true)
                }
            }
            NotificationsAction.LoadNextPage -> {
                val s = _uiState.value
                if (!s.hasNextPage || s.isLoading || s.isPaginating || s.isRefreshing) return
                load(reset = false, isInitial = false)
            }
            NotificationsAction.Retry -> load(reset = true, isInitial = true)
            NotificationsAction.MarkAllRead -> markAllRead()
            is NotificationsAction.MarkRead -> markRead(action.key)
            is NotificationsAction.MarkNotificationsRead -> markNotificationsRead(action.notificationIds)
            is NotificationsAction.AnswerFollowRequest -> answerFollowRequest(action.userId, action.accept)
        }
    }

    private fun answerFollowRequest(userId: Int, accept: Boolean) {
        if (userId in _uiState.value.answeringFollowRequests) return
        val name = _uiState.value.items
            .firstNotNullOfOrNull { (it as? FollowRequestNotification)?.user?.takeIf { user -> user.id == userId } }
            ?.name
            .orEmpty()
        _uiState.update { it.copy(answeringFollowRequests = it.answeringFollowRequests + userId) }
        viewModelScope.launch {
            val result = if (accept) followRequests.approve(userId) else followRequests.decline(userId)
            _uiState.update { it.copy(answeringFollowRequests = it.answeringFollowRequests - userId) }
            when (result) {
                is Result.Success -> {
                    settleFollowRequest(userId)
                    toastManager.showToast(
                        ToastType.SUCCESS,
                        if (accept) R.string.follow_request_accepted_toast else R.string.follow_request_declined_toast,
                        name
                    )
                }
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    /** An answered request loses its buttons in every list the inbox holds. */
    private fun settleFollowRequest(userId: Int) {
        fun List<Notification>.settled() = map {
            if (it is FollowRequestNotification && it.user?.id == userId) it.copy(pending = false) else it
        }
        unfiltered = unfiltered.settled()
        snapshots.replaceAll { _, snapshot -> snapshot.copy(items = snapshot.items.settled(), entries = null) }
        _uiState.update { current ->
            val items = current.items.settled()
            current.copy(items = items).withEntries(entriesFor(items, current))
        }
    }

    /**
     * Everything in the inbox, not only what the current filter shows. The reset query the store
     * fires returns page one unfiltered, which corrects the watermark if this list was narrow.
     */
    private fun markAllRead() {
        if (!_uiState.value.readTrackingEnabled) return
        releaseReadInPlace()
        readStore.markAllRead(known())
    }

    private fun markRead(key: String) {
        if (!_uiState.value.readTrackingEnabled) return
        val entry = _uiState.value.entries.firstOrNull { it.key == key } ?: return
        if (!entry.isUnread) return
        releaseReadInPlace(entry.all)
        // The whole inbox goes with it: reading the last unread row is what lets the store report
        // the inbox read to AniList, and only this list can say whether it was the last one.
        readStore.markRead(entry.all, known())
    }

    private fun markNotificationsRead(notificationIds: List<Int>) {
        if (!_uiState.value.readTrackingEnabled || notificationIds.isEmpty()) return
        val idSet = notificationIds.toSet()
        val allKnown = known()
        val state = readState.value
        val targets = allKnown.filter { it.id in idSet && state.isUnread(it) }
        if (targets.isEmpty()) return
        readInPlace = readInPlace + targets.map { it.id }
        readStore.markRead(targets, allKnown)
    }

    /** Lets rows kept by [readInPlace] move to Earlier, all of them or those of one card. */
    private fun releaseReadInPlace(rows: List<Notification>? = null) {
        if (readInPlace.isEmpty()) return
        readInPlace = if (rows == null) emptySet() else readInPlace - rows.mapTo(HashSet()) { it.id }
        rebuildEntries()
    }

    /** Everything loaded, across filters. Unread rows are the newest, so they are all in here. */
    private fun known(): List<Notification> =
        (unfiltered + _uiState.value.items).distinctBy { it.id }

    private fun anchor(serverUnreadCount: Int) {
        if (!_uiState.value.readTrackingEnabled) return
        if (readState.value.anchored) return
        if (unfiltered.isEmpty() && unfilteredHasMore) return
        readStore.anchor(unfiltered, serverUnreadCount, unfilteredHasMore)
    }

    /** Rebuilds the visible list now. A cached filter waits until it is shown again. */
    private fun rebuildEntries() {
        val rebuilt = entriesFor(_uiState.value.items)
        _uiState.update { it.withEntries(rebuilt) }
        snapshots.replaceAll { _, snapshot -> snapshot.copy(entries = null) }
    }

    /** [items] as inbox rows, under the read state and grouping setting of [state]. */
    private fun entriesFor(
        items: List<Notification>,
        state: NotificationsUiState = _uiState.value
    ): List<NotificationEntry> = buildNotificationEntries(
        items = items,
        readState = readState.value.takeIf { state.readTrackingEnabled },
        groupingEnabled = state.groupingEnabled,
        readInPlace = readInPlace
    )

    private fun NotificationsUiState.withEntries(
        entries: List<NotificationEntry>
    ): NotificationsUiState {
        val (new, earlier) = entries.partition { it.isUnread }
        return copy(
            entries = entries,
            newEntries = new,
            earlierEntries = earlier,
            unreadNotificationCount = new.sumOf { entry -> entry.all.count { it.id !in readInPlace } }
        )
    }

    private fun selectFilter(filter: NotificationFilter) {
        val current = _uiState.value
        if (filter == current.filter) return

        loadJob?.cancel()
        // Preserve current filter's loaded data so the user can return to it instantly.
        if (current.items.isNotEmpty()) {
            snapshots[current.filter] = FilterSnapshot(
                items = current.items,
                entries = current.entries,
                nextStep = nextStep,
                hasNextPage = current.hasNextPage
            )
        }

        val cached = snapshots[filter]
        if (cached != null) {
            nextStep = cached.nextStep
            _uiState.update {
                it.copy(
                    filter = filter,
                    items = cached.items,
                    hasNextPage = cached.hasNextPage,
                    isLoading = false,
                    isRefreshing = false,
                    isPaginating = false,
                    errorMessage = null
                ).withEntries(cached.entries ?: entriesFor(cached.items, it))
            }
            // Silent background refresh, no spinner, unless the page came back inside its window.
            if (fetchedFor(filter).due()) load(reset = true, isInitial = false, quiet = true)
        } else {
            nextStep = 1
            _uiState.update {
                it.copy(
                    filter = filter,
                    items = emptyList(),
                    hasNextPage = true,
                    isLoading = true,
                    isRefreshing = false,
                    isPaginating = false,
                    errorMessage = null
                ).withEntries(emptyList())
            }
            load(reset = true, isInitial = true)
        }
    }

    private fun load(
        reset: Boolean,
        isInitial: Boolean,
        refreshing: Boolean = false,
        quiet: Boolean = false
    ) {
        loadJob?.cancel()
        if (reset) nextStep = 1

        if (!quiet) {
            _uiState.update {
                it.copy(
                    isLoading = isInitial,
                    isRefreshing = refreshing,
                    isPaginating = !isInitial && !refreshing,
                    errorMessage = null
                )
            }
        }

        val filter = _uiState.value.filter
        // Reading the inbox is not the same as reading the notifications in it, so a page never
        // resets the unread count. The exception is read tracking being off, where the visit is the
        // only thing left that can mark anything read.
        val resetCount = !_uiState.value.readTrackingEnabled &&
            !clearedOnOpen &&
            filter == NotificationFilter.ALL

        loadJob = viewModelScope.launch {
            val result = getNotifications.getPage(
                step = nextStep,
                typeFilter = filter.types,
                resetUnreadCount = resetCount
            )
            // Late response from a previous filter, drop it.
            if (_uiState.value.filter != filter) return@launch

            when (result) {
                is Result.Success -> {
                    val page = result.data
                    val state = _uiState.value
                    if (reset) fetchedFor(filter).fetched()
                    // Dedupe by id: new notifications push older ones across page boundaries, so a
                    // page can re-deliver an item already held.
                    val merged =
                        if (reset) page.items
                        else (state.items + page.items).distinctBy { it.id }

                    if (filter == NotificationFilter.ALL) {
                        unfiltered = merged
                        unfilteredHasMore = page.hasNextPage
                        badgeStore.serverUnreadCount.value?.let { anchor(it) }
                    }
                    if (resetCount) {
                        clearedOnOpen = true
                        badgeStore.markedAllRead()
                    }

                    val current = _uiState.value
                    val grouped = withContext(Dispatchers.Default) {
                        // Cards flatten these while composing, so the parse happens here instead.
                        page.items.forEach { it.richTextBodies().forEach(RichTextPlainText::preview) }
                        entriesFor(merged, current)
                    }

                    _uiState.update {
                        it.copy(
                            items = merged,
                            isLoading = false,
                            isRefreshing = false,
                            isPaginating = false,
                            hasNextPage = page.hasNextPage,
                            errorMessage = null
                        ).withEntries(grouped)
                    }
                    snapshots[filter] = FilterSnapshot(
                        items = merged,
                        entries = _uiState.value.entries,
                        nextStep = if (page.hasNextPage) nextStep + 1 else nextStep,
                        hasNextPage = page.hasNextPage
                    )
                    if (page.hasNextPage) nextStep++
                    markOnOpenIfRequested(filter, merged)
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isPaginating = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    /** Opt-in: the visit marks the inbox read, the way the AniList site behaves. */
    private fun markOnOpenIfRequested(filter: NotificationFilter, items: List<Notification>) {
        if (markedOnOpen || filter != NotificationFilter.ALL) return
        if (!_uiState.value.readTrackingEnabled) return
        if (!notificationPreferences.inboxMarkReadOnOpen.value) return
        markedOnOpen = true
        readStore.markAllRead(items)
    }
}
