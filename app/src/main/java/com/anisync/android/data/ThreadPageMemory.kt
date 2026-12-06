package com.anisync.android.data

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.ForumComment
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.PaginatedResult
import com.anisync.android.domain.Result
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A thread and its first page of comments, kept for [Lifetimes.THREAD_PAGE] so opening the same
 * thread again costs no request.
 *
 * One for the whole process. Every screen that touches a thread gets a repository of its own, so a
 * memory kept inside one would be gone by the next time the thread is opened, and a like made from
 * the Forum list could not end what the thread page remembers.
 *
 * Both reads carry the viewer's own state (liked, subscribed, a comment's likes), so the account is
 * in every key. Whatever the viewer changes goes through [changed] or [commentChanged] before and
 * after the request, so a copy that predates a change is never served. A pull to refresh and a link
 * to one comment pass `allowCached = false`, which asks and replaces what is held.
 *
 * Only the first page is kept. A later page, a jump or a change of sort asks every time.
 */
@Singleton
class ThreadPageMemory(wallClock: () -> Long) {

    @Inject
    constructor() : this(System::currentTimeMillis)

    private data class ThreadKey(val owner: Int, val threadId: Int)

    private data class CommentsKey(val owner: Int, val threadId: Int, val newestFirst: Boolean)

    private val threads = ResultMemory<ThreadKey, ForumThread>(
        lifetime = { Lifetimes.THREAD_PAGE },
        capacity = MAX_REMEMBERED_THREADS,
        wallClock = wallClock
    )

    private val firstComments = ResultMemory<CommentsKey, PaginatedResult<ForumComment>>(
        lifetime = { Lifetimes.THREAD_PAGE },
        capacity = MAX_REMEMBERED_THREADS,
        wallClock = wallClock
    )

    suspend fun thread(
        owner: Int,
        threadId: Int,
        allowCached: Boolean,
        load: suspend () -> Result<ForumThread>
    ): Result<ForumThread> =
        threads.load(ThreadKey(owner, threadId), refresh = !allowCached, load = load)

    /** The first page of [threadId]'s comments in one of its two orders. */
    suspend fun comments(
        owner: Int,
        threadId: Int,
        newestFirst: Boolean,
        allowCached: Boolean,
        load: suspend () -> Result<PaginatedResult<ForumComment>>
    ): Result<PaginatedResult<ForumComment>> =
        firstComments.load(CommentsKey(owner, threadId, newestFirst), refresh = !allowCached, load = load)

    /** [threadId] was changed, so neither the thread nor its comments are what is remembered. */
    fun changed(threadId: Int) {
        threads.forget { it.threadId == threadId }
        firstComments.forget { it.threadId == threadId }
    }

    /** A comment was changed in a thread nobody said, so every remembered page of comments may hold it. */
    fun commentChanged() {
        firstComments.forget { true }
    }

    private companion object {
        /** A thread page is heavy, a body and twenty five comments with their replies. */
        const val MAX_REMEMBERED_THREADS = 8
    }
}
