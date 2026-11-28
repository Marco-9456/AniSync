package com.anisync.android.presentation.details

import com.anisync.android.domain.CardHeader
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.RelatedMedia
import com.anisync.android.domain.Trailer
import com.anisync.android.type.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MediaHandoffsTest {

    @Before
    fun clearOffers() = MediaHandoffs.clear()

    @Test
    fun `a library card hands over the viewer's entry`() {
        val handoff = entry(status = LibraryStatus.CURRENT, progress = 5, notes = "rewatch the finale")
            .toHandoff(isViewerEntry = true)

        assertEquals(99, handoff.details.listEntryId)
        assertEquals(LibraryStatus.CURRENT, handoff.details.listStatus)
        assertEquals(5, handoff.details.listProgress)
        assertEquals("rewatch the finale", handoff.details.listNotes)
        assertTrue(handoff.known.entry)
    }

    @Test
    fun `another list's card hands over no entry, only which tracker to hold`() {
        val handoff = entry(status = LibraryStatus.COMPLETED, progress = 12, notes = "theirs")
            .toHandoff(isViewerEntry = false, onList = LibraryStatus.PLANNING)

        assertNull(handoff.details.listEntryId)
        assertNull(handoff.details.listProgress)
        assertNull(handoff.details.listNotes)
        assertEquals(LibraryStatus.PLANNING, handoff.details.listStatus)
        assertFalse(handoff.known.entry)
    }

    @Test
    fun `an unknown status and blank notes are not handed over as the viewer's`() {
        val handoff = entry(status = LibraryStatus.UNKNOWN, notes = "  ").toHandoff(isViewerEntry = true)

        assertNull(handoff.details.listStatus)
        assertNull(handoff.details.listNotes)
    }

    @Test
    fun `a fetched header without a banner says the title has none`() {
        val handoff = entry(headerFetched = true).toHandoff(isViewerEntry = true)

        assertTrue(handoff.known.banner)
        assertNull(handoff.details.bannerUrl)
    }

    @Test
    fun `an entry that never asked for the header leaves the banner open`() {
        assertFalse(entry().toHandoff(isViewerEntry = true).known.banner)
        assertTrue(entry(bannerUrl = "banner.jpg").toHandoff(isViewerEntry = true).known.banner)
        val trailer = Trailer(id = "abc", site = "youtube", thumbnail = "thumb.jpg")
        assertTrue(entry(trailer = trailer).toHandoff(isViewerEntry = true).known.banner)
    }

    @Test
    fun `a related card without a header keeps its own score and leaves the banner open`() {
        related(header = null).offerAsHandoff()

        val handoff = MediaHandoffs.take(5)!!
        assertFalse(handoff.known.banner)
        assertFalse(handoff.known.entry)
        assertEquals("Second Season", handoff.details.titleUserPreferred)
        assertEquals("TV", handoff.details.format)
    }

    @Test
    fun `a related card's header carries the banner, the type and the score`() {
        val header = CardHeader(type = MediaType.ANIME, averageScore = 84, bannerUrl = null, startYear = 2017)
        related(header = header).offerAsHandoff()

        val handoff = MediaHandoffs.take(5)!!
        assertTrue(handoff.known.banner)
        assertEquals(MediaType.ANIME, handoff.details.type)
        assertEquals(84, handoff.details.score)
        assertEquals(2017, handoff.details.seasonYear)
    }

    @Test
    fun `an offer is taken once`() {
        related(header = null).offerAsHandoff()

        assertNotNull(MediaHandoffs.take(5))
        assertNull(MediaHandoffs.take(5))
    }

    @Test
    fun `clearing drops the cover keys with the offers`() {
        MediaHandoffs.offerCoverKey(5, "library-5-HIGH")
        related(header = null).offerAsHandoff()

        MediaHandoffs.clear()

        assertNull(MediaHandoffs.take(5))
        assertNull(MediaHandoffs.takeCoverKey(5))
    }

    @Test
    fun `a copy takes the viewer's entry from a page that has one`() {
        val shown = blankMediaDetails(5).copy(listEntryId = 99, listStatus = LibraryStatus.CURRENT, listProgress = 3)
        val loaded = blankMediaDetails(5).copy(titleUserPreferred = "Loaded", listEntryId = null)

        val merged = loaded.withEntryFrom(shown)

        assertEquals("Loaded", merged.titleUserPreferred)
        assertEquals(99, merged.listEntryId)
        assertEquals(LibraryStatus.CURRENT, merged.listStatus)
        assertEquals(3, merged.listProgress)
    }

    @Test
    fun `a page without an entry leaves the copy's own`() {
        val loaded = blankMediaDetails(5).copy(listEntryId = 7, listStatus = LibraryStatus.PAUSED)

        assertEquals(loaded, loaded.withEntryFrom(null))
        assertEquals(loaded, loaded.withEntryFrom(blankMediaDetails(5)))
    }

    private fun entry(
        status: LibraryStatus = LibraryStatus.CURRENT,
        progress: Int = 0,
        notes: String? = null,
        bannerUrl: String? = null,
        trailer: Trailer? = null,
        headerFetched: Boolean = false,
    ) = LibraryEntry(
        id = 99,
        mediaId = 5,
        titleRomaji = "Shingeki no Kyojin",
        titleEnglish = "Attack on Titan",
        titleNative = null,
        titleUserPreferred = "Shingeki no Kyojin",
        coverUrl = "cover.jpg",
        progress = progress,
        totalEpisodes = 25,
        totalChapters = null,
        totalVolumes = null,
        type = MediaType.ANIME,
        status = status,
        notes = notes,
        bannerUrl = bannerUrl,
        trailer = trailer,
        headerFetched = headerFetched,
    )

    private fun related(header: CardHeader?) = RelatedMedia(
        id = 5,
        titleRomaji = null,
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Second Season",
        coverUrl = "cover.jpg",
        format = "TV",
        status = "FINISHED",
        relationType = "SEQUEL",
        header = header,
    )
}
