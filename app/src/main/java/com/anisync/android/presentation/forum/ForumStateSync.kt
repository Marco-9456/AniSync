package com.anisync.android.presentation.forum

import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.ThreadUpdate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toPersistentList

/**
 * Applies a [ThreadUpdate]'s non-null engagement fields onto [thread]. Shared by
 * every forum list ViewModel so cross-screen sync stays consistent. [ThreadUpdate.isSaved]
 * and [ThreadUpdate.deleted] are handled by the collector (they affect the saved-id
 * set / list membership, not the thread object itself).
 */
internal fun ThreadUpdate.applyTo(thread: ForumThread): ForumThread = thread.copy(
    isLiked = isLiked ?: thread.isLiked,
    likeCount = likeCount ?: thread.likeCount,
    isSubscribed = isSubscribed ?: thread.isSubscribed,
    replyCount = replyCount ?: thread.replyCount
)

/** [threads] with this update applied: the thread changed in place, or gone when it was deleted. */
internal fun ThreadUpdate.applyTo(threads: ImmutableList<ForumThread>): ImmutableList<ForumThread> =
    if (deleted) {
        threads.filterNot { it.id == id }.toPersistentList()
    } else {
        threads.map { if (it.id == id) applyTo(it) else it }.toPersistentList()
    }

/**
 * Whether the update changes what the Overview's sections list, which patching a card in place
 * cannot follow. A like or a subscription is patched. A new reply moves a thread up in Recently
 * active and changes who replied last, an edit changes its preview and a delete leaves a gap, so
 * only a load puts those right. A bookmark moves the thread in or out of the saved set and
 * nothing else.
 */
internal val ThreadUpdate.changesTheOverviewsLists: Boolean
    get() = deleted || replyCount != null || bodyHtml != null || bodyMarkdown != null
