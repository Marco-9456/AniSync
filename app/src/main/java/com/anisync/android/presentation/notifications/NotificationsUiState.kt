package com.anisync.android.presentation.notifications

import com.anisync.android.domain.Notification
import com.anisync.android.domain.NotificationFilter

data class NotificationsUiState(
    val items: List<Notification> = emptyList(),
    val entries: List<NotificationEntry> = emptyList(),
    /** [entries] split by read state, so the screen renders sections rather than deriving them. */
    val newEntries: List<NotificationEntry> = emptyList(),
    val earlierEntries: List<NotificationEntry> = emptyList(),
    /** Total unread notifications across [newEntries], matching the Profile bell badge. */
    val unreadNotificationCount: Int = 0,
    val filter: NotificationFilter = NotificationFilter.ALL,
    val groupingEnabled: Boolean = true,
    /**
     * Whether the inbox keeps read state at all. Off means no New section, no Mark all read and no
     * dots: opening the inbox is what clears the count, the way the website behaves.
     */
    val readTrackingEnabled: Boolean = true,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isPaginating: Boolean = false,
    val hasNextPage: Boolean = true,
    val errorMessage: String? = null,
    /** People whose follow request is being answered, so their buttons wait. */
    val answeringFollowRequests: Set<Int> = emptySet()
)

sealed interface NotificationsAction {
    data class SetFilter(val filter: NotificationFilter) : NotificationsAction
    data object Refresh : NotificationsAction
    data object LoadNextPage : NotificationsAction
    data object Retry : NotificationsAction
    data object MarkAllRead : NotificationsAction
    /** One row was opened, which reads every notification inside it. [key] is [NotificationEntry.key]. */
    data class MarkRead(val key: String) : NotificationsAction
    /** Specific notifications inside an expanded group were opened without reading the whole group. */
    data class MarkNotificationsRead(val notificationIds: List<Int>) : NotificationsAction
    data class AnswerFollowRequest(val userId: Int, val accept: Boolean) : NotificationsAction
}
