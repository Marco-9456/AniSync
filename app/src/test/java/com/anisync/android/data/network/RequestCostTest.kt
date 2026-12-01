package com.anisync.android.data.network

import com.anisync.android.GetLinkPreviewsQuery
import com.anisync.android.GetMediaCharactersQuery
import com.anisync.android.GetSearchTaxonomyQuery
import com.anisync.android.GetUserActivitiesQuery
import com.anisync.android.GetUserProfileQuery
import com.anisync.android.GetUserSocialDataQuery
import com.anisync.android.SearchEverythingQuery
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
            cost(GetUserActivitiesQuery(userId = Optional.present(1), isViewer = Optional.present(true))),
        )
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
        fun search(anime: Boolean, manga: Boolean, entities: Boolean, studios: Boolean) = cost(
            SearchEverythingQuery(
                wantAnime = anime,
                wantManga = manga,
                wantEntities = entities,
                wantStudios = studios,
            ),
        )
        assertEquals(6, search(anime = true, manga = true, entities = true, studios = true))
        assertEquals(1, search(anime = true, manga = false, entities = false, studios = false))
        assertEquals(3, search(anime = false, manga = false, entities = true, studios = false))
        assertEquals(1, search(anime = false, manga = false, entities = false, studios = true))
    }
}
