package com.anisync.android.presentation.entryeditor

import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Result
import com.anisync.android.type.MediaType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntryEditorLoaderTest {

    private fun entry(id: Int, status: LibraryStatus, progress: Int = 0) = LibraryEntry(
        id = id,
        mediaId = 21,
        titleRomaji = "A title",
        titleEnglish = null,
        titleNative = null,
        titleUserPreferred = "A title",
        coverUrl = "https://img/cover.jpg",
        progress = progress,
        totalEpisodes = 12,
        totalChapters = null,
        totalVolumes = null,
        type = MediaType.ANIME,
        status = status,
    )

    private val card = entry(id = 0, status = LibraryStatus.UNKNOWN)

    @Test
    fun `a tracked title opens on what AniList has now`() = runTest {
        val row = entry(id = 7, status = LibraryStatus.CURRENT, progress = 3)
        val loader = EntryEditorLoader(
            libraryRow = { row },
            askAniList = { Result.Success(it.copy(progress = 5)) },
        )

        val draft = loader.load(card, source = "test") as EntryDraft.Ready

        assertEquals(5, draft.entry.progress)
    }

    @Test
    fun `a slow check opens on the row after two seconds`() = runTest {
        val row = entry(id = 7, status = LibraryStatus.CURRENT, progress = 3)
        val loader = EntryEditorLoader(libraryRow = { row }, askAniList = { awaitCancellation() })

        val draft = loader.load(card, source = "test") as EntryDraft.Ready

        assertEquals(row, draft.entry)
        assertEquals(2_000L, currentTime)
    }

    @Test
    fun `a failed check opens on the row as the check left it`() = runTest {
        val row = entry(id = 7, status = LibraryStatus.CURRENT, progress = 3)
        val written = row.copy(progress = 4)
        var reads = 0
        val loader = EntryEditorLoader(
            libraryRow = { if (reads++ == 0) row else written },
            askAniList = { Result.Error("offline") },
        )

        val draft = loader.load(card, source = "test") as EntryDraft.Ready

        assertEquals(written, draft.entry)
    }

    @Test
    fun `a title on no list is drafted as planning`() = runTest {
        val loader = EntryEditorLoader(libraryRow = { null }, askAniList = { Result.Success(it) })

        val draft = loader.load(card, source = "test") as EntryDraft.Ready

        assertEquals(0, draft.entry.id)
        assertEquals(LibraryStatus.PLANNING, draft.entry.status)
    }

    @Test
    fun `an untracked title waits out a rate limit`() = runTest {
        var asks = 0
        val loader = EntryEditorLoader(
            libraryRow = { null },
            askAniList = {
                if (asks++ == 0) Result.Error("limited", code = 429, countdownSeconds = 30) else Result.Success(it)
            },
        )

        val draft = loader.load(card, source = "test")

        assertTrue(draft is EntryDraft.Ready)
        assertEquals(2, asks)
    }

    @Test
    fun `an untracked title that cannot be checked opens nothing to save`() = runTest {
        val loader = EntryEditorLoader(libraryRow = { null }, askAniList = { Result.Error("offline") })

        val draft = loader.load(card, source = "test")

        assertTrue(draft is EntryDraft.Failed)
    }
}
