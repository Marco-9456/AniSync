package com.anisync.android.presentation.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.components.AppModalBottomSheet
import com.anisync.android.presentation.settings.RadioSettingsItem
import com.anisync.android.presentation.settings.SettingsGroup

/**
 * A single-choice bottom-sheet picker built from the shared settings vocabulary: a heading followed
 * by a [SettingsGroup] of [RadioSettingsItem]s. Use this for plain enumerations (theme mode, app
 * language, …) so every picker reads the same. Richer pickers that need previews or grids keep their
 * bespoke sheet.
 *
 * The caller owns dismissal: have [onSelect] apply the value and close the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SettingsPickerSheet(
    title: String,
    items: List<T>,
    selected: T?,
    itemLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    itemSubtitle: @Composable (T) -> String? = { null },
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = modifier,
    ) {
        val scrollState = rememberScrollState()
        val chosenRow = remember { BringIntoViewRequester() }
        // The sheet's window gets its navigation bar inset a few frames in, which shrinks the viewport.
        val viewport = scrollState.viewportSize
        LaunchedEffect(viewport) {
            if (viewport > 0) chosenRow.bringIntoView()
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            SettingsGroup(
                modifier = Modifier
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, end = 16.dp, bottom = 32.dp)
                    .selectableGroup()
            ) {
                items.forEach { item ->
                    val chosen = item == selected
                    RadioSettingsItem(
                        title = itemLabel(item),
                        subtitle = itemSubtitle(item),
                        selected = chosen,
                        onClick = { onSelect(item) },
                        modifier = if (chosen) Modifier.bringIntoViewRequester(chosenRow) else Modifier,
                    )
                }
            }
        }
    }
}
