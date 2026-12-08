package com.anisync.android.presentation.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Settings
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.domain.FollowRequestNotification
import com.anisync.android.domain.NotificationFilter
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.components.AppPullToRefreshBox
import com.anisync.android.presentation.components.EmptyStateConfigs
import com.anisync.android.presentation.components.IconTooltip
import com.anisync.android.presentation.components.alert.rememberRateLimitedRefresh
import com.anisync.android.presentation.components.ErrorState
import com.anisync.android.presentation.notifications.components.LocalVideoThumbnails
import com.anisync.android.presentation.notifications.components.NotificationGroupCard

@Composable
fun NotificationsScreen(
    onBackClick: () -> Unit,
    onMediaClick: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    onActivityClick: (Int) -> Unit,
    onThreadClick: (threadId: Int, commentId: Int?) -> Unit,
    onStaffClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    // The target open in the two-pane detail (or null); the matching notification card shows the ring.
    selectedTarget: NotificationTarget? = null,
    viewModel: NotificationsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val newEntries = uiState.newEntries
    val earlierEntries = uiState.earlierEntries

    val shouldLoadMore by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 4
        }
    }
    // Keyed on the raw items: a page whose notifications all fold into existing groups adds no row.
    LaunchedEffect(shouldLoadMore, uiState.items.size, uiState.hasNextPage) {
        if (shouldLoadMore && uiState.items.isNotEmpty() && uiState.hasNextPage) {
            viewModel.onAction(NotificationsAction.LoadNextPage)
        }
    }

    val notificationCard: @Composable (NotificationEntry) -> Unit = { entry ->
        CompositionLocalProvider(LocalVideoThumbnails provides viewModel.videoThumbnails) {
            NotificationGroupCard(
                entry = entry,
                onMediaClick = onMediaClick,
                onUserClick = onUserClick,
                onActivityClick = onActivityClick,
                onThreadClick = onThreadClick,
                onStaffClick = onStaffClick,
                onCharacterClick = onCharacterClick,
                selectedTarget = selectedTarget,
                isUnread = entry.isUnread,
                onOpened = { viewModel.onAction(NotificationsAction.MarkRead(entry.key)) },
                onMarkNotificationsRead = { ids ->
                    viewModel.onAction(NotificationsAction.MarkNotificationsRead(ids))
                },
                onAnswerFollowRequest = { userId, accept ->
                    viewModel.onAction(NotificationsAction.AnswerFollowRequest(userId, accept))
                },
                isAnsweringFollowRequest = (entry.representative as? FollowRequestNotification)
                    ?.user?.id in uiState.answeringFollowRequests
            )
        }
    }

    CollapsingTopBarScaffold(
        title = stringResource(R.string.notifications_title),
        onBackClick = onBackClick,
        modifier = modifier,
        scrollableState = listState,
        actions = {
            IconTooltip(stringResource(R.string.settings_notifications)) {
                IconButton(onClick = onSettingsClick) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_notifications)
                    )
                }
            }
        },
        titleTrailing = if (uiState.unreadNotificationCount > 0) {
            { NewCountPill(count = uiState.unreadNotificationCount) }
        } else {
            null
        },
        belowBar = {
            NotificationFilterBar(
                selected = uiState.filter,
                onSelect = { viewModel.onAction(NotificationsAction.SetFilter(it)) }
            )
        }
    ) { topContentPadding ->
        AppPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = rememberRateLimitedRefresh { viewModel.onAction(NotificationsAction.Refresh) },
            modifier = Modifier.fillMaxSize(),
            topInset = topContentPadding
        ) {
            when {
                uiState.isLoading && uiState.entries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding),
                        contentAlignment = Alignment.Center
                    ) { AppCircularProgressIndicator() }
                }
                uiState.errorMessage != null && uiState.entries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding)
                    ) {
                        ErrorState(
                            message = uiState.errorMessage ?: "",
                            onRetry = { viewModel.onAction(NotificationsAction.Retry) }
                        )
                    }
                }
                uiState.entries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding)
                    ) {
                        EmptyStateConfigs.NoNotifications(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = topContentPadding + 8.dp,
                            bottom = 8.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (newEntries.isNotEmpty()) {
                            item(key = "section_new") {
                                NotificationSectionHeader(
                                    label = stringResource(R.string.notifications_section_new),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    MarkAllReadButton(
                                        onClick = {
                                            viewModel.onAction(NotificationsAction.MarkAllRead)
                                        }
                                    )
                                }
                            }
                            items(newEntries, key = { it.key }) { entry ->
                                notificationCard(entry)
                            }
                            if (earlierEntries.isNotEmpty()) {
                                item(key = "section_earlier") {
                                    NotificationSectionHeader(
                                        label = stringResource(
                                            R.string.notifications_section_earlier
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        items(earlierEntries, key = { it.key }) { entry ->
                            notificationCard(entry)
                        }
                        if (uiState.isPaginating) {
                            item(key = "paginating") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppCircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "14 new" beside the screen title. Counts unread notifications across visible rows. */
@Composable
private fun NewCountPill(count: Int) {
    val amount = if (count > 99) {
        stringResource(R.string.notifications_new_count_overflow)
    } else {
        count.toString()
    }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = stringResource(R.string.notifications_new_count, amount),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

/**
 * NEW / EARLIER divider. The 10dp above and below lands on the design's 20dp once the list's own
 * 10dp item spacing is added.
 */
@Composable
private fun NotificationSectionHeader(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = color,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
        trailing?.invoke()
    }
}

/** Sits next to what it acts on rather than in the app bar, and only exists while a NEW run does. */
@Composable
private fun MarkAllReadButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.notifications_mark_all_read),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * The inbox's filters in AniList's order. Activity and Forum hold subsections, which open in a row
 * of their own while the section is chosen, the way the website's sections expand. A chosen
 * subsection tapped again goes back to its whole section.
 */
@Composable
private fun NotificationFilterBar(
    selected: NotificationFilter,
    onSelect: (NotificationFilter) -> Unit
) {
    val section = selected.section
    // The row keeps the last section's subsections while it folds away.
    var expanded by remember { mutableStateOf(section) }
    if (section.children.isNotEmpty()) expanded = section
    val motion = MaterialTheme.motionScheme

    Column(modifier = Modifier.fillMaxWidth()) {
        FilterChipRow(modifier = Modifier.padding(vertical = 8.dp)) {
            NotificationFilter.sections.forEach { filter ->
                val opens = filter.children.isNotEmpty()
                FilterChip(
                    selected = filter == section,
                    onClick = { onSelect(filter) },
                    label = { Text(stringResource(filter.labelRes())) },
                    trailingIcon = if (opens) {
                        {
                            val turn by animateFloatAsState(
                                targetValue = if (filter == section) 180f else 0f,
                                animationSpec = motion.fastSpatialSpec(),
                                label = "NotificationSectionChevron"
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(FilterChipDefaults.IconSize)
                                    .rotate(turn)
                            )
                        }
                    } else {
                        null
                    }
                )
            }
        }
        AnimatedVisibility(
            visible = section.children.isNotEmpty(),
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.defaultEffectsSpec())
        ) {
            // The icon set has no mirrored version of this arrow, so it is turned by hand.
            val mirror = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
            FilterChipRow(modifier = Modifier.padding(bottom = 8.dp)) {
                Icon(
                    imageVector = Icons.Default.SubdirectoryArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .size(18.dp)
                        .scale(scaleX = mirror, scaleY = 1f)
                )
                expanded.children.forEach { child ->
                    FilterChip(
                        selected = child == selected,
                        onClick = { onSelect(if (child == selected) expanded else child) },
                        label = { Text(stringResource(child.labelRes())) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .then(modifier)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

private fun NotificationFilter.labelRes(): Int = when (this) {
    NotificationFilter.ALL -> R.string.notifications_filter_all
    NotificationFilter.AIRING -> R.string.notifications_filter_airing
    NotificationFilter.ACTIVITY -> R.string.notifications_filter_activity
    NotificationFilter.ACTIVITY_MESSAGES -> R.string.notifications_filter_messages
    NotificationFilter.ACTIVITY_MENTIONS, NotificationFilter.FORUM_MENTIONS -> R.string.notifications_filter_mentions
    NotificationFilter.ACTIVITY_REPLIES, NotificationFilter.FORUM_REPLIES -> R.string.notifications_filter_replies
    NotificationFilter.ACTIVITY_LIKES, NotificationFilter.FORUM_LIKES -> R.string.notifications_filter_likes
    NotificationFilter.FORUM -> R.string.notifications_filter_forum
    NotificationFilter.FOLLOWS -> R.string.notifications_filter_follows
    NotificationFilter.MEDIA -> R.string.notifications_filter_media
    NotificationFilter.SUBMISSIONS -> R.string.notifications_filter_submissions
}
