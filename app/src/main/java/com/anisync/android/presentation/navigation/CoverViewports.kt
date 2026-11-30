package com.anisync.android.presentation.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.navigation.NavController

/**
 * Where each page shows its scrolling content, below its own top bar and the strip under it.
 *
 * Shared covers fly in the transition overlay above every page, so a cover returning to a card
 * that sits half under a page's top bar would cross over the bar. While a move lands on a page that
 * registered its visible area here, the flying cover is clipped to that area, the same way the card
 * it lands on is.
 */
class CoverViewports(private val navController: NavController) {
    private val areas = HashMap<String, () -> Rect>()
    private var origin = Offset.Zero
    private var overlaySize = Size.Zero
    internal var landingEntryId: (() -> String?)? = null
    internal var landingClipWeight: (() -> Float)? = null

    fun setOrigin(position: Offset, size: Size = Size.Zero) {
        origin = position
        overlaySize = size
    }

    fun register(entryId: String, area: () -> Rect) {
        areas[entryId] = area
    }

    fun unregister(entryId: String) {
        areas.remove(entryId)
    }

    /** The landing page's visible area in the overlay's coordinates, or null when unclipped. */
    fun landingArea(): Rect? {
        val weight = (landingClipWeight?.invoke() ?: 1f).coerceIn(0f, 1f)
        if (weight <= 0f) return null
        val id = landingEntryId?.invoke() ?: navController.currentBackStackEntry?.id ?: return null
        val area = areas[id]?.invoke()?.translate(-origin) ?: return null
        if (weight >= 1f || overlaySize == Size.Zero) return area
        return blendViewport(area, overlaySize, weight)
    }
}

internal fun blendViewport(area: Rect, overlaySize: Size, weight: Float): Rect = Rect(
    left = lerp(0f, area.left, weight),
    top = lerp(0f, area.top, weight),
    right = lerp(overlaySize.width, area.right, weight),
    bottom = lerp(overlaySize.height, area.bottom, weight),
)

val LocalCoverViewports = staticCompositionLocalOf<CoverViewports?> { null }

/** The back stack entry the composition belongs to, set by every navigation destination. */
val LocalNavEntryId = staticCompositionLocalOf<String?> { null }

/** The shared transition layout reports where it sits, since overlay coordinates start there. */
fun Modifier.coverViewportOrigin(viewports: CoverViewports): Modifier =
    onGloballyPositioned { viewports.setOrigin(it.positionInWindow(), it.size.toSize()) }

/**
 * Registers the visible area of this page's content. [topInset] is how much of the top is covered
 * by the page's own bar, read when a cover lands, so a bar that has collapsed since counts as it is.
 */
@Composable
fun Modifier.coverViewport(topInset: () -> Float): Modifier {
    val viewports = LocalCoverViewports.current ?: return this
    val entryId = LocalNavEntryId.current ?: return this
    val holder = remember { ViewportBounds() }
    // A bar that is built again hands in a new lambda, which the registered one has to read.
    val currentTopInset by rememberUpdatedState(topInset)
    DisposableEffect(viewports, entryId) {
        viewports.register(entryId) {
            val bounds = holder.read()
            bounds.copy(top = (bounds.top + currentTopInset()).coerceAtMost(bounds.bottom))
        }
        onDispose { viewports.unregister(entryId) }
    }
    return onPlaced { holder.coordinates = it }
}

/**
 * Where a page sits, worked out only when a cover lands on it rather than on every frame the page
 * moves. A page that has left keeps the last place it was seen.
 */
private class ViewportBounds {
    var coordinates: LayoutCoordinates? = null
    private var last = Rect.Zero

    fun read(): Rect {
        coordinates?.takeIf { it.isAttached }?.let { last = it.boundsInWindow() }
        return last
    }
}

/**
 * The clip for a flying cover: its own [shape], or the corners [blend] gives while it flies, cut to the
 * landing page's visible area.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun rememberCoverClip(shape: Shape, blend: CornerBlend? = null): SharedTransitionScope.OverlayClip {
    val viewports = LocalCoverViewports.current
    return remember(shape, viewports, blend) { CoverClip(shape, viewports, blend) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private class CoverClip(
    private val shape: Shape,
    private val viewports: CoverViewports?,
    private val blend: CornerBlend?,
) : SharedTransitionScope.OverlayClip {
    // Made on first use: most cards carry a clip that never flies.
    private val cover by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val area by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val clip by lazy(LazyThreadSafetyMode.NONE) { Path() }

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val outline = blend?.roundRect(bounds.size, layoutDirection, density)?.let { Outline.Rounded(it) }
            ?: shape.createOutline(bounds.size, layoutDirection, density)
        val visible = viewports?.landingArea()
        // The GPU clips a rounded rectangle as it is, but the path an intersection makes is drawn
        // into a mask on the CPU and uploaded again on every frame of the flight.
        visible?.let { outline.cutTo(it, bounds.topLeft) }?.let { cut ->
            clip.reset()
            clip.addRoundRect(cut)
            return clip
        }
        cover.reset()
        cover.addOutline(outline)
        cover.translate(bounds.topLeft)
        if (visible == null) return cover
        area.reset()
        area.addRect(visible)
        clip.reset()
        clip.op(cover, area, PathOperation.Intersect)
        return clip
    }
}

/**
 * This outline at [offset], cut to [area], as a rounded rectangle. Null when a cut runs through the
 * curve of a corner, where only a path follows the shape.
 */
internal fun Outline.cutTo(area: Rect, offset: Offset): RoundRect? {
    val shape = when (this) {
        is Outline.Rectangle -> RoundRect(rect)
        is Outline.Rounded -> roundRect
        is Outline.Generic -> return null
    }.translate(offset)
    val left = maxOf(shape.left, area.left)
    val top = maxOf(shape.top, area.top)
    val right = minOf(shape.right, area.right)
    val bottom = minOf(shape.bottom, area.bottom)
    if (left >= right || top >= bottom) return RoundRect(Rect.Zero)
    val cutLeft = left > shape.left
    val cutTop = top > shape.top
    val cutRight = right < shape.right
    val cutBottom = bottom < shape.bottom
    // Where every side is straight: a cut inside this core leaves the corners it misses whole.
    val coreLeft = shape.left + maxOf(shape.topLeftCornerRadius.x, shape.bottomLeftCornerRadius.x)
    val coreRight = shape.right - maxOf(shape.topRightCornerRadius.x, shape.bottomRightCornerRadius.x)
    val coreTop = shape.top + maxOf(shape.topLeftCornerRadius.y, shape.topRightCornerRadius.y)
    val coreBottom = shape.bottom - maxOf(shape.bottomLeftCornerRadius.y, shape.bottomRightCornerRadius.y)
    if ((cutLeft && left !in coreLeft..coreRight) || (cutRight && right !in coreLeft..coreRight) ||
        (cutTop && top !in coreTop..coreBottom) || (cutBottom && bottom !in coreTop..coreBottom)
    ) {
        return null
    }
    return RoundRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        topLeftCornerRadius = if (cutLeft || cutTop) CornerRadius.Zero else shape.topLeftCornerRadius,
        topRightCornerRadius = if (cutRight || cutTop) CornerRadius.Zero else shape.topRightCornerRadius,
        bottomRightCornerRadius = if (cutRight || cutBottom) CornerRadius.Zero else shape.bottomRightCornerRadius,
        bottomLeftCornerRadius = if (cutLeft || cutBottom) CornerRadius.Zero else shape.bottomLeftCornerRadius,
    )
}
