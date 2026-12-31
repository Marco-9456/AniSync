package com.anisync.android.presentation.entryeditor

import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryRepository
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Result
import com.anisync.android.presentation.util.retryRateLimited
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** What the entry editor opens on. */
sealed interface EntryDraft {
    /** The entry as AniList has it. Id 0 is a title on no list, drafted as Planning. */
    data class Ready(val entry: LibraryEntry) : EntryDraft

    data class Failed(val error: Result.Error) : EntryDraft
}

/**
 * Reads the entry the editor opens on, for the title page, the Library and every cover that can be
 * held, so all of them follow one rule.
 *
 * A library row can be up to a list refresh old, and a sheet opened on it would save that older
 * progress over a change made elsewhere. The row is checked first, and a check that takes longer
 * than two seconds or fails opens on the row as it is. A title the library has no row for can still
 * be on a list added elsewhere since the last sync, and a blank draft would save over that, so it
 * waits for the answer, through a rate limit too.
 */
class EntryEditorLoader internal constructor(
    private val libraryRow: suspend (mediaId: Int) -> LibraryEntry?,
    private val askAniList: suspend (card: LibraryEntry) -> Result<LibraryEntry>,
) {
    @Inject constructor(libraryRepository: LibraryRepository, detailsRepository: DetailsRepository) :
        this(libraryRepository::getEntry, detailsRepository::loadListEntry)

    /** [card] is the title as the caller shows it, and [source] tags the check in the request ledger. */
    suspend fun load(card: LibraryEntry, source: String): EntryDraft {
        val row = libraryRow(card.mediaId)
        if (row != null) {
            val checked = withTimeoutOrNull(CHECK_TIMEOUT_MS) {
                withRequestPriority(RequestPriority.Prefetch, source) { askAniList(row) }
            }
            val entry = (checked as? Result.Success)?.data ?: libraryRow(card.mediaId) ?: row
            return EntryDraft.Ready(entry.asDraft())
        }
        val answer = retryRateLimited {
            withRequestPriority(RequestPriority.Interactive, source) { askAniList(card) }
        }
        return when (answer) {
            is Result.Success -> EntryDraft.Ready(answer.data.asDraft())
            is Result.Error -> EntryDraft.Failed(answer)
        }
    }

    private companion object {
        const val CHECK_TIMEOUT_MS = 2_000L
    }
}

private fun LibraryEntry.asDraft(): LibraryEntry = if (id == 0) copy(status = LibraryStatus.PLANNING) else this
