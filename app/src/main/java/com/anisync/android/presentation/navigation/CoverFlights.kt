package com.anisync.android.presentation.navigation

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Takes every cover out of its flight once the page it lands on is scrolled.
 *
 * A flight aims at its card's bounds, and a list that scrolls keeps moving them. The spring then
 * chases the card, and even a flight told to sit on its target trails the scroll by a frame, because
 * the target it reads is the one from the frame before. Out of the flight, each cover draws in its
 * card at the card's own position, so it scrolls exactly with the list.
 */
object CoverFlights {
    /** Set by the landing page's first scroll during a move, cleared when the next move starts. */
    internal var landed by mutableStateOf(false)
}

private class CoverFlightConfig(
    private val transitions: AppTransitions?,
    private val entryId: String?,
    private val key: Any,
    private val header: Boolean,
) : SharedTransitionScope.SharedContentConfig {
    override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
        get() = !CoverFlights.landed &&
            (transitions == null || entryId == null || transitions.flies(entryId, key, header))

    override val shouldKeepEnabledForOngoingAnimation: Boolean
        get() = false
}

/**
 * The state of a cover, title or banner that flies between pages and lands early when scrolled.
 * [header] marks a page's own header, which a card's element flies to. Two cards for the same title
 * on two pages share a key, so without it every such pair would fly between them.
 */
@Composable
fun SharedTransitionScope.rememberCoverState(key: Any, header: Boolean = false): SharedTransitionScope.SharedContentState {
    val transitions = LocalAppTransitions.current
    val entryId = LocalNavEntryId.current
    if (header && transitions != null && entryId != null) {
        remember(transitions, entryId, key) { HeaderKey(transitions, entryId, key) }
    }
    val config = remember(transitions, entryId, key, header) { CoverFlightConfig(transitions, entryId, key, header) }
    return rememberSharedContentState(key, config)
}

/** Registered as the header composes, so a card finds it in the frame the move starts. */
private class HeaderKey(
    private val transitions: AppTransitions,
    private val entryId: String,
    private val key: Any,
) : RememberObserver {
    init {
        transitions.addHeaderKey(entryId, key)
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = transitions.removeHeaderKey(entryId, key)

    override fun onAbandoned() = transitions.removeHeaderKey(entryId, key)
}
