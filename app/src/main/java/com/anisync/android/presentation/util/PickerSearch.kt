package com.anisync.android.presentation.util

/**
 * What the pickers that search AniList while the reader types agree on. Each search is charged, so
 * one goes out only after typing has really stopped.
 */
object PickerSearch {
    /** How long typing has to pause before a search goes out. */
    const val DEBOUNCE_MS = 500L
}
