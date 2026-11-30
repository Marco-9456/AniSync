package com.anisync.android.presentation.notifications

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.ActivityDetail
import com.anisync.android.presentation.navigation.CharacterDetails
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.ForumThreadDetail
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.MediaDetails
import com.anisync.android.presentation.navigation.PaneDetailHost
import com.anisync.android.presentation.navigation.StaffDetails
import com.anisync.android.presentation.navigation.StudioDetails
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.navigation.UserProfile
import com.anisync.android.presentation.navigation.navigateSafely
import com.anisync.android.presentation.navigation.paneComposable
import com.anisync.android.presentation.profile.ProfileScreen
import com.anisync.android.presentation.util.LocalAdaptiveInfo

private const val SOURCE = "notifications"

/**
 * The Notifications inbox. Expanded and wider windows host every notification target inside
 * [PaneDetailHost] with full in-pane drilling and Material 3 transitions.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NotificationsListDetail(
    navController: NavHostController,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigateUser: (String) -> Unit = { username ->
        username.trim().takeIf { it.isNotEmpty() }?.let { navController.navigateSafely(UserProfile(it)) }
    }

    var selectedTarget by rememberSaveable(stateSaver = NotificationTargetSaver) {
        mutableStateOf<NotificationTarget?>(null)
    }

    if (!LocalAdaptiveInfo.current.supportsTwoPane) {
        NotificationsScreen(
            onBackClick = onBackClick,
            onMediaClick = { navController.navigate(MediaDetails(it, SOURCE)) },
            onUserClick = navigateUser,
            onActivityClick = { navController.navigate(ActivityDetail(it)) },
            onThreadClick = { threadId, commentId ->
                navController.navigate(ForumThreadDetail(threadId, "", commentId ?: 0))
            },
            onStaffClick = { navController.navigate(StaffDetails(it)) },
            onCharacterClick = { navController.navigate(CharacterDetails(it)) },
            onSettingsClick = onSettingsClick,
            modifier = modifier,
        )
        return
    }

    TwoPaneListDetailScaffold(
        selected = selectedTarget,
        onSelectedChange = { selectedTarget = it },
        modifier = modifier,
        gutterPadding = PaddingValues(16.dp),
        placeholderPane = {
            DetailPanePlaceholder(
                icon = Icons.Outlined.Notifications,
                text = stringResource(R.string.pane_placeholder_notification),
            )
        },
        listPane = { selected, onSelect ->
            NotificationsScreen(
                onBackClick = onBackClick,
                onMediaClick = { onSelect(NotificationTarget.Media(it)) },
                onUserClick = { onSelect(NotificationTarget.Profile(it)) },
                onActivityClick = { onSelect(NotificationTarget.Activity(it)) },
                onThreadClick = { threadId, commentId ->
                    onSelect(NotificationTarget.Thread(threadId, commentId))
                },
                onStaffClick = { onSelect(NotificationTarget.Staff(it)) },
                onCharacterClick = { onSelect(NotificationTarget.Character(it)) },
                onSettingsClick = onSettingsClick,
                selectedTarget = selected,
            )
        },
        detailPane = { target, onClose ->
            PaneDetailHost(
                startRoute = target.toPaneRoute(),
                navController = navController,
                onClose = onClose,
                listIcon = Icons.Outlined.Notifications,
                listLabel = R.string.notifications_title,
                extraGraph = { paneNav, sharedScope, transitions ->
                    paneComposable<UserProfile>(transitions) {
                        val avScope = this
                        Box(modifier = Modifier.fillMaxSize()) {
                            ProfileScreen(
                                onMediaClick = { paneNav.navigate(MediaDetails(it, LIST_DETAIL_PANE_SOURCE)) },
                                onCharacterClick = { paneNav.navigate(CharacterDetails(it)) },
                                onStaffClick = { paneNav.navigate(StaffDetails(it)) },
                                onVoiceActorClick = { paneNav.navigate(StaffDetails(it)) },
                                onStudioClick = { paneNav.navigate(StudioDetails(it)) },
                                onUserClick = navigateUser,
                                onThreadClick = { tId, tt, color ->
                                    paneNav.navigate(ForumThreadDetail(tId, tt, profileColor = color))
                                },
                                onCommentClick = { tId, cId, tt, color ->
                                    paneNav.navigate(ForumThreadDetail(tId, tt, cId, profileColor = color))
                                },
                                onActivityClick = { aId, color ->
                                    paneNav.navigate(ActivityDetail(aId, profileColor = color))
                                },
                                onLastReplyClick = { aId, rId, color ->
                                    paneNav.navigate(ActivityDetail(aId, rId, color))
                                },
                                onLogoutClick = { },
                                isOwnProfile = false,
                                sharedTransitionScope = sharedScope,
                                animatedVisibilityScope = avScope,
                            )
                            FilledTonalIconButton(
                                onClick = { if (!paneNav.popBackStack()) onClose() },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .windowInsetsPadding(WindowInsets.statusBars)
                                    .padding(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.pane_close),
                                )
                            }
                        }
                    }
                },
            )
        },
    )
}

/** The destination a tapped notification opens in the detail pane. */
sealed interface NotificationTarget {
    data class Media(val mediaId: Int) : NotificationTarget
    data class Activity(val activityId: Int) : NotificationTarget
    data class Thread(val threadId: Int, val commentId: Int?) : NotificationTarget
    data class Profile(val username: String) : NotificationTarget
    data class Staff(val staffId: Int) : NotificationTarget
    data class Character(val characterId: Int) : NotificationTarget
}

private fun NotificationTarget.toPaneRoute(): Any = when (this) {
    is NotificationTarget.Media -> MediaDetails(mediaId, LIST_DETAIL_PANE_SOURCE)
    is NotificationTarget.Activity -> ActivityDetail(activityId)
    is NotificationTarget.Thread -> ForumThreadDetail(threadId, "", commentId ?: 0)
    is NotificationTarget.Profile -> UserProfile(username)
    is NotificationTarget.Staff -> StaffDetails(staffId)
    is NotificationTarget.Character -> CharacterDetails(characterId)
}

private val NotificationTargetSaver = listSaver<NotificationTarget?, Any>(
    save = { target ->
        when (target) {
            is NotificationTarget.Media -> listOf("media", target.mediaId)
            is NotificationTarget.Activity -> listOf("activity", target.activityId)
            is NotificationTarget.Thread -> listOf("thread", target.threadId, target.commentId ?: -1)
            is NotificationTarget.Profile -> listOf("profile", target.username)
            is NotificationTarget.Staff -> listOf("staff", target.staffId)
            is NotificationTarget.Character -> listOf("character", target.characterId)
            null -> emptyList()
        }
    },
    restore = { saved ->
        when (saved.getOrNull(0)) {
            "media" -> NotificationTarget.Media(saved[1] as Int)
            "activity" -> NotificationTarget.Activity(saved[1] as Int)
            "thread" -> NotificationTarget.Thread(saved[1] as Int, (saved[2] as Int).takeIf { it >= 0 })
            "profile" -> NotificationTarget.Profile(saved[1] as String)
            "staff" -> NotificationTarget.Staff(saved[1] as Int)
            "character" -> NotificationTarget.Character(saved[1] as Int)
            else -> null
        }
    },
)
