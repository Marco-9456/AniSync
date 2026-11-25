package com.anisync.android.presentation.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.anisync.android.presentation.util.settlingAt
import kotlinx.coroutines.flow.first

/**
 * A Library card growing into its title page and shrinking back into it.
 *
 * The page is laid out once at full size and scaled with the container, so the morph never lays out
 * a page per frame. Each side is drawn only while the container is close to its own size: the page
 * takes over from the card early in the move and hands back late on the way home, so the card is
 * never shown blown up and nothing large is ever faded. How open the morph is comes from the
 * container's bounds on screen, not from a clock, so a slow first frame cannot put the hand-over out
 * of step.
 */
class CoverMorph {
    internal val openness = mutableFloatStateOf(0f)
    internal var cardWidth = 0
    internal var pageWidth = 0

    /**
     * Called as a morph starts. Openness is only tracked on frames the morph draws, so a move that
     * ends at once, with animations off or cut short by a scroll, would leave the next one starting
     * from its value and show the wrong side for a frame. A morph [turning] around mid move keeps the
     * value it tracked, since that is where it is.
     */
    fun start(opening: Boolean, turning: Boolean = false) {
        if (!turning) openness.floatValue = if (opening) 0f else 1f
    }

    /** Called with the container's bounds on every frame the page is drawn in the overlay. */
    internal fun track(width: Float) {
        if (pageWidth > cardWidth && cardWidth > 0) {
            openness.floatValue = ((width - cardWidth) / (pageWidth - cardWidth)).coerceIn(0f, 1f)
        }
    }
}

val LocalCoverMorph = staticCompositionLocalOf<CoverMorph?> { null }

private const val HandOverStart = 0.04f
private const val HandOverSpan = 0.16f

private fun pageAlpha(openness: Float) = ((openness - HandOverStart) / HandOverSpan).coerceIn(0f, 1f)

/** The card side of the morph, for a Library poster or row. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.coverMorphCard(
    key: String,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
): Modifier {
    val morph = LocalCoverMorph.current
    val scheme = MaterialTheme.motionScheme
    val spec = remember(scheme) { scheme.slowSpatialSpec<Rect>().settlingAt(Rect.VisibilityThreshold) }
    val state = rememberCoverState(key)
    return Modifier
        .sharedBounds(
            sharedContentState = state,
            animatedVisibilityScope = animatedVisibilityScope,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = { _, _ -> spec },
            clipInOverlayDuringTransition = rememberCoverClip(shape),
        )
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            if (morph != null && !state.isMatchFound) morph.cardWidth = placeable.width
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        .graphicsLayer {
            alpha = if (morph != null && state.isMatchFound) 1f - pageAlpha(morph.openness.floatValue) else 1f
        }
}

/** The page side of the morph. Matches only a page opened from a Library card. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.coverMorphPage(
    key: String,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
): Modifier {
    val morph = LocalCoverMorph.current
    val scheme = MaterialTheme.motionScheme
    val spec = remember(scheme) { scheme.slowSpatialSpec<Rect>().settlingAt(Rect.VisibilityThreshold) }
    val state = rememberCoverState(key)
    return Modifier
        .sharedBounds(
            sharedContentState = state,
            animatedVisibilityScope = animatedVisibilityScope,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = { _, _ -> spec },
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop, Alignment.TopCenter),
            clipInOverlayDuringTransition = remember(shape, morph) { TrackingClip(shape, morph) },
        )
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            if (morph != null) morph.pageWidth = placeable.width
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        .graphicsLayer {
            alpha = when {
                morph != null && state.isMatchFound -> pageAlpha(morph.openness.floatValue)
                // Out of the morph on the way back: its exit was the morph, so it leaves at once.
                morph != null && CoverFlights.landed &&
                    animatedVisibilityScope.transition.targetState != EnterExitState.Visible -> 0f
                else -> 1f
            }
        }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private class TrackingClip(
    private val shape: Shape,
    private val morph: CoverMorph?,
) : SharedTransitionScope.OverlayClip {
    private val path = Path()

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        morph?.track(bounds.width)
        path.reset()
        path.addOutline(shape.createOutline(bounds.size, layoutDirection, density))
        path.translate(bounds.topLeft)
        return path
    }
}

/**
 * Whether a shared element composing now may join the move in progress. One that only turns up
 * once its page is already moving, like a cover that arrives with the network, would fly in late and
 * on its own, so it sits out that move and joins from the next one, the way back included.
 */
@Composable
fun AnimatedVisibilityScope.rememberJoinsMove(): Boolean {
    val transition = transition
    var joins by remember {
        mutableStateOf(Snapshot.withoutReadObservation { !(transition.isRunning && transition.playTimeNanos > 0) })
    }
    if (!joins) {
        LaunchedEffect(transition) {
            val target = transition.targetState
            snapshotFlow { !transition.isRunning || transition.targetState != target }.first { it }
            joins = true
        }
    }
    return joins
}
