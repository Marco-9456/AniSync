package com.anisync.android.presentation.util

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass

/**
 * AniSync's width buckets, derived from the five Material 3 window size classes (`BREAKPOINTS_V2`).
 * These drive every adaptive layout decision (navigation container, grid columns, pane count,
 * reading-width cap, page padding).
 *
 *  - [COMPACT]     `< 600dp`    phone portrait. Bottom navigation, single pane.
 *  - [MEDIUM]      `600-839dp`  small tablet portrait / unfolded foldable. Collapsed navigation rail.
 *  - [EXPANDED]    `840-1199dp` tablet / large foldable. Collapsed navigation rail, two panes.
 *  - [LARGE]       `1200-1599dp` large tablet / laptop. Collapsed navigation rail, two panes.
 *  - [EXTRA_LARGE] `>= 1600dp`  desktop / DeX / ultra-wide. Expanded navigation rail, up to three panes.
 */
enum class WidthSizeClass { COMPACT, MEDIUM, EXPANDED, LARGE, EXTRA_LARGE }

/**
 * The single source of truth for window dimensions and adaptive layout capabilities. Resolved once
 * near the top of the tree (see [rememberAdaptiveInfo]) and published through [LocalAdaptiveInfo].
 *
 * @param widthClass the active Material 3 [WidthSizeClass].
 * @param paneCount how many panes a multi-pane surface can show (1, 2, or 3 on extra-large).
 * @param contentMaxWidth reading-width cap for single-column surfaces, or [Dp.Unspecified] to fill width.
 * @param pagePadding default horizontal page inset for this width.
 * @param isTabletDevice whether smallest screen width is at least 600dp.
 * @param isCompactHeight whether window height is compact (< 480dp per M3), e.g. phone landscape.
 * @param isPaneScoped whether this describes a detail pane rather than the window, see
 *   [forContainerWidth].
 * @param windowAdaptiveInfo official Jetpack Material 3 Adaptive window info including foldable posture.
 */
@Immutable
data class AdaptiveInfo(
    val widthClass: WidthSizeClass,
    val paneCount: Int,
    val contentMaxWidth: Dp,
    val pagePadding: Dp,
    val isTabletDevice: Boolean = false,
    val isCompactHeight: Boolean = false,
    val isPaneScoped: Boolean = false,
    val windowAdaptiveInfo: WindowAdaptiveInfo? = null,
) {
    val isCompact: Boolean get() = widthClass == WidthSizeClass.COMPACT
    val isMediumOrWider: Boolean get() = widthClass != WidthSizeClass.COMPACT
    val isExpandedOrWider: Boolean
        get() = widthClass == WidthSizeClass.EXPANDED ||
            widthClass == WidthSizeClass.LARGE ||
            widthClass == WidthSizeClass.EXTRA_LARGE
    val isExtraLarge: Boolean get() = widthClass == WidthSizeClass.EXTRA_LARGE
    val supportsTwoPane: Boolean get() = paneCount >= 2
    val supportsThreePane: Boolean get() = paneCount >= 3
}

private val MEDIUM_LOWER_BOUND = WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp
private val EXPANDED_LOWER_BOUND = WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND.dp
private val LARGE_LOWER_BOUND = WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND.dp
private val EXTRA_LARGE_LOWER_BOUND = WindowSizeClass.WIDTH_DP_EXTRA_LARGE_LOWER_BOUND.dp

private const val TABLET_SW_MIN_DP = 600

/**
 * Compact-by-default so previews and any composable read outside a provider behave like a phone.
 * [compositionLocalOf] (not static) so only readers recompose when the window is resized.
 */
val LocalAdaptiveInfo = compositionLocalOf {
    AdaptiveInfo(
        widthClass = WidthSizeClass.COMPACT,
        paneCount = 1,
        contentMaxWidth = Dp.Unspecified,
        pagePadding = 16.dp,
    )
}

/**
 * Computes the current [AdaptiveInfo] from Material 3's official [currentWindowAdaptiveInfoV2] with
 * all five M3 width breakpoints (`BREAKPOINTS_V2`) and foldable posture.
 */
@Composable
fun rememberAdaptiveInfo(): AdaptiveInfo {
    val adaptive = currentWindowAdaptiveInfoV2()
    val sizeClass = adaptive.windowSizeClass
    val widthClass = widthClassFor(sizeClass)
    val isCompactHeight = !sizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
    val isTabletClass = LocalConfiguration.current.smallestScreenWidthDp >= TABLET_SW_MIN_DP
    return remember(widthClass, isCompactHeight, isTabletClass, adaptive) {
        val paneCount = paneCountFor(widthClass, isCompactHeight)
        AdaptiveInfo(
            widthClass = widthClass,
            isTabletDevice = isTabletClass,
            isCompactHeight = isCompactHeight,
            paneCount = paneCount,
            contentMaxWidth = contentMaxWidthFor(widthClass),
            pagePadding = pagePaddingFor(widthClass),
            windowAdaptiveInfo = adaptive,
        )
    }
}

internal fun widthClassFor(sizeClass: WindowSizeClass): WidthSizeClass = when {
    sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXTRA_LARGE_LOWER_BOUND) -> WidthSizeClass.EXTRA_LARGE
    sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND) -> WidthSizeClass.LARGE
    sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> WidthSizeClass.EXPANDED
    sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> WidthSizeClass.MEDIUM
    else -> WidthSizeClass.COMPACT
}

internal fun widthClassFor(width: Dp): WidthSizeClass = when {
    width >= EXTRA_LARGE_LOWER_BOUND -> WidthSizeClass.EXTRA_LARGE
    width >= LARGE_LOWER_BOUND -> WidthSizeClass.LARGE
    width >= EXPANDED_LOWER_BOUND -> WidthSizeClass.EXPANDED
    width >= MEDIUM_LOWER_BOUND -> WidthSizeClass.MEDIUM
    else -> WidthSizeClass.COMPACT
}

internal fun paneCountFor(widthClass: WidthSizeClass, isCompactHeight: Boolean): Int {
    if (isCompactHeight) return 1
    return when (widthClass) {
        WidthSizeClass.EXTRA_LARGE -> 3
        WidthSizeClass.EXPANDED, WidthSizeClass.LARGE -> 2
        WidthSizeClass.COMPACT, WidthSizeClass.MEDIUM -> 1
    }
}

private fun contentMaxWidthFor(widthClass: WidthSizeClass): Dp = when (widthClass) {
    WidthSizeClass.COMPACT -> Dp.Unspecified
    WidthSizeClass.MEDIUM -> 600.dp
    WidthSizeClass.EXPANDED -> 840.dp
    WidthSizeClass.LARGE -> 960.dp
    WidthSizeClass.EXTRA_LARGE -> 1040.dp
}

private fun pagePaddingFor(widthClass: WidthSizeClass): Dp = when (widthClass) {
    WidthSizeClass.COMPACT -> 16.dp
    else -> 24.dp
}

/**
 * Re-reads the window's [AdaptiveInfo] against a container [width] rather than the whole window.
 *
 * A pane never reports multi-pane however wide it gets: a screen that lays itself out in multiple
 * panes would split the pane it is already sitting in.
 */
fun AdaptiveInfo.forContainerWidth(width: Dp): AdaptiveInfo {
    val containerClass = widthClassFor(width)
    return copy(
        widthClass = containerClass,
        paneCount = 1,
        isPaneScoped = true,
        contentMaxWidth = contentMaxWidthFor(containerClass),
        pagePadding = pagePaddingFor(containerClass),
        windowAdaptiveInfo = null,
    )
}

/**
 * Publishes an [AdaptiveInfo] measured from this container instead of the window, so everything
 * inside lays itself out for the room it actually has. Wrap a detail pane's content in it.
 */
@Composable
fun ContainerAdaptiveScope(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val window = LocalAdaptiveInfo.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val width = maxWidth
        val scoped = remember(window, width) { window.forContainerWidth(width) }
        CompositionLocalProvider(LocalAdaptiveInfo provides scoped, content = content)
    }
}

/**
 * Caps a single-column reading surface to [AdaptiveInfo.contentMaxWidth] and centers it within the
 * available width, so prose and list rows do not stretch to unreadable line lengths on wide windows.
 *
 * No-op on compact (where [AdaptiveInfo.contentMaxWidth] is [Dp.Unspecified]) so phones keep full
 * bleed. Apply to the scrollable content of a reading screen, not to individual list items.
 */
fun Modifier.adaptiveReadingWidth(): Modifier = composed {
    val maxWidth = LocalAdaptiveInfo.current.contentMaxWidth
    if (maxWidth == Dp.Unspecified) {
        this
    } else {
        this
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = maxWidth)
    }
}
