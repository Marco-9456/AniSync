package com.anisync.android.presentation.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisync.android.R
import com.anisync.android.presentation.components.navigation.BackTrailButton
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalPaneIsRoot
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/**
 * App-wide collapsing hero top bar.
 *
 * The bar floats above [content]; the content scrolls underneath it and the bar shrinks from a
 * tall "hero" height down to a pinned minimum as the user scrolls up, then snaps fully open or
 * closed once scrolling stops.
 *
 * The bar height is updated *synchronously* inside the nested-scroll callbacks, so the amount of
 * scroll the bar reports as consumed always matches the amount it actually moved — no frame-lag
 * desync between the bar and the content padding that tracks it.
 *
 * PullToRefresh interaction: the bar collapses on upward scroll and expands on downward scroll
 * only while the content is already at the top. Once the bar is fully expanded it stops consuming
 * the downward gesture, so an inner `PullToRefreshBox` connection still gets to trigger a refresh.
 *
 * @param scrollableState the scroll state the [content] scrollable uses (`LazyListState`,
 *   `LazyGridState`, `ScrollState`, ...). Used both to detect "at the top" and to snap the bar
 *   open/closed when scrolling stops.
 * @param topBarModifier applied to the bar surface itself — e.g. a shared-transition overlay
 *   modifier.
 * @param actions trailing icons shown in the top-end corner of the bar.
 * @param belowBar optional fixed strip pinned directly under the bar (e.g. filter chips). It does
 *   not collapse, but tracks the bar's bottom edge as the bar collapses.
 * @param content receives the top inset the scrollable must leave clear for the bar (plus
 *   [belowBar], if any). Apply it as the scrollable's top `contentPadding`.
 */
@Composable
fun CollapsingTopBarScaffold(
    title: String,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    scrollableState: ScrollableState? = null,
    topBarModifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background,
    scrolledContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    navigationIcon: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack,
    actions: @Composable RowScope.() -> Unit = {},
    titleTrailing: (@Composable () -> Unit)? = null,
    belowBar: (@Composable () -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    enableEnterAnimation: Boolean = false,
    /**
     * False when the screen prints its own title in the content. The bar then keeps its pinned
     * height and draws [title] in the compact style, so a screen can hand the bar its title once
     * the real one has scrolled underneath without the two ever showing at the same time.
     */
    heroTitle: Boolean = true,
    /**
     * The status bar the bar reserves and fills with its own colour. A pane that already sits below
     * the status bar passes zero.
     */
    topInset: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
    content: @Composable (topContentPadding: Dp) -> Unit,
) {
    val density = LocalDensity.current

    // The bar protects the status bar: it reserves the height and fills it with its own colour.
    val statusBarHeight = topInset
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = if (heroTitle) {
        (if (title.length > 18) 200.dp else 170.dp) + statusBarHeight
    } else {
        minTopBarHeight
    }

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    // Synchronous height state — written directly inside the nested-scroll callbacks.
    var topBarHeightPx by remember(minTopBarHeightPx, maxTopBarHeightPx) {
        mutableFloatStateOf(maxTopBarHeightPx)
    }
    val collapseFraction by remember {
        derivedStateOf {
            val range = maxTopBarHeightPx - minTopBarHeightPx
            // Without a hero there is nothing to collapse, and the ratio would be 0/0.
            if (range <= 0f) 1f
            else 1f - ((topBarHeightPx - minTopBarHeightPx) / range).coerceIn(0f, 1f)
        }
    }

    // Snap the bar fully open/closed once the content stops scrolling. collectLatest cancels an
    // in-flight snap animation the moment the user grabs the list again.
    val snapSpec by rememberUpdatedState(AppMotion.rememberFloatSpatialSpec())
    LaunchedEffect(scrollableState, minTopBarHeightPx, maxTopBarHeightPx) {
        if (scrollableState == null) return@LaunchedEffect
        snapshotFlow { scrollableState.isScrollInProgress }.collectLatest { scrolling ->
            if (scrolling) return@collectLatest
            val atTop = !scrollableState.canScrollBackward
            val shouldExpand = topBarHeightPx > (minTopBarHeightPx + maxTopBarHeightPx) / 2f
            val target = if (shouldExpand && atTop) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeightPx != target) {
                // The scheme's spring can overshoot, and the bar must never pass its own bounds.
                animate(
                    initialValue = topBarHeightPx,
                    targetValue = target,
                    animationSpec = snapSpec
                ) { value, _ -> topBarHeightPx = value.coerceIn(minTopBarHeightPx, maxTopBarHeightPx) }
            }
        }
    }

    val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx, scrollableState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                when {
                    // Scrolling content up — collapse the bar first.
                    delta < 0f -> {
                        val next = (topBarHeightPx + delta)
                            .coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                        val consumed = next - topBarHeightPx
                        if (consumed == 0f) return Offset.Zero
                        topBarHeightPx = next
                        return Offset(0f, consumed)
                    }
                    // Scrolling content down while it is already at the top — re-expand the bar
                    // before an inner PullToRefresh connection can claim the gesture.
                    delta > 0f && scrollableState?.canScrollBackward == false -> {
                        val next = (topBarHeightPx + delta)
                            .coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                        val consumed = next - topBarHeightPx
                        if (consumed == 0f) return Offset.Zero
                        topBarHeightPx = next
                        return Offset(0f, consumed)
                    }
                    else -> return Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // Expand from any downward scroll left over after the content reached its top
                // (covers flings and the case where no scrollableState was supplied).
                val delta = available.y
                if (delta <= 0f) return Offset.Zero
                val next = (topBarHeightPx + delta)
                    .coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val grew = next - topBarHeightPx
                if (grew == 0f) return Offset.Zero
                topBarHeightPx = next
                return Offset(0f, grew)
            }
        }
    }

    val transitionState = remember { MutableTransitionState(!enableEnterAnimation) }
    LaunchedEffect(Unit) { transitionState.targetState = true }
    val transition = rememberTransition(transitionState, label = "CollapsingTopBarAppear")
    val contentAlpha by transition.animateFloat(
        label = "ContentAlpha",
        transitionSpec = { MaterialTheme.motionScheme.slowEffectsSpec() }
    ) { if (it) 1f else 0f }
    val contentOffset by transition.animateDp(
        label = "ContentOffset",
        transitionSpec = { MaterialTheme.motionScheme.slowSpatialSpec() }
    ) { if (it) 0.dp else 40.dp }

    var belowBarHeightPx by remember { mutableIntStateOf(0) }
    val belowBarHeightDp = with(density) { belowBarHeightPx.toDp() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(containerColor)
            .graphicsLayer {
                if (enableEnterAnimation) {
                    alpha = contentAlpha
                    translationY = contentOffset.toPx()
                }
            }
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScrollConnection)
                    // The content keeps the expanded bar's padding and is moved up by however far
                    // the bar has collapsed, so a collapsing frame relayouts it but never recomposes it.
                    .layout { measurable, constraints ->
                        val travelled = (maxTopBarHeightPx - topBarHeightPx).roundToInt().coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.offset(vertical = travelled))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(0, -travelled)
                        }
                    }
            ) {
                content(maxTopBarHeight + belowBarHeightDp)
            }

            if (belowBar != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .offset { IntOffset(0, topBarHeightPx.roundToInt()) }
                        .drawBehind {
                            drawRect(lerp(containerColor, scrolledContainerColor, collapseFraction))
                        }
                        .onSizeChanged { belowBarHeightPx = it.height }
                ) {
                    belowBar()
                }
            }

            CollapsibleCommonTopBar(
                title = title,
                collapseFraction = { collapseFraction },
                headerHeightPx = { topBarHeightPx },
                onBackClick = onBackClick,
                modifier = topBarModifier,
                containerColor = containerColor,
                scrolledContainerColor = scrolledContainerColor,
                navigationIcon = navigationIcon,
                actions = actions,
                titleTrailing = titleTrailing,
                topInset = topInset,
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                floatingActionButton()
            }
        }
        bottomBar()
    }
}

/**
 * The collapsing hero bar itself: a back button pinned top-start, optional [actions] top-end, and
 * a title that slides and shrinks from a large hero style to a compact app-bar style as
 * [collapseFraction] goes 0f -> 1f.
 *
 * When collapsed the title leaves exactly enough room on the end for whatever [actions] measured,
 * so a long title never runs underneath the action icons.
 *
 * [collapseFraction] and [headerHeightPx] are read in layout, draw and the title's own scope, so a
 * scroll frame redraws the bar without recomposing the rest of it.
 */
@Composable
fun CollapsibleCommonTopBar(
    title: String,
    collapseFraction: () -> Float,
    headerHeightPx: () -> Float,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background,
    scrolledContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    navigationIcon: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack,
    actions: @Composable RowScope.() -> Unit = {},
    /** Optional content beside the title, e.g. a count pill. Follows the title as the bar shrinks. */
    titleTrailing: (@Composable () -> Unit)? = null,
    maxLines: Int = 2,
    expandedTitleStartPadding: Dp = 16.dp,
    collapsedTitleStartPadding: Dp = 68.dp,
    topInset: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
) {
    // Every control in the bar starts below the status bar.
    val statusBarHeight = topInset

    var actionsWidthPx by remember { mutableIntStateOf(0) }

    // At a two-pane detail ROOT the leading back arrow is replaced by a trailing close (✕), so closing
    // is within easy right-thumb reach (Material 3: a two-pane detail has no back button). Drilled
    // entries / full-screen routes keep the normal leading back arrow.
    val paneIsRoot = LocalPaneIsRoot.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val height = headerHeightPx().roundToInt()
                val placeable = measurable.measure(
                    constraints.copy(minHeight = height, maxHeight = height)
                )
                layout(placeable.width, height) { placeable.place(0, 0) }
            }
            .drawBehind {
                drawRect(lerp(containerColor, scrolledContainerColor, collapseFraction()))
            },
        color = Color.Transparent
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (onBackClick != null && !paneIsRoot) {
                BackTrailButton(
                    onClick = onBackClick,
                    icon = navigationIcon,
                    contentDescription = stringResource(R.string.navigate_back),
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .padding(top = statusBarHeight + 4.dp, start = 4.dp)
                        .align(Alignment.TopStart)
                )
            }

            Row(
                modifier = Modifier
                    .padding(top = statusBarHeight + 4.dp, end = 4.dp)
                    .align(Alignment.TopEnd)
                    .onSizeChanged { actionsWidthPx = it.width },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
                if (paneIsRoot && onBackClick != null) {
                    val closeLabel = stringResource(R.string.pane_close)
                    IconTooltip(closeLabel) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = closeLabel,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            CollapsingTitle(
                title = title,
                collapseFraction = collapseFraction,
                // When there is no leading back button (none supplied, or a pane root where it moved
                // to a trailing ✕) the title keeps its expanded start inset even once collapsed.
                collapsedStartPadding = if (onBackClick != null && !paneIsRoot) {
                    collapsedTitleStartPadding
                } else {
                    expandedTitleStartPadding
                },
                expandedStartPadding = expandedTitleStartPadding,
                actionsWidthPx = actionsWidthPx,
                maxLines = maxLines,
                titleTrailing = titleTrailing,
            )
        }
    }
}

@Composable
private fun BoxScope.CollapsingTitle(
    title: String,
    collapseFraction: () -> Float,
    collapsedStartPadding: Dp,
    expandedStartPadding: Dp,
    actionsWidthPx: Int,
    maxLines: Int,
    titleTrailing: (@Composable () -> Unit)?,
) {
    val fraction = collapseFraction()
    val actionsWidthDp = with(LocalDensity.current) { actionsWidthPx.toDp() }
    val titleStartPadding = androidx.compose.ui.unit.lerp(expandedStartPadding, collapsedStartPadding, fraction)
    // Once collapsed, leave exactly enough room on the end for the measured actions.
    val titleEndPadding = androidx.compose.ui.unit.lerp(16.dp, actionsWidthDp + 12.dp, fraction)
    val titleFontSize = androidx.compose.ui.unit.lerp(32.sp, 20.sp, fraction)
    // Expanded: hero title sits near the bottom edge. Collapsed: the title's vertical
    // centre lines up with the back button / action icons (their centre is at
    // statusBar + 28dp; with a ~24dp tall collapsed title in a 64dp+statusBar bar that
    // means a 24dp bottom inset).
    val titleBottomPadding = androidx.compose.ui.unit.lerp(16.dp, 24.dp, fraction)

    // A screen that owns its own title hands it over mid-scroll, so the swap fades
    // rather than popping. Screens whose title is always set never leave 1f.
    val titleAlpha by animateFloatAsState(
        targetValue = if (title.isEmpty()) 0f else 1f,
        animationSpec = AppMotion.rememberEffectsSpec(),
        label = "TopBarTitleAlpha"
    )
    val titleText: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = title,
            fontSize = titleFontSize,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (fraction > 0.8f) 1 else maxLines,
            overflow = TextOverflow.Ellipsis,
            lineHeight = titleFontSize * 1.2f,
            // TalkBack's heading navigation lands on the page title.
            modifier = textModifier
                .semantics { heading() }
                .graphicsLayer { alpha = titleAlpha }
        )
    }
    val titleModifier = Modifier
        .align(Alignment.BottomStart)
        .padding(
            start = titleStartPadding,
            end = titleEndPadding,
            bottom = titleBottomPadding
        )

    if (titleTrailing == null) {
        titleText(titleModifier)
    } else {
        Row(
            modifier = titleModifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            titleText(Modifier.weight(1f, fill = false))
            Spacer(modifier = Modifier.width(12.dp))
            titleTrailing()
        }
    }
}
