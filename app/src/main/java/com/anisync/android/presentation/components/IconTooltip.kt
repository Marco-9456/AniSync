package com.anisync.android.presentation.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.anisync.android.ui.theme.ProvideDisplaySize

/**
 * Names an icon-only control in a plain tooltip on long press and on hover, the way Material pairs
 * icon actions with their labels. The control keeps its own content description, so TalkBack reads
 * nothing new. Not for a control whose long press already does something, such as the back trail.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconTooltip(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            ProvideDisplaySize {
                PlainTooltip { Text(label) }
            }
        },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content
    )
}
