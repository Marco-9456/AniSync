package com.anisync.android.presentation.navigation

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

private object CoverFlightConfig : SharedTransitionScope.SharedContentConfig {
    override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
        get() = !CoverFlights.landed

    override val shouldKeepEnabledForOngoingAnimation: Boolean
        get() = false
}

/** The state of a cover, title or banner that flies between pages and lands early when scrolled. */
@Composable
fun SharedTransitionScope.rememberCoverState(key: Any): SharedTransitionScope.SharedContentState =
    rememberSharedContentState(key, CoverFlightConfig)
