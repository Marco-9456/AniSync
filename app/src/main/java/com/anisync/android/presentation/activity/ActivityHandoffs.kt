package com.anisync.android.presentation.activity

import com.anisync.android.domain.ActivityDetail
import com.anisync.android.domain.ActivityMediaType
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.listActivityBody
import com.anisync.android.presentation.util.HandoffStore
import com.anisync.android.type.MediaType
import com.anisync.android.util.AniListUrls

/**
 * Hands the post a tapped activity card showed to its page, so the page opens on it while the
 * replies load.
 */
object ActivityHandoffs {
    private val offers = HandoffStore<Int, ActivityDetail>()

    fun offer(activity: UserActivity) = offers.offer(activity.id, activity.toDetail())

    fun take(activityId: Int): ActivityDetail? = offers.take(activityId)

    /** A card carries the viewer's like and subscription, which must not reach another account. */
    fun clear() = offers.clear()
}

/** The card's post as the page draws it, without the replies the card never had. */
internal fun UserActivity.toDetail(): ActivityDetail = ActivityDetail(
    id = id,
    body = when (type) {
        ActivityType.MEDIA_LIST -> listActivityBody(
            status = status,
            progress = progress,
            mediaTitle = mediaTitle,
            mediaUrl = mediaId?.let { id ->
                AniListUrls.mediaUrl(id, if (mediaType == ActivityMediaType.MANGA) MediaType.MANGA else MediaType.ANIME)
            },
        )
        else -> text.orEmpty()
    },
    bodyMarkdown = bodyMarkdown,
    createdAt = timestamp / 1000,
    likeCount = likeCount,
    isLiked = isLiked,
    replyCount = replyCount,
    siteUrl = null,
    isMessage = type == ActivityType.MESSAGE,
    isListUpdate = type == ActivityType.MEDIA_LIST,
    isPrivate = isPrivate,
    isSubscribed = isSubscribed,
    authorId = userId ?: 0,
    authorName = userName.orEmpty(),
    authorAvatarUrl = userAvatarUrl,
    authorDonatorTier = userDonatorTier,
    authorDonatorBadge = userDonatorBadge,
    recipientId = recipientId,
    recipientName = recipientName,
    recipientAvatarUrl = recipientAvatarUrl,
    isAuthorMod = isAuthorMod,
    replies = emptyList(),
)
