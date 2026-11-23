package com.anisync.android.presentation.util

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A modifier that handles click interactions with a "bouncy" scale effect and full accessibility support.
 * Uses [MaterialTheme.motionScheme] to ensure physics match the rest of the app.
 *
 * This modifier provides:
 * - Visual feedback via ripple indication that is properly clipped to the shape
 * - Semantic role for screen readers (defaults to [Role.Button])
 * - Custom click action label for accessibility services
 *
 * @param enabled Whether the click is enabled.
 * @param pressedScale The scale factor when pressed (default 0.95f).
 * @param role The semantic role for accessibility services (default [Role.Button]).
 *             Set to null if the parent composable already defines a role.
 * @param onClickLabel The accessibility label describing what happens when clicked.
 *                     This is announced by screen readers (e.g., "Open details for Attack on Titan").
 * @param clipShape Optional shape to clip the ripple effect to. If null, no clipping is applied
 *                  (useful when parent Surface already handles clipping).
 * @param onClick The callback when the item is clicked.
 */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    clipShape: Shape? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val indication = remember(clipShape) { ripple(focusRingShape = clipShape) }

    this
        .semantics(mergeDescendants = false) {
            role?.let { this.role = it }
            onClickLabel?.let { label ->
                onClick(label = label, action = null)
            }
        }
        .then(PressScaleElement(interactionSource, pressedScale))
        .then(if (clipShape != null) Modifier.clip(clipShape) else Modifier)
        .clickable(
            interactionSource = interactionSource,
            // Keyboard focus draws a ring inside the item's own shape, not a flat highlight.
            indication = indication,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * A modifier that handles click and long-click interactions with a "bouncy" scale effect
 * and full accessibility support.
 * Uses [MaterialTheme.motionScheme] to ensure physics match the rest of the app.
 *
 * This modifier provides:
 * - Visual feedback via ripple indication that is properly clipped to the shape
 * - Semantic role for screen readers (defaults to [Role.Button])
 * - Custom click and long-click action labels for accessibility services
 *
 * @param enabled Whether the click is enabled.
 * @param pressedScale The scale factor when pressed (default 0.95f).
 * @param role The semantic role for accessibility services (default [Role.Button]).
 *             Set to null if the parent composable already defines a role.
 * @param onClickLabel The accessibility label describing what happens when clicked.
 * @param onLongClickLabel The accessibility label describing what happens when long-clicked.
 * @param clipShape Optional shape to clip the ripple effect to. If null, no clipping is applied
 *                  (useful when parent Surface already handles clipping).
 * @param onClick The callback when the item is clicked.
 * @param onLongClick The callback when the item is long-clicked.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bouncyCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    clipShape: Shape? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = rememberHapticFeedback()
    val indication = remember(clipShape) { ripple(focusRingShape = clipShape) }

    this
        .semantics(mergeDescendants = false) {
            role?.let { this.role = it }
            onClickLabel?.let { label ->
                onClick(label = label, action = null)
            }
            if (onLongClick != null && onLongClickLabel != null) {
                onLongClick(label = onLongClickLabel, action = null)
            }
        }
        .then(PressScaleElement(interactionSource, pressedScale))
        .then(if (clipShape != null) Modifier.clip(clipShape) else Modifier)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = indication,
            enabled = enabled,
            // Disable system long-press haptic — we fire our own through
            // AppHapticFeedback so it respects the app's haptic toggle and
            // works on devices where View.performHapticFeedback fails.
            hapticFeedbackEnabled = false,
            onClick = onClick,
            onLongClick = if (onLongClick != null) {
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            } else null
        )
}

/**
 * Scales its content to [pressedScale] while [interactionSource] reports a press, on the theme's
 * default spatial spring. The scale lives in the layer, so a press neither recomposes nor relayouts.
 */
private data class PressScaleElement(
    private val interactionSource: InteractionSource,
    private val pressedScale: Float,
) : ModifierNodeElement<PressScaleNode>() {
    override fun create() = PressScaleNode(interactionSource, pressedScale)

    override fun update(node: PressScaleNode) = node.update(interactionSource, pressedScale)

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["pressedScale"] = pressedScale
    }
}

private class PressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float,
) : Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
    private var scale by mutableFloatStateOf(1f)
    private var velocity = 0f
    private var pressCount = 0
    private var collectJob: Job? = null
    private var animationJob: Job? = null

    override fun onAttach() = collectPresses()

    // A press can be cut off by a detach, and a lazy list may reattach this node to another item.
    override fun onDetach() = rest()

    fun update(source: InteractionSource, scaleWhilePressed: Float) {
        pressedScale = scaleWhilePressed
        if (source != interactionSource) {
            interactionSource = source
            collectJob?.cancel()
            animationJob?.cancel()
            rest()
            if (isAttached) collectPresses()
        }
    }

    private fun rest() {
        pressCount = 0
        scale = 1f
        velocity = 0f
    }

    private fun collectPresses() {
        collectJob = coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressCount++
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        pressCount = (pressCount - 1).coerceAtLeast(0)
                    else -> return@collect
                }
                animateTo(if (pressCount > 0) pressedScale else 1f)
            }
        }
    }

    private fun animateTo(target: Float) {
        val spec = currentValueOf(MaterialTheme.LocalMaterialTheme).motionScheme
            .defaultSpatialSpec<Float>()
        animationJob?.cancel()
        animationJob = coroutineScope.launch {
            animate(scale, target, velocity, spec) { value, speed ->
                scale = value
                velocity = speed
            }
            velocity = 0f
        }
    }

    // One block for the node's life, so a relayout does not hand the layer a new one to run.
    private val layerBlock: GraphicsLayerScope.() -> Unit = {
        scaleX = scale
        scaleY = scale
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0, layerBlock = layerBlock)
        }
    }
}
