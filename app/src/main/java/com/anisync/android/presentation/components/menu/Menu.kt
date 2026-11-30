package com.anisync.android.presentation.components.menu

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopupPositionProvider
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.anisync.android.presentation.components.rememberSyncedTextFieldState
import com.anisync.android.ui.theme.ProvideDisplaySize
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Material 3 Expressive dropdown menu, drawn by [MenuPopup] and [MenuSurface] with Material's
 * `DropdownMenuGroup` and `DropdownMenuItem`, so items get segmented shapes, group container
 * colors, partial-width dividers and refined motion.
 *
 * Author content with the [MenuScope] DSL: [MenuScope.item],
 * [MenuScope.divider], [MenuScope.gap]. `gap()` splits subsequent items
 * into a new visual group with 8dp of empty space between groups.
 *
 * Destructive items use the error color triplet on text + icon; selected items
 * pick up the secondaryContainer highlight from the standard expressive tokens.
 */
@Composable
fun Menu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable MenuScope.() -> Unit
) {
    val scope = MenuScopeImpl()
    scope.content()
    val groups = scope.groups()
    if (groups.isEmpty()) return

    MenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
            MenuAnchorPosition.Below,
            offset
        )
    ) {
        ProvideDisplaySize { MenuGroups(groups, scope.scrollingGroup()) }
    }
}

/**
 * Material's `DropdownMenuPopup`, drawn in the app's window by [MenuHost] where there is one, so it
 * starts to grow on its first frame. In a dialog or a sheet it keeps a popup window and opens once
 * that window is on screen: adding the window and drawing it the first time take longer than the
 * whole expand on a slow phone, so Material's own menu arrived with its expand already spent.
 */
@Composable
private fun MenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    positionProvider: DropdownMenuPopupPositionProvider,
    content: @Composable ColumnScope.() -> Unit
) {
    val expandedState = remember { MutableTransitionState(false) }
    if (!expanded) expandedState.targetState = false
    if (!expanded && !expandedState.currentState && !expandedState.targetState) return

    val host = LocalMenuHost.current?.takeIf { it.view === LocalView.current }
    if (host != null) {
        if (expanded) expandedState.targetState = true
        InWindowMenu(host, onDismissRequest, positionProvider) {
            MenuSurface(expandedState, modifier, positionProvider, content)
        }
        return
    }

    Popup(
        onDismissRequest = onDismissRequest,
        popupPositionProvider = positionProvider,
        properties = MenuDefaults.DefaultMenuProperties
    ) {
        if (expanded) {
            val view = LocalView.current
            LaunchedEffect(Unit) {
                view.awaitWindowFocus()
                expandedState.targetState = true
            }
        }
        MenuSurface(expandedState, modifier, positionProvider, content)
    }
}

@Composable
private fun MenuSurface(
    expandedState: MutableTransitionState<Boolean>,
    modifier: Modifier,
    positionProvider: DropdownMenuPopupPositionProvider,
    content: @Composable ColumnScope.() -> Unit
) {
    val transition = rememberTransition(expandedState, label = "DropDownMenu")
    val scaleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val alphaSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val scale by transition.animateFloat(transitionSpec = { scaleSpec }) { open ->
        if (open) 1f else ClosedScale
    }
    val alpha by transition.animateFloat(transitionSpec = { alphaSpec }) { open ->
        if (open) 1f else 0f
    }
    Column(
        modifier = modifier
            .width(IntrinsicSize.Max)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = positionProvider.transformOrigin
            },
        content = content
    )
}

/** A focusable popup takes focus once it is shown. The wait is capped for one that never does. */
private suspend fun View.awaitWindowFocus() {
    if (hasWindowFocus()) return
    var listener: ViewTreeObserver.OnWindowFocusChangeListener? = null
    try {
        withTimeoutOrNull(WindowFocusTimeoutMillis) {
            suspendCancellableCoroutine { continuation ->
                listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                    if (focused && continuation.isActive) continuation.resume(Unit)
                }
                viewTreeObserver.addOnWindowFocusChangeListener(listener)
            }
        }
    } finally {
        listener?.let { viewTreeObserver.removeOnWindowFocusChangeListener(it) }
    }
}

// Material's closed scale, which it keeps internal.
private const val ClosedScale = 0.8f
private const val WindowFocusTimeoutMillis = 250L

/**
 * Text-field-anchored variant of [Menu]. Selecting an option flips the
 * anchor's text. Items are authored via the same [MenuScope] DSL.
 *
 * Form-field menus skip [DropdownMenuGroup] segmentation since the text-field
 * anchor implies a single grouped surface; gaps render as empty padding rather
 * than separate Surface groups.
 */
@Composable
fun MenuField(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    selectedLabel: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    fieldSupportingText: String? = null,
    enabled: Boolean = true,
    content: @Composable MenuScope.() -> Unit
) {
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) onExpandedChange(it) },
        modifier = modifier
    ) {
        OutlinedTextField(
            state = rememberSyncedTextFieldState(selectedLabel, onValueChange = {}),
            readOnly = true,
            enabled = enabled,
            label = label?.let { text -> { Text(text) } },
            supportingText = fieldSupportingText?.let { supporting ->
                {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
        )

        val scope = MenuScopeImpl()
        scope.content()
        val groups = scope.groups()
        if (groups.isEmpty()) return@ExposedDropdownMenuBox

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            ProvideDisplaySize {
                // ExposedDropdownMenu owns its surface, so flatten groups into one
                // column and use spacers between groups instead of nested Surfaces.
                val groupCount = groups.size
                groups.forEachIndexed { gIndex, group ->
                    val itemCount = group.count { it is MenuEntry.Item }
                    var itemIndex = 0
                    group.forEach { entry ->
                        when (entry) {
                            is MenuEntry.Item -> {
                                MenuItemRow(entry, itemIndex, itemCount)
                                itemIndex++
                            }
                            MenuEntry.Divider -> HorizontalDivider(
                                modifier = Modifier.padding(MenuDefaults.HorizontalDividerPadding)
                            )
                        }
                    }
                    if (gIndex < groupCount - 1) Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.MenuGroups(groups: List<List<MenuEntry>>, scrolling: ScrollingGroup?) {
    val groupCount = groups.size
    groups.forEachIndexed { gIndex, group ->
        val shapes = MenuDefaults.groupShape(gIndex, groupCount)
        if (scrolling != null && group === scrolling.entries) {
            // The scroll sits inside the group's own surface, as in Material's scrolling menu. Around
            // the surfaces it would clip their shadows flat at its top and bottom edges.
            Box(Modifier.weight(1f, fill = false)) {
                DropdownMenuGroup(shapes = shapes, containerColor = MenuDefaults.groupStandardContainerColor) {
                    ScrollingRows(scrolling.maxVisibleItems) { MenuRows(group) }
                }
            }
        } else {
            DropdownMenuGroup(shapes = shapes, containerColor = MenuDefaults.groupStandardContainerColor) {
                MenuRows(group)
            }
        }
        if (gIndex < groupCount - 1) Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MenuRows(group: List<MenuEntry>) {
    val itemCount = group.count { it is MenuEntry.Item }
    var itemIndex = 0
    group.forEach { entry ->
        when (entry) {
            is MenuEntry.Item -> {
                MenuItemRow(entry, itemIndex, itemCount)
                itemIndex++
            }
            MenuEntry.Divider -> HorizontalDivider(
                modifier = Modifier.padding(MenuDefaults.HorizontalDividerPadding)
            )
        }
    }
}

/**
 * Rows that show at most [maxVisible] at a time and scroll the rest. A sliver of the next row peeks
 * out under them, an edge with rows behind it fades out and a thin bar marks the position, so a list
 * cut short reads as one that scrolls.
 */
@Composable
private fun ScrollingRows(maxVisible: Int, rows: @Composable () -> Unit) {
    val scrollState = rememberScrollState()
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val measurePolicy = remember(maxVisible) { firstRowsMeasurePolicy(maxVisible) }
    Layout(
        content = rows,
        modifier = Modifier
            .scrollHints(scrollState, barColor)
            // The viewport takes the intrinsic height, which only counts the first rows and the peek.
            .height(IntrinsicSize.Max)
            .verticalScroll(scrollState),
        measurePolicy = measurePolicy
    )
}

/**
 * Stacks every row, but reports the height of the first [count], and of a sliver of the next one, as
 * its intrinsic height.
 */
private fun firstRowsMeasurePolicy(count: Int) = object : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val width = (placeables.maxOfOrNull { it.width } ?: 0)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        return layout(width, placeables.sumOf { it.height }) {
            var y = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(0, y)
                y += placeable.height
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        firstRowsHeight(measurables, count) { it.minIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        firstRowsHeight(measurables, count) { it.maxIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        measurables.maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        measurables.maxOfOrNull { it.maxIntrinsicWidth(height) } ?: 0
}

private fun IntrinsicMeasureScope.firstRowsHeight(
    measurables: List<IntrinsicMeasurable>,
    count: Int,
    height: (IntrinsicMeasurable) -> Int,
): Int {
    val shown = measurables.take(count).sumOf(height)
    val next = measurables.getOrNull(count) ?: return shown
    return shown + minOf(NextRowPeek.roundToPx(), height(next))
}

/** Offscreen so the fade masks the rows alone, not the group surface behind them. */
private fun Modifier.scrollHints(state: ScrollState, barColor: Color): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (state.maxValue == 0) return@drawWithContent
        val fade = ScrollFadeLength.toPx()
        if (state.canScrollBackward) {
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstIn
            )
        }
        if (state.canScrollForward) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Black, Color.Transparent),
                    startY = size.height - fade,
                    endY = size.height
                ),
                topLeft = Offset(0f, size.height - fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstIn
            )
        }
        val inset = ScrollBarInset.toPx()
        val barWidth = ScrollBarWidth.toPx()
        val track = size.height - inset * 2
        val thumb = (track * size.height / (size.height + state.maxValue))
            .coerceIn(minOf(ScrollBarMinLength.toPx(), track), track)
        val x = if (layoutDirection == LayoutDirection.Ltr) size.width - inset - barWidth else inset
        drawRoundRect(
            color = barColor,
            topLeft = Offset(x, inset + (track - thumb) * state.value / state.maxValue),
            size = Size(barWidth, thumb),
            cornerRadius = CornerRadius(barWidth / 2)
        )
    }

private val ScrollFadeLength = 16.dp

// Taller than the fade, so the top of the next row's text shows before it fades out.
private val NextRowPeek = 28.dp

private val ScrollBarWidth = 4.dp
private val ScrollBarInset = 4.dp
private val ScrollBarMinLength = 24.dp

@Composable
private fun MenuItemRow(entry: MenuEntry.Item, index: Int, count: Int) {
    val errorColor = MaterialTheme.colorScheme.error
    val colors = if (entry.destructive) {
        MenuDefaults.selectableItemColors(
            textColor = errorColor,
            leadingIconColor = errorColor,
            trailingContentColor = errorColor
        )
    } else {
        MenuDefaults.selectableItemColors(
            selectedContainerColor = entry.selectedContainerColor,
            selectedTextColor = entry.selectedContentColor,
            selectedLeadingIconColor = entry.selectedContentColor,
            selectedTrailingContentColor = entry.selectedContentColor
        )
    }
    val labelStyle = MaterialTheme.typography.labelMedium
    val textModifier = if (entry.trailing == null && entry.trailingLabel != null) {
        Modifier.leaveRoom(trailingLabelRoom(entry.trailingLabel, labelStyle))
    } else {
        Modifier
    }
    SelectableDropdownMenuItem(
        selected = entry.selected,
        onClick = entry.onClick,
        text = {
            Text(entry.text, modifier = textModifier, maxLines = entry.maxLines, overflow = TextOverflow.Ellipsis)
        },
        shapes = MenuDefaults.itemShape(index, count),
        leadingIcon = entry.leading ?: entry.leadingIcon?.let { icon ->
            { Icon(imageVector = icon, contentDescription = null) }
        },
        trailingContent = entry.trailing ?: entry.trailingLabel?.let { trailing ->
            {
                Text(
                    text = trailing,
                    style = labelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false
                )
            }
        },
        enabled = entry.enabled,
        colors = colors,
        supportingText = entry.supportingText?.let { supporting ->
            {
                Text(supporting, modifier = textModifier, maxLines = entry.maxLines, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}

// Material's item measures its text before the trailing slot and lets the text fill the row, so a long
// supporting line left a trailing label one letter wide. The text gives up the label and the gap before it.
@Composable
private fun trailingLabelRoom(label: String, style: TextStyle): Int {
    val labelWidth = rememberTextMeasurer().measure(label, style).size.width
    val gap = MenuDefaults.DropdownMenuItemHorizontalArrangement.spacing
    return labelWidth + with(LocalDensity.current) { gap.roundToPx() }
}

private fun Modifier.leaveRoom(room: Int): Modifier = layout { measurable, constraints ->
    val maxWidth = if (constraints.hasBoundedWidth) {
        (constraints.maxWidth - room).coerceAtLeast(constraints.minWidth)
    } else {
        constraints.maxWidth
    }
    val placeable = measurable.measure(constraints.copy(maxWidth = maxWidth))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

interface MenuScope {
    fun item(
        text: String,
        onClick: () -> Unit,
        leadingIcon: ImageVector? = null,
        trailingLabel: String? = null,
        supportingText: String? = null,
        destructive: Boolean = false,
        enabled: Boolean = true,
        selected: Boolean = false,
        maxLines: Int = Int.MAX_VALUE,
        /** Drawn in place of [leadingIcon], for a leading image such as an avatar. */
        leading: (@Composable () -> Unit)? = null,
        /** Drawn in place of [trailingLabel], for a trailing mark such as a check. */
        trailing: (@Composable () -> Unit)? = null,
        /** The selected highlight, for an item whose choice carries its own colour pair. */
        selectedContainerColor: Color = Color.Unspecified,
        selectedContentColor: Color = Color.Unspecified
    )

    fun divider()

    /** Splits subsequent items into a new visual group separated by 8dp of empty space. */
    fun gap()

    /**
     * Lets the current group scroll inside its own surface. It shows at most [maxVisibleItems] rows and
     * a sliver of the next, and fewer when the menu has less room, while the other groups stay in view.
     * One group per menu.
     */
    fun scrollable(maxVisibleItems: Int = Int.MAX_VALUE)
}

private sealed interface MenuEntry {
    data class Item(
        val text: String,
        val onClick: () -> Unit,
        val leadingIcon: ImageVector?,
        val trailingLabel: String?,
        val supportingText: String?,
        val destructive: Boolean,
        val enabled: Boolean,
        val selected: Boolean,
        val maxLines: Int,
        val leading: (@Composable () -> Unit)?,
        val trailing: (@Composable () -> Unit)?,
        val selectedContainerColor: Color,
        val selectedContentColor: Color
    ) : MenuEntry

    data object Divider : MenuEntry
}

private class ScrollingGroup(val entries: List<MenuEntry>, val maxVisibleItems: Int)

private class MenuScopeImpl : MenuScope {
    private val groups = mutableListOf(mutableListOf<MenuEntry>())
    private var scrolling: ScrollingGroup? = null

    override fun item(
        text: String,
        onClick: () -> Unit,
        leadingIcon: ImageVector?,
        trailingLabel: String?,
        supportingText: String?,
        destructive: Boolean,
        enabled: Boolean,
        selected: Boolean,
        maxLines: Int,
        leading: (@Composable () -> Unit)?,
        trailing: (@Composable () -> Unit)?,
        selectedContainerColor: Color,
        selectedContentColor: Color
    ) {
        groups.last().add(
            MenuEntry.Item(
                text = text,
                onClick = onClick,
                leadingIcon = leadingIcon,
                trailingLabel = trailingLabel,
                supportingText = supportingText,
                destructive = destructive,
                enabled = enabled,
                selected = selected,
                maxLines = maxLines,
                leading = leading,
                trailing = trailing,
                selectedContainerColor = selectedContainerColor,
                selectedContentColor = selectedContentColor
            )
        )
    }

    override fun divider() {
        groups.last().add(MenuEntry.Divider)
    }

    override fun gap() {
        if (groups.last().isNotEmpty()) {
            groups.add(mutableListOf())
        }
    }

    override fun scrollable(maxVisibleItems: Int) {
        scrolling = ScrollingGroup(groups.last(), maxVisibleItems)
    }

    fun groups(): List<List<MenuEntry>> = groups.filter { it.isNotEmpty() }

    fun scrollingGroup(): ScrollingGroup? = scrolling?.takeIf { it.entries.isNotEmpty() }
}
