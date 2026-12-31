package com.anisync.android.presentation.entryeditor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.presentation.library.components.EditLibraryEntrySheet
import com.anisync.android.presentation.util.LocalLibraryStatuses
import com.anisync.android.presentation.util.LocalPaneSheetBounds
import com.anisync.android.ui.theme.ProvideDisplaySize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Opens the entry editor on the title a held cover shows. [EntryEditorHost] provides it, and where it
 * is null, holding a cover does nothing.
 */
@Stable
class EntryEditor internal constructor(
    private val onOpen: (LibraryEntry, SheetPlace) -> Unit,
    private val tip: EntryHoldTip,
) {
    /** [card] is the title as the cover shows it, on whoever's list the cover sits. */
    fun open(card: LibraryEntry, place: SheetPlace) = onOpen(card, place)

    internal fun tipShowsOn(mediaId: Int, source: String): Boolean = tip.showsOn(mediaId, source)

    internal fun claimTip(mediaId: Int, source: String): Boolean = tip.claim(mediaId, source)

    internal fun releaseTip(mediaId: Int, source: String) = tip.release(mediaId, source)
}

val LocalEntryEditor = staticCompositionLocalOf<EntryEditor?> { null }

/** Where a held cover sits: the sheet wears its page's colors and opens in its pane. */
@Immutable
class SheetPlace(val colors: ColorScheme, val paneBounds: State<Rect?>?)

/**
 * Lets every cover in [content] open the entry editor when held. One host serves the whole app, and
 * the sheet takes its colors and pane from the cover that was held.
 */
@Composable
fun EntryEditorHost(content: @Composable () -> Unit) {
    val viewModel: EntryEditorViewModel = hiltViewModel()
    val canHold by viewModel.canHold.collectAsStateWithLifecycle()
    var place by remember { mutableStateOf<SheetPlace?>(null) }
    val editor = remember(viewModel) {
        EntryEditor(
            onOpen = { card, heldAt ->
                place = heldAt
                viewModel.onAction(EntryEditorAction.Open(card))
            },
            tip = viewModel.holdTip,
        )
    }
    CompositionLocalProvider(LocalEntryEditor provides editor.takeIf { canHold }, content = content)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val entry = state.entry ?: return
    MaterialTheme(colorScheme = place?.colors ?: MaterialTheme.colorScheme) {
        CompositionLocalProvider(LocalPaneSheetBounds provides place?.paneBounds) {
            EditLibraryEntrySheet(
                entry = entry,
                scoreFormat = state.scoreFormat,
                availableCustomLists = state.customLists,
                advancedScoringCategories = state.advancedScoring,
                loading = state.loading,
                loadFailed = state.loadFailed,
                saving = state.saving,
                onDismiss = { viewModel.onAction(EntryEditorAction.Dismiss) },
                onSave = { viewModel.onAction(EntryEditorAction.Save(it)) },
                onDelete = { viewModel.onAction(EntryEditorAction.Delete) },
                onRetry = { viewModel.onAction(EntryEditorAction.Retry) },
            )
        }
    }
}

/** What a screen reader calls the hold on a cover, by whether the title is on one of the viewer's lists. */
@Composable
fun entryHoldLabel(onList: Boolean): String =
    stringResource(if (onList) R.string.a11y_hold_edit_entry else R.string.a11y_hold_add_entry)

/** A held cover's action and what a screen reader calls it. */
@Immutable
class EntryHold(val label: String, val onHold: () -> Unit)

/**
 * The hold that opens the entry editor on the title a cover shows, or null where no
 * [EntryEditorHost] is around the cover. [card] gives the title as the cover shows it.
 */
@Composable
fun rememberEntryHold(mediaId: Int, card: () -> LibraryEntry): EntryHold? {
    val editor = LocalEntryEditor.current ?: return null
    val label = entryHoldLabel(onList = LocalLibraryStatuses.current[mediaId] != null)
    val colors = MaterialTheme.colorScheme
    val paneBounds = LocalPaneSheetBounds.current
    val currentCard by rememberUpdatedState(card)
    return remember(editor, label, colors, paneBounds) {
        EntryHold(label) { editor.open(currentCard(), SheetPlace(colors, paneBounds)) }
    }
}

/**
 * The tip that covers can be held, drawn under this cover when it is the one to show it, see
 * [EntryHoldTip]. [source] is the source this cover opens its title page with. Call it last inside
 * the cover's box. Every other cover composes nothing here.
 */
@Composable
fun BoxScope.EntryHoldTipAnchor(mediaId: Int, source: String) {
    val editor = LocalEntryEditor.current ?: return
    if (!editor.tipShowsOn(mediaId, source)) return
    HoldTip(editor, mediaId, source)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.HoldTip(editor: EntryEditor, mediaId: Int, source: String) {
    val state = rememberTooltipState(isPersistent = true)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var inView by remember { mutableStateOf(false) }
    // Once the page has settled and the cover is in view, so the tip never rides a transition or
    // points at a cover scrolled away.
    LaunchedEffect(inView) {
        if (!inView) return@LaunchedEffect
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        if (!editor.claimTip(mediaId, source)) return@LaunchedEffect
        try {
            withTimeoutOrNull(TipDurationMillis) { state.show() }
        } finally {
            editor.releaseTip(mediaId, source)
        }
    }
    // The tooltip box sizes itself to its anchor, so the anchor is what spans the cover.
    Box(Modifier.matchParentSize().onGloballyPositioned { inView = it.isMostlyInView() }) {
        TooltipBox(
            positionProvider = rememberBelowStartPositionProvider(),
            tooltip = {
                ProvideDisplaySize {
                    PlainTooltip(maxWidth = TipMaxWidth) { Text(stringResource(R.string.edit_entry_hold_tip)) }
                }
            },
            state = state,
            // Never in the way: touches pass through, and any tap or scroll puts it away.
            focusable = false,
            enableUserInput = false,
        ) {
            Box(Modifier.fillMaxSize())
        }
    }
}

private fun LayoutCoordinates.isMostlyInView(): Boolean {
    if (size.width == 0 || size.height == 0) return false
    val shown = boundsInWindow()
    return shown.width >= size.width * 0.9f && shown.height >= size.height * 0.9f
}

/** Under the cover and lined up with its leading edge, or over it when the window ends first. */
@Composable
private fun rememberBelowStartPositionProvider(): PopupPositionProvider {
    val spacing = with(LocalDensity.current) { 4.dp.roundToPx() }
    return remember(spacing) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val x = if (layoutDirection == LayoutDirection.Ltr) {
                    anchorBounds.left
                } else {
                    anchorBounds.right - popupContentSize.width
                }
                val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                val below = anchorBounds.bottom + spacing
                val y = if (below + popupContentSize.height <= windowSize.height) {
                    below
                } else {
                    anchorBounds.top - spacing - popupContentSize.height
                }
                return IntOffset(x.coerceIn(0, maxX), y.coerceAtLeast(0))
            }
        }
    }
}

private const val TipDurationMillis = 4_000L

// Room for the tip on one line. Plain tooltips stop at 200dp, a few short of this one.
private val TipMaxWidth = 280.dp
