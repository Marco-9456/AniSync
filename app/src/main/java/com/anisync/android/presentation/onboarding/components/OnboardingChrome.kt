package com.anisync.android.presentation.onboarding.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.EaseOutQuart
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.anisync.android.R
import com.anisync.android.presentation.components.verticalScrollFades
import com.anisync.android.presentation.onboarding.OnboardingStep
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalAdaptiveInfo

/**
 * Shared furniture for the first-run steps: the header the numbered steps share, the type scale,
 * the scalloped icon plate, and the one full-width action at the bottom of every screen.
 */

/** Side margin every onboarding screen sits on. */
val OnboardingMargin = 20.dp

/**
 * Largest a step's content column is allowed to get. Past this the flow stops reading as a focused
 * task and turns into a banner of stretched text, which is exactly what a phone-only layout does to
 * a tablet.
 */
val OnboardingColumnMaxWidth = 520.dp

/** Widest a numbered step runs in its single column layout, its header included. */
val OnboardingStepMaxWidth = 840.dp

/** Room the numbered steps leave above their content for [OnboardingTopBar], below the status bar. */
val OnboardingTopBarHeight = 64.dp

/** Wide enough to put a step's artwork beside its content instead of above it. */
@Composable
fun isWideOnboarding(): Boolean = LocalAdaptiveInfo.current.isExpandedOrWider

/**
 * Pane split used by every wide step: context and the primary action on the left, the step's own
 * controls on the right. Keeping one ratio across the flow means the headline and the Continue
 * button never move between steps.
 */
const val OnboardingContextPaneWeight = 0.42f
const val OnboardingContentPaneWeight = 0.58f

/** Outer inset and gutter for the wide two-pane steps. */
val OnboardingWidePadding = 40.dp
val OnboardingPaneGap = 32.dp

/**
 * A column that centres its content in the available height while it fits, and scrolls once it does
 * not. Top-aligning instead would strand a short step against the top of a tablet with a screen's
 * worth of empty space under it.
 */
@Composable
fun OnboardingCentredScroll(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val minHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollFades(scrollState, OnboardingScrollFade)
                .verticalScroll(scrollState)
                .heightIn(min = minHeight),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = horizontalAlignment,
            content = content
        )
    }
}

/**
 * The left pane of a wide step: [content] with [action] under it, centred together while they fit.
 * In a window too short for both, like a phone held sideways, [content] scrolls and [action] stays
 * in view beneath it.
 */
@Composable
fun OnboardingContextPane(
    action: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = horizontalAlignment
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScrollFades(scrollState, OnboardingScrollFade)
                .verticalScroll(scrollState),
            horizontalAlignment = horizontalAlignment,
            content = content
        )
        action()
    }
}

/** How far a step fades out toward an edge it can still scroll past. */
val OnboardingScrollFade = 24.dp

/** Horizontal page inset for the current width. */
@Composable
fun onboardingMargin(): Dp =
    if (LocalAdaptiveInfo.current.isCompact) OnboardingMargin else 32.dp

/**
 * Caps and centres a column so nothing stretches across a wide window. A no-op on compact, where the
 * step already fills a phone exactly as designed.
 */
@Composable
fun Modifier.onboardingColumn(max: Dp = OnboardingColumnMaxWidth): Modifier {
    val adaptive = LocalAdaptiveInfo.current
    if (adaptive.isCompact) return this
    // Never wider than the app's own reading cap for this width class, so a step that asks for a
    // two-pane width still collapses sensibly on a tablet in portrait.
    val cap = adaptive.contentMaxWidth
    val limit = if (cap == Dp.Unspecified) max else minOf(max, cap)
    return this
        .fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = limit)
}

/**
 * Status hues the flow uses for the permission plates and the completion emblem. They are semantic
 * (this is on, this is off, this is waiting) rather than themed, so they stay legible against every
 * accent the user can pick on the personalise step.
 */
object OnboardingAccents {
    val Green = Color(0xFF57C77F)
    val Amber = Color(0xFFE0B23C)
    val Blue = Color(0xFF5C9DF5)
    val Red = Color(0xFFE2685C)
}

/**
 * What a step needs to move with the flow: the shared transition its action travels through, its
 * own place in the step change, and whether it arrives the way forward steps do, from the end.
 */
@Stable
class OnboardingMotion(
    val shared: SharedTransitionScope,
    val step: AnimatedVisibilityScope,
    val forward: Boolean
)

val LocalOnboardingMotion = staticCompositionLocalOf<OnboardingMotion?> { null }

/**
 * Lets a step's sections trail one another in along the step's own slide. Each later section starts
 * a little further out on the same spring, so the block lands as a sweep rather than a slab, and
 * there is no delay for a predictive back to scrub through. Leaving, the sections go with the step.
 */
@Composable
fun Modifier.onboardingCascade(index: Int): Modifier {
    val motion = LocalOnboardingMotion.current ?: return this
    val spec = AppMotion.rememberOffsetSpatialSpec()
    val distance = with(LocalDensity.current) { (CascadeStep * index).coerceAtMost(CascadeMax).roundToPx() }
    // Forward steps arrive from the end of the reading direction, which is the left in RTL.
    val sign = if (motion.forward == (LocalLayoutDirection.current == LayoutDirection.Ltr)) 1 else -1
    return with(motion.step) {
        this@onboardingCascade.animateEnterExit(
            enter = slideInHorizontally(spec) { sign * distance },
            exit = ExitTransition.None
        )
    }
}

private val CascadeStep = 12.dp
private val CascadeMax = 60.dp

/**
 * The header of the numbered steps. It is drawn above the steps rather than inside them, so a step
 * change slides the content under a header that stays put while its progress fills and its count
 * rolls over. Driven by the step transition itself, so a predictive back drags it too.
 */
@Composable
fun OnboardingTopBar(
    state: SeekableTransitionState<OnboardingStep>,
    transition: Transition<OnboardingStep>,
    total: Int,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(OnboardingTopBarHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Same control the settings screens use: a default-size IconButton so the touch target and
        // the glyph match the rest of the app rather than shrinking for the header.
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.navigate_back),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.width(4.dp))

        // Read from the seek state while drawing rather than animated on the transition: an animation
        // added mid-step keeps its start value, and the transition re-seeks to zero once it settles.
        StepSegments(total = total, progress = { state.headerProgress(total) })

        Spacer(modifier = Modifier.width(12.dp))

        transition.AnimatedContent(
            transitionSpec = {
                val rise = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (slideInVertically { rise * it } + fadeIn()) togetherWith
                    (slideOutVertically { -rise * it } + fadeOut()) using SizeTransform(clip = false)
            },
            contentKey = { it.headerNumber(total) },
            modifier = Modifier.weight(1f)
        ) { step ->
            Text(
                text = stringResource(R.string.onboarding_step_of, step.headerNumber(total), total),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        TextButton(onClick = onSkip, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(
                text = stringResource(R.string.onboarding_skip),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

/**
 * One pill per numbered step, filled up to [progress]. Drawn rather than laid out, so the fill can
 * follow its spring every frame without composing anything.
 */
@Composable
private fun StepSegments(total: Int, progress: () -> Float) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val fill = MaterialTheme.colorScheme.primary
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = Modifier
            .width(SegmentWidth * total + SegmentGap * (total - 1))
            .height(SegmentHeight)
            .drawBehind {
                val width = SegmentWidth.toPx()
                val gap = SegmentGap.toPx()
                val radius = CornerRadius(size.height / 2f)
                val value = progress()
                repeat(total) { index ->
                    val start = if (rtl) size.width - (index + 1) * width - index * gap else index * (width + gap)
                    drawRoundRect(track, Offset(start, 0f), Size(width, size.height), radius)
                    val filled = (value - index).coerceIn(0f, 1f) * width
                    if (filled > 0f) {
                        val left = if (rtl) start + width - filled else start
                        drawRoundRect(fill, Offset(left, 0f), Size(filled, size.height), radius)
                    }
                }
            }
    )
}

private val SegmentWidth = 34.dp
private val SegmentGap = 6.dp
private val SegmentHeight = 4.dp

/**
 * How far the pills are filled right now. The seek fraction runs linearly over the slowest spring's
 * whole tail, so it is eased to keep pace with the content it accompanies.
 */
private fun SeekableTransitionState<OnboardingStep>.headerProgress(total: Int): Float {
    val from = currentState.headerProgress(total)
    val to = targetState.headerProgress(total)
    return if (from == to) to else lerp(from, to, EaseOutQuart.transform(fraction))
}

/** How far the header's pills are filled at [this] step. Past the last step they stay full. */
private fun OnboardingStep.headerProgress(total: Int): Float = when {
    numberedIndex > 0 -> numberedIndex.toFloat()
    this == OnboardingStep.DONE -> total.toFloat()
    else -> 0f
}

/** The count the header reads at [this] step, held at its ends while the header comes and goes. */
private fun OnboardingStep.headerNumber(total: Int): Int = when {
    numberedIndex > 0 -> numberedIndex
    this == OnboardingStep.DONE -> total
    else -> 1
}

@Composable
fun OnboardingHeadline(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 40.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

@Composable
fun OnboardingBody(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

/** The small uppercase label above a group of choices. */
@Composable
fun OnboardingSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

/** The muted aside that sits directly above the action button. */
@Composable
fun OnboardingNote(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The one action of every screen. Each step draws its own, and they all share one key, so a step
 * change carries the button from where the old step had it to where the new one wants it while its
 * label cross-fades. Where both steps keep it docked at the bottom it simply stays.
 */
@Composable
fun OnboardingPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null
) {
    val motion = LocalOnboardingMotion.current
    val shared = if (motion == null) {
        Modifier
    } else {
        with(motion.shared) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(PrimaryActionKey),
                animatedVisibilityScope = motion.step,
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds
            )
        }
    }
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(PrimaryButtonHeight),
        modifier = modifier
            .then(shared)
            .fillMaxWidth()
            .height(PrimaryButtonHeight)
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

private const val PrimaryActionKey = "OnboardingPrimaryAction"
private val PrimaryButtonHeight = 56.dp

/**
 * The scalloped plate the flow puts behind every icon. Same construction the Settings rows use: a
 * tinted shape at low opacity with the glyph at full strength over it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconBlob(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(MaterialShapes.Cookie12Sided.toShape())
                .background(tint.copy(alpha = 0.22f))
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
