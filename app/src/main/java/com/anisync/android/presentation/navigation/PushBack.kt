package com.anisync.android.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Turns a push around from where the page is when back lands while the push is still moving.
 *
 * NavHost takes a plain back during its transition for a back gesture that was cancelled: it plays
 * the push backwards over the time it has run, on an ease in and out, and then snaps. A spring does
 * most of its moving early, so played backwards the page holds still for a few frames and then
 * jumps away. Handed to NavHost as a back gesture that starts on one frame and completes on a later
 * one, the same back turns the move around instead, and the pop runs from wherever the page is.
 *
 * The handler is only in place while a push is moving, and it has to be in place before it can tell
 * what kind of back is coming. So a back gesture started in that window also lands here: the page
 * keeps moving under the finger and turns around when the gesture is released.
 */
@Stable
class PushBack internal constructor(
    private val navController: NavHostController,
    private val transitions: AppTransitions,
) {
    private val input = DirectNavigationEventInput()
    private var scope: CoroutineScope? = null
    private var turning = false

    private val handler = object : NavigationEventHandler<NavigationEventInfo>(
        initialInfo = NavigationEventInfo.None,
        isBackEnabled = false,
        isForwardEnabled = false,
    ) {
        override fun onBackCompleted() {
            scope?.launch { turnAround() }
        }
    }

    /** The pop for the pages' own back buttons, which take the same route while a push moves. */
    fun pop() {
        if (handler.isBackEnabled) {
            scope?.launch { turnAround() }
        } else {
            navController.popBackStack()
        }
    }

    /** Puts the handler in place. Call it after the NavHost, so its handler sits above NavHost's own. */
    @Composable
    fun Register() {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher ?: return
        scope = rememberCoroutineScope()
        DisposableEffect(dispatcher) {
            dispatcher.addInput(input)
            dispatcher.addHandler(handler)
            onDispose {
                handler.remove()
                dispatcher.removeInput(input)
            }
        }
        LaunchedEffect(Unit) { followMoves() }
    }

    /** Enables the handler exactly while a push into the top entry is still moving. */
    private suspend fun followMoves() {
        navController.currentBackStackEntryFlow.collectLatest { top ->
            combine(top.lifecycle.currentStateFlow, snapshotFlow { transitions.move }) { state, move ->
                state == Lifecycle.State.STARTED && move != null && move.deeper && move.to == top.id &&
                    move.from == navController.previousBackStackEntry?.id
            }.collect { pushing -> handler.isBackEnabled = pushing && !turning }
        }
    }

    private suspend fun turnAround() {
        val pushed = navController.currentBackStackEntry?.id ?: return
        turning = true
        handler.isBackEnabled = false
        transitions.turningAway = pushed
        try {
            input.backStarted(NavigationEvent(progress = 0f))
            // The gesture has turned the move once NavHost picks the pop's transitions, a frame or two on.
            var frames = 0
            while (!transitions.isPopping(pushed) && frames < MaxFrames) {
                withFrameNanos { }
                frames++
            }
            if (navController.currentBackStackEntry?.id == pushed) {
                input.backCompleted()
            } else {
                transitions.turningAway = null
                input.backCancelled()
            }
        } finally {
            turning = false
        }
    }

    private companion object {
        /** About a fifth of a second on the slowest phone, far past what the turn needs. */
        const val MaxFrames = 12
    }
}

@Composable
fun rememberPushBack(navController: NavHostController, transitions: AppTransitions): PushBack =
    remember(navController, transitions) { PushBack(navController, transitions) }
