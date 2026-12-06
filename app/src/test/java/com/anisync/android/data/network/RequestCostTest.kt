package com.anisync.android.data.network

import com.anisync.android.GetLinkPreviewsQuery
import com.anisync.android.GetMediaCharactersQuery
import com.anisync.android.GetSearchTaxonomyQuery
import com.anisync.android.GetUserActivitiesQuery
import com.anisync.android.GetUserProfileQuery
import com.anisync.android.GetUserSocialDataQuery
import com.anisync.android.SearchEverythingQuery
import com.anisync.android.data.activityPagesQuery
import com.anisync.android.domain.ActivityRoot
import com.anisync.android.ToggleUserFollowMutation
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Optional
import org.junit.Assert.assertEquals
import org.junit.Test

class RequestCostTest {

    private fun cost(operation: Operation<*>): Int = RequestCost.of(operation, CustomScalarAdapters.Empty)

    @Test
    fun `a single root costs one`() {
        assertEquals(1, cost(GetMediaCharactersQuery(id = Optional.present(1))))
        assertEquals(1, cost(ToggleUserFollowMutation(userId = 1)))
    }

    @Test
    fun `every root field is charged`() {
        assertEquals(2, cost(GetSearchTaxonomyQuery()))
    }

    @Test
    fun `a page is charged per list inside it`() {
        assertEquals(5, cost(GetUserSocialDataQuery(userId = 1)))
    }

    @Test
    fun `a profile list pays only for itself`() {
        val followersOnly = GetUserSocialDataQuery(
            userId = 1,
            withFollowing = Optional.present(false),
            withMutuals = Optional.present(false),
            withThreads = Optional.present(false),
            withComments = Optional.present(false),
        )
        assertEquals(1, cost(followersOnly))
    }

    @Test
    fun `a skipped root is free`() {
        assertEquals(1, cost(GetUserProfileQuery(name = Optional.present("x"))))
        assertEquals(
            2,
            cost(GetUserProfileQuery(name = Optional.present("x"), includeViewer = Optional.present(true))),
        )
    }

    @Test
    fun `a default variable decides an include`() {
        assertEquals(3, cost(GetUserActivitiesQuery(userId = Optional.present(1))))
        assertEquals(
            4,
            cost(GetUserActivitiesQuery(userId = Optional.present(1), withSent = Optional.present(true))),
        )
    }

    @Test
    fun `a profile load pays for the feed alone`() {
        assertEquals(1, cost(activityPagesQuery(1, setOf(ActivityRoot.ALL))))
    }

    @Test
    fun `the status and message filters pay for their own pages`() {
        assertEquals(1, cost(activityPagesQuery(1, setOf(ActivityRoot.TEXT))))
        assertEquals(1, cost(activityPagesQuery(1, setOf(ActivityRoot.RECEIVED))))
        assertEquals(2, cost(activityPagesQuery(1, setOf(ActivityRoot.RECEIVED, ActivityRoot.SENT))))
    }

    @Test
    fun `every activity page together still costs what the profile used to`() {
        assertEquals(4, cost(activityPagesQuery(1, ActivityRoot.entries.toSet())))
    }

    @Test
    fun `link previews pay only for the kinds a post links to`() {
        assertEquals(
            1,
            cost(
                GetLinkPreviewsQuery(
                    mediaIds = Optional.present(listOf(1, 2)),
                    wantMedia = true,
                    wantCharacters = false,
                    wantStaff = false,
                ),
            ),
        )
    }

    @Test
    fun `search pays for the buckets it asks for`() {
        fun search(
            anime: Boolean = false,
            manga: Boolean = false,
            characters: Boolean = false,
            staff: Boolean = false,
            users: Boolean = false,
            studios: Boolean = false,
        ) = cost(
            SearchEverythingQuery(
                wantAnime = anime,
                wantManga = manga,
                wantCharacters = characters,
                wantStaff = staff,
                wantUsers = users,
                wantStudios = studios,
            ),
        )
        assertEquals(6, search(anime = true, manga = true, characters = true, staff = true, users = true, studios = true))
        assertEquals(1, search(anime = true))
        assertEquals(3, search(characters = true, staff = true, users = true))
        assertEquals(1, search(studios = true))
        assertEquals("a people category on its own is one list", 1, search(characters = true))
        assertEquals(1, search(staff = true))
        assertEquals(1, search(users = true))
    }
}
