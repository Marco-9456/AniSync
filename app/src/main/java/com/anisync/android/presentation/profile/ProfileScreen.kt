package com.anisync.android.presentation.profile

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.domain.MediaReview
import com.anisync.android.presentation.components.AppAlertDialog
import com.anisync.android.presentation.components.EmptyState
import com.anisync.android.presentation.components.ErrorState
import com.anisync.android.presentation.components.ProfileColorThemeOverride
import com.anisync.android.presentation.components.navigation.BackTrailButton
import com.anisync.android.presentation.feed.PrivatePostDialog
import com.anisync.android.presentation.login.AniListAuth
import com.anisync.android.presentation.navigation.ShareStudio
import com.anisync.android.presentation.profile.components.EditProfileSheet
import com.anisync.android.presentation.profile.components.ProfileAccounts
import com.anisync.android.presentation.profile.components.ProfileLoadingSkeleton
import com.anisync.android.presentation.profile.components.CancelFollowRequestDialog
import com.anisync.android.presentation.profile.components.UnfollowDialog
import com.anisync.android.presentation.review.ReviewHandoffs
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.openUrl
import com.anisync.android.util.AniListUrls

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ProfileScreen(
    onMediaClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit = {},
    onStaffClick: (Int) -> Unit = {},
    onVoiceActorClick: (Int) -> Unit = {},
    onStudioClick: (Int) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onThreadClick: (threadId: Int, threadTitle: String, profileColor: String?) -> Unit,
    onCommentClick: (threadId: Int, commentId: Int, threadTitle: String, profileColor: String?) -> Unit,
    onActivityClick: (activityId: Int, profileColor: String?) -> Unit,
    onLastReplyClick: (activityId: Int, replyId: Int, profileColor: String?) -> Unit,
    onLogoutClick: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onManageAccounts: (() -> Unit)? = null,
    isOwnProfile: Boolean = true,
    onShareCard: (ShareStudio) -> Unit = {},
    onOpenRecap: (String) -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    navController: NavHostController? = null,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val ownProfile = isOwnProfile || viewModel.showsViewer
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollToTopRequest by viewModel.scrollToTopRequest.collectAsStateWithLifecycle()
    val dockRequest by viewModel.dockRequest.collectAsStateWithLifecycle()
    val heldPrivatePost by viewModel.heldPrivatePost.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val unreadNotificationCount = uiState.unreadNotificationCount
    val profileAccounts = remember(accounts, activeAccountId, unreadNotificationCount, onManageAccounts, viewModel) {
        ProfileAccounts(
            accounts = accounts,
            activeAccountId = activeAccountId,
            unreadNotificationCount = unreadNotificationCount,
            onSwitch = viewModel::switchAccount,
            onAddAccount = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AniListAuth.AUTH_URL))) },
            onManageAccounts = onManageAccounts
        )
    }.takeIf { ownProfile }

    // Hoisted above the adaptive layout switch so resizing across breakpoints keeps the open detail.
    var selectedTarget by rememberSaveable(stateSaver = ProfileTargetSaver) {
        mutableStateOf<ProfileTarget?>(null)
    }

    // Cooldown-gated ON_RESUME refresh. The 60s floor counts from when the page was left (#164).
    val leftAtMs = rememberSaveable { mutableLongStateOf(0L) }
    LifecycleResumeEffect(viewModel) {
        if (SystemClock.elapsedRealtime() - leftAtMs.longValue > 60_000L) {
            viewModel.onAction(ProfileAction.Refresh(forceNetwork = false))
        }
        onPauseOrDispose { leftAtMs.longValue = SystemClock.elapsedRealtime() }
    }

    val profileColor = uiState.profile?.profileColor.takeUnless { ownProfile }
    val useDetailPane = LocalAdaptiveInfo.current.supportsTwoPane && navController != null

    val effectiveMediaClick: (Int) -> Unit = if (useDetailPane) {
        { id -> selectedTarget = ProfileTarget.Media(id) }
    } else {
        onMediaClick
    }
    val effectiveCharacterClick: (Int) -> Unit = if (useDetailPane) {
        { id -> selectedTarget = ProfileTarget.Character(id) }
    } else {
        onCharacterClick
    }
    val effectiveStaffClick: (Int) -> Unit = if (useDetailPane) {
        { id -> selectedTarget = ProfileTarget.Staff(id) }
    } else {
        onStaffClick
    }
    val effectiveVoiceActorClick: (Int) -> Unit = if (useDetailPane) {
        { id -> selectedTarget = ProfileTarget.Staff(id) }
    } else {
        onVoiceActorClick
    }
    val effectiveStudioClick: (Int) -> Unit = if (useDetailPane) {
        { id -> selectedTarget = ProfileTarget.Studio(id) }
    } else {
        onStudioClick
    }
    val effectiveThreadClick: (Int, String) -> Unit = if (useDetailPane) {
        { threadId, threadTitle ->
            selectedTarget = ProfileTarget.Thread(threadId, threadTitle, profileColor = profileColor)
        }
    } else {
        { threadId, threadTitle -> onThreadClick(threadId, threadTitle, profileColor) }
    }
    val effectiveCommentClick: (Int, Int, String) -> Unit = if (useDetailPane) {
        { threadId, commentId, threadTitle ->
            selectedTarget = ProfileTarget.Thread(
                id = threadId,
                title = threadTitle,
                commentId = commentId,
                profileColor = profileColor,
            )
        }
    } else {
        { threadId, commentId, threadTitle ->
            onCommentClick(threadId, commentId, threadTitle, profileColor)
        }
    }
    val effectiveActivityClick: (Int) -> Unit = if (useDetailPane) {
        { activityId -> selectedTarget = ProfileTarget.Activity(activityId, profileColor = profileColor) }
    } else {
        { activityId -> onActivityClick(activityId, profileColor) }
    }
    val effectiveLastReplyClick: (Int, Int) -> Unit = if (useDetailPane) {
        { activityId, replyId ->
            selectedTarget = ProfileTarget.Activity(activityId, replyId = replyId, profileColor = profileColor)
        }
    } else {
        { activityId, replyId -> onLastReplyClick(activityId, replyId, profileColor) }
    }
    val effectiveReviewClick: (MediaReview) -> Unit = if (useDetailPane) {
        { review ->
            ReviewHandoffs.offer(review)
            selectedTarget = ProfileTarget.Review(review.id)
        }
    } else {
        { review -> viewModel.onAction(ProfileAction.SelectReview(review)) }
    }

    ProfileColorThemeOverride(profileColor = profileColor) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val profile = uiState.profile
            val errorText = uiState.errorMessage
            when {
                uiState.isLoading && profile == null -> {
                    ProfileLoadingSkeleton(name = uiState.targetName, onBackClick = onBackClick)
                }

                uiState.loadFailure == ProfileLoadFailure.UNAVAILABLE && profile == null -> {
                    ProfileUnavailable(name = uiState.targetName, onBackClick = onBackClick)
                }

                uiState.loadFailure == ProfileLoadFailure.NEVER_SAVED && profile == null -> {
                    ProfileStateFrame(name = uiState.targetName, onBackClick = onBackClick) {
                        EmptyState(
                            icon = Icons.Default.CloudOff,
                            title = stringResource(R.string.profile_offline_title),
                            description = uiState.targetName?.let { stringResource(R.string.profile_offline_never_saved_named, it) }
                                ?: stringResource(R.string.profile_offline_never_saved),
                            actionLabel = stringResource(R.string.profile_try_again),
                            actionIcon = Icons.Default.Refresh,
                            onAction = { viewModel.onAction(ProfileAction.Refresh()) }
                        )
                    }
                }

                errorText != null && profile == null -> {
                    ErrorState(
                        message = errorText,
                        onRetry = { viewModel.onAction(ProfileAction.Refresh()) }
                    )
                }

                profile != null -> {
                    ProfileContent(
                        profile = profile,
                        uiState = uiState,
                        scrollToTopRequest = scrollToTopRequest,
                        dockRequest = dockRequest,
                        isOwnProfile = ownProfile,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onAction = viewModel::onAction,
                        onSettingsClick = onNavigateToSettings,
                        onNotificationsClick = onNavigateToNotifications,
                        unreadNotificationCount = uiState.unreadNotificationCount,
                        onMediaClick = effectiveMediaClick,
                        onCharacterClick = effectiveCharacterClick,
                        onStaffClick = effectiveStaffClick,
                        onVoiceActorClick = effectiveVoiceActorClick,
                        onStudioClick = effectiveStudioClick,
                        onUserClick = onUserClick,
                        onThreadClick = effectiveThreadClick,
                        onCommentClick = effectiveCommentClick,
                        onActivityClick = effectiveActivityClick,
                        onLastReplyClick = effectiveLastReplyClick,
                        onReviewClick = effectiveReviewClick,
                        accounts = profileAccounts,
                        onShareCard = onShareCard,
                        onOpenRecap = onOpenRecap,
                        onBackClick = onBackClick,
                        navController = navController,
                        selectedTarget = selectedTarget,
                        onSelectTarget = { selectedTarget = it },
                    )
                }

                else -> {
                    ErrorState(
                        message = if (ownProfile) {
                            stringResource(R.string.profile_unknown_error)
                        } else {
                            stringResource(R.string.profile_user_load_error)
                        },
                        onRetry = { viewModel.onAction(ProfileAction.Refresh()) }
                    )
                }
            }
        }
    }
    }

    val profile = uiState.profile
    if (profile != null && uiState.isEditProfileDialogVisible && ownProfile) {
        EditProfileSheet(
            // Edit the raw markdown source, falling back to rendered HTML only when no raw bio is cached yet.
            about = profile.aboutMarkdown?.takeUnless { it.isBlank() } ?: profile.about.orEmpty(),
            isSaving = uiState.isSavingAbout,
            onSave = { about -> viewModel.onAction(ProfileAction.UpdateAbout(about)) },
            onDismiss = { viewModel.onAction(ProfileAction.SetEditProfileDialogVisible(false)) }
        )
    }

    if (uiState.isUnfollowConfirmVisible && profile != null) {
        UnfollowDialog(
            name = profile.name,
            onConfirm = { viewModel.onAction(ProfileAction.ConfirmUnfollow) },
            onDismiss = { viewModel.onAction(ProfileAction.DismissUnfollow) },
            takesRequests = uiState.takesFollowRequests || profile.takesFollowRequests
        )
    }

    if (uiState.isCancelRequestConfirmVisible && profile != null) {
        CancelFollowRequestDialog(
            name = profile.name,
            onConfirm = { viewModel.onAction(ProfileAction.ConfirmCancelFollowRequest) },
            onDismiss = { viewModel.onAction(ProfileAction.DismissCancelFollowRequest) }
        )
    }

    if (heldPrivatePost != null) {
        PrivatePostDialog(
            onConfirm = { viewModel.onAction(ProfileAction.ConfirmPrivatePost) },
            onDismiss = { viewModel.onAction(ProfileAction.DismissPrivatePost) }
        )
    }

    uiState.followerToRemove?.let { follower ->
        AppAlertDialog(
            onDismissRequest = { viewModel.onAction(ProfileAction.DismissRemoveFollower) },
            title = { Text(stringResource(R.string.profile_remove_follower_title)) },
            text = { Text(stringResource(R.string.profile_remove_follower_body, follower.name)) },
            confirmButton = {
                TextButton(onClick = { viewModel.onAction(ProfileAction.ConfirmRemoveFollower) }) {
                    Text(
                        text = stringResource(R.string.profile_remove_follower_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onAction(ProfileAction.DismissRemoveFollower) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/** AniList answers a private profile and a deleted one with the same 404, so the copy covers both. */
@Composable
private fun ProfileUnavailable(name: String?, onBackClick: (() -> Unit)?) {
    val context = LocalContext.current
    ProfileStateFrame(name = name, onBackClick = onBackClick) {
        EmptyState(
            icon = Icons.Outlined.Lock,
            title = stringResource(R.string.profile_unavailable_title),
            description = name?.let { stringResource(R.string.profile_unavailable_body, it) }
                ?: stringResource(R.string.profile_user_unavailable),
            actionLabel = name?.let { stringResource(R.string.profile_open_on_anilist) },
            actionIcon = name?.let { Icons.AutoMirrored.Filled.OpenInNew },
            onAction = name?.let { { openUrl(context, AniListUrls.userUrl(it)) } }
        )
    }
}

/** A profile that cannot show: the bar says whose it was, the block below says why. */
@Composable
private fun ProfileStateFrame(name: String?, onBackClick: (() -> Unit)?, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .height(64.dp)
                    .padding(start = 4.dp, end = 16.dp)
            ) {
                if (onBackClick != null) BackTrailButton(onClick = onBackClick)
                if (name != null) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(start = if (onBackClick != null) 4.dp else 12.dp)
                    )
                }
            }
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}
