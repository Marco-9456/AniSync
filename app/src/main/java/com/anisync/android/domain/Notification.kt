package com.anisync.android.domain

import com.anisync.android.type.NotificationType

sealed interface Notification {
    val id: Int
    val type: NotificationType
    val createdAt: Int
}

/** A notification about one activity: a status, a list update or a message. */
sealed interface ActivityNotification : Notification {
    val user: User?
    val activityId: Int?
}

/** A notification about a forum thread. */
sealed interface ThreadNotification : Notification {
    val user: User?
    val threadId: Int
    val threadTitle: String
}

/** A forum notification about one comment in its thread. */
sealed interface ThreadCommentNotification : ThreadNotification {
    val commentId: Int?
    val commentPreview: String?
}

data class AiringNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val episode: Int,
    val contexts: List<String>,
    val media: Media?
) : Notification

data class FollowingNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val user: User?
) : Notification

/** [user] asked to follow the viewer. [pending] stays true until the viewer answers. */
data class FollowRequestNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val user: User?,
    val pending: Boolean
) : Notification

data class FollowRequestAcceptedNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val user: User?
) : Notification

/**
 * Discriminator for the AniList ActivityUnion. Lets the UI pick a precise
 * verb ("status update" vs "anime list update" vs "message") instead of the
 * generic "activity" string AniList serves.
 */
enum class ActivityKind { TEXT, ANIME_LIST, MANGA_LIST, MESSAGE, UNKNOWN }

data class ActivitySnapshot(
    val kind: ActivityKind,
    val text: String? = null,        // TextActivity body
    val message: String? = null,     // MessageActivity body
    val listStatus: String? = null,  // ListActivity verb (e.g. "Watched", "Plans to watch")
    val listProgress: String? = null,// ListActivity progress (e.g. "5", "5/12")
    val listMedia: Media? = null     // ListActivity target media
)

data class ActivityLikeNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val activityId: Int?,
    val activity: ActivitySnapshot?
) : ActivityNotification

data class ActivityReplyNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val activityId: Int?,
    val activity: ActivitySnapshot?
) : ActivityNotification

data class ActivityReplySubscribedNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val activityId: Int?,
    val activity: ActivitySnapshot?
) : ActivityNotification

data class ActivityReplyLikeNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val activityId: Int?,
    val activity: ActivitySnapshot?
) : ActivityNotification

data class ActivityMentionNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val activityId: Int?,
    val activity: ActivitySnapshot?
) : ActivityNotification

data class ActivityMessageNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val activityId: Int?,
    val messagePreview: String?
) : ActivityNotification

data class ThreadCommentReplyNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val threadId: Int,
    override val threadTitle: String,
    override val commentId: Int?,
    override val commentPreview: String?
) : ThreadCommentNotification

data class ThreadCommentSubscribedNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val threadId: Int,
    override val threadTitle: String,
    override val commentId: Int?,
    override val commentPreview: String?
) : ThreadCommentNotification

data class ThreadCommentMentionNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val threadId: Int,
    override val threadTitle: String,
    override val commentId: Int?,
    override val commentPreview: String?
) : ThreadCommentNotification

data class ThreadLikeNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val threadId: Int,
    override val threadTitle: String
) : ThreadNotification

data class ThreadCommentLikeNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    override val user: User?,
    override val threadId: Int,
    override val threadTitle: String,
    override val commentId: Int?,
    override val commentPreview: String?
) : ThreadCommentNotification

data class RelatedMediaAdditionNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val mediaId: Int,
    val media: Media?
) : Notification

data class MediaDataChangeNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val reason: String,
    val mediaId: Int,
    val media: Media?
) : Notification

data class MediaMergeNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val reason: String,
    val mediaId: Int,
    val deletedMediaTitles: List<String>,
    val media: Media?
) : Notification

data class MediaDeletionNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val context: String,
    val reason: String,
    val deletedMediaTitle: String
) : Notification

/**
 * AniList's answer to a data submission the viewer made. The sentence reads `contexts[0]`, the
 * subject, `contexts[1]`, then [status], which is how AniList's site puts it together, and [notes]
 * is the reviewer's note.
 */
data class MediaSubmissionUpdateNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val contexts: List<String>,
    val status: String,
    val notes: String,
    /** Null when the submission proposed a new title and was turned down. */
    val media: Media?,
    /** The proposed title of a new entry, set only when [media] is null. */
    val submittedTitle: String?
) : Notification

data class StaffSubmissionUpdateNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val contexts: List<String>,
    val status: String,
    val notes: String,
    val staffId: Int?,
    val staffName: String?,
    val staffImageUrl: String?
) : Notification

data class CharacterSubmissionUpdateNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int,
    val contexts: List<String>,
    val status: String,
    val notes: String,
    val characterId: Int?,
    val characterName: String?,
    val characterImageUrl: String?
) : Notification

data class UnknownNotification(
    override val id: Int,
    override val type: NotificationType,
    override val createdAt: Int
) : Notification

// Reusing existing models where possible, or defining simplified versions for Notifications
data class Media(
    val id: Int,
    val title: String,
    val coverUrl: String?,
    val cover: CoverImage? = null,
    val type: com.anisync.android.type.MediaType
)

data class User(
    val id: Int,
    val name: String,
    val avatarUrl: String?
)
