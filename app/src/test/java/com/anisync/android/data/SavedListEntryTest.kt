package com.anisync.android.data

import com.anisync.android.SaveMediaListEntryMutation
import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.data.local.entity.MediaDetailsEntity
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Trailer
import com.anisync.android.domain.titleOnly
import com.anisync.android.fragment.ViewerListEntryFields
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaListStatus
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedListEntryTest {

    private fun saved(
        id: Int = 4711,
        status: MediaListStatus? = MediaListStatus.PLANNING,
        progress: Int? = 0,
        score: Double? = 0.0,
    ) = SaveMediaListEntryMutation.SaveMediaListEntry(
        __typename = "MediaList",
        id = id,
        status = status,
        progress = progress,
        progressVolumes = null,
        score = score,
        advancedScores = null,
        repeat = 0,
        priority = 0,
        notes = "Start after the movie",
        startedAt = SaveMediaListEntryMutation.StartedAt("FuzzyDate", 2026, 12, 2),
        completedAt = null,
        customLists = mapOf("Favourites" to true, "Rewatch" to false),
        `private` = true,
        hiddenFromStatusLists = false,
        updatedAt = 1_796_200_000,
        createdAt = 1_796_200_000,
    )

    private fun cachedTitle(
        format: String? = "TV",
        season: String? = "FALL",
    ) = MediaDetailsEntity(
        id = 120377,
        titleRomaji = "Cyberpunk: Edgerunners",
        titleEnglish = "Cyberpunk: Edgerunners",
        titleNative = null,
        titleUserPreferred = "Cyberpunk: Edgerunners",
        coverUrl = "https://img/extra.jpg",
        coverMedium = "https://img/medium.jpg",
        coverLarge = "https://img/large.jpg",
        coverExtraLarge = "https://img/extra.jpg",
        coverColor = "#e4a15d",
        bannerUrl = "https://img/banner.jpg",
        description = "",
        score = 86,
        popularity = 250_000,
        episodes = 10,
        nextAiringEpisode = 7,
        nextAiringEpisodeTime = 1_796_300_000L,
        nextAiringTimeUntil = 100_000,
        chapters = null,
        volumes = null,
        mediaType = MediaType.ANIME,
        status = "RELEASING",
        format = format,
        genres = listOf("Action", "Sci-Fi"),
        source = null,
        studio = null,
        year = 2022,
        startDate = null,
        endDate = null,
        season = season,
        seasonYear = 2022,
        duration = 25,
        tags = emptyList(),
        trailer = Trailer.of("abc", "youtube", null),
        listEntryId = null,
        listStatus = null,
        listProgress = null,
        characters = emptyList(),
        relations = emptyList(),
        externalLinks = emptyList(),
    )

    @Test
    fun `a save answer keeps every list field and both timestamps`() {
        val entry = saved().asViewerEntry()

        assertEquals(4711, entry.id)
        assertEquals(MediaListStatus.PLANNING, entry.status)
        assertEquals("Start after the movie", entry.notes)
        assertEquals(true, entry.`private`)
        assertEquals(2026, entry.startedAt?.year)
        assertEquals(12, entry.startedAt?.month)
        assertNull(entry.completedAt)
        assertEquals(mapOf("Favourites" to true, "Rewatch" to false), entry.customLists)
        assertEquals(1_796_200_000, entry.updatedAt)
        assertEquals(1_796_200_000, entry.createdAt)
    }

    @Test
    fun `the cached title gives the half of the row the list sync would have filled`() {
        val row = cachedTitle().toLibraryEntry()

        assertEquals(0, row.id)
        assertEquals(120377, row.mediaId)
        assertEquals(MediaFormat.TV, row.format)
        assertEquals(MediaSeason.FALL, row.season)
        assertEquals(2022, row.seasonYear)
        assertEquals(listOf("Action", "Sci-Fi"), row.genres)
        assertEquals(86, row.averageScore)
        assertEquals("#e4a15d", row.coverColor)
        assertEquals("https://img/banner.jpg", row.bannerUrl)
        assertEquals(25, row.duration)
        assertEquals(7, row.nextAiringEpisode)
        assertEquals(100_000, row.timeUntilAiring)
        assertEquals(1_796_300_000L, row.nextAiringEpisodeTime)
        assertEquals("RELEASING", row.mediaStatus)
        assertEquals("https://img/medium.jpg", row.cover?.medium)
        assertTrue("a header the details carried is marked as fetched", row.headerFetched)
    }

    @Test
    fun `a format or season the app does not know is left unset`() {
        val row = cachedTitle(format = "HOLOGRAM", season = "MONSOON").toLibraryEntry()

        assertNull(row.format)
        assertNull(row.season)
    }

    @Test
    fun `a new entry's row is the title's half with the answer's list half`() {
        val row = cachedTitle().toLibraryEntry().withListEntry(saved(status = MediaListStatus.CURRENT, progress = 3).asViewerEntry())

        assertEquals(4711, row.id)
        assertEquals(LibraryStatus.CURRENT, row.status)
        assertEquals(3, row.progress)
        assertEquals("Start after the movie", row.notes)
        assertTrue(row.isPrivate)
        assertEquals(listOf("Favourites"), row.customLists)
        assertEquals(1_796_200_000_000L, row.updatedAt)
        assertEquals(MediaFormat.TV, row.format)
        assertEquals(listOf("Action", "Sci-Fi"), row.genres)
    }

    private val askedAt = 1_796_200_000_000L

    private fun existingRow(lastUpdated: Long) = LibraryEntryEntity(
        id = 4711,
        ownerId = 1,
        mediaId = 120377,
        titleRomaji = null,
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Cyberpunk: Edgerunners",
        coverUrl = null,
        progress = 0,
        totalEpisodes = 10,
        totalChapters = null,
        totalVolumes = null,
        mediaType = MediaType.ANIME,
        status = LibraryStatus.PLANNING,
        nextAiringEpisode = null,
        timeUntilAiring = null,
        mediaStatus = null,
        lastUpdated = lastUpdated,
    )

    @Test
    fun `a saved entry with no row yet is taken`() {
        val plan = planListEntrySync(localWhenAsked = null, local = null, server = saved().asViewerEntry(), askedAt = askedAt)

        assertTrue(plan is ListEntrySync.Take)
    }

    @Test
    fun `a row a list sync wrote while the save was out is left alone`() {
        val plan = planListEntrySync(
            localWhenAsked = null,
            local = existingRow(lastUpdated = askedAt + 500),
            server = saved().asViewerEntry(),
            askedAt = askedAt,
        )

        assertEquals(ListEntrySync.Keep, plan)
    }

    /** A title as another member's list shows it, with their entry on it. */
    private fun card(type: MediaType? = MediaType.MANGA, mediaStatus: String? = "FINISHED") = LibraryEntry(
        id = 99,
        mediaId = 120377,
        titleRomaji = "Chainsaw Man",
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "Chainsaw Man",
        coverUrl = "https://img/card.jpg",
        progress = 40,
        totalEpisodes = null,
        totalChapters = 97,
        totalVolumes = 11,
        type = type,
        status = LibraryStatus.COMPLETED,
        mediaStatus = mediaStatus,
        score = 9.0,
    )

    @Test
    fun `the row the library holds is the title's half before anything else`() {
        val half = mediaHalfForSave(existingRow(lastUpdated = askedAt), cachedTitle(), card())

        assertEquals("Cyberpunk: Edgerunners", half?.titleUserPreferred)
        assertEquals(4711, half?.id)
    }

    @Test
    fun `the cached details come before a card`() {
        val half = mediaHalfForSave(null, cachedTitle(), card())

        assertEquals(MediaType.ANIME, half?.type)
        assertEquals("https://img/extra.jpg", half?.coverUrl)
    }

    @Test
    fun `a card is the title's half when nothing else knows the title`() {
        val half = mediaHalfForSave(null, null, card())

        assertEquals(MediaType.MANGA, half?.type)
        assertEquals(97, half?.totalChapters)
        assertEquals("FINISHED", half?.mediaStatus)
    }

    @Test
    fun `the answer replaces the list half a card came with`() {
        val row = mediaHalfForSave(null, null, card())!!
            .withListEntry(saved(id = 4711, status = MediaListStatus.PLANNING, progress = 0, score = 0.0).asViewerEntry())

        assertEquals(4711, row.id)
        assertEquals(LibraryStatus.PLANNING, row.status)
        assertEquals(0, row.progress)
        assertEquals(0.0, row.score ?: 0.0, 0.0)
        assertEquals("Chainsaw Man", row.titleUserPreferred)
    }

    @Test
    fun `a card with no type is not used`() {
        assertNull(mediaHalfForSave(null, null, card(type = null)))
    }

    @Test
    fun `a media status that is not AniList's is dropped from a card`() {
        assertNull(mediaHalfForSave(null, null, card(mediaStatus = "UPCOMING"))?.mediaStatus)
    }

    @Test
    fun `nothing known gives no half`() {
        assertNull(mediaHalfForSave(null, null, null))
    }

    @Test
    fun `a card from someone else's list opens as the title alone`() {
        val theirs = cachedTitle().toLibraryEntry().copy(
            id = 99,
            status = LibraryStatus.COMPLETED,
            progress = 10,
            score = 9.0,
            notes = "Their note",
            rewatches = 2,
            customLists = listOf("Theirs"),
            startedAt = 1_796_000_000_000L,
            isPrivate = true,
        )

        val card = theirs.titleOnly()

        assertEquals(0, card.id)
        assertEquals(LibraryStatus.UNKNOWN, card.status)
        assertEquals(0, card.progress)
        assertEquals(0.0, card.score)
        assertNull(card.notes)
        assertEquals(0, card.rewatches)
        assertTrue(card.customLists.isEmpty())
        assertNull(card.startedAt)
        assertEquals(false, card.isPrivate)
        assertEquals(theirs.mediaId, card.mediaId)
        assertEquals(theirs.titleUserPreferred, card.titleUserPreferred)
        assertEquals(theirs.cover, card.cover)
        assertEquals(theirs.totalEpisodes, card.totalEpisodes)
        assertEquals(theirs.format, card.format)
        assertEquals(theirs.coverColor, card.coverColor)
        assertTrue(card.headerFetched)
    }

    @Test
    fun `the answer's type and totals fill what a card did not know`() {
        val card = cachedTitle().toLibraryEntry().copy(type = null, format = null, totalEpisodes = null)
        val answer = card.copy(type = MediaType.ANIME, format = MediaFormat.ONA, totalEpisodes = 12)

        val filled = card.withTotalsFrom(answer)

        assertEquals(MediaType.ANIME, filled.type)
        assertEquals(MediaFormat.ONA, filled.format)
        assertEquals(12, filled.totalEpisodes)
    }

    @Test
    fun `an answer without totals leaves the row's own`() {
        val row = cachedTitle().toLibraryEntry()
        val answer = row.copy(type = null, format = null, totalEpisodes = null)

        val kept = row.withTotalsFrom(answer)

        assertEquals(MediaType.ANIME, kept.type)
        assertEquals(MediaFormat.TV, kept.format)
        assertEquals(10, kept.totalEpisodes)
    }
}
