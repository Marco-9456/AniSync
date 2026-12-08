package com.anisync.android.presentation.notifications

import com.anisync.android.domain.ActivityLikeNotification
import com.anisync.android.domain.ActivityMentionNotification
import com.anisync.android.domain.ActivityMessageNotification
import com.anisync.android.domain.ActivityNotification
import com.anisync.android.domain.ActivityReplyLikeNotification
import com.anisync.android.domain.ActivityReplyNotification
import com.anisync.android.domain.ActivityReplySubscribedNotification
import com.anisync.android.domain.ActivitySnapshot
import com.anisync.android.domain.AiringNotification
import com.anisync.android.domain.CharacterSubmissionUpdateNotification
import com.anisync.android.domain.FollowRequestAcceptedNotification
import com.anisync.android.domain.FollowRequestNotification
import com.anisync.android.domain.FollowingNotification
import com.anisync.android.domain.MediaDataChangeNotification
import com.anisync.android.domain.MediaDeletionNotification
import com.anisync.android.domain.MediaMergeNotification
import com.anisync.android.domain.MediaSubmissionUpdateNotification
import com.anisync.android.domain.Notification
import com.anisync.android.domain.NotificationReadState
import com.anisync.android.domain.StaffSubmissionUpdateNotification
import com.anisync.android.domain.ThreadCommentLikeNotification
import com.anisync.android.domain.ThreadCommentMentionNotification
import com.anisync.android.domain.ThreadCommentNotification
import com.anisync.android.domain.ThreadCommentReplyNotification
import com.anisync.android.domain.ThreadCommentSubscribedNotification
import com.anisync.android.domain.ThreadLikeNotification
import com.anisync.android.domain.ThreadNotification
import com.anisync.android.domain.User

const val GROUP_WINDOW_SECONDS: Int = 48 * 60 * 60
private const val MAX_PURE_LIKE_ROWS = 15
private const val MAX_THREAD_SUBSCRIBED_ROWS = 4

enum class NotificationGroupKind {
    SINGLE,
    ACTIVITY,
    THREAD,
    FOLLOWS,
    AIRING,
}

/** Ordered from highest user signal to lowest, used for breakdown chips and actor ordering. */
enum class NotificationEventKind {
    MESSAGE,
    MENTION,
    REPLY,
    COMMENT,
    LIKE,
    FOLLOW,
}

data class EventBreakdownItem(
    val kind: NotificationEventKind,
    val count: Int,
)

/**
 * A logical row in the inbox: either one notification or a target-based group of related
 * notifications (activity, forum thread, follow burst, or multi-episode airing).
 */
data class NotificationEntry(
    val key: String,
    val representative: Notification,
    val all: List<Notification>,
    val actors: List<User>,
    val groupKind: NotificationGroupKind = NotificationGroupKind.SINGLE,
    val breakdown: List<EventBreakdownItem> = emptyList(),
    val isUnread: Boolean = false,
) {
    val count: Int get() = all.size
    val isGrouped: Boolean get() = count > 1
    val isMixed: Boolean get() = breakdown.size > 1

    /** Unread and read notifications never share an entry, so an unread entry is unread throughout. */
    val unreadCount: Int get() = if (isUnread) count else 0

    /** Whether the card opens into one row per notification. Airing groups only list their episodes. */
    val isExpandable: Boolean get() = isGrouped && groupKind != NotificationGroupKind.AIRING

    /** Distinct aired episode numbers sorted ascending when this entry represents an airing group. */
    fun airedEpisodes(): List<Int> = all
        .filterIsInstance<AiringNotification>()
        .map { it.episode }
        .distinct()
        .sorted()

    /** Picks the richest ActivitySnapshot across all members of an activity group. */
    fun bestActivitySnapshot(): ActivitySnapshot? = all.firstNotNullOfOrNull(::activitySnapshotOf)

    /** Picks a message preview if an ActivityMessageNotification is part of the group. */
    fun bestMessagePreview(): String? = all
        .filterIsInstance<ActivityMessageNotification>()
        .firstNotNullOfOrNull { it.messagePreview?.takeIf { text -> text.isNotBlank() } }

    /**
     * Picks the highest-priority comment notification inside a forum thread group so tapping the
     * collapsed card lands on the most relevant comment rather than an arbitrary thread like.
     */
    fun primaryThreadComment(): ThreadCommentNotification? = all
        .filterIsInstance<ThreadCommentNotification>()
        .minWithOrNull(
            compareBy<ThreadCommentNotification> { eventKindOf(it)?.ordinal ?: Int.MAX_VALUE }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
        )
}

/**
 * Builds the inbox entries from raw notifications.
 *
 * When [groupingEnabled] is false, every notification stays individual (matching AniList's flat
 * chronological stream). When true and [readState] is active, unread and read items are grouped
 * separately so new activity never drags already-read history back into the New section. Earlier
 * (and untracked) groups cap consecutive event gaps at [windowSeconds] so old pages do not pull
 * into recent cards.
 */
fun buildNotificationEntries(
    items: List<Notification>,
    readState: NotificationReadState?,
    groupingEnabled: Boolean,
    windowSeconds: Int = GROUP_WINDOW_SECONDS,
): List<NotificationEntry> {
    if (items.isEmpty()) return emptyList()

    val sorted = items.sortedWith(NotificationReadState.NEWEST_FIRST)
    if (!groupingEnabled) {
        return sorted.map { n -> singleEntry(n, isUnread = readState != null && readState.isUnread(n)) }
    }

    if (readState == null) {
        return groupBucket(
            items = sorted,
            keyPrefix = "all_",
            isUnread = false,
            windowSeconds = windowSeconds,
        )
    }

    val (unreadItems, readItems) = sorted.partition { readState.isUnread(it) }
    val newEntries = groupBucket(
        items = unreadItems,
        keyPrefix = "new_",
        isUnread = true,
        windowSeconds = null,
    )
    val earlierEntries = groupBucket(
        items = readItems,
        keyPrefix = "earlier_",
        isUnread = false,
        windowSeconds = windowSeconds,
    )
    return newEntries + earlierEntries
}

/** Notifications that become one entry, collected newest first. */
private class Bucket(
    val key: String,
    val groupKind: NotificationGroupKind,
    val windowIndex: Int,
    first: Notification,
) {
    val members = mutableListOf(first)
    var oldestTimestamp = first.createdAt

    fun toEntry(isUnread: Boolean) = NotificationEntry(
        key = key,
        representative = members.first(),
        all = members,
        actors = prioritizedActors(members),
        groupKind = if (members.size > 1) groupKind else NotificationGroupKind.SINGLE,
        breakdown = buildBreakdown(members),
        isUnread = isUnread,
    )
}

private fun singleBucket(n: Notification) = Bucket("single_${n.id}", NotificationGroupKind.SINGLE, 0, n)

private fun singleEntry(n: Notification, isUnread: Boolean) = singleBucket(n).toEntry(isUnread)

private fun groupBucket(
    items: List<Notification>,
    keyPrefix: String,
    isUnread: Boolean,
    windowSeconds: Int?,
): List<NotificationEntry> {
    val output = mutableListOf<Bucket>()
    val activeByTarget = mutableMapOf<String, Bucket>()

    for (n in items) {
        val target = targetOf(n)
        if (target == null) {
            output += singleBucket(n)
            continue
        }
        val (baseKey, kind) = target
        val existing = activeByTarget[baseKey]
        if (existing != null && (windowSeconds == null || existing.oldestTimestamp - n.createdAt <= windowSeconds)) {
            existing.members += n
            existing.oldestTimestamp = n.createdAt
        } else {
            val index = if (existing == null) 0 else existing.windowIndex + 1
            val bucket = Bucket("$keyPrefix${baseKey}_$index", kind, index, n)
            activeByTarget[baseKey] = bucket
            output += bucket
        }
    }
    return output.map { it.toEntry(isUnread) }
}

private fun targetOf(n: Notification): Pair<String, NotificationGroupKind>? = when (n) {
    is ActivityNotification -> n.activityId?.let { "act_$it" to NotificationGroupKind.ACTIVITY }
    is ThreadNotification -> n.threadId.takeIf { it > 0 }?.let { "thread_$it" to NotificationGroupKind.THREAD }
    is FollowingNotification -> "follows" to NotificationGroupKind.FOLLOWS
    is AiringNotification -> n.media?.id?.takeIf { it > 0 }?.let { "airing_$it" to NotificationGroupKind.AIRING }
    else -> null
}

/** The activity a notification is about, when it carries one. */
private fun activitySnapshotOf(n: Notification): ActivitySnapshot? = when (n) {
    is ActivityLikeNotification -> n.activity
    is ActivityReplyNotification -> n.activity
    is ActivityReplySubscribedNotification -> n.activity
    is ActivityReplyLikeNotification -> n.activity
    is ActivityMentionNotification -> n.activity
    else -> null
}

/** The rich text a card flattens into previews, so a page can be parsed before it is shown. */
internal fun Notification.richTextBodies(): List<String> = when (this) {
    is ActivityMessageNotification -> listOfNotNull(messagePreview)
    is ActivityNotification -> activitySnapshotOf(this)?.let { listOfNotNull(it.text, it.message) }.orEmpty()
    is ThreadCommentNotification -> listOfNotNull(commentPreview)
    is MediaDataChangeNotification -> listOf(reason)
    is MediaMergeNotification -> listOf(reason)
    is MediaDeletionNotification -> listOf(reason)
    is MediaSubmissionUpdateNotification -> listOf(notes)
    is StaffSubmissionUpdateNotification -> listOf(notes)
    is CharacterSubmissionUpdateNotification -> listOf(notes)
    else -> emptyList()
}.filter { it.isNotBlank() }

internal fun eventKindOf(n: Notification): NotificationEventKind? = when (n) {
    is ActivityMessageNotification -> NotificationEventKind.MESSAGE
    is ActivityMentionNotification,
    is ThreadCommentMentionNotification -> NotificationEventKind.MENTION
    is ActivityReplyNotification,
    is ActivityReplySubscribedNotification,
    is ThreadCommentReplyNotification -> NotificationEventKind.REPLY
    is ThreadCommentSubscribedNotification -> NotificationEventKind.COMMENT
    is ActivityLikeNotification,
    is ActivityReplyLikeNotification,
    is ThreadLikeNotification,
    is ThreadCommentLikeNotification -> NotificationEventKind.LIKE
    is FollowingNotification,
    is FollowRequestNotification,
    is FollowRequestAcceptedNotification -> NotificationEventKind.FOLLOW
    else -> null
}

private fun buildBreakdown(members: List<Notification>): List<EventBreakdownItem> {
    val counts = LinkedHashMap<NotificationEventKind, Int>()
    for (n in members) {
        val kind = eventKindOf(n) ?: continue
        counts[kind] = (counts[kind] ?: 0) + 1
    }
    return NotificationEventKind.entries.mapNotNull { kind ->
        counts[kind]?.let { count -> EventBreakdownItem(kind, count) }
    }
}

private fun prioritizedActors(members: List<Notification>): List<User> {
    return members
        .sortedWith(
            compareBy<Notification> { eventKindOf(it)?.ordinal ?: Int.MAX_VALUE }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
        )
        .mapNotNull(::actorOf)
        .distinctBy { it.id }
}

internal fun actorOf(n: Notification): User? = when (n) {
    is ActivityNotification -> n.user
    is ThreadNotification -> n.user
    is FollowingNotification -> n.user
    is FollowRequestNotification -> n.user
    is FollowRequestAcceptedNotification -> n.user
    else -> null
}

/** One row shown when a grouped card is expanded in place. */
sealed interface ExpandedNotificationRow {
    val key: String
    val createdAt: Int
    val notificationIds: List<Int>

    data class Event(
        override val key: String,
        val notification: Notification,
        val actor: User?,
        val kind: NotificationEventKind,
        override val createdAt: Int,
        val htmlExcerpt: String? = null,
        val threadId: Int? = null,
        val commentId: Int? = null,
    ) : ExpandedNotificationRow {
        override val notificationIds: List<Int> = listOf(notification.id)
    }

    data class CollapsedSummary(
        override val key: String,
        val notifications: List<Notification>,
        val actors: List<User>,
        val likesCount: Int,
        val isReplyLikeOnly: Boolean,
        val isThreadLike: Boolean,
        val isCommentLike: Boolean,
        val extraCommentsCount: Int = 0,
        override val createdAt: Int,
    ) : ExpandedNotificationRow {
        override val notificationIds: List<Int> = notifications.map { it.id }
    }
}

/**
 * Builds the inline breakdown rows for an expanded grouped card.
 *
 * High-signal events (messages, mentions, replies) pin above likes. Inside mixed cards, two or
 * more likes fold into one compact summary row so a burst of likes never buries replies. Inside
 * forum threads, each shown comment keeps its own commentId and preview for direct navigation.
 */
fun buildExpandedRows(entry: NotificationEntry): List<ExpandedNotificationRow> {
    if (!entry.isExpandable) return emptyList()

    if (entry.groupKind == NotificationGroupKind.FOLLOWS) return entry.all.map(::toEventRow)

    val isPureLikes = entry.breakdown.size == 1 && entry.breakdown.first().kind == NotificationEventKind.LIKE
    if (isPureLikes) {
        val visible = entry.all.take(MAX_PURE_LIKE_ROWS)
        val overflow = entry.all.drop(MAX_PURE_LIKE_ROWS)
        val rows: MutableList<ExpandedNotificationRow> = visible.mapTo(mutableListOf()) { toEventRow(it) }
        if (overflow.isNotEmpty()) {
            rows += buildSummaryRow(
                key = "${entry.key}_likes_overflow",
                likes = overflow,
                extraComments = emptyList(),
            )
        }
        return rows
    }

    if (entry.groupKind == NotificationGroupKind.THREAD) {
        val mentions = entry.all.filterIsInstance<ThreadCommentMentionNotification>()
        val replies = entry.all.filterIsInstance<ThreadCommentReplyNotification>()
        val comments = entry.all.filterIsInstance<ThreadCommentSubscribedNotification>()
        val likes = entry.all.filter { it is ThreadLikeNotification || it is ThreadCommentLikeNotification }

        val visibleComments = comments.take(MAX_THREAD_SUBSCRIBED_ROWS)
        val extraComments = comments.drop(MAX_THREAD_SUBSCRIBED_ROWS)

        val rows: MutableList<ExpandedNotificationRow> =
            (mentions + replies + visibleComments).mapTo(mutableListOf(), ::toEventRow)
        if (likes.size == 1 && extraComments.isEmpty()) {
            rows += toEventRow(likes.first())
        } else if (likes.isNotEmpty() || extraComments.isNotEmpty()) {
            rows += buildSummaryRow(
                key = "${entry.key}_summary",
                likes = likes,
                extraComments = extraComments,
            )
        }
        return rows
    }

    // Activity group (pure replies or mixed)
    val messages = entry.all.filterIsInstance<ActivityMessageNotification>()
    val mentions = entry.all.filterIsInstance<ActivityMentionNotification>()
    val replies = entry.all.filter {
        it is ActivityReplyNotification || it is ActivityReplySubscribedNotification
    }
    val likes = entry.all.filter {
        it is ActivityLikeNotification || it is ActivityReplyLikeNotification
    }

    val rows: MutableList<ExpandedNotificationRow> =
        (messages + mentions + replies).mapTo(mutableListOf(), ::toEventRow)
    if (likes.size == 1) {
        rows += toEventRow(likes.first())
    } else if (likes.size > 1) {
        rows += buildSummaryRow(
            key = "${entry.key}_likes",
            likes = likes,
            extraComments = emptyList(),
        )
    }
    return rows
}

private fun toEventRow(n: Notification) = ExpandedNotificationRow.Event(
    key = "row_${n.id}",
    notification = n,
    actor = actorOf(n),
    kind = eventKindOf(n) ?: NotificationEventKind.REPLY,
    createdAt = n.createdAt,
    htmlExcerpt = (n as? ThreadCommentNotification)?.commentPreview,
    threadId = (n as? ThreadNotification)?.threadId,
    commentId = (n as? ThreadCommentNotification)?.commentId,
)

private fun buildSummaryRow(
    key: String,
    likes: List<Notification>,
    extraComments: List<Notification>,
): ExpandedNotificationRow.CollapsedSummary {
    val combined = likes + extraComments
    val actors = (likes.ifEmpty { extraComments }).mapNotNull(::actorOf).distinctBy { it.id }
    val newest = combined.maxOf { it.createdAt }
    val isReplyLikeOnly = likes.isNotEmpty() && likes.all { it is ActivityReplyLikeNotification }
    val isThreadLike = likes.isNotEmpty() && likes.any { it is ThreadLikeNotification }
    val isCommentLike = likes.isNotEmpty() && likes.all { it is ThreadCommentLikeNotification }
    return ExpandedNotificationRow.CollapsedSummary(
        key = key,
        notifications = combined,
        actors = actors,
        likesCount = likes.size,
        isReplyLikeOnly = isReplyLikeOnly,
        isThreadLike = isThreadLike,
        isCommentLike = isCommentLike,
        extraCommentsCount = extraComments.size,
        createdAt = newest,
    )
}
