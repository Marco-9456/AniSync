package com.anisync.android.presentation.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.presentation.components.AppModalBottomSheet
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.components.WhatsNewPill
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.components.rememberControlledSliderState
import kotlin.math.roundToInt

/**
 * Bottom sheet for the Library's view button. Replaces the old plain grid/list toggle with:
 *  - a List / Grid choice (Material 3 segmented buttons),
 *  - an "Automatic" switch that sizes grid columns to the window width, and
 *  - a columns slider (2..8) used when Automatic is off.
 *
 * The column controls only apply to the grid layout, so they are disabled in list mode. The column
 * preference is app-wide (see AppSettings / posterGridColumns); the list/grid choice is the Library's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryViewOptionsSheet(
    visible: Boolean,
    isGridView: Boolean,
    autoColumns: Boolean,
    columnCount: Int,
    showScore: Boolean,
    showAverageScore: Boolean,
    onSetGridView: (Boolean) -> Unit,
    onSetAutoColumns: (Boolean) -> Unit,
    onSetColumnCount: (Int) -> Unit,
    onSetShowScore: (Boolean) -> Unit,
    onSetShowAverageScore: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val whatsNewStore = LocalWhatsNew.current
    // Read as the sheet opens, so the pill stays up while it is open and is gone the next time.
    val averageScoreNew = remember { WhatsNewItem.LIBRARY_AVERAGE_SCORE in whatsNewStore.active.value }
    LaunchedEffect(Unit) { whatsNewStore.markSeen(WhatsNewItem.LIBRARY_AVERAGE_SCORE) }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = stringResource(R.string.library_card_options),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Spacer(Modifier.height(16.dp))

            // Automatic columns — only meaningful for the grid layout.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_view_automatic),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.library_view_automatic_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoColumns,
                    onCheckedChange = onSetAutoColumns,
                    enabled = isGridView
                )
            }

            Spacer(Modifier.height(8.dp))

            // Manual column count (2..8), used when Automatic is off.
            val sliderEnabled = isGridView && !autoColumns
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.library_view_columns),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (sliderEnabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = columnCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                state = rememberControlledSliderState(
                    value = columnCount.toFloat(),
                    valueRange = AppSettings.MIN_GRID_COLUMNS.toFloat()..AppSettings.MAX_GRID_COLUMNS.toFloat(),
                    steps = AppSettings.MAX_GRID_COLUMNS - AppSettings.MIN_GRID_COLUMNS - 1
                ),
                onValueChange = { onSetColumnCount(it.roundToInt()) },
                enabled = sliderEnabled
            )

            Spacer(Modifier.height(16.dp))

            // Score badge — applies to both layouts, so it's not gated on grid mode.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_view_show_score),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.library_view_show_score_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showScore,
                    onCheckedChange = onSetShowScore
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.library_view_show_average_score),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (averageScoreNew) WhatsNewPill(WhatsNewItem.Kind.NEW)
                    }
                    Text(
                        text = stringResource(R.string.library_view_show_average_score_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showAverageScore,
                    onCheckedChange = onSetShowAverageScore
                )
            }
        }
    }
}
