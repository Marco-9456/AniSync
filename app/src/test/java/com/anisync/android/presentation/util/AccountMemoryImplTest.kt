package com.anisync.android.presentation.util

import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.UserActivity
import com.anisync.android.presentation.activity.ActivityHandoffs
import com.anisync.android.presentation.details.KnownParts
import com.anisync.android.presentation.details.MediaHandoff
import com.anisync.android.presentation.details.MediaHandoffs
import com.anisync.android.presentation.details.PersonHandoff
import com.anisync.android.presentation.details.PersonHandoffs
import com.anisync.android.presentation.details.blankMediaDetails
import com.anisync.android.presentation.forum.ThreadHandoffs
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.profile.ProfileHandoffs
import com.anisync.android.presentation.review.ReviewHandoffs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountMemoryImplTest {

    private val recentPages = RecentPages()
    private val memory = AccountMemoryImpl(recentPages)

    private fun viewerEntry(mediaId: Int) = MediaHandoff(
        details = blankMediaDetails(mediaId).copy(listEntryId = 7, listStatus = LibraryStatus.CURRENT, listProgress = 10),
        known = KnownParts(header = true, banner = true, entry = true),
    )

    private fun thread(id: Int) = ForumThread(
        id = id,
        title = "Thread",
        body = null,
        replyCount = 0,
        viewCount = 0,
        likeCount = 0,
        isLiked = true,
        isSubscribed = true,
        isLocked = false,
        authorId = 1,
        authorName = "author",
        authorAvatarUrl = null,
        categories = emptyList(),
        createdAt = 0L,
        updatedAt = 0L,
        siteUrl = null,
    )

    @Test
    fun `an account change drops every hand-off`() {
        MediaHandoffs.offer(viewerEntry(21))
        PersonHandoffs.offer(PersonHandoffs.Kind.CHARACTER, 40, PersonHandoff("Luffy", "Luffy", null, null))
        ProfileHandoffs.offered("someone", "https://example.org/a.png")
        ThreadHandoffs.offer(thread(5))
        ReviewHandoffs.offer(
            MediaReview(
                id = 9, summary = "", score = 80, rating = 0, ratingAmount = 0,
                userName = "reviewer", userAvatarUrl = null, createdAt = 0L,
            )
        )
        ActivityHandoffs.offer(UserActivity(id = 3, type = ActivityType.TEXT, timestamp = 0L), TitleLanguage.ROMAJI)
        Morphs.offer(Morphs.CHARACTER, 40, Morphs.SEARCH)

        memory.clearHandoffs()

        assertNull(MediaHandoffs.take(21))
        assertNull(PersonHandoffs.take(PersonHandoffs.Kind.CHARACTER, 40))
        assertNull(ProfileHandoffs.avatarFor("someone"))
        assertNull(ThreadHandoffs.peek(5))
        assertNull(ReviewHandoffs.take(9))
        assertNull(ActivityHandoffs.take(3))
        assertNull(Morphs.take(Morphs.CHARACTER, 40))
    }

    @Test
    fun `a store added later is cleared without being listed`() {
        val store = HandoffStore<Int, String>()
        store.offer(1, "card")

        memory.clearHandoffs()

        assertNull(store.take(1))
    }

    @Test
    fun `a removed account's pages go and another account's stay`() {
        recentPages.media.put(ownerId = 1, key = 21, page = blankMediaDetails(21))
        recentPages.media.put(ownerId = 2, key = 22, page = blankMediaDetails(22))

        memory.forget(1)

        assertNull(recentPages.media.get(1, 21))
        assertEquals(22, recentPages.media.get(2, 22)?.id)
    }
}
