package com.anisync.android.domain

import androidx.compose.runtime.Immutable

@Immutable
data class ActivityReply(
    val id: Int,
    val body: String,
    /** Raw markdown source (asHtml: false). Available for replies the viewer can edit. */
    val bodyMarkdown: String? = null,
    val likeCount: Int,
    val isLiked: Boolean,
    val authorId: Int,
    val authorName: String,
    val authorAvatarUrl: String?,
    val createdAt: Long
)

@Immutable
data class ActivityDetail(
    val id: Int,
    val body: String,
    /** Raw markdown source (asHtml: false). Only populated for TextActivity. */
    val bodyMarkdown: String? = null,
    val createdAt: Long,
    val likeCount: Int,
    val isLiked: Boolean,
    val replyCount: Int,
    val siteUrl: String?,
    val isMessage: Boolean,
    /** A list update, which AniList writes from the list rather than the user. */
    val isListUpdate: Boolean = false,
    val isPrivate: Boolean,
    val isSubscribed: Boolean = false,
    val authorId: Int,
    val authorName: String,
    val authorAvatarUrl: String?,
    val authorDonatorTier: Int = 0,
    val authorDonatorBadge: String? = null,
    val recipientId: Int?,
    val recipientName: String?,
    val recipientAvatarUrl: String?,
    val isAuthorMod: Boolean = false,
    val replies: List<ActivityReply>
)

@Immutable
data class LikeState(val id: Int, val likeCount: Int, val isLiked: Boolean)

/** The line a list update reads as, such as "Watched episode 5 of" and the title as a link. */
fun listActivityBody(status: String?, progress: String?, mediaTitle: String, mediaUrl: String?): String {
    val statusText = (status ?: "Updated").trim()
    val progressText = progress?.trim().orEmpty()
    val mediaLink = if (mediaUrl != null) "[$mediaTitle]($mediaUrl)" else mediaTitle
    return buildString {
        append(statusText.replaceFirstChar { it.titlecase() })
        if (progressText.isNotEmpty()) append(" ").append(progressText).append(" of")
        append(" ").append(mediaLink)
    }
}
