package com.anisync.android.presentation.feed

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Asks before a private account posts a status, since nobody but the poster will see it. AniList's
 * website asks the same since 2026-12-06. Only a new status is asked about, never an edit, a reply
 * or a message.
 */
class PrivatePostGate(private val isPrivate: suspend () -> Boolean) {

    private val _held = MutableStateFlow<String?>(null)

    /** The status waiting for a yes, or null when nothing is being asked. */
    val held: StateFlow<String?> = _held.asStateFlow()

    /** True when [text] can be posted now, false when it waits in [held] for an answer. */
    suspend fun admits(text: String): Boolean {
        if (!isPrivate()) return true
        _held.value = text
        return false
    }

    /** Lets the held status go, to be posted without asking again. */
    fun confirm(): String? = _held.value.also { _held.value = null }

    fun dismiss() {
        _held.value = null
    }
}
