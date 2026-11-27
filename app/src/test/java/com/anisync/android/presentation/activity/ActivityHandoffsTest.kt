package com.anisync.android.presentation.activity

import com.anisync.android.domain.ActivityMediaType
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.listActivityBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityHandoffsTest {

    @Test
    fun `a list update reads the way the page writes it`() {
        assertEquals(
            "Watched episode 5 of [ONE PIECE](https://anilist.co/anime/21)",
            listActivityBody("watched episode", "5", "ONE PIECE", "https://anilist.co/anime/21")
        )
        assertEquals("Completed ONE PIECE", listActivityBody("completed", null, "ONE PIECE", null))
    }

    @Test
    fun `a list card hands over its line with a link to the title`() {
        val card = UserActivity(
            id = 9,
            type = ActivityType.MEDIA_LIST,
            status = "read chapter",
            progress = "1100",
            mediaId = 30013,
            mediaTitle = "ONE PIECE",
            mediaType = ActivityMediaType.MANGA,
            timestamp = 1_700_000_000_000L,
            userName = "Marco9455",
            replyCount = 3,
        )

        val page = card.toDetail()

        assertEquals("Read chapter 1100 of [ONE PIECE](https://anilist.co/manga/30013)", page.body)
        assertEquals(1_700_000_000L, page.createdAt)
        assertTrue(page.isListUpdate)
        assertFalse(page.isMessage)
        assertEquals(3, page.replyCount)
        assertTrue(page.replies.isEmpty())
    }

    @Test
    fun `a status card hands over its own text`() {
        val card = UserActivity(id = 4, type = ActivityType.MESSAGE, text = "<p>hi</p>", timestamp = 2_000L)

        val page = card.toDetail()

        assertEquals("<p>hi</p>", page.body)
        assertTrue(page.isMessage)
        assertEquals(2L, page.createdAt)
    }
}
