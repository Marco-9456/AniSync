package com.anisync.android.presentation.navigation

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember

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
