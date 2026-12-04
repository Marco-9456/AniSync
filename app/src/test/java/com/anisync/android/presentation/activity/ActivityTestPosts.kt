package com.anisync.android.presentation.activity

import com.anisync.android.domain.ActivityDetail

/** A post as its page holds it, with only what a test of the editor looks at filled in. */
internal fun aPost(id: Int = 1, markdown: String? = "hello there", isMessage: Boolean = false) = ActivityDetail(
    id = id,
    body = "<p>text</p>",
    bodyMarkdown = markdown,
    createdAt = 0,
    likeCount = 0,
    isLiked = false,
    replyCount = 0,
    siteUrl = null,
    isMessage = isMessage,
    isPrivate = false,
    authorId = 1,
    authorName = "me",
    authorAvatarUrl = null,
    recipientId = null,
    recipientName = null,
    recipientAvatarUrl = null,
    replies = emptyList(),
)
