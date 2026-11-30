package com.anisync.android.data.mapper

import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Trailer
import com.anisync.android.fragment.MediaHeaderFields
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryEntryHeaderTest {

    @Test
    fun `the header's fields land on the entry and mark it fetched`() {
        val withHeader = entry().withHeader(header())

        assertEquals("#e4a15d", withHeader.coverColor)
        assertEquals("banner.jpg", withHeader.bannerUrl)
        assertEquals(Trailer(id = "abc", site = "youtube", thumbnail = "thumb.jpg"), withHeader.trailer)
        assertEquals(MediaSeason.SPRING, withHeader.season)
        assertEquals(24, withHeader.duration)
        assertTrue(withHeader.headerFetched)
    }

    @Test
    fun `a trailer without an id or a site is dropped`() {
        val noSite = header(trailer = MediaHeaderFields.Trailer("MediaTrailer", id = "abc", site = null, thumbnail = "t"))
        val noId = header(trailer = MediaHeaderFields.Trailer("MediaTrailer", id = null, site = "youtube", thumbnail = "t"))

        assertNull(entry().withHeader(noSite).trailer)
        assertNull(entry().withHeader(noId).trailer)
    }

    @Test
    fun `the start date and next episode fill in only what the entry lacks`() {
        val bare = entry().withHeader(header())
        assertEquals(mapFuzzyDateToLong(2013, 4, 7), bare.mediaStartDate)
        assertEquals(5, bare.nextAiringEpisode)
        assertEquals(600, bare.timeUntilAiring)
        assertEquals(1_700_000_000L, bare.nextAiringEpisodeTime)

        val own = entry().copy(mediaStartDate = 1L, nextAiringEpisode = 9, timeUntilAiring = 60, nextAiringEpisodeTime = 2L)
            .withHeader(header())
        assertEquals(1L, own.mediaStartDate)
        assertEquals(9, own.nextAiringEpisode)
        assertEquals(60, own.timeUntilAiring)
        assertEquals(2L, own.nextAiringEpisodeTime)
    }

    @Test
    fun `a header without a banner clears the entry's old one`() {
        val withHeader = entry().copy(bannerUrl = "old.jpg").withHeader(header(bannerImage = null))

        assertNull(withHeader.bannerUrl)
        assertTrue(withHeader.headerFetched)
    }

    private fun entry() = LibraryEntry(
        id = 1,
        mediaId = 16498,
        titleRomaji = "Shingeki no Kyojin",
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Shingeki no Kyojin",
        coverUrl = null,
        progress = 0,
        totalEpisodes = 25,
        totalChapters = null,
        totalVolumes = null,
        type = MediaType.ANIME,
        status = LibraryStatus.CURRENT,
    )

    private fun header(
        bannerImage: String? = "banner.jpg",
        trailer: MediaHeaderFields.Trailer? = MediaHeaderFields.Trailer("MediaTrailer", "abc", "youtube", "thumb.jpg"),
    ) = MediaHeaderFields(
        __typename = "Media",
        coverImage = MediaHeaderFields.CoverImage("MediaCoverImage", color = "#e4a15d"),
        bannerImage = bannerImage,
        trailer = trailer,
        season = MediaSeason.SPRING,
        duration = 24,
        startDate = MediaHeaderFields.StartDate("FuzzyDate", year = 2013, month = 4, day = 7),
        nextAiringEpisode = MediaHeaderFields.NextAiringEpisode(
            "AiringSchedule", episode = 5, timeUntilAiring = 600, airingAt = 1_700_000_000, id = 1
        ),
        id = 16498,
    )
}
