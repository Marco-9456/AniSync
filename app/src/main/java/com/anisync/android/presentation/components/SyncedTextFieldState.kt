package com.anisync.android.presentation.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

/**
 * A [TextFieldState] for a field whose text lives in screen state. Every edit goes out through
 * [onValueChange], and a [value] that changes from outside, such as a reset or a restored draft,
 * comes back in.
 *
 * An outside value is only taken while the field still holds the text it last reported. A reply
 * that lags behind fast typing would otherwise put back the text from a keystroke ago.
 */
@Composable
fun rememberSyncedTextFieldState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    val sync = remember { TextSync(lastReported = value) }
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        val text = state.text.toString()
        if (value != text && text == sync.lastReported) state.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            sync.lastReported = text
            if (text != currentValue) currentOnValueChange(text)
        }
    }
    return state
}

private class TextSync(var lastReported: String)
