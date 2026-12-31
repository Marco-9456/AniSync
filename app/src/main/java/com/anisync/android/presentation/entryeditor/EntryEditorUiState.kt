package com.anisync.android.presentation.entryeditor

import androidx.compose.runtime.Immutable
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.ScoreFormat

@Immutable
data class EntryEditorUiState(
    /** The entry the sheet shows, or null while it is closed. */
    val entry: LibraryEntry? = null,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
    val saving: Boolean = false,
    val scoreFormat: ScoreFormat = ScoreFormat.POINT_100,
    /** The viewer's custom lists for the entry's type. */
    val customLists: List<String> = emptyList(),
    /** The advanced scoring categories for the entry's type, empty while advanced scoring is off. */
    val advancedScoring: List<String> = emptyList(),
)

sealed interface EntryEditorAction {
    /** A cover was held. [card] is the title as that cover shows it. */
    data class Open(val card: LibraryEntry) : EntryEditorAction

    data object Retry : EntryEditorAction

    data class Save(val entry: LibraryEntry) : EntryEditorAction

    data object Delete : EntryEditorAction

    data object Dismiss : EntryEditorAction
}
