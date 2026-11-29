package com.anisync.android.presentation.forum

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.CreateThread
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.ForumThreadDetail
import com.anisync.android.presentation.navigation.PaneDetailHost
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.navigation.UserProfile
import com.anisync.android.presentation.navigation.navigateSafely
import com.anisync.android.presentation.util.LocalAdaptiveInfo

private data class ForumTarget(val threadId: Int, val threadTitle: String = "", val commentId: Int = 0)

private val ForumTargetSaver = listSaver<ForumTarget?, Any>(
    save = { target ->
        if (target == null) emptyList() else listOf(target.threadId, target.threadTitle, target.commentId)
    },
    restore = { saved ->
        if (saved.isEmpty()) null else ForumTarget(saved[0] as Int, saved[1] as String, saved[2] as Int)
    },
)

/**
 * The Forum tab. Expanded and wider windows open tapped threads and anchored comments inside
 * [PaneDetailHost] with selection preserved across window resizes.
 */
@Composable
fun ForumListDetail(
    navController: NavHostController,
    onThreadClickFullScreen: (threadId: Int, threadTitle: String) -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    var selectedTarget by rememberSaveable(stateSaver = ForumTargetSaver) {
        mutableStateOf<ForumTarget?>(null)
    }

    if (!LocalAdaptiveInfo.current.supportsTwoPane) {
        ForumScreen(
            onThreadClick = onThreadClickFullScreen,
            selectedThreadId = null,
            onThreadCommentClick = { threadId, commentId ->
                navController.navigate(ForumThreadDetail(threadId, "", commentId))
            },
            onCreateThreadClick = { navController.navigate(CreateThread()) },
            onCreateThreadForMedia = { mediaId, title, coverUrl ->
                navController.navigate(CreateThread(mediaId, title, coverUrl.orEmpty()))
            },
            onUserClick = { navController.navigateSafely(UserProfile(it)) },
            onNavigateToSettings = onNavigateToSettings,
        )
        return
    }

    TwoPaneListDetailScaffold(
        selected = selectedTarget,
        onSelectedChange = { selectedTarget = it },
        placeholderPane = {
            DetailPanePlaceholder(
                icon = Icons.Outlined.Forum,
                text = stringResource(R.string.pane_placeholder_thread),
            )
        },
        listPane = { selected, onSelect ->
            ForumScreen(
                onThreadClick = { threadId, threadTitle ->
                    onSelect(ForumTarget(threadId, threadTitle))
                },
                selectedThreadId = selected?.threadId,
                onThreadCommentClick = { threadId, commentId ->
                    onSelect(ForumTarget(threadId, commentId = commentId))
                },
                onCreateThreadClick = { navController.navigate(CreateThread()) },
                onCreateThreadForMedia = { mediaId, title, coverUrl ->
                    navController.navigate(CreateThread(mediaId, title, coverUrl.orEmpty()))
                },
                onUserClick = { navController.navigateSafely(UserProfile(it)) },
                onNavigateToSettings = onNavigateToSettings,
            )
        },
        detailPane = { target, onClose ->
            PaneDetailHost(
                startRoute = ForumThreadDetail(target.threadId, target.threadTitle, target.commentId),
                navController = navController,
                onClose = onClose,
                listIcon = Icons.Outlined.Forum,
                listLabel = R.string.nav_forum,
            )
        },
    )
}
