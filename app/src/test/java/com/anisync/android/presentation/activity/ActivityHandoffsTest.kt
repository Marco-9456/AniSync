package com.anisync.android.presentation.activity

import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.ActivityMediaType
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.TitleSet
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.listActivityBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

        val page = card.toDetail(TitleLanguage.ROMAJI)

        assertEquals("Read chapter 1100 of [ONE PIECE](https://anilist.co/manga/30013)", page.body)
        assertEquals(1_700_000_000L, page.createdAt)
        assertTrue(page.isListUpdate)
        assertFalse(page.isMessage)
        assertEquals(3, page.replyCount)
        assertTrue(page.replies.isEmpty())
    }

    @Test
    fun `a list card names its title in the chosen language`() {
        val card = UserActivity(
            id = 9,
            type = ActivityType.MEDIA_LIST,
            status = "completed",
            mediaId = 98446,
            mediaTitle = "Shoujo Shuumatsu Ryokou",
            mediaTitles = TitleSet("Shoujo Shuumatsu Ryokou", "Girls' Last Tour", "少女終末旅行", "Shoujo Shuumatsu Ryokou"),
            mediaType = ActivityMediaType.ANIME,
            timestamp = 0L,
        )

        assertEquals(
            "Completed [Girls' Last Tour](https://anilist.co/anime/98446)",
            card.toDetail(TitleLanguage.ENGLISH).body
        )
        assertEquals(
            "Completed [少女終末旅行](https://anilist.co/anime/98446)",
            card.toDetail(TitleLanguage.NATIVE).body
        )
    }

    @Test
    fun `a status card hands over its own text`() {
        val card = UserActivity(id = 4, type = ActivityType.MESSAGE, text = "<p>hi</p>", timestamp = 2_000L)

        val page = card.toDetail(TitleLanguage.ROMAJI)

        assertEquals("<p>hi</p>", page.body)
        assertTrue(page.isMessage)
        assertEquals(2L, page.createdAt)
    }

    @Test
    fun `the editor takes the post its page offered once`() {
        val offered = aPost(id = 70_001)

        ActivityHandoffs.offerEdit(offered)

        assertEquals(offered, ActivityHandoffs.takeEdit(70_001))
        assertNull(ActivityHandoffs.takeEdit(70_001))
    }

    @Test
    fun `an edit offer is for the post it names`() {
        ActivityHandoffs.offerEdit(aPost(id = 70_002))

        assertNull(ActivityHandoffs.takeEdit(70_003))
        assertNotNull(ActivityHandoffs.takeEdit(70_002))
    }

    @Test
    fun `a post without its raw text is not offered to the editor`() {
        ActivityHandoffs.offerEdit(aPost(id = 70_004, markdown = null, isMessage = true))

        assertNull(ActivityHandoffs.takeEdit(70_004))
    }

    @Test
    fun `a message with its raw text is offered like a status`() {
        val message = aPost(id = 70_005, markdown = "see you **tomorrow**", isMessage = true)

        ActivityHandoffs.offerEdit(message)

        assertEquals(message, ActivityHandoffs.takeEdit(70_005))
    }
}
