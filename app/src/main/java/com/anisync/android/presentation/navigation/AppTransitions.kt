package com.anisync.android.presentation.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigationevent.NavigationEvent
import com.anisync.android.presentation.util.settlingAt

/**
 * The moves every destination shares, on springs from the theme's motion scheme. Tabs slide a fifth
 * of the width in tab order, a push slides the new page in over the old one and a pop is its exact
 * reverse. A page opened from a card that can grow into it morphs instead. The page underneath
 * darkens under a scrim instead of fading, because a page drawn at partial alpha is rendered
 * offscreen on every frame.
 *
 * Every destination asks the same four questions, entering or leaving, forward or back, and the
 * answer comes from the two entries alone. That matters when a push is turned around before it
 * lands: AnimatedContent then asks the page that is leaving through the lambda it was handed for
 * the push, and keeps what the page it returns to was told when the push began.
 */
@Stable
class AppTransitions(
    scheme: MotionScheme,
    /** The entry on top of the back stack, read when a page is touched. */
    private val currentEntryId: () -> String? = { null },
    /**
     * The key an entry's page shares with the card that opened it, or null when it slides in instead
     * of growing out of the card.
     */
    private val morphKey: (NavBackStackEntry) -> String? = { null },
    /** Told as the morph of an entry's page starts, opening or closing. */
    private val onMorph: (entry: NavBackStackEntry, opening: Boolean) -> Unit = { _, _ -> },
    /** Whether Settings acts as a top-level rail destination rather than a pushed page. */
    private val settingsInRail: () -> Boolean = { false },
) {
    private val page: FiniteAnimationSpec<IntOffset> =
        scheme.slowSpatialSpec<IntOffset>().settlingAt(IntOffset.VisibilityThreshold)
    private val tabSlide: FiniteAnimationSpec<IntOffset> =
        scheme.fastSpatialSpec<IntOffset>().settlingAt(IntOffset.VisibilityThreshold)
    private val tabFade: FiniteAnimationSpec<Float> = scheme.fastEffectsSpec()
    internal val scrim: FiniteAnimationSpec<Float> = scheme.slowSpatialSpec()

    /** The entry that sits under the move in progress. Read while drawing, so a plain field. */
    internal var underneath: String? = null

    /** The move NavHost started last, as its transitions were picked. */
    internal var move by mutableStateOf<Move?>(null)
        private set

    /** The last push, kept so a push that is turned around can be told apart from a new move. */
    private var lastPush: Move? = null

    /** The page a turned around push is taking back off the stack, see [rememberPushBack]. */
    internal var turningAway by mutableStateOf<String?>(null)

    /**
     * Set by the landing page's first scroll during a move, and cleared when the next move starts:
     * every cover then leaves its flight. A flight aims at its card's bounds, which a scrolling list
     * keeps moving, so the spring chases the card a frame behind. Out of the flight, each cover draws
     * in its card and scrolls exactly with the list. Kept per host, so a move in a detail pane and a
     * move of the pages around it do not land each other's covers.
     */
    internal var landed by mutableStateOf(false)

    /** The keys of the covers, titles and banners each page's header flies, see [rememberCoverState]. */
    private val headerKeys = HashMap<String, HashSet<Any>>()

    internal fun addHeaderKey(entryId: String, key: Any) {
        headerKeys.getOrPut(entryId) { HashSet() }.add(key)
    }

    internal fun removeHeaderKey(entryId: String, key: Any) {
        val keys = headerKeys[entryId] ?: return
        keys.remove(key)
        if (keys.isEmpty()) headerKeys.remove(entryId)
    }

    /** Each page's flight ends by key. */
    private val flightEnds = HashMap<String, HashMap<Any, FlightEnd>>()

    internal fun addFlightEnd(entryId: String, key: Any, end: FlightEnd) {
        flightEnds.getOrPut(entryId) { HashMap() }[key] = end
    }

    internal fun removeFlightEnd(entryId: String, key: Any, end: FlightEnd) {
        val ends = flightEnds[entryId] ?: return
        if (ends[key] === end) ends.remove(key)
        if (ends.isEmpty()) flightEnds.remove(entryId)
    }

    /** The card end of [key]'s flight in the move in progress, or with [header] the header end. */
    internal fun flightEnd(key: Any, header: Boolean): FlightEnd? {
        val move = move ?: return null
        return flightEnds[if (header) move.openedPage else move.underPage]?.get(key)
    }

    /**
     * Whether an element with [key] on [entryId]'s page flies in the move in progress. A page's header
     * flies while its page opens or closes, and a card only toward that header, never toward a card
     * on the other page that shows the same title.
     */
    internal fun flies(entryId: String, key: Any, header: Boolean): Boolean {
        val move = move ?: return false
        return if (header) {
            move.openedPage == entryId
        } else {
            move.underPage == entryId && headerKeys[move.openedPage]?.contains(key) == true
        }
    }

    /**
     * Every move starts here: it names the page underneath, records the move and lets cover flights
     * run again. [deeper] is true for a push, [morph] for a page growing out of a card or into it.
     */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.begin(
        underneath: String?,
        deeper: Boolean,
        morph: Boolean = false,
    ) {
        this@AppTransitions.underneath = underneath
        val started = Move(from = initialState.id, to = targetState.id, deeper = deeper, morph = morph)
        move = started
        if (deeper) lastPush = started
        if (turningAway != null && turningAway != initialState.id) turningAway = null
        landed = false
    }

    /** Whether the back stack has moved past [entryId], so its page is on its way out or covered. */
    internal fun isPassed(entryId: String): Boolean = currentEntryId()?.let { it != entryId } ?: false

    /** Whether NavHost has started taking [entryId] off the stack. */
    internal fun isPopping(entryId: String): Boolean = move?.let { !it.deeper && it.from == entryId } == true

    /** A push into the initial entry that is being taken back before it landed. */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTurn(): Boolean =
        turningAway == initialState.id && lastPush?.let { it.to == initialState.id && it.from == targetState.id } == true

    /** For a destination's enter transition, which NavHost asks on the way forward. */
    fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(): EnterTransition =
        entering(back = isTurn(), swipeEdge = NavigationEvent.EDGE_NONE)

    /** For a destination's exit transition, which NavHost asks on the way forward. */
    fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(): ExitTransition =
        leaving(back = isTurn(), swipeEdge = NavigationEvent.EDGE_NONE)

    fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(): EnterTransition =
        entering(back = true, swipeEdge = NavigationEvent.EDGE_NONE)

    fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(): ExitTransition =
        leaving(back = true, swipeEdge = NavigationEvent.EDGE_NONE)

    /** The page follows the finger: a swipe from the right edge carries it off to the left. */
    fun AnimatedContentTransitionScope<NavBackStackEntry>.predictivePopEnter(swipeEdge: Int): EnterTransition =
        entering(back = true, swipeEdge = swipeEdge)

    fun AnimatedContentTransitionScope<NavBackStackEntry>.predictivePopExit(swipeEdge: Int): ExitTransition =
        leaving(back = true, swipeEdge = swipeEdge)

    /** Fade-through for swapping a peer root item in a list-detail pane without a directional push. */
    fun AnimatedContentTransitionScope<NavBackStackEntry>.peerEnter(): EnterTransition {
        begin(null, deeper = false)
        return fadeIn(tabFade)
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.peerExit(): ExitTransition {
        begin(null, deeper = false)
        return fadeOut(tabFade)
    }

    /** The key [entry]'s page grows out of its card with, see [Morphs]. */
    internal fun morphKeyOf(entry: NavBackStackEntry): String? = morphKey(entry)

    private fun morphs(entry: NavBackStackEntry): Boolean = morphKey(entry) != null

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.entering(back: Boolean, swipeEdge: Int): EnterTransition =
        when {
            initialState.destination.isTab() && targetState.destination.isTab() -> tabIn(forward())
            !back && morphs(targetState) -> {
                begin(null, deeper = true, morph = true)
                onMorph(targetState, true)
                EnterTransition.None
            }
            back && morphs(initialState) -> {
                begin(null, deeper = false, morph = true)
                EnterTransition.None
            }
            !back -> push()
            else -> uncover(swipeEdge)
        }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.leaving(back: Boolean, swipeEdge: Int): ExitTransition =
        when {
            initialState.destination.isTab() && targetState.destination.isTab() -> tabOut(forward())
            !back && morphs(targetState) -> {
                begin(null, deeper = true, morph = true)
                ExitTransition.KeepUntilTransitionsFinished
            }
            back && morphs(initialState) -> {
                begin(null, deeper = false, morph = true)
                onMorph(initialState, false)
                ExitTransition.KeepUntilTransitionsFinished
            }
            !back -> cover()
            else -> pop(swipeEdge)
        }

    /**
     * Slides the new page in over the old one. AnimatedContent keeps this for the page the push left,
     * and plays it if that page comes back before the push lands, so on the way back it starts where
     * a covered page sits instead of at the far edge.
     */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.push(): EnterTransition {
        begin(initialState.id, deeper = true)
        return slideIntoContainer(SlideDirection.Start, page) { width ->
            if (move?.deeper == false) -(width / Parallax) else width
        }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.cover(): ExitTransition {
        begin(initialState.id, deeper = true)
        return slideOutOfContainer(SlideDirection.Start, page) { it / Parallax }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.uncover(swipeEdge: Int): EnterTransition {
        begin(targetState.id, deeper = false)
        if (swipeEdge == NavigationEvent.EDGE_NONE) {
            return slideIntoContainer(SlideDirection.End, page) { it / Parallax }
        }
        val sign = if (swipeEdge == BackEventCompat.EDGE_RIGHT) 1 else -1
        return slideInHorizontally(page) { sign * it / Parallax }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.pop(swipeEdge: Int): ExitTransition {
        begin(targetState.id, deeper = false)
        if (swipeEdge == NavigationEvent.EDGE_NONE) {
            return slideOutOfContainer(SlideDirection.End, page) { it }
        }
        val sign = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
        return slideOutHorizontally(page) { sign * it }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabIn(forward: Boolean): EnterTransition {
        begin(null, deeper = false)
        return slideIntoContainer(if (forward) SlideDirection.Start else SlideDirection.End, tabSlide) {
            it / TabShift
        } + fadeIn(tabFade)
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabOut(forward: Boolean): ExitTransition {
        begin(null, deeper = false)
        return slideOutOfContainer(if (forward) SlideDirection.Start else SlideDirection.End, tabSlide) {
            it / TabShift
        } + fadeOut(tabFade)
    }

    private fun NavDestination.isTab(): Boolean =
        if (settingsInRail()) isRailTab() || hasRoute<Login>() else isMainTab() || hasRoute<Login>()

    private fun NavDestination.tabOrder(): Int =
        (if (settingsInRail()) railTab() else mainTab())?.ordinal ?: 0

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.forward(): Boolean =
        targetState.destination.tabOrder() > initialState.destination.tabOrder()

    private companion object {
        const val Parallax = 4
        const val TabShift = 5
    }
}

/**
 * A move between two back stack entries. [deeper] is true for a push, false for a pop or a tab
 * switch, and [morph] when the page grows out of a card or shrinks back into it.
 */
@Immutable
internal data class Move(val from: String, val to: String, val deeper: Boolean, val morph: Boolean = false) {
    /** The page a push brings in or a pop takes away. */
    val openedPage: String get() = if (deeper) to else from

    /** The page under [openedPage], which holds the card it was opened from. */
    val underPage: String get() = if (deeper) from else to

    /** The page that grows out of a card in this move or shrinks back into one. */
    val morphingPage: String? get() = openedPage.takeIf { morph }

    /** The page that holds the card [morphingPage] grows out of or shrinks into. */
    val cardPage: String? get() = underPage.takeIf { morph }
}

/** The transitions of the navigation host the page belongs to. */
val LocalAppTransitions = staticCompositionLocalOf<AppTransitions?> { null }

/** The shared transition scope the navigation host's pages move in. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalNavSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The page's own visibility in the navigation host, for cards that fly or morph out of it. */
val LocalNavAnimatedScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

private val ScrimColor = Color.Black
private const val ScrimAlpha = 0.3f

/** Darkens [entry] while another page slides over it, in step with that page. */
@OptIn(ExperimentalSharedTransitionApi::class)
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
                    transitions.landed = true
                }
                return Offset.Zero
            }
        }
    }
    // A push turned around returns to the page it left, which AnimatedContent then draws on top as
    // it did when that page was the target. The page leaving is drawn above it instead, under the
    // covers still in flight.
    val turnedAway = LocalNavSharedScope.current?.run {
        Modifier.renderInSharedTransitionScopeOverlay(
            zIndexInOverlay = -1f,
            renderInOverlay = {
                transitions.turningAway == entry.id && transition.targetState != EnterExitState.Visible
            },
        )
    } ?: Modifier
    Box(
        turnedAway
            .then(if (besideRail) Modifier.besideRail(LocalRailInset.current) else Modifier)
            .fillMaxSize()
            .nestedScroll(landing)
            .ignoresTouchesOncePassed(entry.id, transitions)
            .drawWithContent {
                drawContent()
                if (transitions.underneath == entry.id) {
                    val amount = depth.value.coerceIn(0f, 1f)
                    if (amount > 0f) drawRect(ScrimColor, alpha = ScrimAlpha * amount)
                }
            }
    ) {
        // Kept on a child node so the animating depth scrim above stays outside this layer
        // instead of invalidating the cached page buffer on every frame.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val move = transitions.move
                    compositingStrategy = if (move != null && move.cardPage == entry.id && transition.isRunning) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
        ) {
            CompositionLocalProvider(
                LocalNavEntryId provides entry.id,
                LocalAppTransitions provides transitions,
                LocalNavAnimatedScope provides this@DepthScrim,
            ) {
                // A page that grows out of a card does so whole, app bar and status bar scrim included.
                // An entry's key never changes, so a page keeps one shape for its whole life.
                val morphKey = transitions.morphKeyOf(entry)
                if (morphKey == null) {
                    content()
                } else {
                    Box(Modifier.fillMaxSize().morphPage(morphKey)) {
                        // Separate LayoutNode inside skipToLookaheadSize so per-frame RemeasureToBounds
                        // constraints on the outer Box do not invalidate this offscreen layer.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val move = transitions.move
                                    compositingStrategy = if (move != null && move.morphingPage == entry.id && transition.isRunning) {
                                        CompositingStrategy.Offscreen
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                }
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

/**
 * A page the back stack has moved past takes no more touches, so a quick second tap on a row cannot
 * open its page again while the first one slides in.
 */
fun Modifier.ignoresTouchesOncePassed(entryId: String, transitions: AppTransitions): Modifier =
    pointerInput(entryId) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (transitions.isPassed(entryId)) event.changes.forEach { it.consume() }
            }
        }
    }

/**
 * A destination below the tabs: pushed over the page it came from and popped back off it. A bar or
 * rail destination, declared with [tab], slides in tab order among tabs instead and keeps beside the
 * rail.
 */
inline fun <reified T : Any> NavGraphBuilder.page(
    transitions: AppTransitions,
    deepLinks: List<NavDeepLink> = emptyList(),
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        deepLinks = deepLinks,
        enterTransition = { with(transitions) { enter() } },
        exitTransition = { with(transitions) { exit() } },
        popEnterTransition = { with(transitions) { popEnter() } },
        popExitTransition = { with(transitions) { popExit() } },
    ) { entry ->
        DepthScrim(entry, transitions, besideRail = entry.destination.isRailTab()) { content(entry) }
    }
}

/** A bar or rail destination, see [page]. */
inline fun <reified T : Any> NavGraphBuilder.tab(
    transitions: AppTransitions,
    deepLinks: List<NavDeepLink> = emptyList(),
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) = page<T>(transitions, deepLinks, content)
