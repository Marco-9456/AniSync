package com.anisync.android.presentation.components.menu

import android.content.Context
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.popup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.PopupPositionProvider

/**
 * Draws menus inside the app's own window instead of a popup window of their own.
 *
 * A popup window costs a window manager round trip to add it, another to lay it out and a first
 * draw into a new surface, about 75 ms on a slow phone before the menu's first frame. Here a menu
 * is one more layer of the same frame. It behaves as the popup did: a touch outside closes it and
 * goes no further, back closes it, a keyboard or a screen reader moves into it, and the page under
 * it is hidden from the screen reader while it is open. Menus in a dialog or a sheet live in another
 * window and keep their popup.
 */
@Stable
class MenuHost internal constructor(internal val view: View) {
    internal val layers = mutableStateListOf<MenuLayer>()
    internal var coordinates: LayoutCoordinates? = null

    /** The page's focus, saved when a menu takes it so it can go back to the menu's button. */
    internal val pageFocus = FocusRequester()
    internal var restoresFocus = false
}

internal class MenuLayer(positionProvider: PopupPositionProvider, locals: CompositionLocalContext) {
    var positionProvider by mutableStateOf(positionProvider)
    var locals by mutableStateOf(locals)
    var onDismissRequest: () -> Unit by mutableStateOf({})
    var content: @Composable () -> Unit by mutableStateOf({})
    var anchor: LayoutCoordinates? by mutableStateOf(null)
    var anchorMoved by mutableIntStateOf(0)
}

internal val LocalMenuHost = staticCompositionLocalOf<MenuHost?> { null }

@Composable
fun MenuHost(content: @Composable () -> Unit) {
    val view = LocalView.current
    val host = remember(view) { MenuHost(view) }
    val open = host.layers.isNotEmpty()
    LaunchedEffect(open) {
        if (!open && host.restoresFocus) {
            host.restoresFocus = false
            host.pageFocus.restoreFocusedChild()
        }
    }
    Box(Modifier.fillMaxSize().onPlaced { host.coordinates = it }) {
        Box(
            Modifier
                .fillMaxSize()
                .semantics { if (open) hideFromAccessibility() }
                // A keyboard cannot move from the menu back into the page under it.
                .focusRequester(host.pageFocus)
                .focusProperties { onEnter = { if (open) cancelFocusChange() } }
                .focusGroup()
        ) {
            CompositionLocalProvider(LocalMenuHost provides host, content = content)
        }
        host.layers.forEach { layer -> key(layer) { MenuLayerContent(host, layer) } }
    }
}

@Composable
private fun MenuLayerContent(host: MenuHost, layer: MenuLayer) {
    BackHandler { layer.onDismissRequest() }
    val focusRequester = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (inputMode.inputMode == InputMode.Keyboard || context.isTouchExploring()) {
            if (host.pageFocus.saveFocusedChild()) host.restoresFocus = true
            focusRequester.requestFocus()
        }
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.systemBars.union(WindowInsets.ime).union(WindowInsets.displayCutout)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(layer) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    layer.onDismissRequest()
                }
            }
    )
    Layout(
        content = {
            CompositionLocalProvider(layer.locals) {
                Box(
                    Modifier
                        .semantics {
                            popup()
                            isTraversalGroup = true
                        }
                        .focusRequester(focusRequester)
                        .focusProperties { onExit = { cancelFocusChange() } }
                        .focusGroup()
                        .onKeyEvent { event ->
                            if (event.key == Key.Escape && event.type == KeyEventType.KeyUp) {
                                layer.onDismissRequest()
                                true
                            } else {
                                false
                            }
                        }
                ) { layer.content() }
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(
            Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        )
        val hostCoordinates = host.coordinates
        layout(constraints.maxWidth, constraints.maxHeight) {
            // Read while placing, so an anchor that moves places the menu again without measuring it.
            layer.anchorMoved
            val anchor = layer.anchor?.takeIf { it.isAttached }
            if (hostCoordinates == null || anchor == null || !hostCoordinates.isAttached) return@layout
            val anchorBounds: IntRect = hostCoordinates.localBoundingBoxOf(anchor, clipBounds = false).roundToIntRect()
            // The popup was given the window's visible frame: the window less its bars and keyboard.
            val visible = IntSize(
                constraints.maxWidth - insets.getLeft(density, layoutDirection) - insets.getRight(density, layoutDirection),
                constraints.maxHeight - insets.getTop(density) - insets.getBottom(density)
            )
            val position: IntOffset = layer.positionProvider.calculatePosition(
                anchorBounds = anchorBounds,
                windowSize = visible,
                layoutDirection = layoutDirection,
                popupContentSize = IntSize(placeable.width, placeable.height)
            )
            placeable.place(position)
        }
    }
}

private fun Context.isTouchExploring(): Boolean =
    (getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true

/** Hands a menu to [host] and keeps its anchor's bounds current while it is shown. */
@Composable
internal fun InWindowMenu(
    host: MenuHost,
    onDismissRequest: () -> Unit,
    positionProvider: PopupPositionProvider,
    content: @Composable () -> Unit,
) {
    val locals = currentCompositionLocalContext
    val layer = remember(host) { MenuLayer(positionProvider, locals) }
    SideEffect {
        layer.onDismissRequest = onDismissRequest
        layer.content = content
        layer.positionProvider = positionProvider
        layer.locals = locals
    }
    DisposableEffect(host, layer) {
        host.layers.add(layer)
        onDispose { host.layers.remove(layer) }
    }
    Layout(
        content = {},
        modifier = Modifier.onGloballyPositioned {
            layer.anchor = it.parentLayoutCoordinates
            layer.anchorMoved++
        }
    ) { _, _ -> layout(0, 0) {} }
}
