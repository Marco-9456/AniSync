package com.anisync.android.presentation.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Routes Ctrl+F from a hardware keyboard to the search of the screen on top. A screen with a
 * search registers how to open it while it is composed, and the activity calls the latest one.
 */
class SearchShortcut {
    private val handlers = ArrayList<() -> Unit>()

    internal fun register(handler: () -> Unit) {
        handlers += handler
    }

    internal fun unregister(handler: () -> Unit) {
        handlers -= handler
    }

    /** Opens the search of the screen on top, and returns false when no screen has one. */
    fun open(): Boolean {
        val handler = handlers.lastOrNull() ?: return false
        handler()
        return true
    }
}

val LocalSearchShortcut = staticCompositionLocalOf<SearchShortcut?> { null }

/** Lets Ctrl+F run [onOpen] while the calling screen is in composition. */
@Composable
fun SearchShortcutTarget(onOpen: () -> Unit) {
    val shortcut = LocalSearchShortcut.current ?: return
    val currentOnOpen by rememberUpdatedState(onOpen)
    DisposableEffect(shortcut) {
        val handler: () -> Unit = { currentOnOpen() }
        shortcut.register(handler)
        onDispose { shortcut.unregister(handler) }
    }
}
