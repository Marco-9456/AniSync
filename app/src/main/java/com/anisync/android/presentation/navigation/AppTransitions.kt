package com.anisync.android.presentation.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDeepLink
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.settlingAt

/**
 * The moves every destination shares, on springs from the theme's motion scheme. Tabs slide a fifth
 * of the width in tab order, a push slides the new page in over the old one and a pop is its exact
 * reverse. The page underneath darkens under a scrim instead of fading, because a page drawn at
 * partial alpha is rendered offscreen on every frame.
 */
@Stable
class AppTransitions(
    scheme: MotionScheme,
    /** The entry on top of the back stack, read when a page is touched. */
    private val currentEntryId: () -> String? = { null },
) {
    private val page: FiniteAnimationSpec<IntOffset> =
        scheme.slowSpatialSpec<IntOffset>().settlingAt(IntOffset.VisibilityThreshold)
    private val tabSlide: FiniteAnimationSpec<IntOffset> =
        scheme.fastSpatialSpec<IntOffset>().settlingAt(IntOffset.VisibilityThreshold)
    private val tabFade: FiniteAnimationSpec<Float> = scheme.fastEffectsSpec()
    internal val scrim: FiniteAnimationSpec<Float> = scheme.slowSpatialSpec()

    /** The entry that sits under the move in progress. Read while drawing, so a plain field. */
    internal var underneath: String? = null

    /** Every move starts here: it names the page underneath and lets cover flights run again. */
    private fun begin(underneath: String?) {
        this.underneath = underneath
        CoverFlights.landed = false
    }

    /** Whether the back stack has moved past [entryId], so its page is on its way out or covered. */
    internal fun isPassed(entryId: String): Boolean = currentEntryId()?.let { it != entryId } ?: false

    fun AnimatedContentTransitionScope<NavBackStackEntry>.push(): EnterTransition {
        begin(initialState.id)
        return slideIntoContainer(SlideDirection.Start, page) { it }
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.cover(): ExitTransition {
        begin(initialState.id)
        return slideOutOfContainer(SlideDirection.Start, page) { it / Parallax }
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.uncover(): EnterTransition {
        begin(targetState.id)
        return slideIntoContainer(SlideDirection.End, page) { it / Parallax }
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.pop(): ExitTransition {
        begin(targetState.id)
        return slideOutOfContainer(SlideDirection.End, page) { it }
    }

    /** The page follows the finger: a swipe from the right edge carries it off to the left. */
    fun AnimatedContentTransitionScope<NavBackStackEntry>.predictiveUncover(swipeEdge: Int): EnterTransition {
        begin(targetState.id)
        val sign = if (swipeEdge == BackEventCompat.EDGE_RIGHT) 1 else -1
        return slideInHorizontally(page) { sign * it / Parallax }
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.predictivePop(swipeEdge: Int): ExitTransition {
        begin(targetState.id)
        val sign = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
        return slideOutHorizontally(page) { sign * it }
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabIn(forward: Boolean): EnterTransition {
        begin(null)
        return slideIntoContainer(if (forward) SlideDirection.Start else SlideDirection.End, tabSlide) {
            it / TabShift
        } + fadeIn(tabFade)
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabOut(forward: Boolean): ExitTransition {
        begin(null)
        return slideOutOfContainer(if (forward) SlideDirection.Start else SlideDirection.End, tabSlide) {
            it / TabShift
        } + fadeOut(tabFade)
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnter(): EnterTransition =
        if (initialState.destination.isTab()) tabIn(forward()) else push()

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabExit(): ExitTransition = when {
        targetState.destination.isTab() -> tabOut(forward())
        targetState.morphsFromLibrary() -> {
            begin(null)
            ExitTransition.KeepUntilTransitionsFinished
        }
        else -> cover()
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabPopEnter(): EnterTransition = when {
        initialState.destination.isTab() -> tabIn(forward())
        initialState.morphsFromLibrary() -> {
            begin(null)
            EnterTransition.None
        }
        else -> uncover()
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabPopExit(): ExitTransition =
        if (targetState.destination.isTab()) tabOut(forward()) else pop()

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.forward(): Boolean =
        targetState.destination.tabOrder() > initialState.destination.tabOrder()

    private companion object {
        const val Parallax = 4
        const val TabShift = 5
    }
}

internal fun NavDestination.isTab(): Boolean =
    hasRoute<Login>() || hasRoute<Library>() || hasRoute<Discover>() || hasRoute<Feed>() ||
        hasRoute<Forum>() || hasRoute<Profile>()

private fun NavDestination.tabOrder(): Int = when {
    hasRoute<Discover>() -> 1
    hasRoute<Feed>() -> 2
    hasRoute<Forum>() -> 3
    hasRoute<Profile>() -> 4
    else -> 0
}

/** A title opened from a Library card grows out of the card instead of sliding in. */
internal fun NavBackStackEntry.morphsFromLibrary(): Boolean =
    destination.hasRoute<MediaDetails>() && toRoute<MediaDetails>().sourceScreen == TransitionKeys.LIBRARY

private val ScrimColor = Color.Black
private const val ScrimAlpha = 0.3f

/** Darkens [entry] while another page slides over it, in step with that page. */
@Composable
fun AnimatedVisibilityScope.DepthScrim(
    entry: NavBackStackEntry,
    transitions: AppTransitions,
    besideRail: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Only the page underneath animates, so a tab switch is not held open by a scrim nobody sees.
    val depth = transition.animateFloat(
        transitionSpec = { if (transitions.underneath == entry.id) transitions.scrim else snap() },
        label = "depth",
    ) { state ->
        if (state == EnterExitState.Visible) 0f else 1f
    }
    val landing = remember(transition) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && transition.isRunning &&
                    transition.targetState == EnterExitState.Visible
                ) {
                    CoverFlights.landed = true
                }
                return Offset.Zero
            }
        }
    }
    Box(
        Modifier
            .then(if (besideRail) Modifier.besideRail(LocalRailInset.current) else Modifier)
            .fillMaxSize()
            .nestedScroll(landing)
            // A page the back stack has moved past takes no more touches, so a quick second tap on a
            // row cannot open its page again while the first one slides in.
            .pointerInput(entry.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (transitions.isPassed(entry.id)) event.changes.forEach { it.consume() }
                    }
                }
            }
            .drawWithContent {
                drawContent()
                if (transitions.underneath == entry.id) {
                    val amount = depth.value.coerceIn(0f, 1f)
                    if (amount > 0f) drawRect(ScrimColor, alpha = ScrimAlpha * amount)
                }
            }
    ) {
        CompositionLocalProvider(LocalNavEntryId provides entry.id, content = content)
    }
}

/** A destination below the tabs: pushed over the page it came from and popped back off it. */
inline fun <reified T : Any> NavGraphBuilder.page(
    transitions: AppTransitions,
    deepLinks: List<NavDeepLink> = emptyList(),
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        deepLinks = deepLinks,
        enterTransition = { with(transitions) { push() } },
        exitTransition = { with(transitions) { cover() } },
        popEnterTransition = { with(transitions) { uncover() } },
        popExitTransition = { with(transitions) { pop() } },
    ) { entry ->
        DepthScrim(entry, transitions) { content(entry) }
    }
}

/** A bar or rail destination: slides in tab order among tabs and pushes and pops like a page otherwise. */
inline fun <reified T : Any> NavGraphBuilder.tab(
    transitions: AppTransitions,
    deepLinks: List<NavDeepLink> = emptyList(),
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        deepLinks = deepLinks,
        enterTransition = { with(transitions) { tabEnter() } },
        exitTransition = { with(transitions) { tabExit() } },
        popEnterTransition = { with(transitions) { tabPopEnter() } },
        popExitTransition = { with(transitions) { tabPopExit() } },
    ) { entry ->
        DepthScrim(entry, transitions, besideRail = entry.destination.showsRail()) { content(entry) }
    }
}
