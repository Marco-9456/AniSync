package com.anisync.android.presentation.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlin.math.roundToInt

/**
 * The room a tab page leaves for the tablet rail.
 *
 * The rail is drawn over the pages, so a push or a pop that hides or shows it never resizes one: a
 * tab keeps the width it has beside the rail, a page keeps the full width, and the rail clips away
 * over them. Laid out per frame instead, both pages of the move were measured again on every frame
 * of it. Only the rail making way for a search on the same tab moves the tab's edge along with it.
 */
@Stable
class RailInset {
    /** The rail's own width, collapsed or expanded. Written while the rail is measured, before the pages. */
    internal var railWidth by mutableIntStateOf(0)

    /** How much of the rail shows, from 0 to 1. The rail's first composition sets it. */
    internal var shown: Animatable<Float, AnimationVector1D>? = null

    /** Whether the rail's last change was a search on the same tab rather than a move between pages. */
    internal var followsRail by mutableStateOf(false)

    internal fun inset(): Int =
        if (followsRail) (railWidth * (shown?.value ?: 1f).coerceIn(0f, 1f)).roundToInt() else railWidth
}

val LocalRailInset = staticCompositionLocalOf<RailInset?> { null }

/** The destinations the rail shows beside. */
fun NavDestination.showsRail(): Boolean =
    hasRoute<Library>() || hasRoute<Discover>() || hasRoute<Feed>() || hasRoute<Forum>() || hasRoute<Profile>()

/** Leaves the rail's room at a tab page's leading edge. */
internal fun Modifier.besideRail(inset: RailInset?): Modifier =
    if (inset == null) this else layout { measurable, constraints ->
        val start = inset.inset().coerceIn(0, constraints.maxWidth)
        val placeable = measurable.measure(constraints.offset(horizontal = -start))
        layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(start, 0) }
    }
