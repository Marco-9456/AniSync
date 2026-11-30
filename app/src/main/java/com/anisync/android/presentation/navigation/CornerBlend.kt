package com.anisync.android.presentation.navigation

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.min

/**
 * The clip a moving element draws at a size, in place of its own shape.
 *
 * A shared element keeps one clip for its whole move, so its corners snap where a card grows into a
 * square page or a round avatar flies into a portrait. Every shape that moves here is a rounded
 * rectangle, so the corners are blended from one end's radii to the other's instead. The clip stays a
 * rounded rectangle, which the GPU clips as it is, where a morph between polygons is a path drawn into
 * a mask on every frame.
 */
internal fun interface CornerBlend {
    /** The clip at [size], or null to keep the element's own shape. */
    fun roundRect(size: Size, layoutDirection: LayoutDirection, density: Density): RoundRect?
}

/** A rounded rectangle's corner radii in pixels. */
internal class CornerRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
) {
    companion object {
        val Zero = CornerRadii(0f, 0f, 0f, 0f)
    }
}

/** This shape's corner radii at [size], or null for a shape that is not a rounded rectangle. */
internal fun Shape.cornerRadii(size: Size, layoutDirection: LayoutDirection, density: Density): CornerRadii? {
    if (this === RectangleShape) return CornerRadii.Zero
    if (this !is RoundedCornerShape) return null
    val half = size.minDimension / 2
    val topStart = min(topStart.toPx(size, density), half)
    val topEnd = min(topEnd.toPx(size, density), half)
    val bottomEnd = min(bottomEnd.toPx(size, density), half)
    val bottomStart = min(bottomStart.toPx(size, density), half)
    return if (layoutDirection == LayoutDirection.Ltr) {
        CornerRadii(topStart, topEnd, bottomEnd, bottomStart)
    } else {
        CornerRadii(topEnd, topStart, bottomStart, bottomEnd)
    }
}

/** A rounded rectangle of [size] whose corners are [fraction] of the way from [from] to [to]. */
internal fun blendCorners(size: Size, from: CornerRadii, to: CornerRadii, fraction: Float): RoundRect {
    val half = size.minDimension / 2
    fun corner(start: Float, stop: Float) = CornerRadius(min(lerp(start, stop, fraction), half))
    return RoundRect(
        left = 0f,
        top = 0f,
        right = size.width,
        bottom = size.height,
        topLeftCornerRadius = corner(from.topLeft, to.topLeft),
        topRightCornerRadius = corner(from.topRight, to.topRight),
        bottomRightCornerRadius = corner(from.bottomRight, to.bottomRight),
        bottomLeftCornerRadius = corner(from.bottomLeft, to.bottomLeft),
    )
}

/**
 * How far an element of [size] has gone from [from] to [to]. The side that changes most measures it:
 * a poster grows wider and taller, a row that already spans the page mostly grows taller. Null while
 * either end has no size yet, or when both ends are the same size.
 */
internal fun sizeFraction(size: Size, from: Size, to: Size): Float? {
    if (from == Size.Zero || to == Size.Zero) return null
    val dw = to.width - from.width
    val dh = to.height - from.height
    val fraction = when {
        abs(dh) > abs(dw) && dh != 0f -> (size.height - from.height) / dh
        dw != 0f -> (size.width - from.width) / dw
        else -> return null
    }
    return fraction.coerceIn(0f, 1f)
}
