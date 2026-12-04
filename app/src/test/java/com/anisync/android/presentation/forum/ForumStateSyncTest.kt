package com.anisync.android.presentation.forum

import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.ThreadUpdate
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumStateSyncTest {

    private fun thread(id: Int, likes: Int = 0, replies: Int = 0) = ForumThread(
        id = id,
        title = "thread $id",
        body = null,
        replyCount = replies,
        viewCount = 0,
        likeCount = likes,
        isLiked = false,
        isSubscribed = false,
        isLocked = false,
        authorId = 1,
        authorName = "me",
        authorAvatarUrl = null,
        categories = emptyList(),
        createdAt = 0,
        updatedAt = 0,
        siteUrl = null,
    )

    @Test
    fun `a like is patched in place and does not end the Overview window`() {
        assertFalse(ThreadUpdate(1, isLiked = true, likeCount = 4).changesTheOverviewsLists)
    }

    @Test
    fun `a subscription is patched in place and does not end the Overview window`() {
        assertFalse(ThreadUpdate(1, isSubscribed = true).changesTheOverviewsLists)
    }

    @Test
    fun `a new reply count changes what the sections list`() {
        assertTrue(ThreadUpdate(1, replyCount = 9).changesTheOverviewsLists)
    }

    @Test
    fun `a delete changes what the sections list`() {
        assertTrue(ThreadUpdate(1, deleted = true).changesTheOverviewsLists)
    }

    @Test
    fun `an edited body changes what the sections list`() {
        assertTrue(ThreadUpdate(1, bodyHtml = "<p>a</p>", bodyMarkdown = "a").changesTheOverviewsLists)
    }

    @Test
    fun `a bookmark alone does not`() {
        assertFalse(ThreadUpdate(1, isSaved = true).changesTheOverviewsLists)
    }

    @Test
    fun `an update patches the thread it names in a list and leaves the others`() {
        val list = persistentListOf(thread(1, likes = 2), thread(2, likes = 5))

        val patched = ThreadUpdate(2, isLiked = true, likeCount = 6, replyCount = 3).applyTo(list)

        assertEquals(listOf(2, 6), patched.map { it.likeCount })
        assertTrue(patched[1].isLiked)
        assertEquals(3, patched[1].replyCount)
        assertEquals(thread(1, likes = 2), patched[0])
    }

    @Test
    fun `a delete takes the thread out of a list`() {
        val list = persistentListOf(thread(1), thread(2), thread(3))

        val patched = ThreadUpdate(2, deleted = true).applyTo(list)

        assertEquals(listOf(1, 3), patched.map { it.id })
    }
}
