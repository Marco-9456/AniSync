package com.anisync.android.presentation.entryeditor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anisync.android.data.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one tip that says covers can be held, since nobody can see a hold. A title page offers it once
 * its editor has been used, and the cover it was opened from shows it when the reader is back on
 * that page. It shows once, and never after a cover has been held.
 */
@Singleton
class EntryHoldTip @Inject constructor(private val appSettings: AppSettings) {
    /**
     * The cover that shows the tip next, kept until the showing is over. A title can have several
     * covers on one page, so the source the title page was opened from picks the one.
     */
    private var pending: Pair<Int, String>? by mutableStateOf(null)

    fun offer(mediaId: Int, source: String) {
        if (appSettings.entryHoldTipAllowed()) pending = mediaId to source
    }

    fun showsOn(mediaId: Int, source: String): Boolean = pending == (mediaId to source)

    /** True for the one cover that gets to show it, which records the showing. */
    fun claim(mediaId: Int, source: String): Boolean {
        if (!showsOn(mediaId, source) || !appSettings.entryHoldTipAllowed()) return false
        appSettings.noteEntryHoldTipShown()
        return true
    }

    fun release(mediaId: Int, source: String) {
        if (showsOn(mediaId, source)) pending = null
    }

    fun noteHeld() {
        pending = null
        appSettings.noteEntryHeld()
    }
}
