package com.anisync.android.presentation.details

import com.anisync.android.domain.CharacterMedia
import com.anisync.android.domain.StudioDetails
import com.anisync.android.domain.StudioMediaEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonPageMergeTest {

    private fun appearance(id: Int) = CharacterMedia(
        id = id,
        titleRomaji = null,
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Title $id",
        coverUrl = null,
        bannerUrl = null,
        type = null,
        characterRole = null,
        startYear = null,
        popularity = null,
        averageScore = null,
        favourites = null,
        isOnList = false,
        voiceActors = emptyList(),
    )

    private fun character(vararg media: Int, hasNextPage: Boolean = true) =
        PersonHandoff("Luffy", "Luffy", null, null).toCharacter(40)
            .copy(media = media.map(::appearance), hasNextPage = hasNextPage)

    private fun work(id: Int) = StudioMediaEntry(
        mediaId = id,
        titleUserPreferred = "Title $id",
        titleRomaji = null,
        titleEnglish = null,
        titleNative = null,
        coverUrl = null,
        format = null,
        type = null,
        status = null,
        year = null,
        averageScore = null,
        popularity = null,
        favourites = null,
        isMainStudio = true,
        isOnList = false,
    )

    private fun studio(vararg media: Int, hasNextPage: Boolean = true) = StudioDetails(
        id = 18,
        name = "Toei Animation",
        isAnimationStudio = true,
        siteUrl = null,
        favourites = 4067,
        isFavourite = false,
        media = media.map(::work),
        hasNextPage = hasNextPage,
    )

    @Test
    fun `a refresh keeps the appearances paged in meanwhile`() {
        val shown = character(1, 2, 3, 4, hasNextPage = false)
        val fresh = character(1, 2).copy(favourites = 99)

        val merged = fresh.refreshedOver(shown, pagedIn = true)

        assertEquals(listOf(1, 2, 3, 4), merged.media.map { it.id })
        assertFalse(merged.hasNextPage)
        assertEquals(99, merged.favourites)
    }

    @Test
    fun `a refresh with nothing paged in replaces the list`() {
        val shown = character(1, 2, 3)
        val fresh = character(1, 5)

        assertSame(fresh, fresh.refreshedOver(shown, pagedIn = false))
    }

    @Test
    fun `a page lands on the page as it is now`() {
        // A refresh replaced the first page while the second was on its way.
        val now = character(1, 2).copy(favourites = 99)

        val merged = now.withPage(character(2, 3, hasNextPage = false))

        assertEquals(listOf(1, 2, 3), merged.media.map { it.id })
        assertFalse(merged.hasNextPage)
        assertEquals(99, merged.favourites)
    }

    @Test
    fun `a staff refresh keeps each list that was paged in`() {
        val handoff = PersonHandoff("Mayumi Tanaka", "Mayumi Tanaka", null, null)
        val shown = handoff.toStaff(7).copy(hasNextPage = false, productionMediaHasNextPage = false)
        val fresh = handoff.toStaff(7).copy(hasNextPage = true, productionMediaHasNextPage = true, favourites = 5)

        val charactersOnly = fresh.refreshedOver(shown, charactersPagedIn = true, creditsPagedIn = false)

        assertFalse(charactersOnly.hasNextPage)
        assertTrue(charactersOnly.productionMediaHasNextPage)
        assertEquals(5, charactersOnly.favourites)
    }

    @Test
    fun `a studio page skips titles it already shows`() {
        val merged = studio(1, 2).withPage(studio(2, 3, hasNextPage = false))

        assertEquals(listOf(1, 2, 3), merged.media.map { it.mediaId })
        assertFalse(merged.hasNextPage)
    }

    @Test
    fun `a studio refresh keeps the titles paged in meanwhile`() {
        val merged = studio(1).refreshedOver(studio(1, 2, 3, hasNextPage = false), pagedIn = true)

        assertEquals(listOf(1, 2, 3), merged.media.map { it.mediaId })
    }
}
