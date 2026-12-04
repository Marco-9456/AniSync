package com.anisync.android.presentation.forum

import com.anisync.android.domain.ThreadUpdate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumStateSyncTest {

    @Test
    fun `a like changes what a card shows`() {
        assertTrue(ThreadUpdate(1, isLiked = true, likeCount = 4).changesWhatACardShows)
    }

    @Test
    fun `a subscription changes what a card shows`() {
        assertTrue(ThreadUpdate(1, isSubscribed = true).changesWhatACardShows)
    }

    @Test
    fun `a new reply count changes what a card shows`() {
        assertTrue(ThreadUpdate(1, replyCount = 9).changesWhatACardShows)
    }

    @Test
    fun `a delete changes what a card shows`() {
        assertTrue(ThreadUpdate(1, deleted = true).changesWhatACardShows)
    }

    @Test
    fun `an edited body changes what a card shows`() {
        assertTrue(ThreadUpdate(1, bodyHtml = "<p>a</p>", bodyMarkdown = "a").changesWhatACardShows)
    }

    @Test
    fun `a bookmark alone does not`() {
        assertFalse(ThreadUpdate(1, isSaved = true).changesWhatACardShows)
    }
}
