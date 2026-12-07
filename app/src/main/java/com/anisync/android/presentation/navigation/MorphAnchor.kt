package com.anisync.android.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced

/**
 * Where a page that is mostly text starts its own content, so the card it grows out of turns into
 * it line for line: the column its text reads in, and the top of its scrolling content below the bar.
 *
 * A post, a thread and a profile's About open this way, see [coverMorphPage]. The page marks its
 * first piece of content with [morphAnchor] and its bar says where it ends with [MorphContentTop], so
 * a page scrolled since it opened still shrinks back from the first line showing.
 */
@Stable
class MorphAnchor {
    internal var page: LayoutCoordinates? = null
    internal var first: LayoutCoordinates? = null
    internal var contentTop: (() -> Float)? = null

    /** The column's left edge, in the page's own pixels, as of the last [resolve]. */
    internal var left = 0f
        private set

    /** The column's width, the whole page until the page marks its content. */
    internal var width = 0f
        private set

    /** The top of the first line showing. */
    internal var top = 0f
        private set

    internal fun resolve(pageWidth: Float) {
        top = contentTop?.invoke() ?: 0f
        val page = page?.takeIf { it.isAttached }
        val first = first?.takeIf { it.isAttached && it.size.width > 0 }
        if (page != null && first != null) {
            val at = page.localPositionOf(first, Offset.Zero)
            left = at.x
            width = first.size.width.toFloat()
            // Scrolled under the bar, the content starts where the bar ends.
            top = maxOf(top, at.y)
        } else if (width <= 0f || left + width > pageWidth + 1f) {
            // Never seen yet, or seen on a wider page. Scrolled away, it stays where it was seen last.
            left = 0f
            width = pageWidth
        }
    }
}

val LocalMorphAnchor = staticCompositionLocalOf<MorphAnchor?> { null }

/** Marks the first piece of a page's content: what a card growing into the page lands on. */
@Composable
fun Modifier.morphAnchor(): Modifier {
    val anchor = LocalMorphAnchor.current ?: return this
    return this.then(remember(anchor) { Modifier.onPlaced { anchor.first = it } })
}

/**
 * Says where the page's scrolling content starts, read as a morph runs, so a bar that has collapsed
 * since counts as it is. The page's own bar is composed before anything inside it, so a bar further
 * in, on a sheet, never takes its place.
 */
@Composable
fun MorphContentTop(top: () -> Float) {
    val anchor = LocalMorphAnchor.current ?: return
    val current by rememberUpdatedState(top)
    DisposableEffect(anchor) {
        val own: () -> Float = { current() }
        if (anchor.contentTop == null) anchor.contentTop = own
        onDispose { if (anchor.contentTop === own) anchor.contentTop = null }
    }
}
