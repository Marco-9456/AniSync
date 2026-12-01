package com.anisync.android.presentation.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.domain.SocialUser
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import com.anisync.android.presentation.components.EmptyState
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.profile.components.CancelFollowRequestDialog

/** The website keeps this list in its account settings, beside blocked users. */
@Composable
fun SentFollowRequestsScreen(
    onBackClick: (() -> Unit)?,
    onUserClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SentFollowRequestsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var toCancel by remember { mutableStateOf<SocialUser?>(null) }

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_sent_follow_requests),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        when {
            uiState.isLoading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                contentAlignment = Alignment.Center
            ) {
                AppCircularProgressIndicator()
            }

            uiState.loadFailed -> EmptyState(
                icon = Icons.Default.CloudOff,
                title = stringResource(R.string.sent_follow_requests_failed),
                description = stringResource(R.string.sent_follow_requests_failed_body),
                actionLabel = stringResource(R.string.sent_follow_requests_retry),
                actionIcon = Icons.Default.Refresh,
                onAction = { viewModel.onAction(SentFollowRequestsAction.Retry) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
            )

            uiState.users.isEmpty() -> EmptyState(
                icon = Icons.Default.Schedule,
                title = stringResource(R.string.sent_follow_requests_empty),
                description = stringResource(R.string.sent_follow_requests_empty_body),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
            )

            else -> {
                SettingsGroup {
                    uiState.users.forEach { user ->
                        SettingsItem(
                            title = user.name,
                            onClick = { onUserClick(user.name) },
                            leadingContent = { UserAvatar(contentDescription = null, size = 40.dp, url = user.avatarUrl) },
                            trailingContent = {
                                OutlinedButton(
                                    onClick = { toCancel = user },
                                    enabled = user.id !in uiState.cancelling
                                ) {
                                    Text(stringResource(R.string.sent_follow_requests_cancel), maxLines = 1)
                                }
                            }
                        )
                    }
                }
                if (uiState.hasNextPage) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (uiState.isLoadingMore) {
                            AppCircularProgressIndicator()
                        } else {
                            TextButton(onClick = { viewModel.onAction(SentFollowRequestsAction.LoadMore) }) {
                                Text(stringResource(R.string.sent_follow_requests_load_more))
                            }
                        }
                    }
                }
            }
        }
    }

    toCancel?.let { user ->
        CancelFollowRequestDialog(
            name = user.name,
            onConfirm = {
                toCancel = null
                viewModel.onAction(SentFollowRequestsAction.Cancel(user))
            },
            onDismiss = { toCancel = null }
        )
    }
}
