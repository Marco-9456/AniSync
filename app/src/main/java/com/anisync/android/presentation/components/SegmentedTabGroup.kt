package com.anisync.android.presentation.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisync.android.presentation.util.rememberHapticFeedback
import kotlin.math.roundToInt

/**
 * The app's single connected-[ToggleButton] segmented selector.
 *
 * Sibling of [SegmentedTabItem] in the app's segmented-tab family: this renders the *whole*
 * connected group itself, while [SegmentedTabItem] is a single animated pill the caller lays out in
 * a scrollable row. They share the naming, not a parent/child composition — neither uses the other.
 *
 * One Material 3 Expressive button group, parameterised over an arbitrary option type, so every
 * screen-level switcher (Anime/Manga, forum feeds, profile tabs, …) shares one implementation
 * instead of re-deriving the same Row + shapes + haptics boilerplate. Each screen keeps a thin
 * typed wrapper that maps its enum to a [label]/[icon]; this owns the look and behaviour.
 *
 * Two layouts:
 * - [fillEqually] `= false` (default): a horizontally scrollable row, for an open-ended number of
 *   options (forum feeds, profile tabs). Adds a 16.dp horizontal content inset, and scrolls the
 *   selected option into view when it is first laid out and whenever the selection moves.
 * - [fillEqually] `= true`: equal-weight buttons spanning the full width, for a small fixed set
 *   (the binary Anime/Manga toggle). The labels share one size. When they do not all fit, the
 *   whole group lets them shrink to 12sp, then narrows its padding, then drops its icons. Below
 *   12sp the buttons take widths that follow their labels where that keeps the labels larger, down
 *   to 10sp, past which a label ends in an ellipsis. The fit is worked out while measuring, so a
 *   parent that asks for intrinsic sizes cannot hold this layout.
 *
 * State is hoisted: events go up via [onSelect], the [selected] value comes down.
 *
 * @param options Ordered options to render, left to right.
 * @param selected Currently selected option (compared with `==`).
 * @param onSelect Invoked with the tapped option.
 * @param label Display text for an option (composable so callers may use `stringResource`).
 * @param modifier Modifier for the row.
 * @param icon Optional leading icon for an option; `null` renders text only.
 * @param fillEqually See layout note above.
 * @param labelStyle Text style for labels (defaults to `labelLarge`).
 * @param scrollState Horizontal scroll state of the scrollable layout. Hoist it when the same
 *   logical strip is rendered twice (e.g. an in-list copy plus a pinned copy) so both stay at the
 *   same offset; ignored when [fillEqually] is true.
 * @param badge Optional mark after an option's label, such as the What's New dot.
 * @param colors The buttons' colors, for a group that has to read as a secondary choice.
 * @param labelWeight The labels' weight, lighter where a long label has to fit an equal share.
 * @param contentPadding Space around each label, narrower where four labels share one row.
 */
@Composable
fun <T> SegmentedTabGroup(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    icon: (T) -> ImageVector? = { null },
    fillEqually: Boolean = false,
    labelStyle: TextStyle = MaterialTheme.typography.labelLarge,
    scrollState: ScrollState = rememberScrollState(),
    badge: (T) -> (@Composable () -> Unit)? = { null },
    colors: ToggleButtonColors = ToggleButtonDefaults.colors(),
    labelWeight: FontWeight = FontWeight.Bold,
    contentPadding: PaddingValues = ToggleButtonDefaults.contentPaddingFor(ToggleButtonDefaults.size),
) {
    val haptic = rememberHapticFeedback()
    val labels = options.map { label(it) }
    val style = labelStyle.copy(fontWeight = labelWeight)
    val onClick = { option: T ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelect(option)
    }

    if (!fillEqually) {
        val reveal = remember { SelectionReveal() }
        val placed = remember(options.size) { arrayOfNulls<LayoutCoordinates>(options.size) }
        val selectedIndex = options.indexOf(selected)
        val direction = LocalLayoutDirection.current
        val inset = with(LocalDensity.current) { ScrollInset.roundToPx() }
        LaunchedEffect(selectedIndex) {
            // One frame on, so the buttons have been placed with the selection this effect is for.
            withFrameNanos { }
            reveal.show(placed.getOrNull(selectedIndex), scrollState, inset, direction)
        }

        Row(
            modifier = modifier
                .onPlaced { reveal.viewport = it }
                .horizontalScroll(scrollState)
                .padding(horizontal = ScrollInset),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            options.forEachIndexed { index, option ->
                SegmentButton(
                    checked = selected == option,
                    onClick = { onClick(option) },
                    shapes = segmentShapes(index, options.lastIndex),
                    colors = colors,
                    contentPadding = contentPadding,
                    icon = icon(option),
                    label = labels[index],
                    style = style,
                    fitted = false,
                    badge = badge(option),
                    modifier = Modifier
                        .tabTag(option)
                        .onPlaced { placed[index] = it }
                )
            }
        }
        return
    }

    val maxSize = style.fontSize.takeIf { it.isSp } ?: DefaultLabelSize
    val floorSize = if (maxSize.value < MinLabelSize.value) maxSize else MinLabelSize
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // Kept across resizes, so a new width mostly asks about sizes already measured.
    val widths = remember(labels, style, measurer) { LabelWidths(labels, style, measurer) }
    val icons = options.map(icon)
    val badges = options.map(badge)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val direction = LocalLayoutDirection.current
        val fit = if (constraints.hasBoundedWidth && options.isNotEmpty()) {
            // Whole pixels, rounded the way the row, the paddings and the icon round them, so the
            // room worked out here is never more than the label is given.
            with(LocalDensity.current) {
                val gaps = ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx() * (options.size - 1)
                val start = contentPadding.calculateStartPadding(direction)
                val end = contentPadding.calculateEndPadding(direction)
                fitSegments(
                    hasIcon = icons.map { it != null },
                    hasBadge = badges.map { it != null },
                    widthAt = widths::widthAt,
                    space = (constraints.maxWidth - gaps).toFloat(),
                    padding = (start.roundToPx() + end.roundToPx()).toFloat(),
                    compactPadding = (start.coerceAtMost(CompactPadding).roundToPx() +
                        end.coerceAtMost(CompactPadding).roundToPx()).toFloat(),
                    iconSpace = (IconSize.roundToPx() + IconGap.roundToPx()).toFloat(),
                    badgeSpace = (BadgeGap.roundToPx() + WhatsNewDotSize.roundToPx()).toFloat(),
                    maxSize = maxSize.value,
                    comfortSize = ComfortLabelSize.value,
                    floorSize = floorSize.value,
                    step = LabelSizeStep.value
                )
            }
        } else {
            SegmentFit(icons = true, compact = false, fontSize = maxSize.value)
        }
        val padding = if (fit.compact) contentPadding.compact(direction) else contentPadding
        val fittedStyle = style.copy(fontSize = fit.fontSize.sp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            options.forEachIndexed { index, option ->
                SegmentButton(
                    checked = selected == option,
                    onClick = { onClick(option) },
                    shapes = segmentShapes(index, options.lastIndex),
                    colors = colors,
                    contentPadding = padding,
                    icon = if (fit.icons) icons[index] else null,
                    label = labels[index],
                    style = fittedStyle,
                    fitted = true,
                    badge = badges[index],
                    modifier = Modifier
                        .weight(fit.weights?.get(index) ?: 1f)
                        .tabTag(option)
                )
            }
        }
    }
}

@Composable
private fun SegmentButton(
    checked: Boolean,
    onClick: () -> Unit,
    shapes: ToggleButtonShapes,
    colors: ToggleButtonColors,
    contentPadding: PaddingValues,
    icon: ImageVector?,
    label: String,
    style: TextStyle,
    fitted: Boolean,
    badge: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        modifier = modifier,
        shapes = shapes,
        colors = colors,
        contentPadding = contentPadding,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(IconSize))
            Spacer(modifier = Modifier.width(IconGap))
        }
        Text(
            text = label,
            style = style,
            maxLines = 1,
            // Only a group too narrow for its labels even at the floor gets here.
            overflow = if (fitted) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = if (fitted) Modifier.weight(1f, fill = false) else Modifier
        )
        if (badge != null) {
            Spacer(modifier = Modifier.width(BadgeGap))
            badge()
        }
    }
}

@Composable
private fun segmentShapes(index: Int, lastIndex: Int): ToggleButtonShapes = when (index) {
    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

/** Each label's single-line width in pixels, measured once for every size the fit asks about. */
private class LabelWidths(
    private val labels: List<String>,
    private val style: TextStyle,
    private val measurer: TextMeasurer,
) {
    private val measured = HashMap<Pair<Int, Float>, Float>()

    fun widthAt(index: Int, size: Float): Float = measured.getOrPut(index to size) {
        measurer.measure(labels[index], style.copy(fontSize = size.sp), maxLines = 1, softWrap = false)
            .size.width.toFloat()
    }
}

/**
 * Scrolls the row just far enough to show the selected button clear of the content inset. The first
 * call jumps, so a group opens on its selection, and later ones animate. It scrolls to an absolute
 * offset because two copies of one strip share a [ScrollState], and both run this.
 */
private class SelectionReveal {
    var viewport: LayoutCoordinates? = null
    private var shown = false

    suspend fun show(button: LayoutCoordinates?, scrollState: ScrollState, inset: Int, direction: LayoutDirection) {
        val viewport = viewport?.takeIf { it.isAttached } ?: return
        val bounds = button?.takeIf { it.isAttached }?.let { viewport.localBoundingBoxOf(it, clipBounds = false) } ?: return
        val width = viewport.size.width
        val overflow = when {
            bounds.left < inset -> bounds.left - inset
            bounds.right > width - inset -> bounds.right - (width - inset)
            else -> 0f
        }
        val first = !shown
        shown = true
        if (overflow == 0f) return
        // A right-to-left row scrolls the other way, so the same physical overflow needs the opposite sign.
        val delta = if (direction == LayoutDirection.Rtl) -overflow else overflow
        val target = (scrollState.value + delta.roundToInt()).coerceIn(0, scrollState.maxValue)
        if (first) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
    }
}

private val ScrollInset = 16.dp

private fun <T> Modifier.tabTag(option: T): Modifier =
    (option as? Enum<*>)?.let { testTag("tab_${it.name}") } ?: this

private fun PaddingValues.compact(direction: LayoutDirection) = PaddingValues(
    start = calculateStartPadding(direction).coerceAtMost(CompactPadding),
    top = calculateTopPadding(),
    end = calculateEndPadding(direction).coerceAtMost(CompactPadding),
    bottom = calculateBottomPadding()
)

private val IconSize = 24.dp
private val IconGap = 8.dp
private val BadgeGap = 6.dp
private val CompactPadding = 8.dp
private val DefaultLabelSize = 14.sp
private val ComfortLabelSize = 12.sp
private val MinLabelSize = 10.sp
private val LabelSizeStep = 0.25.sp
