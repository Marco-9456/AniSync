package com.anisync.android.data.local

import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryHeaderTest {

    /** A row an add to planning wrote from a card: a name and a cover, an entry, no header. */
    private val thin = LibraryEntryEntity(
        id = 4711,
        ownerId = 1,
        mediaId = 120377,
        titleRomaji = null,
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Cyberpunk: Edgerunners",
        coverUrl = "cover-from-card",
        progress = 3,
        totalEpisodes = 10,
        totalChapters = null,
        totalVolumes = null,
        mediaType = MediaType.ANIME,
        status = LibraryStatus.CURRENT,
        nextAiringEpisode = null,
        timeUntilAiring = null,
        mediaStatus = null,
        score = 8.5,
        notes = "after the movie",
        customLists = listOf("Favourites"),
        isPrivate = true,
        updatedAt = 1_796_200_000_000L,
        lastUpdated = 5L,
    )

    private val header = thin.copy(
        id = 0,
        titleRomaji = "Cyberpunk: Edgerunners",
        titleEnglish = "Cyberpunk: Edgerunners",
        titleNative = "サイバーパンク エッジランナーズ",
        coverUrl = "cover-from-details",
        coverLarge = "large",
        format = MediaFormat.TV,
        nextAiringEpisode = 4,
        timeUntilAiring = 3_600,
        nextAiringEpisodeTime = 1_796_203_600L,
        mediaStatus = "RELEASING",
        genres = listOf("Action", "Sci-Fi"),
        averageScore = 86,
        bannerUrl = "banner",
        season = MediaSeason.FALL,
        duration = 25,
        // The details know nothing of the viewer's entry, these must not travel.
        progress = 0,
        status = LibraryStatus.UNKNOWN,
        score = 0.0,
        notes = null,
        customLists = emptyList(),
        isPrivate = false,
        updatedAt = null,
        headerFetched = true,
    )

    @Test
    fun `the title's columns come from the header and the row says it has them`() {
        val filled = thin.withHeaderOf(header)

        assertEquals(listOf("Action", "Sci-Fi"), filled.genres)
        assertEquals(4, filled.nextAiringEpisode)
        assertEquals(1_796_203_600L, filled.nextAiringEpisodeTime)
        assertEquals("RELEASING", filled.mediaStatus)
        assertEquals("banner", filled.bannerUrl)
        assertEquals(86, filled.averageScore)
        assertEquals(MediaFormat.TV, filled.format)
        assertEquals("cover-from-details", filled.coverUrl)
        assertTrue(filled.headerFetched)
    }

    @Test
    fun `the viewer's entry stays as the row had it`() {
        val filled = thin.withHeaderOf(header)

        assertEquals(4711, filled.id)
        assertEquals(1, filled.ownerId)
        assertEquals(3, filled.progress)
        assertEquals(LibraryStatus.CURRENT, filled.status)
        assertEquals(8.5, filled.score)
        assertEquals("after the movie", filled.notes)
        assertEquals(listOf("Favourites"), filled.customLists)
        assertTrue(filled.isPrivate)
        assertEquals(1_796_200_000_000L, filled.updatedAt)
        assertEquals(5L, filled.lastUpdated)
    }

    @Test
    fun `a row starts without a header until it is given one`() {
        assertFalse(thin.headerFetched)
    }
}
