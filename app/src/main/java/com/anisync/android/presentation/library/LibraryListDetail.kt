package com.anisync.android.presentation.library

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.MediaListDetailScaffold
import com.anisync.android.presentation.util.LocalAdaptiveInfo

/**
 * The Library tab. Compact and medium widths show [LibraryScreen] full-screen with card morphs.
 * Expanded and wider windows use [MediaListDetailScaffold] with selection preserved across resizes.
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
    var selectedMediaId by rememberSaveable { mutableStateOf<Int?>(null) }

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

    MediaListDetailScaffold(
        navController = navController,
        listIcon = Icons.Outlined.VideoLibrary,
        listLabel = R.string.nav_library,
        selectedMediaId = selectedMediaId,
        onSelectedMediaIdChange = { selectedMediaId = it },
    ) { selectedId, onMediaClick ->
        LibraryScreen(
            onMediaClick = onMediaClick,
            onSearchResultClick = onMediaClick,
            onNavigateToCalendar = onNavigateToCalendar,
            onNavigateToNotes = onNavigateToNotes,
            onBrowseDiscover = onBrowseDiscover,
            onOpenRecap = onOpenRecap,
            selectedMediaId = selectedId,
            sharedTransitionScope = null,
            animatedVisibilityScope = null,
        )
    }
}
