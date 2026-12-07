package com.anisync.android.domain

import com.anisync.android.type.NotificationType

private val ActivityMessages = listOf(NotificationType.ACTIVITY_MESSAGE)
private val ActivityMentions = listOf(NotificationType.ACTIVITY_MENTION)
private val ActivityReplies = listOf(NotificationType.ACTIVITY_REPLY, NotificationType.ACTIVITY_REPLY_SUBSCRIBED)
private val ActivityLikes = listOf(NotificationType.ACTIVITY_LIKE, NotificationType.ACTIVITY_REPLY_LIKE)
private val ForumMentions = listOf(NotificationType.THREAD_COMMENT_MENTION)
private val ForumReplies = listOf(NotificationType.THREAD_COMMENT_REPLY, NotificationType.THREAD_SUBSCRIBED)
private val ForumLikes = listOf(NotificationType.THREAD_LIKE, NotificationType.THREAD_COMMENT_LIKE)

/**
 * The inbox's filters, grouped and ordered the way AniList's notifications page has grouped them
 * since 2026-12-06. Activity and Forum hold subsections, and each of the two shows everything its
 * subsections do.
 */
enum class NotificationFilter(
    val types: List<NotificationType>,
    /** The section a subsection belongs to, null for a section of its own. */
    val parent: NotificationFilter? = null
) {
    ALL(NotificationType.knownEntries),
    AIRING(listOf(NotificationType.AIRING)),
    ACTIVITY(ActivityMessages + ActivityMentions + ActivityReplies + ActivityLikes),
    ACTIVITY_MESSAGES(ActivityMessages, ACTIVITY),
    ACTIVITY_MENTIONS(ActivityMentions, ACTIVITY),
    ACTIVITY_REPLIES(ActivityReplies, ACTIVITY),
    ACTIVITY_LIKES(ActivityLikes, ACTIVITY),
    FORUM(ForumMentions + ForumReplies + ForumLikes),
    FORUM_MENTIONS(ForumMentions, FORUM),
    FORUM_REPLIES(ForumReplies, FORUM),
    FORUM_LIKES(ForumLikes, FORUM),
    FOLLOWS(listOf(
        NotificationType.FOLLOWING,
        NotificationType.FOLLOW_REQUEST,
        NotificationType.FOLLOW_REQUEST_ACCEPTED
    )),
    MEDIA(listOf(
        NotificationType.RELATED_MEDIA_ADDITION,
        NotificationType.MEDIA_DATA_CHANGE,
        NotificationType.MEDIA_MERGE,
        NotificationType.MEDIA_DELETION
    )),
    SUBMISSIONS(listOf(
        NotificationType.MEDIA_SUBMISSION_UPDATE,
        NotificationType.STAFF_SUBMISSION_UPDATE,
        NotificationType.CHARACTER_SUBMISSION_UPDATE
    ));

    /** The section this filter sits under in the top row, which is itself for a section. */
    val section: NotificationFilter get() = parent ?: this

    /** Its subsections in AniList's order, empty for all but Activity and Forum. */
    val children: List<NotificationFilter> get() = entries.filter { it.parent == this }

    companion object {
        /** The top row, in AniList's order. */
        val sections: List<NotificationFilter> = entries.filter { it.parent == null }
    }
}
