package com.anisync.android.presentation.forum

import com.anisync.android.domain.ForumThread
import com.anisync.android.presentation.util.HandoffStore

/**
 * The thread a tapped card showed, so its page draws the real header while the body loads. Keyed
 * by thread id. Read rather than taken: a header is the same whichever card showed it, and a page
 * built again after a configuration change reads it again. A thread carries the viewer's like and
 * subscription, so it goes with the rest on an account change.
 */
object ThreadHandoffs {
    private val threads = HandoffStore<Int, ForumThread>(capacity = 8, lifetimeMillis = HandoffStore.NoExpiry)

    fun offer(thread: ForumThread) = threads.offer(thread.id, thread)

    fun peek(threadId: Int): ForumThread? = threads.peek(threadId)
}
