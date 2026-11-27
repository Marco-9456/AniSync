package com.anisync.android.presentation.library.components

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import coil3.compose.AsyncImagePainter

/**
 * Holds the app's fully drawn report until this cover has loaded or failed, so a start counts as
 * complete only once the Library's covers are on screen. Pass the result to the cover's `onState`.
 */
@Composable
internal fun rememberCoverDrawnReport(key: Any?): (AsyncImagePainter.State) -> Unit {
    var settled by remember(key) { mutableStateOf(false) }
    ReportDrawnWhen { settled }
    return remember(key) {
        { state ->
            if (state is AsyncImagePainter.State.Success || state is AsyncImagePainter.State.Error) settled = true
        }
    }
}
