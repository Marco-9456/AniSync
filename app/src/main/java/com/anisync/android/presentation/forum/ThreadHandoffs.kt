package com.anisync.android.presentation.forum

import com.anisync.android.domain.ForumThread

/**
 * The thread a tapped card showed, so its page draws the real header while the body loads. Keyed
 * by thread id. Read rather than taken: a header is the same whichever card showed it, and a page
 * built again after a configuration change reads it again.
 */
object ThreadHandoffs {
    private const val MAX_ENTRIES = 8

    private val threads = object : LinkedHashMap<Int, ForumThread>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ForumThread>) = size > MAX_ENTRIES
    }

    fun offer(thread: ForumThread) {
        synchronized(threads) { threads[thread.id] = thread }
    }

    fun peek(threadId: Int): ForumThread? = synchronized(threads) { threads[threadId] }

    /** A thread carries the viewer's like and subscription, so it does not outlive their account. */
    fun clear() {
        synchronized(threads) { threads.clear() }
    }
}
