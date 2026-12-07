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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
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
    /** A page that is mostly text, which the card's colour covers before it fades in, see [MorphAnchor]. */
    var fit = false
        set(value) {
            field = value
            openness = openness
        }

    // Plain float read during draw by CornerBlend so per-frame bounds updates do not invalidate
    // graphicsLayer scopes outside the short handover band.
    var openness: Float = 0f
        set(value) {
            field = value
            val nextAlpha = if (fit) fitPageAlpha(value) else pageAlpha(value)
            if (handoverAlpha.floatValue != nextAlpha) {
                handoverAlpha.floatValue = nextAlpha
            }
            val nextCover = if (fit) fitCoverAlpha(value) else 0f
            if (coverAlpha.floatValue != nextCover) {
                coverAlpha.floatValue = nextCover
            }
        }

    // Snapshot state written only when pageAlpha(openness) changes (around 4 to 6 frames of a
    // morph), leaving both page and card graphics layers clean for the remaining ~85% of frames.
    val handoverAlpha = mutableFloatStateOf(0f)

    /** How far the card's colour fills a fitted page's container. */
    val coverAlpha = mutableFloatStateOf(0f)

    var cardSize = IntSize.Zero
    var pageSize = IntSize.Zero
    var cardShape: Shape? = null
    var pageShape: Shape = RectangleShape
    var cardColor = Color.Unspecified

    /** Where the card and the page rest, which a fitted page reads as it moves between them. */
    var cardRest: LayoutCoordinates? = null
    var pageRest: LayoutCoordinates? = null

    /** The card's resting corner in a fitted page's container, as of the page's last placement. */
    var cardCorner = Offset.Unspecified

    // Kept to spare a fitted page's cover two paths a frame.
    val cardOutline = Path()
    val besideCard = Path()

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

// A fitted page first covers the card with the card's own colour, then fades in over that colour,
// so the card's lines and the page's never show at once. Material calls this a fade through.
private const val FitCoverEnd = 0.08f
private const val FitPageEnd = 0.24f

private fun fitCoverAlpha(openness: Float) = (openness / FitCoverEnd).coerceIn(0f, 1f)

private fun fitPageAlpha(openness: Float) =
    ((openness - FitCoverEnd) / (FitPageEnd - FitCoverEnd)).coerceIn(0f, 1f)

/**
 * The card side of the morph. [key] is null for a card whose source slides its page in instead, see
 * [Morphs]. [color] is the card's own, for a card opening a page that is mostly text, see
 * [MorphAnchor].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.coverMorphCard(
    key: String?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
    color: Color = Color.Unspecified,
): Modifier {
    if (key == null) return Modifier
    val morph = LocalCoverMorph.current
    val spec = AppMotion.rememberSlowSpatialSpec()
    val state = rememberMorphState(key, page = false)
    val rest = remember { CardRest() }
    return Modifier
        .then(if (color.isSpecified) remember(rest) { Modifier.onPlaced { rest.coordinates = it } } else Modifier)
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
                rest.width = placeable.width
                rest.height = placeable.height
            } else if (morph != null && state.isMatchFound) {
                morph.track(key)?.let { track ->
                    if (rest.width > 0 && rest.height > 0) track.cardSize = IntSize(rest.width, rest.height)
                    track.cardShape = shape
                    track.cardColor = color
                    track.cardRest = rest.coordinates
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

/** Where a card rests, kept from the lookahead pass and its last placement. */
private class CardRest {
    var width = 0
    var height = 0
    var coordinates: LayoutCoordinates? = null
}

/**
 * The card side of a morph for a card that does not hold the navigation scopes itself: it reads the
 * ones of the page it sits on.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.morphCard(key: String?, shape: Shape, color: Color = Color.Unspecified): Modifier {
    if (key == null) return this
    val shared = LocalNavSharedScope.current ?: return this
    val visibility = LocalNavAnimatedScope.current ?: return this
    return this.then(with(shared) { coverMorphCard(key, visibility, shape, color) })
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
fun Modifier.morphPage(key: String?, shape: Shape = RectangleShape, anchor: MorphAnchor? = null): Modifier {
    if (key == null) return this
    val shared = LocalNavSharedScope.current ?: return this
    val visibility = LocalNavAnimatedScope.current ?: return this
    return this.then(with(shared) { coverMorphPage(key, visibility, shape, anchor) })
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
 *
 * A page with an [anchor] is mostly text and grows the way Material's container transform does: its
 * first line starts on the card and its bar comes in from above as it opens, see [fittedPage].
 * Any other page is revealed in place as the container grows over it.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.coverMorphPage(
    key: String?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    shape: Shape,
    anchor: MorphAnchor? = null,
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
    val fit = anchor != null
    if (track.fit != fit) track.fit = fit
    // A card that does not say its colour is most likely one of the plain ones.
    val cover = MaterialTheme.colorScheme.surfaceContainerLow
    DisposableEffect(morph, key) { onDispose { morph.release(key) } }
    val transitions = LocalAppTransitions.current
    val entryId = LocalNavEntryId.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val fallback by animatedVisibilityScope.transition.animateFloat(
        transitionSpec = { fallbackSpec },
        label = "morphFallback",
    ) { visibility -> if (visibility == EnterExitState.Visible) 0f else 1f }
    return Modifier
        // Where the page rests, before the shared bounds move it.
        .then(if (fit) remember(track) { Modifier.onPlaced { track.pageRest = it } } else Modifier)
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
        .then(
            if (anchor != null) {
                fittedPage(state, track, anchor, cover)
            } else {
                Modifier
                    .skipToLookaheadSize { state.isMatchFound && isTransitionActive }
                    .skipToLookaheadPosition { state.isMatchFound && isTransitionActive }
            }
        )
        .graphicsLayer {
            val leaving = animatedVisibilityScope.transition.targetState != EnterExitState.Visible
            // A morphed page that opens another one stays put under it.
            val morphing = entryId != null && transitions?.move?.morphingPage == entryId
            val pageAlpha = track.handoverAlpha.floatValue
            // The page content sits inside its own child Offscreen layer, so ModulateAlpha applies
            // the handover alpha directly to that single cached texture without allocating a second
            // layer or letting child layers bleed through each other. A fitted page fades one
            // layer further out, over the card's colour.
            compositingStrategy = if (!fit && state.isMatchFound && animatedVisibilityScope.transition.isRunning) {
                CompositingStrategy.ModulateAlpha
            } else {
                CompositingStrategy.Auto
            }
            when {
                state.isMatchFound -> if (!fit) alpha = pageAlpha
                !morphing -> Unit
                // Out of the morph on the way back: its exit was the morph, so it leaves at once.
                transitions.landed && leaving -> alpha = 0f
                else -> translationX = direction * fallback * size.width
            }
        }
}

/**
 * A page that is mostly text, growing out of its card the way Material's container transform does.
 *
 * The page is laid out once at its full size and drawn scaled, so the column its text reads in starts
 * as wide as the card, its first line on the card's top edge, and its bar above that comes in as the
 * container grows. Where the page's line sits moves from the card's corner to its own place in the
 * page as the morph opens, so it lands exactly even when the container overshoots a little.
 *
 * The card's colour fills the container first and the page fades in over it, so a card that sets its
 * lines out differently from the page, a thread card with its author above the title, never shows
 * through the page as it arrives.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
private fun SharedTransitionScope.fittedPage(
    state: SharedTransitionScope.SharedContentState,
    track: MorphTrack,
    anchor: MorphAnchor,
    cover: Color,
): Modifier = Modifier
    .drawBehind {
        if (!state.isMatchFound || !isTransitionActive) return@drawBehind
        val color = track.cardColor.takeOrElse { cover }
        val alpha = track.coverAlpha.floatValue
        if (alpha > 0f) drawRect(color, alpha = alpha)
        val corner = track.cardCorner
        val shape = track.cardShape
        if (alpha >= 1f || corner.isUnspecified || shape == null || track.cardSize == IntSize.Zero) return@drawBehind
        // Only the cover over the card fades. Beside it the container stays solid and shrinks onto the
        // card, so what sits next to the card is never seen dimmed through it.
        val card = track.cardOutline.apply {
            reset()
            addOutline(shape.createOutline(track.cardSize.toSize(), layoutDirection, this@drawBehind))
        }
        val beside = track.besideCard.apply {
            reset()
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addPath(card, corner)
        }
        drawPath(beside, color)
    }
    .layout { measurable, constraints ->
        val full = track.pageSize
        if (isLookingAhead || full == IntSize.Zero || !state.isMatchFound || !isTransitionActive) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val placeable = measurable.measure(Constraints.fixed(full.width, full.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            anchor.resolve(full.width.toFloat())
            val open = track.openness
            val from = if (track.cardSize.width > 0 && anchor.width > 0f) track.cardSize.width / anchor.width else 1f
            val scale = lerp(from, 1f, open)
            val container = coordinates?.takeIf { it.isAttached }?.positionInRoot()
            val page = track.pageRest?.takeIf { it.isAttached }?.positionInRoot()
            val card = track.cardRest?.takeIf { it.isAttached }?.positionInRoot()
            track.cardCorner = if (container != null && card != null) card - container else Offset.Unspecified
            val dx: Float
            val dy: Float
            if (container != null && page != null && card != null) {
                dx = lerp(card.x, page.x + anchor.left, open) - anchor.left * scale - container.x
                dy = lerp(card.y, page.y + anchor.top, open) - anchor.top * scale - container.y
            } else {
                // Not placed yet: the line starts on the container's corner.
                dx = -(1f - open) * from * anchor.left
                dy = -(1f - open) * from * anchor.top
            }
            placeable.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = dx
                translationY = dy
                alpha = track.handoverAlpha.floatValue
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        }
    }
    .onPlaced { anchor.page = it }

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
