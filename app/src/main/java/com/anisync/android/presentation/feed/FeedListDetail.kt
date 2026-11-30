package com.anisync.android.presentation.feed

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.ActivityDetail
import com.anisync.android.presentation.navigation.CreateStatus
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.MediaDetails
import com.anisync.android.presentation.navigation.PaneDetailHost
import com.anisync.android.presentation.navigation.SettingsAniList
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.navigation.UserProfile
import com.anisync.android.presentation.navigation.navigateSafely
import com.anisync.android.presentation.util.LocalAdaptiveInfo

private sealed interface FeedTarget {
    data class Activity(val id: Int, val replyId: Int = 0) : FeedTarget
    data class Media(val id: Int) : FeedTarget
}

private fun FeedTarget.toPaneRoute(): Any = when (this) {
    is FeedTarget.Activity -> ActivityDetail(id, targetReplyId = replyId)
    is FeedTarget.Media -> MediaDetails(id, LIST_DETAIL_PANE_SOURCE)
}

private val FeedTargetSaver = listSaver<FeedTarget?, Any>(
    save = { target ->
        when (target) {
            is FeedTarget.Activity -> listOf("activity", target.id, target.replyId)
            is FeedTarget.Media -> listOf("media", target.id)
            null -> emptyList()
        }
    },
    restore = { saved ->
        when (saved.getOrNull(0)) {
            "activity" -> FeedTarget.Activity(saved[1] as Int, saved[2] as Int)
            "media" -> FeedTarget.Media(saved[1] as Int)
            else -> null
        }
    },
)

/**
 * The Feed tab. Expanded and wider windows open tapped activities, replies, and linked media
 * inside [PaneDetailHost] with selection preserved across window resizes.
 */
@Composable
fun FeedListDetail(
    navController: NavHostController,
    onActivityClickFullScreen: (Int) -> Unit,
) {
    var selectedTarget by rememberSaveable(stateSaver = FeedTargetSaver) {
        mutableStateOf<FeedTarget?>(null)
    }

    if (!LocalAdaptiveInfo.current.supportsTwoPane) {
        FeedScreen(
            onActivityClick = onActivityClickFullScreen,
            selectedActivityId = null,
            onUserClick = { navController.navigateSafely(UserProfile(it)) },
            onMediaClick = { navController.navigate(MediaDetails(it, "feed")) },
            onLastReplyClick = { activityId, replyId ->
                navController.navigate(ActivityDetail(activityId, replyId))
            },
            onComposeStatus = { navController.navigate(CreateStatus) },
            onOpenActivitySettings = { navController.navigateSafely(SettingsAniList) },
        )
        return
    }

    TwoPaneListDetailScaffold(
        selected = selectedTarget,
        onSelectedChange = { selectedTarget = it },
        placeholderPane = {
            DetailPanePlaceholder(
                icon = Icons.Outlined.DynamicFeed,
                text = stringResource(R.string.pane_placeholder_activity),
            )
        },
        listPane = { selected, onSelect ->
            FeedScreen(
                onActivityClick = { onSelect(FeedTarget.Activity(it)) },
                selectedActivityId = (selected as? FeedTarget.Activity)?.id,
                onUserClick = { navController.navigateSafely(UserProfile(it)) },
                onMediaClick = { onSelect(FeedTarget.Media(it)) },
                onLastReplyClick = { activityId, replyId ->
                    onSelect(FeedTarget.Activity(activityId, replyId))
                },
                onComposeStatus = { navController.navigate(CreateStatus) },
                onOpenActivitySettings = { navController.navigateSafely(SettingsAniList) },
            )
        },
        detailPane = { target, onClose ->
            PaneDetailHost(
                startRoute = target.toPaneRoute(),
                navController = navController,
                onClose = onClose,
                listIcon = Icons.Outlined.DynamicFeed,
                listLabel = R.string.nav_feed,
            )
        },
    )
}
