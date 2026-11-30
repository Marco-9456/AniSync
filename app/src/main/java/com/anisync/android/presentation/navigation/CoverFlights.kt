package com.anisync.android.presentation.navigation

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape

private class CoverFlightConfig(
    private val transitions: AppTransitions?,
    private val entryId: String?,
    private val key: Any,
    private val header: Boolean,
) : SharedTransitionScope.SharedContentConfig {
    override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
        get() = transitions?.landed != true &&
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

/**
 * One end of a cover's flight, the card or the page header it flies to, registered with the host so
 * the other end can read its [shape] and the [size] it rests at. Both ends clip to [blend] while they
 * fly: the card's corners blended into the header's as the flight grows.
 */
internal class FlightEnd(
    private val transitions: AppTransitions,
    private val entryId: String,
    private val key: Any,
    var shape: Shape,
) : RememberObserver {
    var size = Size.Zero

    val blend = CornerBlend { current, direction, density ->
        val card = transitions.flightEnd(key, header = false) ?: return@CornerBlend null
        val header = transitions.flightEnd(key, header = true) ?: return@CornerBlend null
        val fraction = sizeFraction(current, card.size, header.size) ?: return@CornerBlend null
        val from = card.shape.cornerRadii(card.size, direction, density) ?: return@CornerBlend null
        val to = header.shape.cornerRadii(header.size, direction, density) ?: return@CornerBlend null
        blendCorners(current, from, to, fraction)
    }

    init {
        transitions.addFlightEnd(entryId, key, this)
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = transitions.removeFlightEnd(entryId, key, this)

    override fun onAbandoned() = transitions.removeFlightEnd(entryId, key, this)
}

/** This element's end of the flight for [key], or null off a page of a navigation host. */
@Composable
internal fun rememberFlightEnd(key: Any, shape: Shape): FlightEnd? {
    val transitions = LocalAppTransitions.current ?: return null
    val entryId = LocalNavEntryId.current ?: return null
    val end = remember(transitions, entryId, key) { FlightEnd(transitions, entryId, key, shape) }
    end.shape = shape
    return end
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
