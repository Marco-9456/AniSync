package com.anisync.android.presentation.components

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.MutableWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarColors
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberContainedSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.util.fastFirst
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalMainNavBarSuppressor
import com.anisync.android.presentation.util.settlingAt
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Where the collapsed search bar sits, so [EmbeddedFullScreenSearchBar] grows out of it and lands
 * back on it. [Modifier.searchBarAnchor] goes on a box around the collapsed field rather than on
 * the field itself, whose modifiers change as the search opens and would leave the anchor pointing
 * at a detached node for that frame.
 */
@Stable
class SearchBarAnchor {
    internal var coordinates: LayoutCoordinates? by mutableStateOf(null)
}

fun Modifier.searchBarAnchor(anchor: SearchBarAnchor): Modifier =
    onGloballyPositioned { anchor.coordinates = it }

/**
 * Material's contained search state on the theme's full-screen spring, so the search opens and
 * closes at the pace of every other full-screen move and follows the Motion setting.
 */
@Composable
fun rememberAppSearchBarState(initialValue: SearchBarValue = SearchBarValue.Collapsed): SearchBarState {
    val scheme = MaterialTheme.motionScheme
    val spec = remember(scheme) { scheme.slowSpatialSpec<Float>().settlingAt(ProgressThreshold) }
    return rememberContainedSearchBarState(
        initialValue = initialValue,
        animationSpecForExpand = spec,
        animationSpecForCollapse = spec
    )
}

/**
 * The expanded search page sits on surfaceContainerLow, one surface step over the page a rail is
 * drawn against, so every surface role inside moves up one step and each layer keeps its contrast.
 * The field stays on surfaceContainerHigh above it, Material's contained search.
 */
@Composable
fun OnSearchSurface(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val raised = remember(scheme) {
        scheme.copy(
            background = scheme.surfaceContainerLow,
            surfaceContainerLow = scheme.surfaceContainer,
            surfaceContainer = scheme.surfaceContainerHigh,
            surfaceContainerHigh = scheme.surfaceContainerHighest
        )
    }
    MaterialTheme(colorScheme = raised, content = content)
}

/** The page colour of the expanded search, for content that paints its own background over it. */
val SearchPageColor: Color
    @Composable get() = SearchBarDefaults.fullScreenContainedSearchBarColor

/**
 * Keeps what the expanded bar covers away from screen readers and keyboard focus, as the dialog
 * window used to.
 */
fun Modifier.coveredBySearch(state: SearchBarState): Modifier =
    if (state.currentValue == SearchBarValue.Expanded) {
        clearAndSetSemantics {}
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup()
    } else {
        this
    }

/**
 * Keeps back presses away from what the expanded bar covers, as the dialog window used to.
 *
 * Back goes to the handler registered last, and covered content can register after the bar: a
 * detail pane composes inside its pane's subcomposition, so when the screen comes back, its handler
 * lands after the bar's and back closes the hidden pane instead of the search.
 */
@Composable
fun KeepBackFromCovered(state: SearchBarState, content: @Composable () -> Unit) {
    val owner = rememberNavigationEventDispatcherOwner(
        enabled = state.currentValue != SearchBarValue.Expanded
    )
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner, content = content)
}

/**
 * Material's `ExpandedFullScreenContainedSearchBar`, drawn in the screen's own composition instead
 * of a dialog window. The page grows out of the collapsed field on surfaceContainerLow, without a
 * divider, and the field keeps its pill as it rises to the top.
 *
 * The dialog sat above the navigation host, so a result could only open once the search had closed,
 * and back from it landed on the screen behind the search. Drawn here, the search is part of the
 * screen: a result covers it, and back uncovers it with its query, results and scroll position as
 * they were. The field takes focus when the user opens the search, not when the search comes back.
 *
 * Without an [anchor] there is no collapsed bar to return to, so the search is a page of its own:
 * back leaves the page through the navigation host, and no navigation bar sits under it to hide.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmbeddedFullScreenSearchBar(
    state: SearchBarState,
    anchor: SearchBarAnchor?,
    inputField: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** For the expanded field as a whole, its pill included, such as [SearchFieldCollapse.field]. */
    fieldModifier: Modifier = Modifier,
    colors: SearchBarColors = SearchBarDefaults.colors(containerColor = SearchPageColor),
    fieldColor: Color = SearchBarDefaults.collapsedContainedSearchBarColor,
    windowInsets: WindowInsets = SearchBarDefaults.fullScreenWindowInsets,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Outlives the expanded bar, so the collapse a back gesture starts runs to the end.
    val scope = rememberCoroutineScope()
    if (state.currentValue != SearchBarValue.Expanded) return

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val opening = remember { state.isAnimating }
    var fieldFocused by rememberSaveable { mutableStateOf(false) }
    var firstBackEvent by remember { mutableStateOf<BackEventCompat?>(null) }
    var lastBackEvent by remember { mutableStateOf<BackEventCompat?>(null) }

    PredictiveBackHandler(enabled = anchor != null && state.targetValue == SearchBarValue.Expanded) { events ->
        try {
            events.collect { event ->
                if (firstBackEvent == null) firstBackEvent = event
                lastBackEvent = event
            }
        } catch (e: CancellationException) {
            firstBackEvent = null
            lastBackEvent = null
            throw e
        }
        focusManager.clearFocus()
        keyboardController?.hide()
        scope.launch { state.animateToCollapsed() }
    }

    LaunchedEffect(Unit) {
        if (opening || fieldFocused) focusRequester.requestFocus()
        if (opening) {
            // The page composes on a frame the move is already running through, and on a slow
            // phone that frame outlasts most of the move. The move starts again from what that
            // frame drew, so none of it is spent before it reaches the screen.
            state.snapTo(state.progress)
            state.animateToExpanded()
        } else if (!state.isAnimating && state.progress < 1f) {
            // A configuration change mid animation restores the bar part way open, with nothing
            // left to finish the move.
            state.animateToExpanded()
        }
    }
    LaunchedEffect(state.targetValue) {
        if (state.targetValue == SearchBarValue.Collapsed) keyboardController?.hide()
    }

    // The results fade on their own short timing, as the contained bar's do, so they never ride
    // the field's spring. Coming back from a result they are already there.
    val contentAlpha = remember { Animatable(if (opening) 0f else 1f) }
    LaunchedEffect(state.targetValue) {
        if (state.targetValue == SearchBarValue.Expanded) {
            contentAlpha.animateTo(1f, ContentFadeIn)
        } else {
            contentAlpha.animateTo(0f, ContentFadeOut)
        }
    }

    // The bottom bar would sit over the results. A rail stays beside them. The bar stays away
    // while a result covers the search too, or it would flash in on the way back.
    val navBarSuppressor = LocalMainNavBarSuppressor.current
    val entryId = (LocalLifecycleOwner.current as? NavBackStackEntry)?.id
    val adaptive = LocalAdaptiveInfo.current
    val hidesBottomBar = anchor != null && (adaptive.isCompact || adaptive.isCompactHeight)
    DisposableEffect(navBarSuppressor, entryId, hidesBottomBar) {
        if (hidesBottomBar && entryId != null) navBarSuppressor?.hideOn(entryId)
        onDispose {
            if (entryId != null && state.currentValue == SearchBarValue.Collapsed) {
                navBarSuppressor?.showOn(entryId)
            }
        }
    }

    val density = LocalDensity.current
    val surfaceShape = remember(density) {
        GenericShape { size, _ ->
            val fraction = max(1 - state.progress, lastBackEvent.easedProgress())
            val radius = with(density) {
                (SearchBarDefaults.InputFieldHeight / 2 * fraction).toPx()
            }
            if (radius < 1e-3f) {
                addRect(size.toRect())
            } else {
                addRoundRect(RoundRect(size.toRect(), CornerRadius(radius)))
            }
        }
    }
    val inputFieldShape = SearchBarDefaults.inputFieldShape
    val unconsumedInsets = remember { MutableWindowInsets() }
    val nonTopInsets =
        unconsumedInsets.insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

    Layout(
        modifier = modifier
            // Esc from a hardware keyboard closes the search the way back does.
            .onPreviewKeyEvent { event ->
                if (anchor == null || event.key != Key.Escape) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    scope.launch { state.animateToCollapsed() }
                }
                true
            }
            // Takes the touches the screen beneath would get while the bar grows and shrinks.
            .pointerInput(Unit) {}
            .onConsumedWindowInsetsChanged { consumed ->
                unconsumedInsets.insets = windowInsets.exclude(consumed)
            }
            .consumeWindowInsets(windowInsets),
        content = {
            Box(
                modifier = Modifier
                    .layoutId(INPUT_FIELD_ID)
                    .then(fieldModifier)
                    .padding(nonTopInsets.only(WindowInsetsSides.Horizontal).asPaddingValues())
                    .clip(inputFieldShape)
                    .background(fieldColor),
                propagateMinConstraints = true
            ) {
                Box(
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .onFocusChanged { fieldFocused = it.hasFocus }
                        // The down arrow leaves the field for the results, which a single line
                        // field would otherwise keep as a cursor move.
                        .onPreviewKeyEvent { event ->
                            event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown &&
                                focusManager.moveFocus(FocusDirection.Down)
                        },
                    propagateMinConstraints = true
                ) {
                    inputField()
                }
            }
            Surface(
                modifier = Modifier.layoutId(SURFACE_ID),
                shape = surfaceShape,
                color = colors.containerColor,
                contentColor = contentColorFor(colors.containerColor),
                content = {}
            )
            Column(
                modifier = Modifier.layoutId(CONTENT_ID).padding(nonTopInsets.asPaddingValues()),
                content = content
            )
        }
    ) { measurables, constraints ->
        val progress = state.progress
        val backProgress = lastBackEvent.easedProgress()
        val collapsedSize = anchor?.coordinates?.takeIf { it.isAttached }?.size
        val collapsedWidth = collapsedSize?.width?.takeIf { it != 0 }
            ?: CollapsedMinWidth.roundToPx()
        val collapsedHeight = collapsedSize?.height?.takeIf { it != 0 }
            ?: SearchBarDefaults.InputFieldHeight.roundToPx()

        val backEndWidth = (constraints.maxWidth * BACK_MIN_SCALE).roundToInt()
            .coerceAtLeast(collapsedWidth)
        val backEndHeight = (constraints.maxHeight * BACK_MIN_SCALE).roundToInt()
            .coerceAtLeast(collapsedHeight)
        // The open page's size, which a back gesture shrinks.
        val endWidth = lerp(constraints.maxWidth, backEndWidth, backProgress)
        val endHeight = lerp(constraints.maxHeight, backEndHeight, backProgress)
        // The page grows out of the collapsed field and shrinks back into it.
        val width = lerp(collapsedWidth, endWidth, progress)
        val height = lerp(collapsedHeight, endHeight, progress)

        val surfacePlaceable = measurables.fastFirst { it.layoutId == SURFACE_ID }
            .measure(Constraints.fixed(width, height))
        val fieldWidth = endWidth - ExpandedFieldPadding.roundToPx() * 2
        val inputFieldPlaceable = measurables.fastFirst { it.layoutId == INPUT_FIELD_ID }
            .measure(Constraints.fixed(lerp(collapsedWidth, fieldWidth, progress), collapsedHeight))

        val topPadding = unconsumedInsets.getTop(this) + TopPadding.roundToPx()
        val animatedTopPadding = lerp(0, topPadding, min(progress, 1 - backProgress))
        val bottomPadding = VerticalPadding.roundToPx()
        // The results are laid out at their open size, so the page grows around them instead of
        // laying them out again on every frame.
        val openFieldHeight = inputFieldPlaceable.height + topPadding + bottomPadding
        val contentPlaceable = measurables.fastFirst { it.layoutId == CONTENT_ID }.measure(
            Constraints(
                minWidth = endWidth,
                maxWidth = endWidth,
                minHeight = 0,
                maxHeight = (endHeight - openFieldHeight).coerceAtLeast(0)
            )
        )
        val cornerRadius = SearchBarDefaults.InputFieldHeight.toPx() / 2 * max(1 - progress, backProgress)

        layout(constraints.maxWidth, constraints.maxHeight) {
            val collapsed = anchor?.coordinates?.takeIf { it.isAttached }?.let { source ->
                coordinates?.localBoundingBoxOf(source, clipBounds = false)?.roundToIntRect()
            } ?: IntRect.Zero
            val margin = BackMinMargin.roundToPx()

            // The back gesture shrinks the bar towards the side away from the swipe and lets it
            // follow the finger a little vertically, as Material's dialog does.
            val backOffsetX = lastBackEvent?.let { event ->
                val target = if (event.swipeEdge == BackEventCompat.EDGE_LEFT) {
                    constraints.maxWidth - margin - backEndWidth
                } else {
                    margin
                }
                target.coerceAtLeast(collapsed.right - backEndWidth).coerceAtMost(collapsed.left)
            } ?: 0
            val backOffsetY = lastBackEvent?.let { event ->
                val startY = firstBackEvent?.touchY ?: return@let 0
                val deltaY = event.touchY - startY
                val room = ((constraints.maxHeight - backEndHeight) / 2 - margin).coerceAtLeast(0)
                val reach = min(room, BackMaxOffsetY.roundToPx())
                val travel = lerp(0, reach, abs(deltaY) / constraints.maxHeight)
                (travel * sign(deltaY).toInt() + topPadding).coerceAtMost(collapsed.top)
            } ?: 0

            val offsetX = lerp(0, backOffsetX, backProgress)
            val surfaceOffsetY = lerp(0, backOffsetY, backProgress)
            val offsetY = lerp(collapsed.top, surfaceOffsetY, progress)
            val surfaceX = lerp(collapsed.left, offsetX, progress)
            val centerX = lerp(collapsed.center.x.toFloat(), offsetX + endWidth / 2f, progress)

            surfacePlaceable.place(surfaceX, offsetY)
            inputFieldPlaceable.place(
                x = (centerX - inputFieldPlaceable.width / 2f).roundToInt(),
                y = offsetY + animatedTopPadding
            )
            val contentY = offsetY + animatedTopPadding + inputFieldPlaceable.height + bottomPadding
            // While the page grows, the results show only inside it.
            val pageClip = if (progress < 1f) {
                PageClip(
                    RoundRect(
                        left = (surfaceX - offsetX).toFloat(),
                        top = (offsetY - contentY).toFloat(),
                        right = (surfaceX - offsetX + width).toFloat(),
                        bottom = (offsetY - contentY + height).toFloat(),
                        cornerRadius = CornerRadius(cornerRadius)
                    )
                )
            } else {
                null
            }
            contentPlaceable.placeWithLayer(x = offsetX, y = contentY) {
                alpha = contentAlpha.value
                if (pageClip != null) {
                    shape = pageClip
                    clip = true
                }
            }
        }
    }
}

/** The growing page's outline, in the coordinates of the results laid out inside it. */
private class PageClip(private val outline: RoundRect) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(outline)
}

private fun BackEventCompat?.easedProgress(): Float =
    if (this == null) 0f else BackEasing.transform(progress)

private const val INPUT_FIELD_ID = "InputField"
private const val SURFACE_ID = "Surface"
private const val CONTENT_ID = "Content"

// Material's own values for the contained full screen bar, which it keeps internal.
private val CollapsedMinWidth = 360.dp
private val ExpandedFieldPadding = 8.dp
private val TopPadding = 4.dp
private val VerticalPadding = 8.dp
private val ContentFadeIn = tween<Float>(durationMillis = 100, delayMillis = 50, easing = CubicBezierEasing(0.3f, 0f, 1f, 1f))
private val ContentFadeOut = tween<Float>(durationMillis = 100, easing = CubicBezierEasing(0f, 0f, 0f, 1f))
private const val BACK_MIN_SCALE = 9f / 10f
private val BackMinMargin = 8.dp
private val BackMaxOffsetY = 24.dp
private val BackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

// The page's height times this is a couple of pixels at the end of the move, not twenty.
private const val ProgressThreshold = 0.001f
