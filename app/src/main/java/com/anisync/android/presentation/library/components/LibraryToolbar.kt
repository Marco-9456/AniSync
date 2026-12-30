package com.anisync.android.presentation.library.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.components.WhatsNewDot
import com.anisync.android.presentation.components.WhatsNewPill
import com.anisync.android.presentation.components.menu.Menu
import com.anisync.android.presentation.components.rememberActiveWhatsNew
import com.anisync.android.presentation.library.LibrarySort

@Composable
fun LibrarySort.label(): String = when (this) {
    LibrarySort.TITLE -> stringResource(R.string.sort_title_az)
    LibrarySort.PROGRESS -> stringResource(R.string.sort_progress)
    LibrarySort.AIRING_SOON -> stringResource(R.string.sort_airing_soon)
    LibrarySort.SCORE -> stringResource(R.string.sort_score)
    LibrarySort.LAST_UPDATED -> stringResource(R.string.sort_last_updated)
    LibrarySort.LAST_ADDED -> stringResource(R.string.sort_last_added)
    LibrarySort.START_DATE -> stringResource(R.string.sort_start_date)
    LibrarySort.RELEASE_DATE -> stringResource(R.string.sort_release_date)
    LibrarySort.PRIORITY -> stringResource(R.string.sort_priority)
}

/**
 * The library overflow.
 *
 * Calendar and Notes moved here from the search field, where they sat as two unlabelled icons: both
 * navigate away from the library, so neither is a library control. "Show private entries" gets its
 * first entry point at all — the action existed in the ViewModel with nothing calling it — and
 * Refresh gives pull-to-refresh a path that does not require a gesture.
 */
@Composable
fun LibraryOverflowMenu(
    expanded: Boolean,
    showPrivateEntries: Boolean,
    onDismiss: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenNotes: () -> Unit,
    onTogglePrivate: (Boolean) -> Unit,
    onManageLists: () -> Unit,
    onCardOptions: () -> Unit,
    onRefresh: () -> Unit,
    /** Grid or list, when the bar has no room for its own toggle. Null leaves the choice out. */
    isGridView: Boolean? = null,
    onSetGridView: (Boolean) -> Unit = {}
) {
    val whatsNewStore = LocalWhatsNew.current
    // Read as the menu opens, so the pill stays up while it is open and is gone the next time.
    val showViewMoved = remember(expanded) {
        expanded && isGridView != null && WhatsNewItem.LIBRARY_VIEW_MOVED in whatsNewStore.active.value
    }
    LaunchedEffect(showViewMoved) {
        if (showViewMoved) whatsNewStore.markSeen(WhatsNewItem.LIBRARY_VIEW_MOVED)
    }
    val averageScoreNew = WhatsNewItem.LIBRARY_AVERAGE_SCORE in rememberActiveWhatsNew()
    Menu(expanded = expanded, onDismissRequest = onDismiss) {
        item(
            text = stringResource(R.string.calendar_open),
            leadingIcon = Icons.Default.CalendarMonth,
            onClick = {
                onDismiss()
                onOpenCalendar()
            }
        )
        item(
            text = stringResource(R.string.a11y_open_notes_journal),
            leadingIcon = Icons.AutoMirrored.Filled.EventNote,
            onClick = {
                onDismiss()
                onOpenNotes()
            }
        )
        gap()
        if (isGridView != null) {
            // On the row that is not selected, where the pill keeps its own container colour.
            val movedPill: @Composable () -> Unit = { WhatsNewPill(WhatsNewItem.Kind.MOVED) }
            item(
                text = stringResource(R.string.library_menu_grid),
                leadingIcon = Icons.Outlined.GridView,
                selected = isGridView,
                trailing = if (showViewMoved && !isGridView) movedPill else null,
                onClick = {
                    onDismiss()
                    onSetGridView(true)
                }
            )
            item(
                text = stringResource(R.string.library_menu_list),
                leadingIcon = Icons.Outlined.ViewAgenda,
                selected = !isGridView,
                trailing = if (showViewMoved && isGridView) movedPill else null,
                onClick = {
                    onDismiss()
                    onSetGridView(false)
                }
            )
            gap()
        }
        item(
            text = stringResource(R.string.manage_tabs),
            leadingIcon = Icons.AutoMirrored.Filled.List,
            onClick = {
                onDismiss()
                onManageLists()
            }
        )
        item(
            text = stringResource(R.string.library_card_options),
            leadingIcon = Icons.Default.Tune,
            trailing = if (averageScoreNew) ({ WhatsNewDot() }) else null,
            onClick = {
                onDismiss()
                onCardOptions()
            }
        )
        item(
            text = stringResource(R.string.library_show_private),
            leadingIcon = if (showPrivateEntries) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
            trailingLabel = stringResource(
                if (showPrivateEntries) R.string.library_on else R.string.library_off
            ),
            selected = showPrivateEntries,
            onClick = {
                onDismiss()
                onTogglePrivate(!showPrivateEntries)
            }
        )
        item(
            text = stringResource(R.string.library_refresh),
            leadingIcon = Icons.Default.Refresh,
            onClick = {
                onDismiss()
                onRefresh()
            }
        )
    }
}
