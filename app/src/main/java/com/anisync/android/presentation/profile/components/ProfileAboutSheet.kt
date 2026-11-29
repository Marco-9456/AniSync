package com.anisync.android.presentation.profile.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import com.anisync.android.R
import com.anisync.android.domain.UserProfile
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.components.IconTooltip
import com.anisync.android.presentation.profile.sections.ProfileAboutContent
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalMainNavBarSuppressor

internal const val PROFILE_ABOUT_MORPH_KEY = "profile_about_morph"

/**
 * Full-screen About view that morphs out of the profile's BioPreview card using
 * [SharedTransitionScope.ResizeMode.RemeasureToBounds] and shrinks back into it on dismiss.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.ProfileAboutOverlay(
    visible: Boolean,
    profile: UserProfile,
    isOwnProfile: Boolean,
    onEditAbout: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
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

    BackHandler(enabled = visible) { onDismissRequest() }

    val motionScheme = MaterialTheme.motionScheme
    val spatialBounds = remember(motionScheme) { motionScheme.slowSpatialSpec<Rect>() }
    val fadeSpec = remember(motionScheme) { motionScheme.fastEffectsSpec<Float>() }
    val corner by animateDpAsState(
        targetValue = if (visible) 0.dp else 20.dp,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "ProfileAboutMorphCorner",
    )
    val clipShape = RoundedCornerShape(corner.coerceAtLeast(0.dp))

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
        modifier = modifier
            .fillMaxSize()
            .zIndex(2f),
    ) {
        val listState = rememberLazyListState()
        val title = if (isOwnProfile) {
            stringResource(R.string.profile_about_title_own)
        } else {
            stringResource(R.string.profile_about_title, profile.name)
        }
        val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {}
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = PROFILE_ABOUT_MORPH_KEY),
                    animatedVisibilityScope = this@AnimatedVisibility,
                    boundsTransform = { _, _ -> spatialBounds },
                    enter = EnterTransition.None,
                    exit = ExitTransition.None,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                    clipInOverlayDuringTransition = OverlayClip(clipShape),
                )
                .background(MaterialTheme.colorScheme.background),
        ) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .animateEnterExit(enter = fadeIn(fadeSpec), exit = fadeOut(fadeSpec))
                    .skipToLookaheadSize()
                    .skipToLookaheadPosition(),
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
                        )
                    }
                }
            }
        }
    }
}
