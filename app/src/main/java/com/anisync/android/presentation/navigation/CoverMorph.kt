package com.anisync.android.presentation.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.settlingAt
import kotlinx.coroutines.flow.first

/**
 * A card growing into the page it opens and shrinking back into it.
 *
 * The page is laid out once at full size (`skipToLookaheadSize` and `skipToLookaheadPosition`)
 * and revealed through the container's animating bounds (`RemeasureToBounds`), so the morph never
 * relayouts or scales the page on every frame. Each side is drawn only while the container is close
 * to its own size: the page takes over from the card early in the move and hands back late on the
 * way home, so the card is never shown blown up and nothing large is ever faded. How open the morph
 * is comes from the container's bounds on screen, not from a clock, so a slow first frame cannot put
 * the hand-over out of step.
 *
 * Every card and page pair has its own track, keyed like their shared bounds, so a second morph
 * started while the first is still moving, or a row next to a poster, never reads the other's sizes.
 */
@Stable
class CoverMorph {
    private val tracks = mutableStateMapOf<String, MorphTrack>()
    private var activeKey: String? = null

    /**
     * Called as the morph for [key] starts. Openness is only tracked on frames the morph draws, so a
     * move that ends at once, with animations off or cut short by a scroll, would leave the next one
     * starting from its value and show the wrong side for a frame. A morph [turning] around mid move
     * keeps the value it tracked, since that is where it is.
     */
    fun start(key: String, opening: Boolean, turning: Boolean = false) {
        // A page that never laid itself out never releases its track, so a new move drops it.
        tracks.keys.filter { it != key && tracks[it]?.pageSize == IntSize.Zero }.forEach(tracks::remove)
        activeKey = key
        val track = tracks.getOrPut(key) { MorphTrack() }
        if (!turning) track.openness = if (opening) 0f else 1f
    }

    /** Current handover alpha of the active morph, or null when no morph track is active. */
    internal fun activeHandoverAlpha(): Float? = activeKey?.let { tracks[it]?.handoverAlpha?.floatValue }

    internal fun track(key: String): MorphTrack? = tracks[key]

    internal fun trackFor(key: String): MorphTrack = tracks.getOrPut(key) { MorphTrack() }

    internal fun release(key: String) {
        tracks.remove(key)
        if (activeKey == key) activeKey = null
    }
}

/** How far one card and page pair is between the two, and the sizes that measures it. */
internal class MorphTrack : CornerBlend {
    // Plain float read during draw by CornerBlend so per-frame bounds updates do not invalidate
    // graphicsLayer scopes outside the short handover band.
    var openness: Float = 0f
        set(value) {
            field = value
            val nextAlpha = pageAlpha(value)
            if (handoverAlpha.floatValue != nextAlpha) {
                handoverAlpha.floatValue = nextAlpha
            }
        }

    // Snapshot state written only when pageAlpha(openness) changes (around 4 to 6 frames of a
    // morph), leaving both page and card graphics layers clean for the remaining ~85% of frames.
    val handoverAlpha = mutableFloatStateOf(0f)

    var cardSize = IntSize.Zero
    var pageSize = IntSize.Zero
    var cardShape: Shape? = null
    var pageShape: Shape = RectangleShape

    /** The container's clip: the card's corners blended into the page's as the morph opens. */
    override fun roundRect(size: Size, layoutDirection: LayoutDirection, density: Density): RoundRect? {
        val card = cardShape ?: return null
        if (cardSize == IntSize.Zero || pageSize == IntSize.Zero) return null
        val from = card.cornerRadii(cardSize.toSize(), layoutDirection, density) ?: return null
        val to = pageShape.cornerRadii(pageSize.toSize(), layoutDirection, density) ?: return null
        return blendCorners(size, from, to, openness)
    }

    /**
     * Follows the container's bounds. The side that changes most measures it: a poster grows wider
     * and taller, a row that already spans the page mostly grows taller.
     */
    fun follow(bounds: Rect) = follow(bounds.size)

    fun follow(size: Size) {
        val next = sizeFraction(size, cardSize.toSize(), pageSize.toSize()) ?: return
        openness = next
    }
}

val LocalCoverMorph = staticCompositionLocalOf<CoverMorph?> { null }

private const val HandOverStart = 0.04f
private const val HandOverSpan = 0.16f

private fun pageAlpha(openness: Float) = ((openness - HandOverStart) / HandOverSpan).coerceIn(0f, 1f)

/**
 * The card side of the morph. [key] is null for a card whose source slides its page in instead, see
 * [Morphs].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.coverMorphCard(
    key: String?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
): Modifier {
    if (key == null) return Modifier
    val morph = LocalCoverMorph.current
    val spec = AppMotion.rememberSlowSpatialSpec()
    val state = rememberMorphState(key, page = false)
    val rest = remember { intArrayOf(0, 0) }
    return Modifier
        .sharedBounds(
            sharedContentState = state,
            animatedVisibilityScope = animatedVisibilityScope,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = { _, _ -> spec },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            // The card stays where it rests, in its list and under its page's bars and buttons. In
            // the overlay above every page it crossed a pinned header or a floating button it sat
            // under, and the container's clip cut into it as the page shrank back onto it.
            renderInOverlayDuringTransition = false,
        )
        // Placed above skipToLookaheadSize so RemeasureToBounds constraints invoke this layout pass
        // on every frame before graphicsLayer runs during placement, keeping cardSize and
        // handoverAlpha in sync with the current frame's bounds.
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            // The lookahead pass lays the card out where it rests, even while it is in a morph.
            if (isLookingAhead) {
                rest[0] = placeable.width
                rest[1] = placeable.height
            } else if (morph != null && state.isMatchFound) {
                morph.track(key)?.let { track ->
                    if (rest[0] > 0 && rest[1] > 0) track.cardSize = IntSize(rest[0], rest[1])
                    track.cardShape = shape
                    track.follow(Size(placeable.width.toFloat(), placeable.height.toFloat()))
                }
            }
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        .skipToLookaheadSize { state.isMatchFound && isTransitionActive }
        .skipToLookaheadPosition { state.isMatchFound && isTransitionActive }
        .graphicsLayer {
            val track = if (morph != null && state.isMatchFound) morph.track(key) else null
            alpha = if (track != null) 1f - track.handoverAlpha.floatValue else 1f
        }
}

/**
 * The card side of a morph for a card that does not hold the navigation scopes itself: it reads the
 * ones of the page it sits on.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.morphCard(key: String?, shape: Shape): Modifier {
    if (key == null) return this
    val shared = LocalNavSharedScope.current ?: return this
    val visibility = LocalNavAnimatedScope.current ?: return this
    return this.then(with(shared) { coverMorphCard(key, visibility, shape) })
}

/**
 * Whether a card here sits on a single-pane navigation page that can grow out of it.
 * Multi-pane large screens use pane transitions and directional slides instead of stretching a card
 * across the whole window.
 */
@Composable
fun canMorphHere(): Boolean =
    LocalNavSharedScope.current != null &&
        LocalNavAnimatedScope.current != null &&
        !LocalAdaptiveInfo.current.supportsTwoPane

/** The page side of a morph, for a page root that reads the navigation scopes of its host. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.morphPage(key: String?, shape: Shape = RectangleShape): Modifier {
    if (key == null) return this
    val shared = LocalNavSharedScope.current ?: return this
    val visibility = LocalNavAnimatedScope.current ?: return this
    return this.then(with(shared) { coverMorphPage(key, visibility, shape) })
}

/**
 * A cover that flies to the page it opens. The page's cover carries the same [key] and passes
 * [header]: a header joins only a move its page was part of from the start, see [rememberJoinsMove].
 * [state] is for a header that reads its own flight state elsewhere on the page.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.coverFlight(
    key: Any,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
    header: Boolean = false,
    spec: FiniteAnimationSpec<Rect> = AppMotion.rememberSlowSpatialSpec(),
    state: SharedTransitionScope.SharedContentState? = null,
    renderInOverlayDuringTransition: Boolean = true,
): Modifier {
    if (header && !animatedVisibilityScope.rememberJoinsMove()) return this
    val end = rememberFlightEnd(key, shape)
    val zIndex = rememberFlightZIndex(key, header)
    return with(sharedTransitionScope) {
        this@coverFlight
            .sharedBounds(
                sharedContentState = state ?: rememberCoverState(key, header = header),
                animatedVisibilityScope = animatedVisibilityScope,
                // Both ends show the same picture. The one leaving stays whole under the one fading
                // in, where two copies fading against each other let the page show through.
                exit = ExitTransition.None,
                boundsTransform = { _, _ -> spec },
                renderInOverlayDuringTransition = renderInOverlayDuringTransition,
                zIndexInOverlay = zIndex,
                clipInOverlayDuringTransition = rememberCoverClip(shape, end?.blend),
            )
            .then(if (end != null) Modifier.restSize(end) else Modifier)
    }
}

/**
 * Puts the end a flight is heading for above the one it leaves: the header on the way in, the card on
 * the way back. The overlay otherwise draws the two in the order they joined, so a push turned around
 * before it landed kept the header's copy over the card it returned to, and the card's badges and
 * crop only appeared once the move had ended. Read through derivedStateOf, so only the flying pair
 * recomposes when a move starts.
 */
@Composable
private fun rememberFlightZIndex(key: Any, header: Boolean): Float {
    val transitions = LocalAppTransitions.current ?: return 0f
    val entryId = LocalNavEntryId.current ?: return 0f
    val heading by remember(transitions, entryId, key, header) {
        derivedStateOf {
            val move = transitions.move
            move != null && move.deeper == header && transitions.flies(entryId, key, header)
        }
    }
    return if (heading) 1f else 0f
}

/** Records the size [end] rests at, which the lookahead pass lays out even while it flies. */
private fun Modifier.restSize(end: FlightEnd): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    if (isLookingAhead) end.size = Size(placeable.width.toFloat(), placeable.height.toFloat())
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** [coverFlight] for a card that does not hold the navigation scopes itself. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.coverFlight(key: String, shape: Shape): Modifier {
    val shared = LocalNavSharedScope.current ?: return this
    val visibility = LocalNavAnimatedScope.current ?: return this
    return coverFlight(key, shared, visibility, shape)
}

/**
 * The page side of the morph, for a page's root. [key] is null for a page that slid in, see
 * [Morphs]. When the card is gone, scrolled away or moved to another list, the page slides out
 * instead of waiting under the card that is not there.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.coverMorphPage(
    key: String?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
): Modifier {
    if (key == null) return Modifier
    val morph = LocalCoverMorph.current ?: return Modifier
    val scheme = MaterialTheme.motionScheme
    val spec = AppMotion.rememberSlowSpatialSpec()
    // A share of the page's width, so the slide settles within about a pixel instead of ten.
    val fallbackSpec = remember(scheme) { scheme.slowSpatialSpec<Float>().settlingAt(0.001f) }
    val state = rememberMorphState(key, page = true)
    val track = remember(key) { morph.trackFor(key) }
    track.pageShape = shape
    DisposableEffect(morph, key) { onDispose { morph.release(key) } }
    val transitions = LocalAppTransitions.current
    val entryId = LocalNavEntryId.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val fallback by animatedVisibilityScope.transition.animateFloat(
        transitionSpec = { fallbackSpec },
        label = "morphFallback",
    ) { visibility -> if (visibility == EnterExitState.Visible) 0f else 1f }
    return Modifier
        .sharedBounds(
            sharedContentState = state,
            animatedVisibilityScope = animatedVisibilityScope,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = { _, _ -> spec },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = remember(shape, track) { TrackingClip(shape, track) },
        )
        // Placed above skipToLookaheadSize so RemeasureToBounds updates openness and handoverAlpha
        // during measure before graphicsLayer reads handoverAlpha during placement.
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            if (isLookingAhead) {
                track.pageSize = IntSize(placeable.width, placeable.height)
            } else if (state.isMatchFound) {
                track.follow(Size(placeable.width.toFloat(), placeable.height.toFloat()))
            }
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        .skipToLookaheadSize { state.isMatchFound && isTransitionActive }
        .skipToLookaheadPosition { state.isMatchFound && isTransitionActive }
        .graphicsLayer {
            val leaving = animatedVisibilityScope.transition.targetState != EnterExitState.Visible
            // A morphed page that opens another one stays put under it.
            val morphing = entryId != null && transitions?.move?.morphingPage == entryId
            val pageAlpha = track.handoverAlpha.floatValue
            // The page content sits inside its own child Offscreen layer, so ModulateAlpha applies
            // the handover alpha directly to that single cached texture without allocating a second
            // layer or letting child layers bleed through each other.
            compositingStrategy = if (state.isMatchFound && animatedVisibilityScope.transition.isRunning) {
                CompositingStrategy.ModulateAlpha
            } else {
                CompositingStrategy.Auto
            }
            when {
                state.isMatchFound -> alpha = pageAlpha
                !morphing -> Unit
                // Out of the morph on the way back: its exit was the morph, so it leaves at once.
                transitions.landed && leaving -> alpha = 0f
                else -> translationX = direction * fallback * size.width
            }
        }
}

/**
 * Keys name a kind of page, not one page, so a page on screen shares its key with the card for the
 * same title on another page of that kind. Each side joins only the morph it is part of: the page
 * that grows or shrinks, and the cards of the page under it.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.rememberMorphState(key: String, page: Boolean): SharedTransitionScope.SharedContentState {
    val transitions = LocalAppTransitions.current
    val entryId = LocalNavEntryId.current
    val config = remember(transitions, entryId, page) { MorphConfig(transitions, entryId, page) }
    return rememberSharedContentState(key, config)
}

@OptIn(ExperimentalSharedTransitionApi::class)
private class MorphConfig(
    private val transitions: AppTransitions?,
    private val entryId: String?,
    private val page: Boolean,
) : SharedTransitionScope.SharedContentConfig {
    override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
        get() {
            if (transitions?.landed == true) return false
            if (transitions == null || entryId == null) return true
            val move = transitions.move ?: return false
            return entryId == if (page) move.morphingPage else move.cardPage
        }

    override val shouldKeepEnabledForOngoingAnimation: Boolean
        get() = false
}

@OptIn(ExperimentalSharedTransitionApi::class)
private class TrackingClip(
    private val shape: Shape,
    private val track: MorphTrack,
) : SharedTransitionScope.OverlayClip {
    private val path = Path()

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        track.follow(bounds)
        path.reset()
        val blended = track.roundRect(bounds.size, layoutDirection, density)
        if (blended != null) {
            path.addRoundRect(blended)
        } else {
            path.addOutline(shape.createOutline(bounds.size, layoutDirection, density))
        }
        path.translate(bounds.topLeft)
        return path
    }
}

/**
 * Whether a shared element composing now may join the move in progress. One that only turns up
 * once its page is already moving, like a cover that arrives with the network, would fly in late and
 * on its own, so it sits out that move and joins from the next one, the way back included.
 *
 * One composed on the move's first frame joins on its second. That is the frame Compose restarts the
 * bounds animation of every shared element composed before the move turned active, as the page and
 * the card it grows from always are. Joining a frame earlier put the cover a whole frame ahead of the
 * page, most of the way to the header after a slow first frame.
 */
@Composable
fun AnimatedVisibilityScope.rememberJoinsMove(): Boolean {
    val transition = transition
    val (atRest, late) = remember {
        Snapshot.withoutReadObservation {
            (transition.currentState == transition.targetState) to (transition.isRunning && transition.playTimeNanos > 0)
        }
    }
    var joined by remember { mutableStateOf(atRest) }
    if (joined) return true
    if (late) {
        LaunchedEffect(transition) {
            val target = transition.targetState
            snapshotFlow { !transition.isRunning || transition.targetState != target }.first { it }
            joined = true
        }
        return false
    }
    // Read in composition, so the header joins within the frame the move first advances.
    val advanced = transition.playTimeNanos > 0 || transition.currentState == transition.targetState
    if (advanced) SideEffect { joined = true }
    return advanced
}

/**
 * Isolates a lazy list item carrying [morphCard] or [coverMorphCard] behind a stateless wrapper
 * node so the lazy layout's direct child never reads snapshot state during lookahead measurement.
 *
 * Compose 1.13's `Modifier.sharedBounds` attaches `EnterExitTransitionModifierNode`, which reads
 * `transition.currentState` and `transition.targetState` before checking `isLookingAhead`, and
 * `SkipToLookaheadSizeNode` reads its enabled lambda during lookahead measurement as well. When a
 * lazy layout inside `SharedTransitionLayout` subcomposes an item only during the approach pass
 * (for example while an earlier card's `animateContentSize` is growing) and later deactivates it
 * into the reuse pool, `LayoutNodeSubcompositionsState.resetLayoutState` resets the virtual slot
 * wrapper instead of its unfolded child, leaving `measuredByParentInLookahead == InMeasureBlock`.
 * When the transition settles, the deactivated node becomes pending for lookahead remeasure and
 * crashes on the next lazy layout lookahead relayout in `LookaheadPassDelegate.onBeforeLayoutChildren`.
 * Putting a plain `Box` as the lazy item's direct child prevents lookahead measure invalidations on
 * the inner card from propagating while deactivated.
 */
@Composable
fun MorphCardHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier, propagateMinConstraints = true) {
        content()
    }
}
