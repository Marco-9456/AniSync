package com.anisync.android.presentation.entryeditor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anisync.android.data.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one tip that says covers can be held, since nobody can see a hold. A title page offers it once
 * its editor has been used, and the cover of that title shows it when the reader is back on the page
 * they opened it from. It shows once, and never after a cover has been held.
 */
@Singleton
class EntryHoldTip @Inject constructor(private val appSettings: AppSettings) {
    /** The title whose cover shows the tip next, kept until the showing is over. */
    var pendingFor: Int? by mutableStateOf(null)
        private set

    fun offer(mediaId: Int) {
        if (appSettings.entryHoldTipAllowed()) pendingFor = mediaId
    }

    /** True for the one cover that gets to show it, which records the showing. */
    fun claim(mediaId: Int): Boolean {
        if (pendingFor != mediaId || !appSettings.entryHoldTipAllowed()) return false
        appSettings.noteEntryHoldTipShown()
        return true
    }

    fun release(mediaId: Int) {
        if (pendingFor == mediaId) pendingFor = null
    }

    fun noteHeld() {
        pendingFor = null
        appSettings.noteEntryHeld()
    }
}
