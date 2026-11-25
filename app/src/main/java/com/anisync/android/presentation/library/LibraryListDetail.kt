package com.anisync.android.presentation.library

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.MediaListDetailScaffold
import com.anisync.android.presentation.util.LocalAdaptiveInfo

/**
 * The Library tab. Compact/medium widths show the plain [LibraryScreen] and push the full-screen
 * detail (keeping the card→page shared-element morph). Expanded widths use the shared Material 3
 * two-pane [MediaListDetailScaffold] — a permanent library list with an on-demand, resizable detail
 * pane.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryListDetail(
    navController: NavHostController,
    onMediaClickFullScreen: (Int) -> Unit,
    /** A search result, which opens from its own row rather than the card the search covers. */
    onSearchResultClickFullScreen: (Int) -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onBrowseDiscover: () -> Unit,
    onOpenRecap: (String) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    if (!LocalAdaptiveInfo.current.supportsTwoPane) {
        LibraryScreen(
            onMediaClick = onMediaClickFullScreen,
            onSearchResultClick = onSearchResultClickFullScreen,
            onNavigateToCalendar = onNavigateToCalendar,
            onNavigateToNotes = onNavigateToNotes,
            onBrowseDiscover = onBrowseDiscover,
            onOpenRecap = onOpenRecap,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
        )
        return
    }

    // Library list items don't show a selected state, so the pane's selected id is ignored here.
    MediaListDetailScaffold(
        navController = navController,
        listIcon = Icons.Outlined.VideoLibrary,
        listLabel = R.string.nav_library,
    ) { _, onMediaClick ->
        LibraryScreen(
            onMediaClick = onMediaClick,
            onSearchResultClick = onMediaClick,
            onNavigateToCalendar = onNavigateToCalendar,
            onNavigateToNotes = onNavigateToNotes,
            onBrowseDiscover = onBrowseDiscover,
            onOpenRecap = onOpenRecap,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
        )
    }
}
