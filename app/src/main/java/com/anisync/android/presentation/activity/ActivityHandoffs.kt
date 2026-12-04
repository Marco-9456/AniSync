package com.anisync.android.presentation.activity

import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.ActivityDetail
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.listActivityBody
import com.anisync.android.presentation.details.toMediaType
import com.anisync.android.presentation.util.HandoffStore
import com.anisync.android.type.MediaType
import com.anisync.android.util.AniListUrls
import com.anisync.android.util.getMediaTitle

/**
 * Hands the post a tapped activity card showed to its page, so the page opens on it while the
 * replies load. A page does the same for the editor it opens on its own post.
 */
object ActivityHandoffs {
    private val offers = HandoffStore<Int, ActivityDetail>()
    private val edits = HandoffStore<Int, ActivityDetail>()

    fun offer(activity: UserActivity, language: TitleLanguage) = offers.offer(activity.id, activity.toDetail(language))

    fun take(activityId: Int): ActivityDetail? = offers.take(activityId)

    /**
     * The post as its page holds it, offered when the author taps Edit so the editor opens on it
     * without asking again. A post whose raw text the page does not hold, as a message does not,
     * is left out and the editor asks for it.
     */
    fun offerEdit(activity: ActivityDetail) {
        if (activity.bodyMarkdown != null) edits.offer(activity.id, activity)
    }

    fun takeEdit(activityId: Int): ActivityDetail? = edits.take(activityId)
}

/** The card's post as the page draws it, without the replies the card never had. */
internal fun UserActivity.toDetail(language: TitleLanguage): ActivityDetail = ActivityDetail(
    id = id,
    body = when (type) {
        ActivityType.MEDIA_LIST -> listActivityBody(
            status = status,
            progress = progress,
            mediaTitle = getMediaTitle(language),
            mediaUrl = mediaId?.let { id -> AniListUrls.mediaUrl(id, mediaType?.toMediaType() ?: MediaType.ANIME) },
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
