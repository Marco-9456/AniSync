package com.anisync.android.presentation.details.components

import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.anisync.android.R
import com.anisync.android.ui.theme.ProvideDisplaySize
import kotlinx.coroutines.launch

/**
 * A staff role, which can run long ("Key Animation (eps 1, 3, 5, 7)"). One that does not fit opens
 * in full on a tap, as the website's roles do since 23/11/2026, and the rest of the card keeps its
 * own tap and long press.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoleText(
    text: String,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null
) {
    var cut by remember(text) { mutableStateOf(false) }
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    val showLabel = stringResource(R.string.a11y_show_full_role)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            ProvideDisplaySize {
                PlainTooltip { Text(text) }
            }
        },
        state = state,
        // Focusable, so the tap that closes it does not also open the card beneath.
        focusable = true,
        enableUserInput = false,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            onTextLayout = { cut = it.hasVisualOverflow },
            modifier = if (cut) {
                Modifier.clickable(onClickLabel = showLabel) { scope.launch { state.show() } }
            } else {
                Modifier
            }
        )
    }
}
