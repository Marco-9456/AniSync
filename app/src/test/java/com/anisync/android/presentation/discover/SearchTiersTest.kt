package com.anisync.android.presentation.discover

import com.anisync.android.domain.ResultCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration

class SearchTiersTest {

    @Test
    fun `a text query asks for titles first`() {
        val first = SearchTiers.first("mika", browsingStudios = false, activeCategory = ResultCategory.ALL)

        assertEquals(SearchBuckets.MEDIA, first)
    }

    @Test
    fun `titles carry the same first request on the anime and manga chips`() {
        assertEquals(
            SearchBuckets.MEDIA,
            SearchTiers.first("mika", browsingStudios = false, activeCategory = ResultCategory.MANGA)
        )
    }

    @Test
    fun `a text query on a people category asks for everything at once`() {
        for (category in listOf(ResultCategory.CHARACTERS, ResultCategory.STAFF, ResultCategory.USERS, ResultCategory.STUDIOS)) {
            val first = SearchTiers.first("mika", browsingStudios = false, activeCategory = category)

            assertEquals(SearchBuckets.ALL, first)
            assertNull(SearchTiers.rest(first, "mika", mediaTotal = 500))
        }
    }

    @Test
    fun `a search with filters and no text never asks for people`() {
        val first = SearchTiers.first("", browsingStudios = false, activeCategory = ResultCategory.ALL)

        assertEquals(SearchBuckets.MEDIA, first)
        assertNull(SearchTiers.rest(first, "", mediaTotal = 500))
    }

    @Test
    fun `browsing studios asks for studios alone`() {
        val first = SearchTiers.first("", browsingStudios = true, activeCategory = ResultCategory.STUDIOS)

        assertEquals(SearchBuckets.STUDIOS, first)
        assertNull(SearchTiers.rest(first, "", mediaTotal = 0))
    }

    @Test
    fun `people follow after a moment when the titles are plentiful`() {
        val rest = SearchTiers.rest(SearchBuckets.MEDIA, "mika", mediaTotal = 240)

        assertEquals(SearchBuckets.PEOPLE to SearchTiers.PEOPLE_MOMENT, rest)
    }

    @Test
    fun `the people lists wait for a tap only when prefetch is off and they are the follow up`() {
        val later = SearchBuckets.PEOPLE to SearchTiers.PEOPLE_MOMENT
        val atOnce = SearchBuckets.PEOPLE to Duration.ZERO

        assertEquals(true, SearchTiers.waitsForTap(later, prefetch = false))
        assertEquals(false, SearchTiers.waitsForTap(later, prefetch = true))
        assertEquals(false, SearchTiers.waitsForTap(atOnce, prefetch = false))
        assertEquals(false, SearchTiers.waitsForTap(null, prefetch = false))
    }

    @Test
    fun `a next page asks for the open category alone`() {
        fun SearchBuckets.lists() = listOf(anime, manga, characters, staff, users, studios).count { it }

        for (category in ResultCategory.entries - ResultCategory.ALL) {
            assertEquals("$category", 1, SearchTiers.more(category)?.lists())
        }
        assertEquals(SearchBuckets(characters = true), SearchTiers.more(ResultCategory.CHARACTERS))
        assertEquals(SearchBuckets(staff = true), SearchTiers.more(ResultCategory.STAFF))
        assertEquals(SearchBuckets(users = true), SearchTiers.more(ResultCategory.USERS))
        assertEquals(SearchBuckets.STUDIOS, SearchTiers.more(ResultCategory.STUDIOS))
    }

    @Test
    fun `all has no pages of its own`() {
        assertNull(SearchTiers.more(ResultCategory.ALL))
    }

    @Test
    fun `people follow at once when the titles are thin`() {
        for (total in 0 until SearchTiers.THIN_MEDIA) {
            assertEquals(SearchBuckets.PEOPLE to Duration.ZERO, SearchTiers.rest(SearchBuckets.MEDIA, "miyazaki", total))
        }
        assertEquals(
            SearchTiers.PEOPLE_MOMENT,
            SearchTiers.rest(SearchBuckets.MEDIA, "miyazaki", SearchTiers.THIN_MEDIA)?.second
        )
    }
}
