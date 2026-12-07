package com.anisync.android.presentation.profile.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import com.anisync.android.R
import com.anisync.android.domain.UserProfile
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.components.IconTooltip
import com.anisync.android.presentation.navigation.CoverMorph
import com.anisync.android.presentation.navigation.LocalAppTransitions
import com.anisync.android.presentation.navigation.LocalCoverMorph
import com.anisync.android.presentation.navigation.LocalMorphAnchor
import com.anisync.android.presentation.navigation.LocalNavEntryId
import com.anisync.android.presentation.navigation.MorphAnchor
import com.anisync.android.presentation.navigation.coverMorphPage
import com.anisync.android.presentation.navigation.morphAnchor
import com.anisync.android.presentation.profile.sections.ProfileAboutContent
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalMainNavBarSuppressor
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

internal fun profileAboutMorphKey(userId: Int): String = "profile_about_morph_$userId"

/**
 * Suppresses the compact main navigation bar while the full About page is open and scrubs
 * [transitionState] directly during predictive back gestures so edge swipes shrink the page live.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ProfileAboutSystemEffects(
    visible: Boolean,
    transitionState: SeekableTransitionState<Boolean>,
    morphKey: String,
    aboutMorph: CoverMorph,
    aboutSharedTransitionScope: SharedTransitionScope?,
    onDismissRequest: () -> Unit,
) {
    val navBarSuppressor = LocalMainNavBarSuppressor.current
    val entryId = (LocalLifecycleOwner.current as? NavBackStackEntry)?.id
    val adaptive = LocalAdaptiveInfo.current
    val hidesBottomBar = visible && (adaptive.isCompact || adaptive.isCompactHeight)
    DisposableEffect(navBarSuppressor, entryId, hidesBottomBar) {
        if (hidesBottomBar && entryId != null) navBarSuppressor?.hideOn(entryId)
        onDispose {
            if (hidesBottomBar && entryId != null) navBarSuppressor?.showOn(entryId)
        }
    }

    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = visible) { backEvents ->
        var started = false
        var committed = false
        try {
            backEvents.collect { event ->
                if (!started) {
                    started = true
                    aboutMorph.start(
                        key = morphKey,
                        opening = false,
                        turning = aboutSharedTransitionScope?.isTransitionActive == true,
                    )
                }
                transitionState.seekTo(
                    fraction = event.progress.coerceIn(0f, 0.99f),
                    targetState = false,
                )
            }
            committed = true
            if (!started) {
                aboutMorph.start(
                    key = morphKey,
                    opening = false,
                    turning = aboutSharedTransitionScope?.isTransitionActive == true,
                )
            }
            onDismissRequest()
        } catch (e: CancellationException) {
            if (!committed && started) {
                aboutMorph.start(
                    key = morphKey,
                    opening = true,
                    turning = true,
                )
                scope.launch { transitionState.animateTo(true) }
            }
            throw e
        }
    }
}

/**
 * Full-screen About view that morphs out of the profile's BioPreview card using
 * [SharedTransitionScope.ResizeMode.RemeasureToBounds] and shrinks back into it on dismiss.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ProfileAboutOverlay(
    morphKey: String,
    aboutMorph: CoverMorph,
    aboutSharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    profile: UserProfile,
    isOwnProfile: Boolean,
    onEditAbout: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val title = if (isOwnProfile) {
        stringResource(R.string.profile_about_title_own)
    } else {
        stringResource(R.string.profile_about_title, profile.name)
    }
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
    // Scope the local CoverMorph strictly to the overlay wrapper so inline link cards inside
    // the bio continue to use NavHost's shared transition locals.
    val anchor = remember { MorphAnchor() }
    var pageMorph: Modifier = Modifier
    if (aboutSharedTransitionScope != null) {
        CompositionLocalProvider(
            LocalCoverMorph provides aboutMorph,
            LocalAppTransitions provides null,
            LocalNavEntryId provides null,
        ) {
            pageMorph = with(aboutSharedTransitionScope) {
                coverMorphPage(
                    key = morphKey,
                    animatedVisibilityScope = animatedVisibilityScope,
                    shape = RectangleShape,
                    anchor = anchor,
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(pageMorph),
    ) {
        // Separate LayoutNode inside skipToLookaheadSize so per-frame RemeasureToBounds
        // constraints on the outer Box do not invalidate this offscreen layer.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = if (aboutSharedTransitionScope != null && animatedVisibilityScope.transition.isRunning) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .background(MaterialTheme.colorScheme.background),
        ) {
            CompositionLocalProvider(LocalMorphAnchor provides anchor) {
                CollapsingTopBarScaffold(
                    title = title,
                    onBackClick = onDismissRequest,
                    scrollableState = listState,
                    actions = {
                        if (isOwnProfile) {
                            val editLabel = stringResource(R.string.profile_edit)
                            IconTooltip(editLabel) {
                                IconButton(onClick = onEditAbout) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = editLabel,
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) { topPadding ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPadding + 8.dp, bottom = bottomPadding),
                    ) {
                        item(key = "about_content") {
                            ProfileAboutContent(
                                profile = profile,
                                isOwnProfile = isOwnProfile,
                                onEditAbout = onEditAbout,
                                modifier = Modifier.morphAnchor(),
                            )
                        }
                    }
                }
            }
        }
    }
}
