package com.anisync.android.presentation.notifications.components

import android.content.Context
import android.content.res.Resources
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import com.anisync.android.R
import com.anisync.android.data.media.VideoThumbnailCache
import com.anisync.android.data.media.formatVideoDuration
import com.anisync.android.domain.ActivityKind
import com.anisync.android.domain.ActivityLikeNotification
import com.anisync.android.domain.ActivityMentionNotification
import com.anisync.android.domain.ActivityMessageNotification
import com.anisync.android.domain.ActivityReplyLikeNotification
import com.anisync.android.domain.ActivityReplyNotification
import com.anisync.android.domain.ActivityReplySubscribedNotification
import com.anisync.android.domain.ActivitySnapshot
import com.anisync.android.domain.AiringNotification
import com.anisync.android.domain.CharacterSubmissionUpdateNotification
import com.anisync.android.domain.FollowRequestAcceptedNotification
import com.anisync.android.domain.FollowRequestNotification
import com.anisync.android.domain.FollowingNotification
import com.anisync.android.domain.MediaDataChangeNotification
import com.anisync.android.domain.MediaDeletionNotification
import com.anisync.android.domain.MediaMergeNotification
import com.anisync.android.domain.MediaSubmissionUpdateNotification
import com.anisync.android.domain.RelatedMediaAdditionNotification
import com.anisync.android.domain.StaffSubmissionUpdateNotification
import com.anisync.android.domain.ThreadCommentLikeNotification
import com.anisync.android.domain.ThreadCommentMentionNotification
import com.anisync.android.domain.ThreadCommentReplyNotification
import com.anisync.android.domain.ThreadCommentSubscribedNotification
import com.anisync.android.domain.ThreadLikeNotification
import com.anisync.android.domain.UnknownNotification
import com.anisync.android.domain.User
import com.anisync.android.domain.parser.RichTextPlainText
import com.anisync.android.domain.parser.RichTextPreview
import com.anisync.android.domain.parser.RichTextPreviewMedia
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.components.formatRelativeTimeSeconds
import com.anisync.android.presentation.details.offerTitleHandoff
import com.anisync.android.presentation.notifications.EventBreakdownItem
import com.anisync.android.presentation.notifications.ExpandedNotificationRow
import com.anisync.android.presentation.notifications.NotificationEntry
import com.anisync.android.presentation.notifications.NotificationEventKind
import com.anisync.android.presentation.notifications.NotificationGroupKind
import com.anisync.android.presentation.notifications.NotificationTarget
import com.anisync.android.presentation.notifications.buildExpandedRows
import com.anisync.android.presentation.util.selectedPaneItem
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.emphasis
import com.anisync.android.util.getQuantityStringOrDefault

@Composable
fun NotificationGroupCard(
    entry: NotificationEntry,
    onMediaClick: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    onActivityClick: (Int) -> Unit,
    onThreadClick: (threadId: Int, commentId: Int?) -> Unit,
    modifier: Modifier = Modifier,
    onStaffClick: (Int) -> Unit = {},
    onCharacterClick: (Int) -> Unit = {},
    selectedTarget: NotificationTarget? = null,
    isUnread: Boolean = false,
    onOpened: () -> Unit = {},
    onMarkNotificationsRead: (List<Int>) -> Unit = {},
    onAnswerFollowRequest: (userId: Int, accept: Boolean) -> Unit = { _, _ -> },
    isAnsweringFollowRequest: Boolean = false
) {
    val res = LocalResources.current
    val context = LocalContext.current
    val payload = remember(entry, res) { entry.toPayload(res, context) }
    val expandedRows = remember(entry) { buildExpandedRows(entry) }
    val isExpandableGroup = expandedRows.isNotEmpty()

    val openSubject: (() -> Unit)? = if (payload.hasSubject) {
        {
            if (!entry.isGrouped) onOpened()
            payload.openSubject(onMediaClick, onStaffClick, onCharacterClick)
        }
    } else {
        null
    }

    // Tapping an avatar on a grouped or post-centred card opens that profile without marking
    // unrelated unread activity notifications read. Single user-target rows still mark read.
    val openAvatarUser: (String) -> Unit = { username ->
        if (payload.avatarTapMarksRead) onOpened()
        onUserClick(username)
    }

    var expanded by rememberSaveable(entry.key) { mutableStateOf(false) }
    val containerColor = if (isUnread) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val insetColor = if (isUnread) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val insetTileColor = if (isUnread) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val unreadLabel = stringResource(R.string.a11y_notification_unread)

    Card(
        onClick = {
            if (payload.expandableNote) {
                onOpened()
                expanded = !expanded
            } else if (entry.groupKind == NotificationGroupKind.FOLLOWS && isExpandableGroup) {
                expanded = !expanded
            } else {
                onOpened()
                payload.handleClick(
                    onMediaClick, onUserClick, onActivityClick, onThreadClick, onStaffClick, onCharacterClick
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .selectedPaneItem(payload.isSelectedBy(entry, selectedTarget), MaterialTheme.shapes.large)
            .semantics { if (isUnread) stateDescription = unreadLabel },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        if (payload.leadingMediaCover != null) {
            MediaCardBody(
                entry = entry,
                payload = payload,
                expanded = expanded,
                isUnread = isUnread,
                onSubjectClick = openSubject
            )
        } else {
            SocialCardBody(
                entry = entry,
                payload = payload,
                expanded = expanded,
                isExpandableGroup = isExpandableGroup,
                expandedRows = expandedRows,
                isUnread = isUnread,
                containerColor = containerColor,
                insetColor = insetColor,
                insetTileColor = insetTileColor,
                selectedTarget = selectedTarget,
                onToggleGroupExpand = { expanded = !expanded },
                onSubjectClick = openSubject,
                onAvatarUserClick = openAvatarUser,
                onSubRowClick = { row ->
                    when (row) {
                        is ExpandedNotificationRow.Event -> {
                            when {
                                row.threadId != null -> {
                                    onMarkNotificationsRead(row.notificationIds)
                                    onThreadClick(row.threadId, row.commentId)
                                }
                                row.kind == NotificationEventKind.FOLLOW -> {
                                    onMarkNotificationsRead(row.notificationIds)
                                    row.actor?.name?.let(onUserClick)
                                }
                                payload.activityId != null -> {
                                    onOpened()
                                    onActivityClick(payload.activityId)
                                }
                                else -> row.actor?.name?.let(onUserClick)
                            }
                        }
                        is ExpandedNotificationRow.CollapsedSummary -> {
                            onOpened()
                            payload.handleClick(
                                onMediaClick, onUserClick, onActivityClick, onThreadClick, onStaffClick, onCharacterClick
                            )
                        }
                    }
                },
                onSubRowAvatarClick = { row ->
                    if (row.kind == NotificationEventKind.FOLLOW) {
                        onMarkNotificationsRead(row.notificationIds)
                    }
                    row.actor?.name?.let(onUserClick)
                },
                onAnswerFollowRequest = { userId, accept ->
                    onOpened()
                    onAnswerFollowRequest(userId, accept)
                },
                isAnsweringFollowRequest = isAnsweringFollowRequest
            )
        }
    }
}

@Composable
private fun TimestampCluster(timestampSeconds: Int, isUnread: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isUnread) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = formatRelativeTimeSeconds(
                LocalResources.current,
                timestampSeconds.toLong()
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (isUnread) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ExpandAffordance(
    expanded: Boolean,
    collapsedLabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    val label = if (expanded) {
        stringResource(R.string.notifications_group_show_less)
    } else {
        collapsedLabel ?: stringResource(R.string.show_more)
    }
    val base = Modifier.padding(top = 8.dp)
    val rowMod = if (onClick != null) {
        base
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = 8.dp, top = 4.dp, bottom = 4.dp)
    } else {
        base
    }
    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun MediaCardBody(
    entry: NotificationEntry,
    payload: GroupPayload,
    expanded: Boolean,
    isUnread: Boolean,
    onSubjectClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        MediaCoverThumb(
            url = payload.leadingMediaCover!!,
            onClick = onSubjectClick
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = payload.headline,
                style = MaterialTheme.typography.titleSmall.emphasis(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            SubtitleSlots(payload = payload, expanded = expanded)
            payload.episodeCountPill?.let { countLabel ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            if (payload.expandableNote) {
                ExpandAffordance(expanded)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        TimestampCluster(timestampSeconds = entry.representative.createdAt, isUnread = isUnread)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SocialCardBody(
    entry: NotificationEntry,
    payload: GroupPayload,
    expanded: Boolean,
    isExpandableGroup: Boolean,
    expandedRows: List<ExpandedNotificationRow>,
    isUnread: Boolean,
    containerColor: Color,
    insetColor: Color,
    insetTileColor: Color,
    selectedTarget: NotificationTarget?,
    onToggleGroupExpand: () -> Unit,
    onSubjectClick: (() -> Unit)?,
    onAvatarUserClick: (String) -> Unit,
    onSubRowClick: (ExpandedNotificationRow) -> Unit,
    onSubRowAvatarClick: (ExpandedNotificationRow.Event) -> Unit,
    onAnswerFollowRequest: (userId: Int, accept: Boolean) -> Unit,
    isAnsweringFollowRequest: Boolean
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NotificationLeading(
                payload = payload,
                onSubjectClick = onSubjectClick,
                onUserClick = onAvatarUserClick,
                containerColor = containerColor
            )
            Spacer(modifier = Modifier.weight(1f))
            TimestampCluster(timestampSeconds = entry.representative.createdAt, isUnread = isUnread)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = payload.headline,
            style = MaterialTheme.typography.titleSmall.emphasis(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )

        if (entry.isMixed && entry.breakdown.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            BreakdownPillRow(entry.breakdown)
        }

        if (payload.insetContext != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val hideThreadCommentInContext = expanded && entry.groupKind == NotificationGroupKind.THREAD
            InsetContextCard(
                contextData = if (hideThreadCommentInContext) {
                    payload.insetContext.copy(
                        bodyPlain = null,
                        bodyHtml = null,
                        mediaPreview = null,
                        authorPrefix = null
                    )
                } else {
                    payload.insetContext
                },
                containerColor = insetColor,
                tileColor = insetTileColor,
                onCoverClick = onSubjectClick
            )
        } else {
            SubtitleSlots(payload = payload, expanded = expanded)
        }

        if (payload.expandableNote) {
            ExpandAffordance(expanded)
        }

        if (isExpandableGroup && expanded) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            ExpandedBreakdownList(
                entry = entry,
                rows = expandedRows,
                isUnread = isUnread,
                cardContainerColor = containerColor,
                selectedTarget = selectedTarget,
                onRowClick = onSubRowClick,
                onAvatarClick = onSubRowAvatarClick
            )
        }

        if (isExpandableGroup) {
            ExpandAffordance(
                expanded = expanded,
                collapsedLabel = payload.groupExpandLabel,
                onClick = onToggleGroupExpand
            )
        }

        payload.followRequestUserId?.let { userId ->
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onAnswerFollowRequest(userId, true) },
                    enabled = !isAnsweringFollowRequest
                ) {
                    Text(stringResource(R.string.follow_request_accept))
                }
                OutlinedButton(
                    onClick = { onAnswerFollowRequest(userId, false) },
                    enabled = !isAnsweringFollowRequest
                ) {
                    Text(stringResource(R.string.follow_request_decline))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BreakdownPillRow(items: List<EventBreakdownItem>) {
    val res = LocalResources.current
    val context = LocalContext.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { item ->
            val (bg, fg, icon) = eventKindVisuals(item.kind, isPill = true)
            val label = breakdownLabel(res, context, item)
            Surface(
                color = bg,
                contentColor = fg,
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun InsetContextCard(
    contextData: InsetContextData,
    containerColor: Color,
    tileColor: Color,
    onCoverClick: (() -> Unit)?
) {
    val res = LocalResources.current
    val context = LocalContext.current

    val preview = contextData.mediaPreview ?: contextData.bodyHtml
        ?.takeIf { it.isNotBlank() }
        ?.let { remember(it) { RichTextPlainText.preview(it) } }

    val media = preview?.media
    val rawExcerpt = preview?.text?.takeIf { it.isNotBlank() }
        ?: contextData.bodyPlain?.takeIf { it.isNotBlank() }

    if (contextData.title == null && rawExcerpt == null && contextData.coverUrl == null && media == null) return

    var videoThumb by remember(media) {
        mutableStateOf(
            if (media is RichTextPreviewMedia.Video) VideoThumbnailCache.peek(media.url) else null
        )
    }
    if (media is RichTextPreviewMedia.Video) {
        LaunchedEffect(media.url) {
            if (videoThumb == null) {
                videoThumb = VideoThumbnailCache.getOrLoad(context, media.url)
            }
        }
    }

    val useQuoteBar = contextData.coverUrl == null && media == null

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (useQuoteBar) Modifier.height(IntrinsicSize.Min) else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                contextData.coverUrl != null -> {
                    val base = Modifier
                        .size(width = 34.dp, height = 48.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(tileColor)
                    val mod = if (onCoverClick != null) base.clickable(onClick = onCoverClick) else base
                    AsyncImage(
                        model = contextData.coverUrl,
                        contentDescription = contextData.title,
                        contentScale = ContentScale.Crop,
                        modifier = mod
                    )
                }
                media is RichTextPreviewMedia.Video -> {
                    VideoPreviewThumb(
                        imageFile = videoThumb?.imageFile,
                        count = media.count,
                        tileColor = tileColor
                    )
                }
                media is RichTextPreviewMedia.YouTube -> {
                    YouTubePreviewThumb(
                        thumbnailUrl = media.thumbnailUrl,
                        count = media.count,
                        tileColor = tileColor
                    )
                }
                media is RichTextPreviewMedia.Image -> {
                    ImagePreviewThumb(
                        url = media.url,
                        isGif = media.isGif,
                        count = media.count,
                        tileColor = tileColor
                    )
                }
                media is RichTextPreviewMedia.Spoiler -> {
                    SpoilerPreviewTile(tileColor = tileColor)
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val formattedExcerpt = rawExcerpt?.let { body ->
                    val prefix = contextData.authorPrefix
                    if (prefix != null) {
                        res.getString(R.string.notifications_media_author_prefix, prefix, body)
                    } else {
                        body
                    }
                }

                if (contextData.title != null) {
                    Text(
                        text = contextData.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val secondaryLine = formattedExcerpt ?: media?.let { m ->
                        val base = mediaSummaryLabel(res, context, m, videoThumb?.durationMs)
                        val prefix = contextData.authorPrefix
                        if (prefix != null) {
                            res.getString(R.string.notifications_media_author_prefix, prefix, base)
                        } else {
                            base
                        }
                    }
                    secondaryLine?.let { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (formattedExcerpt != null) {
                    Text(
                        text = formattedExcerpt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (media != null) {
                    Text(
                        text = mediaPrimaryLabel(res, context, media),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = when (media) {
                        is RichTextPreviewMedia.Video -> videoThumb?.durationMs?.let(::formatVideoDuration)
                        is RichTextPreviewMedia.Spoiler -> media.label
                        else -> null
                    }
                    metaLine?.let { meta ->
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPreviewThumb(
    imageFile: java.io.File?,
    count: Int,
    tileColor: Color
) {
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        if (imageFile != null) {
            AsyncImage(
                model = imageFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Color.Black.copy(alpha = 0.62f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        if (count > 1) {
            ThumbCornerBadge(
                text = "+${count - 1}",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
            )
        }
    }
}

@Composable
private fun YouTubePreviewThumb(
    thumbnailUrl: String,
    count: Int,
    tileColor: Color
) {
    var loaded by remember(thumbnailUrl) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { loaded = true },
            onError = { loaded = false },
            modifier = Modifier.fillMaxSize()
        )
        if (loaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Color.Black.copy(alpha = 0.62f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        if (count > 1) {
            ThumbCornerBadge(
                text = "+${count - 1}",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
            )
        }
    }
}

@Composable
private fun ImagePreviewThumb(
    url: String,
    isGif: Boolean,
    count: Int,
    tileColor: Color
) {
    val context = LocalContext.current
    val request = remember(context, url, isGif) {
        ImageRequest.Builder(context)
            .data(url)
            .apply { if (isGif) repeatCount(0) }
            .build()
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        val badgeText = when {
            count > 1 -> "+${count - 1}"
            isGif -> stringResource(R.string.notifications_media_gif_badge)
            else -> null
        }
        if (badgeText != null) {
            ThumbCornerBadge(
                text = badgeText,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
            )
        }
    }
}

@Composable
private fun SpoilerPreviewTile(tileColor: Color) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.VisibilityOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ThumbCornerBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.74f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ExpandedBreakdownList(
    entry: NotificationEntry,
    rows: List<ExpandedNotificationRow>,
    isUnread: Boolean,
    cardContainerColor: Color,
    selectedTarget: NotificationTarget?,
    onRowClick: (ExpandedNotificationRow) -> Unit,
    onAvatarClick: (ExpandedNotificationRow.Event) -> Unit
) {
    val res = LocalResources.current
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEach { row ->
            when (row) {
                is ExpandedNotificationRow.Event -> {
                    val isSelectedSubRow = selectedTarget is NotificationTarget.Thread &&
                        row.threadId != null &&
                        selectedTarget.threadId == row.threadId &&
                        selectedTarget.commentId == row.commentId
                    ExpandedEventSubRow(
                        row = row,
                        isUnread = isUnread,
                        isSelected = isSelectedSubRow,
                        cardContainerColor = cardContainerColor,
                        text = expandedEventText(res, row),
                        onClick = { onRowClick(row) },
                        onAvatarClick = { onAvatarClick(row) }
                    )
                }
                is ExpandedNotificationRow.CollapsedSummary -> {
                    ExpandedSummarySubRow(
                        row = row,
                        isUnread = isUnread,
                        cardContainerColor = cardContainerColor,
                        text = expandedSummaryText(res, context, entry, row),
                        onClick = { onRowClick(row) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedEventSubRow(
    row: ExpandedNotificationRow.Event,
    isUnread: Boolean,
    isSelected: Boolean,
    cardContainerColor: Color,
    text: AnnotatedString,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit
) {
    val preview = row.htmlExcerpt
        ?.takeIf { it.isNotBlank() }
        ?.let { remember(it) { RichTextPlainText.preview(it) } }
    val excerpt = preview?.text?.takeIf { it.isNotBlank() }
    val mediaOnly = if (excerpt == null) preview?.media else null
    val hasSecondary = excerpt != null || mediaOnly != null

    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = if (hasSecondary) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.size(30.dp)) {
            UserAvatar(
                url = row.actor?.avatarUrl,
                contentDescription = row.actor?.name,
                size = 28.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clickable(enabled = row.actor != null, onClick = onAvatarClick)
            )
            TypeBadge(
                kind = row.kind,
                size = 15.dp,
                iconSize = 9.dp,
                borderWidth = 1.5.dp,
                borderColor = cardContainerColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TimestampCluster(timestampSeconds = row.createdAt, isUnread = isUnread)
            }
            if (excerpt != null) {
                Text(
                    text = excerpt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (mediaOnly != null) {
                SubRowMediaLine(media = mediaOnly)
            }
        }
    }
}

@Composable
private fun SubRowMediaLine(media: RichTextPreviewMedia) {
    val res = LocalResources.current
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (media) {
            is RichTextPreviewMedia.Image -> {
                val request = remember(context, media.url, media.isGif) {
                    ImageRequest.Builder(context)
                        .data(media.url)
                        .apply { if (media.isGif) repeatCount(0) }
                        .build()
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            is RichTextPreviewMedia.Video,
            is RichTextPreviewMedia.YouTube -> {
                Icon(
                    imageVector = Icons.Default.PlayCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
            }
            is RichTextPreviewMedia.Spoiler -> {
                Icon(
                    imageVector = Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Text(
            text = mediaSummaryLabel(res, context, media, durationMs = null),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExpandedSummarySubRow(
    row: ExpandedNotificationRow.CollapsedSummary,
    isUnread: Boolean,
    cardContainerColor: Color,
    text: AnnotatedString,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (row.actors.isNotEmpty()) {
            val visible = row.actors.take(3)
            val size = 22.dp
            val step = 12.dp
            Box(
                modifier = Modifier.width(size + step * (visible.size - 1)),
                contentAlignment = Alignment.CenterStart
            ) {
                visible.asReversed().forEachIndexed { reversedIdx, actor ->
                    val actualIdx = visible.size - 1 - reversedIdx
                    UserAvatar(
                        url = actor.avatarUrl,
                        contentDescription = actor.name,
                        size = size,
                        modifier = Modifier.padding(start = step * actualIdx),
                        borderWidth = 1.5.dp,
                        borderColor = cardContainerColor
                    )
                }
            }
        } else {
            TypeBadge(
                kind = if (row.likesCount > 0) NotificationEventKind.LIKE else NotificationEventKind.COMMENT,
                size = 22.dp,
                iconSize = 12.dp,
                borderWidth = 0.dp,
                borderColor = Color.Transparent
            )
        }

        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TimestampCluster(timestampSeconds = row.createdAt, isUnread = isUnread)
    }
}

@Composable
private fun TypeBadge(
    kind: NotificationEventKind,
    size: Dp,
    iconSize: Dp,
    borderWidth: Dp,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = eventKindVisuals(kind, isPill = false)
    val base = modifier
        .size(size)
        .clip(CircleShape)
        .background(bg)
    val mod = if (borderWidth > 0.dp) {
        base.border(borderWidth, borderColor, CircleShape)
    } else {
        base
    }
    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun eventKindVisuals(
    kind: NotificationEventKind,
    isPill: Boolean
): Triple<Color, Color, ImageVector> = when (kind) {
    NotificationEventKind.MENTION -> Triple(
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer,
        Icons.Default.AlternateEmail
    )
    NotificationEventKind.REPLY -> Triple(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer,
        Icons.AutoMirrored.Filled.Chat
    )
    NotificationEventKind.MESSAGE -> Triple(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer,
        Icons.Default.Mail
    )
    NotificationEventKind.COMMENT -> Triple(
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer,
        Icons.Default.Forum
    )
    NotificationEventKind.LIKE -> if (isPill) {
        Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Favorite
        )
    } else {
        Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.Favorite
        )
    }
    NotificationEventKind.FOLLOW -> Triple(
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer,
        Icons.Default.PersonAdd
    )
}

@Composable
private fun SubtitleSlots(payload: GroupPayload, expanded: Boolean = false) {
    val plain = payload.subtitlePlain
    val bodyExcerpt = payload.subtitleHtml
        ?.takeIf { it.isNotBlank() }
        ?.let { remember(it) { htmlToPlainExcerpt(it) } }
        ?.takeIf { it.isNotBlank() }
    if (plain == null && bodyExcerpt == null) return
    val maxLines = if (expanded) Int.MAX_VALUE else 2

    if (plain != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = plain,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (bodyExcerpt != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = bodyExcerpt,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun htmlToPlainExcerpt(html: String): String = RichTextPlainText.excerpt(html)

@Composable
private fun NotificationLeading(
    payload: GroupPayload,
    onSubjectClick: (() -> Unit)?,
    onUserClick: (String) -> Unit,
    containerColor: Color
) {
    val avatarSize = 44.dp
    when {
        payload.leadingMediaCover != null -> {
            MediaCoverThumb(
                url = payload.leadingMediaCover,
                onClick = onSubjectClick
            )
        }
        payload.actors.isNotEmpty() -> {
            StackedAvatars(
                actors = payload.actors,
                onUserClick = onUserClick,
                size = avatarSize,
                overlapColor = containerColor,
                badgeKind = payload.avatarBadgeKind
            )
        }
        payload.fallbackIcon != null -> {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = payload.fallbackIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun StackedAvatars(
    actors: List<User>,
    onUserClick: (String) -> Unit,
    size: Dp,
    overlapColor: Color,
    badgeKind: NotificationEventKind? = null,
    maxVisible: Int = 3
) {
    val visible = actors.take(maxVisible)
    val overflow = (actors.size - maxVisible).coerceAtLeast(0)
    val step = size * 0.6f

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.CenterStart) {
            visible.asReversed().forEachIndexed { reversedIdx, actor ->
                val actualIdx = visible.size - 1 - reversedIdx
                UserAvatar(
                    url = actor.avatarUrl,
                    contentDescription = actor.name,
                    size = size,
                    modifier = Modifier
                        .padding(start = step * actualIdx)
                        .clickable { onUserClick(actor.name) },
                    borderWidth = if (visible.size > 1) 2.dp else 0.dp,
                    borderColor = overlapColor
                )
            }
            if (badgeKind != null) {
                TypeBadge(
                    kind = badgeKind,
                    size = 20.dp,
                    iconSize = 11.dp,
                    borderWidth = 2.dp,
                    borderColor = overlapColor,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 2.dp)
                )
            }
        }

        if (overflow > 0) {
            Spacer(modifier = Modifier.width(if (badgeKind != null) 10.dp else 6.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "+$overflow",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun MediaCoverThumb(url: String, onClick: (() -> Unit)?) {
    val base = Modifier
        .size(width = 44.dp, height = 60.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
    val mod = if (onClick != null) base.clickable(onClick = onClick) else base
    Box(modifier = mod) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

// ---------- Domain to display payload ----------

private data class InsetContextData(
    val title: String? = null,
    val bodyPlain: String? = null,
    val bodyHtml: String? = null,
    val coverUrl: String? = null,
    val mediaPreview: RichTextPreview? = null,
    val authorPrefix: String? = null,
)

private data class GroupPayload(
    val headline: String,
    val subtitlePlain: String? = null,
    val subtitleHtml: String? = null,
    val insetContext: InsetContextData? = null,
    val episodeCountPill: String? = null,
    val groupExpandLabel: String? = null,
    val avatarBadgeKind: NotificationEventKind? = null,
    val avatarTapMarksRead: Boolean = false,
    val actors: List<User> = emptyList(),
    val fallbackIcon: ImageVector? = null,
    val leadingMediaCover: String? = null,
    val activityId: Int? = null,
    val mediaId: Int? = null,
    val mediaTitle: String? = null,
    val mediaType: MediaType? = null,
    val staffId: Int? = null,
    val characterId: Int? = null,
    val threadId: Int? = null,
    val threadCommentId: Int? = null,
    val userName: String? = null,
    val expandableNote: Boolean = false,
    val followRequestUserId: Int? = null
) {
    fun handleClick(
        onMediaClick: (Int) -> Unit,
        onUserClick: (String) -> Unit,
        onActivityClick: (Int) -> Unit,
        onThreadClick: (Int, Int?) -> Unit,
        onStaffClick: (Int) -> Unit,
        onCharacterClick: (Int) -> Unit
    ) {
        when {
            activityId != null -> onActivityClick(activityId)
            threadId != null -> onThreadClick(threadId, threadCommentId)
            hasSubject -> openSubject(onMediaClick, onStaffClick, onCharacterClick)
            userName != null -> onUserClick(userName)
        }
    }

    val hasSubject: Boolean get() = mediaId != null || staffId != null || characterId != null

    fun openSubject(
        onMediaClick: (Int) -> Unit,
        onStaffClick: (Int) -> Unit,
        onCharacterClick: (Int) -> Unit
    ) {
        when {
            mediaId != null -> {
                mediaTitle?.let {
                    offerTitleHandoff(mediaId, it, leadingMediaCover ?: insetContext?.coverUrl, type = mediaType)
                }
                onMediaClick(mediaId)
            }
            staffId != null -> onStaffClick(staffId)
            characterId != null -> onCharacterClick(characterId)
        }
    }

    fun isSelectedBy(entry: NotificationEntry, target: NotificationTarget?): Boolean = when {
        target == null -> false
        activityId != null -> target is NotificationTarget.Activity && target.activityId == activityId
        threadId != null -> target is NotificationTarget.Thread &&
            target.threadId == threadId &&
            (entry.isGrouped || target.commentId == threadCommentId)
        entry.groupKind == NotificationGroupKind.FOLLOWS ->
            target is NotificationTarget.Profile && entry.actors.any { it.name == target.username }
        mediaId != null -> target is NotificationTarget.Media && target.mediaId == mediaId
        staffId != null -> target is NotificationTarget.Staff && target.staffId == staffId
        characterId != null ->
            target is NotificationTarget.Character && target.characterId == characterId
        userName != null -> target is NotificationTarget.Profile && target.username == userName
        else -> false
    }
}

private fun NotificationEntry.toPayload(res: Resources, context: Context): GroupPayload {
    if (isGrouped) {
        when (groupKind) {
            NotificationGroupKind.ACTIVITY -> return groupedActivityPayload(res, context)
            NotificationGroupKind.THREAD -> return groupedThreadPayload(res, context)
            NotificationGroupKind.FOLLOWS -> return groupedFollowsPayload(res, context)
            NotificationGroupKind.AIRING -> return groupedAiringPayload(res, context)
            NotificationGroupKind.SINGLE -> Unit
        }
    }

    val rep = representative
    return when (rep) {
        is AiringNotification -> GroupPayload(
            headline = rep.media?.title ?: res.getString(R.string.notification_media_title_fallback),
            subtitlePlain = res.getString(R.string.notifications_item_episode, rep.episode),
            leadingMediaCover = rep.media?.coverUrl,
            mediaTitle = rep.media?.title,
            mediaType = rep.media?.type,
            fallbackIcon = Icons.Default.PlayCircleOutline,
            mediaId = rep.media?.id
        )
        is FollowingNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_following, actorName(res, rep.user)),
            avatarBadgeKind = NotificationEventKind.FOLLOW,
            avatarTapMarksRead = true,
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.Person,
            userName = rep.user?.name
        )
        is FollowRequestNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_follow_request, actorName(res, rep.user)),
            avatarBadgeKind = NotificationEventKind.FOLLOW,
            avatarTapMarksRead = true,
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.PersonAdd,
            userName = rep.user?.name,
            followRequestUserId = rep.user?.id?.takeIf { rep.pending }
        )
        is FollowRequestAcceptedNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_follow_request_accepted, actorName(res, rep.user)),
            avatarBadgeKind = NotificationEventKind.FOLLOW,
            avatarTapMarksRead = true,
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.Person,
            userName = rep.user?.name
        )
        is ActivityLikeNotification -> singleActivityPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.LIKE,
            headline = res.getString(
                R.string.notifications_item_liked_activity,
                actorName(res, rep.user),
                activityNoun(res, rep.activity)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityReplyLikeNotification -> singleActivityPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.LIKE,
            headline = res.getString(R.string.notifications_item_liked_reply, actorName(res, rep.user)),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityReplyNotification -> singleActivityPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.REPLY,
            headline = res.getString(
                R.string.notifications_item_replied_activity,
                actorName(res, rep.user),
                activityNoun(res, rep.activity)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityReplySubscribedNotification -> singleActivityPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.REPLY,
            headline = res.getString(
                R.string.notifications_item_replied_subscribed,
                actorName(res, rep.user)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityMentionNotification -> singleActivityPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.MENTION,
            headline = res.getString(
                R.string.notifications_item_mentioned_activity,
                actorName(res, rep.user),
                activityNoun(res, rep.activity, indefinite = true)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityMessageNotification -> {
            val name = actorName(res, rep.user)
            val preview = rep.messagePreview?.takeIf { it.isNotBlank() }?.let(RichTextPlainText::preview)
            GroupPayload(
                headline = res.getString(R.string.notifications_item_message, name),
                subtitlePlain = preview?.takeIf { it.media == null }?.text?.takeIf { it.isNotBlank() },
                insetContext = preview?.takeIf { it.media != null }?.let { InsetContextData(mediaPreview = it) },
                avatarBadgeKind = NotificationEventKind.MESSAGE,
                actors = listOfNotNull(rep.user),
                fallbackIcon = Icons.Default.Person,
                activityId = rep.activityId,
                userName = name
            )
        }
        is ThreadLikeNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_liked_thread, actorName(res, rep.user)),
            subtitlePlain = rep.threadTitle.takeIf { it.isNotBlank() },
            avatarBadgeKind = NotificationEventKind.LIKE,
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.Person,
            threadId = rep.threadId
        )
        is ThreadCommentLikeNotification -> threadCommentPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.LIKE,
            headline = res.getString(R.string.notifications_item_liked_comment, actorName(res, rep.user)),
            threadTitle = rep.threadTitle,
            threadId = rep.threadId,
            commentId = rep.commentId,
            html = rep.commentPreview
        )
        is ThreadCommentReplyNotification -> threadCommentPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.REPLY,
            headline = res.getString(R.string.notifications_item_replied_comment, actorName(res, rep.user)),
            threadTitle = rep.threadTitle,
            threadId = rep.threadId,
            commentId = rep.commentId,
            html = rep.commentPreview
        )
        is ThreadCommentSubscribedNotification -> threadCommentPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.COMMENT,
            headline = res.getString(R.string.notifications_item_commented_subscribed, actorName(res, rep.user)),
            threadTitle = rep.threadTitle,
            threadId = rep.threadId,
            commentId = rep.commentId,
            html = rep.commentPreview
        )
        is ThreadCommentMentionNotification -> threadCommentPayload(
            user = rep.user,
            badgeKind = NotificationEventKind.MENTION,
            headline = res.getString(R.string.notifications_item_mentioned_comment, actorName(res, rep.user)),
            threadTitle = rep.threadTitle,
            threadId = rep.threadId,
            commentId = rep.commentId,
            html = rep.commentPreview
        )
        is RelatedMediaAdditionNotification -> GroupPayload(
            headline = rep.media?.title
                ?: res.getString(R.string.notifications_item_media_added_fallback),
            subtitlePlain = rep.context.trim()
                .ifEmpty { res.getString(R.string.notifications_item_media_added_context) },
            leadingMediaCover = rep.media?.coverUrl,
            mediaTitle = rep.media?.title,
            mediaType = rep.media?.type,
            fallbackIcon = Icons.Default.PlayCircleOutline,
            mediaId = rep.mediaId
        )
        is MediaDataChangeNotification -> GroupPayload(
            headline = rep.media?.title
                ?: res.getString(R.string.notifications_item_media_changed_fallback),
            subtitlePlain = rep.context.trim()
                .ifBlank { res.getString(R.string.notifications_item_media_changed_context) },
            subtitleHtml = rep.reason.takeIf { it.isNotBlank() },
            leadingMediaCover = rep.media?.coverUrl,
            mediaTitle = rep.media?.title,
            mediaType = rep.media?.type,
            fallbackIcon = Icons.Default.Edit,
            mediaId = rep.mediaId,
            expandableNote = rep.reason.isNotBlank()
        )
        is MediaMergeNotification -> {
            val merged = rep.deletedMediaTitles.joinToString(", ")
                .ifBlank { res.getString(R.string.notifications_item_media_merged_fallback) }
            val target = rep.media?.title
                ?: res.getString(R.string.notifications_item_media_merged_target)
            GroupPayload(
                headline = res.getString(R.string.notifications_item_media_merged, merged, target),
                subtitleHtml = rep.reason.takeIf { it.isNotBlank() },
                leadingMediaCover = rep.media?.coverUrl,
                mediaTitle = rep.media?.title,
                mediaType = rep.media?.type,
                fallbackIcon = Icons.AutoMirrored.Filled.MergeType,
                mediaId = rep.mediaId,
                expandableNote = rep.reason.isNotBlank()
            )
        }
        is MediaDeletionNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_media_deleted, rep.deletedMediaTitle),
            subtitleHtml = rep.reason.takeIf { it.isNotBlank() },
            fallbackIcon = Icons.Default.Delete,
            expandableNote = rep.reason.isNotBlank()
        )
        is MediaSubmissionUpdateNotification -> submissionPayload(
            res = res,
            subject = rep.media?.title ?: rep.submittedTitle,
            status = rep.status,
            notes = rep.notes,
            image = rep.media?.coverUrl,
            mediaId = rep.media?.id
        )
        is StaffSubmissionUpdateNotification -> submissionPayload(
            res = res,
            subject = rep.staffName,
            status = rep.status,
            notes = rep.notes,
            image = rep.staffImageUrl,
            staffId = rep.staffId
        )
        is CharacterSubmissionUpdateNotification -> submissionPayload(
            res = res,
            subject = rep.characterName,
            status = rep.status,
            notes = rep.notes,
            image = rep.characterImageUrl,
            characterId = rep.characterId
        )
        is UnknownNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_unknown)
        )
    }
}

private fun NotificationEntry.groupedActivityPayload(res: Resources, context: Context): GroupPayload {
    val messagePreview = bestMessagePreview()
    val snapshot = bestActivitySnapshot() ?: if (all.any { it is ActivityMessageNotification }) {
        ActivitySnapshot(kind = ActivityKind.MESSAGE, message = messagePreview)
    } else {
        null
    }
    val activityId = all.firstNotNullOfOrNull { n ->
        when (n) {
            is ActivityLikeNotification -> n.activityId
            is ActivityReplyLikeNotification -> n.activityId
            is ActivityReplyNotification -> n.activityId
            is ActivityReplySubscribedNotification -> n.activityId
            is ActivityMentionNotification -> n.activityId
            is ActivityMessageNotification -> n.activityId
            else -> null
        }
    }
    val actorList = combineActors(res, context, actors)
    val onlySubscribed = all.all { it is ActivityReplySubscribedNotification }
    val onlyReplyLikes = all.all { it is ActivityReplyLikeNotification }
    val singleKind = breakdown.singleOrNull()?.kind

    val headline = when {
        isMixed -> {
            val allSubscribedOrReplyLike = all.all {
                it is ActivityReplySubscribedNotification || it is ActivityReplyLikeNotification
            }
            if (allSubscribedOrReplyLike) {
                res.getString(R.string.notifications_group_subscribed_mixed, actorList)
            } else {
                res.getString(R.string.notifications_group_activity_mixed, actorList, activityNoun(res, snapshot))
            }
        }
        singleKind == NotificationEventKind.LIKE && onlyReplyLikes ->
            res.getString(R.string.notifications_item_liked_reply, actorList)
        singleKind == NotificationEventKind.LIKE ->
            res.getString(R.string.notifications_item_liked_activity, actorList, activityNoun(res, snapshot))
        singleKind == NotificationEventKind.REPLY && onlySubscribed ->
            res.getString(R.string.notifications_item_replied_subscribed, actorList)
        singleKind == NotificationEventKind.REPLY ->
            res.getString(R.string.notifications_item_replied_activity, actorList, activityNoun(res, snapshot))
        singleKind == NotificationEventKind.MENTION ->
            res.getString(R.string.notifications_item_mentioned_activity, actorList, activityNoun(res, snapshot, indefinite = true))
        singleKind == NotificationEventKind.MESSAGE ->
            res.getString(R.string.notifications_item_message, actorList)
        else ->
            res.getString(R.string.notifications_group_activity_mixed, actorList, activityNoun(res, snapshot))
    }

    val expandPlural = when {
        isMixed -> R.plurals.notifications_group_expand_updates
        singleKind == NotificationEventKind.LIKE -> R.plurals.notifications_group_expand_likes
        singleKind == NotificationEventKind.REPLY -> R.plurals.notifications_group_expand_replies
        else -> R.plurals.notifications_group_expand_updates
    }

    val listMedia = snapshot?.listMedia
    return GroupPayload(
        headline = headline,
        insetContext = activityInsetContext(snapshot, messagePreview),
        groupExpandLabel = res.getQuantityStringOrDefault(context, expandPlural, count, count),
        avatarBadgeKind = if (isMixed) null else singleKind,
        actors = actors,
        fallbackIcon = Icons.Default.Person,
        activityId = activityId,
        mediaId = listMedia?.id,
        mediaTitle = listMedia?.title,
        mediaType = listMedia?.type,
    )
}

private fun NotificationEntry.groupedThreadPayload(res: Resources, context: Context): GroupPayload {
    val threadId = all.firstNotNullOfOrNull { n ->
        when (n) {
            is ThreadLikeNotification -> n.threadId
            is ThreadCommentLikeNotification -> n.threadId
            is ThreadCommentReplyNotification -> n.threadId
            is ThreadCommentSubscribedNotification -> n.threadId
            is ThreadCommentMentionNotification -> n.threadId
            else -> null
        }
    } ?: 0
    val threadTitle = all.firstNotNullOfOrNull { n ->
        val t = when (n) {
            is ThreadLikeNotification -> n.threadTitle
            is ThreadCommentLikeNotification -> n.threadTitle
            is ThreadCommentReplyNotification -> n.threadTitle
            is ThreadCommentSubscribedNotification -> n.threadTitle
            is ThreadCommentMentionNotification -> n.threadTitle
            else -> ""
        }
        t.takeIf { it.isNotBlank() }
    }
    val primaryComment = primaryThreadComment()
    val actorList = combineActors(res, context, actors)
    val singleKind = breakdown.singleOrNull()?.kind
    val allCommentLikes = all.all { it is ThreadCommentLikeNotification }

    val headline = when {
        isMixed -> res.getString(R.string.notifications_group_thread_mixed, actorList)
        singleKind == NotificationEventKind.LIKE && allCommentLikes ->
            res.getString(R.string.notifications_item_liked_comment, actorList)
        singleKind == NotificationEventKind.LIKE ->
            res.getString(R.string.notifications_item_liked_thread, actorList)
        singleKind == NotificationEventKind.REPLY ->
            res.getString(R.string.notifications_item_replied_comment, actorList)
        singleKind == NotificationEventKind.COMMENT ->
            res.getString(R.string.notifications_item_commented_subscribed, actorList)
        singleKind == NotificationEventKind.MENTION ->
            res.getString(R.string.notifications_item_mentioned_comment, actorList)
        else -> res.getString(R.string.notifications_group_thread_mixed, actorList)
    }

    val primaryPreview = primaryComment?.preview
        ?.takeIf { it.isNotBlank() }
        ?.let(RichTextPlainText::preview)
        ?.takeIf { !it.isEmpty }
    val authorPrefix = primaryComment?.actor?.name?.takeIf { isMixed && primaryPreview != null }

    val expandPlural = when {
        isMixed -> R.plurals.notifications_group_expand_updates
        singleKind == NotificationEventKind.LIKE -> R.plurals.notifications_group_expand_likes
        singleKind == NotificationEventKind.REPLY -> R.plurals.notifications_group_expand_replies
        singleKind == NotificationEventKind.COMMENT -> R.plurals.notifications_group_expand_comments
        else -> R.plurals.notifications_group_expand_updates
    }

    val contextData = if (threadTitle != null || primaryPreview != null) {
        InsetContextData(
            title = threadTitle,
            mediaPreview = primaryPreview,
            authorPrefix = authorPrefix
        )
    } else {
        null
    }

    return GroupPayload(
        headline = headline,
        insetContext = contextData,
        groupExpandLabel = res.getQuantityStringOrDefault(context, expandPlural, count, count),
        avatarBadgeKind = if (isMixed) null else singleKind,
        actors = actors,
        fallbackIcon = Icons.Default.Person,
        threadId = threadId,
        threadCommentId = primaryComment?.commentId
    )
}

private fun NotificationEntry.groupedFollowsPayload(res: Resources, context: Context): GroupPayload {
    val actorList = combineActors(res, context, actors)
    return GroupPayload(
        headline = res.getString(R.string.notifications_item_following, actorList),
        groupExpandLabel = res.getQuantityStringOrDefault(
            context,
            R.plurals.notifications_group_expand_people,
            count,
            count
        ),
        avatarBadgeKind = NotificationEventKind.FOLLOW,
        actors = actors,
        fallbackIcon = Icons.Default.Person,
        userName = actors.firstOrNull()?.name
    )
}

private fun NotificationEntry.groupedAiringPayload(res: Resources, context: Context): GroupPayload {
    val rep = representative as AiringNotification
    val episodes = airedEpisodes()
    val subtitle = when (episodes.size) {
        0 -> res.getString(R.string.notifications_item_episode, rep.episode)
        1 -> res.getString(R.string.notifications_item_episode, episodes.first())
        2 -> res.getString(R.string.notifications_group_airing_pair, episodes.first(), episodes.last())
        else -> res.getString(R.string.notifications_group_airing_range, episodes.first(), episodes.last())
    }
    val pill = if (episodes.size > 1) {
        res.getQuantityStringOrDefault(
            context,
            R.plurals.notifications_group_episodes_pill,
            episodes.size,
            episodes.size
        )
    } else {
        null
    }
    return GroupPayload(
        headline = rep.media?.title ?: res.getString(R.string.notification_media_title_fallback),
        subtitlePlain = subtitle,
        episodeCountPill = pill,
        leadingMediaCover = rep.media?.coverUrl,
        mediaTitle = rep.media?.title,
        mediaType = rep.media?.type,
        fallbackIcon = Icons.Default.PlayCircleOutline,
        mediaId = rep.media?.id
    )
}

private fun submissionPayload(
    res: Resources,
    subject: String?,
    status: String,
    notes: String,
    image: String?,
    mediaId: Int? = null,
    staffId: Int? = null,
    characterId: Int? = null
): GroupPayload = GroupPayload(
    headline = subject?.takeIf { it.isNotBlank() }
        ?: res.getString(R.string.notifications_item_submission_fallback),
    subtitlePlain = status.takeIf { it.isNotBlank() }
        ?.let { res.getString(R.string.notifications_item_submission_status, it.lowercase()) },
    subtitleHtml = notes.takeIf { it.isNotBlank() },
    fallbackIcon = Icons.Default.Edit,
    leadingMediaCover = image,
    mediaTitle = subject?.takeIf { mediaId != null },
    mediaId = mediaId,
    staffId = staffId,
    characterId = characterId,
    expandableNote = notes.isNotBlank()
)

private fun singleActivityPayload(
    user: User?,
    badgeKind: NotificationEventKind,
    headline: String,
    activity: ActivitySnapshot?,
    activityId: Int?
): GroupPayload {
    val listMedia = activity?.listMedia
    val isListWithMedia = listMedia != null &&
        (activity.kind == ActivityKind.ANIME_LIST || activity.kind == ActivityKind.MANGA_LIST)
    if (isListWithMedia) {
        return GroupPayload(
            headline = headline,
            insetContext = activityInsetContext(activity, null),
            avatarBadgeKind = badgeKind,
            actors = listOfNotNull(user),
            fallbackIcon = Icons.Default.Person,
            activityId = activityId,
            mediaId = listMedia.id,
            mediaTitle = listMedia.title,
            mediaType = listMedia.type,
            userName = user?.name
        )
    }
    val (plain, html) = activitySubtitle(activity)
    val preview = html?.let(RichTextPlainText::preview)
    if (preview != null && preview.media != null) {
        return GroupPayload(
            headline = headline,
            insetContext = InsetContextData(mediaPreview = preview),
            avatarBadgeKind = badgeKind,
            actors = listOfNotNull(user),
            fallbackIcon = Icons.Default.Person,
            activityId = activityId,
            userName = user?.name
        )
    }
    return GroupPayload(
        headline = headline,
        subtitlePlain = plain ?: preview?.text?.takeIf { it.isNotBlank() },
        avatarBadgeKind = badgeKind,
        actors = listOfNotNull(user),
        fallbackIcon = Icons.Default.Person,
        activityId = activityId,
        userName = user?.name
    )
}

private fun threadCommentPayload(
    user: User?,
    badgeKind: NotificationEventKind,
    headline: String,
    threadTitle: String,
    threadId: Int,
    commentId: Int?,
    html: String?
): GroupPayload {
    val preview = html?.takeIf { it.isNotBlank() }?.let(RichTextPlainText::preview)
    if (preview != null && preview.media != null) {
        return GroupPayload(
            headline = headline,
            insetContext = InsetContextData(
                title = threadTitle.takeIf { it.isNotBlank() },
                mediaPreview = preview
            ),
            avatarBadgeKind = badgeKind,
            actors = listOfNotNull(user),
            fallbackIcon = Icons.Default.Person,
            threadId = threadId,
            threadCommentId = commentId
        )
    }
    return GroupPayload(
        headline = headline,
        subtitlePlain = threadTitle.takeIf { it.isNotBlank() },
        subtitleHtml = html?.takeIf { it.isNotBlank() },
        avatarBadgeKind = badgeKind,
        actors = listOfNotNull(user),
        fallbackIcon = Icons.Default.Person,
        threadId = threadId,
        threadCommentId = commentId
    )
}

private fun activityInsetContext(
    activity: ActivitySnapshot?,
    messagePreview: String?
): InsetContextData? {
    if (activity != null) {
        when (activity.kind) {
            ActivityKind.ANIME_LIST, ActivityKind.MANGA_LIST -> {
                val media = activity.listMedia
                val statusLine = formatListStatusOnly(activity)
                if (media != null) {
                    return InsetContextData(
                        title = media.title,
                        bodyPlain = statusLine,
                        coverUrl = media.coverUrl
                    )
                }
                val fallback = formatListActivity(activity)
                return fallback?.let { InsetContextData(bodyPlain = it) }
            }
            ActivityKind.TEXT -> {
                val html = activity.text?.takeIf { it.isNotBlank() } ?: return null
                val preview = RichTextPlainText.preview(html).takeIf { !it.isEmpty } ?: return null
                return InsetContextData(mediaPreview = preview)
            }
            ActivityKind.MESSAGE -> {
                val html = activity.message?.takeIf { it.isNotBlank() } ?: messagePreview
                val preview = html?.takeIf { it.isNotBlank() }?.let(RichTextPlainText::preview)?.takeIf { !it.isEmpty }
                return preview?.let { InsetContextData(mediaPreview = it) }
            }
            ActivityKind.UNKNOWN -> Unit
        }
    }
    val preview = messagePreview?.takeIf { it.isNotBlank() }?.let(RichTextPlainText::preview)?.takeIf { !it.isEmpty }
    return preview?.let { InsetContextData(mediaPreview = it) }
}

private fun mediaPrimaryLabel(
    res: Resources,
    context: Context,
    media: RichTextPreviewMedia
): String = when (media) {
    is RichTextPreviewMedia.Video -> res.getQuantityStringOrDefault(
        context,
        R.plurals.notifications_media_videos,
        media.count,
        media.count
    )
    is RichTextPreviewMedia.YouTube -> res.getQuantityStringOrDefault(
        context,
        R.plurals.notifications_media_youtube_videos,
        media.count,
        media.count
    )
    is RichTextPreviewMedia.Image -> res.getQuantityStringOrDefault(
        context,
        if (media.isGif) R.plurals.notifications_media_gifs else R.plurals.notifications_media_photos,
        media.count,
        media.count
    )
    is RichTextPreviewMedia.Spoiler -> res.getString(R.string.notifications_media_spoiler)
}

private fun mediaSummaryLabel(
    res: Resources,
    context: Context,
    media: RichTextPreviewMedia,
    durationMs: Long?
): String {
    val base = mediaPrimaryLabel(res, context, media)
    return when {
        media is RichTextPreviewMedia.Video && durationMs != null ->
            res.getString(R.string.notifications_media_spoiler_labeled, base, formatVideoDuration(durationMs))
        media is RichTextPreviewMedia.Spoiler && !media.label.isNullOrBlank() ->
            res.getString(R.string.notifications_media_spoiler_labeled, base, media.label)
        else -> base
    }
}

private fun breakdownLabel(res: Resources, context: Context, item: EventBreakdownItem): String {
    val pluralRes = when (item.kind) {
        NotificationEventKind.MENTION -> R.plurals.notifications_group_pill_mentions
        NotificationEventKind.REPLY -> R.plurals.notifications_group_pill_replies
        NotificationEventKind.MESSAGE -> R.plurals.notifications_group_pill_messages
        NotificationEventKind.COMMENT -> R.plurals.notifications_group_pill_comments
        NotificationEventKind.LIKE -> R.plurals.notifications_group_pill_likes
        NotificationEventKind.FOLLOW -> R.plurals.notifications_group_expand_people
    }
    return res.getQuantityStringOrDefault(context, pluralRes, item.count, item.count)
}

private fun expandedEventText(res: Resources, row: ExpandedNotificationRow.Event): AnnotatedString {
    val name = actorName(res, row.actor)
    val full = when (row.notification) {
        is ActivityMentionNotification,
        is ThreadCommentMentionNotification -> res.getString(R.string.notifications_group_subrow_mentioned, name)
        is ActivityMessageNotification -> res.getString(R.string.notifications_group_subrow_message, name)
        is ThreadCommentReplyNotification -> res.getString(R.string.notifications_group_subrow_replied_comment, name)
        is ActivityReplyNotification,
        is ActivityReplySubscribedNotification -> res.getString(R.string.notifications_group_subrow_replied, name)
        is ThreadCommentSubscribedNotification -> res.getString(R.string.notifications_group_subrow_commented, name)
        is ActivityReplyLikeNotification -> res.getString(R.string.notifications_group_subrow_liked_reply, name)
        is ThreadCommentLikeNotification -> res.getString(R.string.notifications_group_subrow_liked_comment, name)
        is ThreadLikeNotification -> res.getString(R.string.notifications_group_subrow_liked_thread, name)
        is FollowingNotification -> res.getString(R.string.notifications_group_subrow_followed, name)
        else -> res.getString(R.string.notifications_group_subrow_liked, name)
    }
    return boldPrefix(full, name)
}

private fun expandedSummaryText(
    res: Resources,
    context: Context,
    entry: NotificationEntry,
    row: ExpandedNotificationRow.CollapsedSummary
): AnnotatedString {
    val extraCommentsText = if (row.extraCommentsCount > 0) {
        res.getQuantityStringOrDefault(
            context,
            R.plurals.notifications_group_more_comments,
            row.extraCommentsCount,
            row.extraCommentsCount
        )
    } else {
        null
    }

    if (row.likesCount == 0 && extraCommentsText != null) {
        return AnnotatedString(extraCommentsText)
    }

    val names = combineActors(res, context, row.actors)
    val likesLine = when {
        row.isThreadLike -> res.getString(R.string.notifications_group_liked_summary_thread, names)
        row.isCommentLike -> res.getString(R.string.notifications_group_liked_summary_comment, names)
        row.isReplyLikeOnly -> res.getString(R.string.notifications_group_liked_summary_reply, names)
        else -> res.getString(
            R.string.notifications_group_liked_summary_activity,
            names,
            activityNoun(res, entry.bestActivitySnapshot())
        )
    }

    val full = if (extraCommentsText != null) {
        res.getString(R.string.notifications_group_more_comments_combined, likesLine, extraCommentsText)
    } else {
        likesLine
    }
    return boldPrefix(full, names)
}

private fun boldPrefix(full: String, prefix: String): AnnotatedString = buildAnnotatedString {
    val idx = full.indexOf(prefix)
    if (idx < 0) {
        append(full)
        return@buildAnnotatedString
    }
    append(full.substring(0, idx))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
        append(prefix)
    }
    append(full.substring(idx + prefix.length))
}

private fun actorName(res: Resources, user: User?): String =
    user?.name ?: res.getString(R.string.notification_actor_someone)

/** "Hameru", "Hameru and Bob", "Hameru, Bob and 2 others". */
private fun combineActors(res: Resources, context: Context, actors: List<User>): String = when (actors.size) {
    0 -> res.getString(R.string.notification_actor_someone)
    1 -> actors[0].name
    2 -> res.getString(R.string.notification_actors_two, actors[0].name, actors[1].name)
    else -> {
        val others = actors.size - 2
        res.getString(
            R.string.notifications_actors_list,
            actors[0].name,
            actors[1].name,
            res.getQuantityStringOrDefault(context, R.plurals.notifications_actors_tail, others, others)
        )
    }
}

private fun activityNoun(
    res: Resources,
    activity: ActivitySnapshot?,
    indefinite: Boolean = false
): String = res.getString(
    when (activity?.kind) {
        ActivityKind.TEXT ->
            if (indefinite) R.string.notification_kind_status_indefinite
            else R.string.notification_kind_status
        ActivityKind.ANIME_LIST ->
            if (indefinite) R.string.notification_kind_anime_list_indefinite
            else R.string.notification_kind_anime_list
        ActivityKind.MANGA_LIST ->
            if (indefinite) R.string.notification_kind_manga_list_indefinite
            else R.string.notification_kind_manga_list
        ActivityKind.MESSAGE ->
            if (indefinite) R.string.notification_kind_message_indefinite
            else R.string.notification_kind_message
        ActivityKind.UNKNOWN, null ->
            if (indefinite) R.string.notification_kind_post_indefinite
            else R.string.notification_kind_post
    }
)

private fun activitySubtitle(activity: ActivitySnapshot?): Pair<String?, String?> {
    if (activity == null) return null to null
    return when (activity.kind) {
        ActivityKind.TEXT -> null to activity.text?.takeIf { it.isNotBlank() }
        ActivityKind.MESSAGE -> null to activity.message?.takeIf { it.isNotBlank() }
        ActivityKind.ANIME_LIST, ActivityKind.MANGA_LIST -> formatListActivity(activity) to null
        ActivityKind.UNKNOWN -> null to null
    }
}

private fun formatListStatusOnly(activity: ActivitySnapshot): String? {
    val rawStatus = activity.listStatus?.trim().orEmpty()
    val progress = activity.listProgress?.trim().orEmpty()
    if (rawStatus.isEmpty() && progress.isEmpty()) return null
    val status = rawStatus.replaceFirstChar { it.uppercase() }
    return if (progress.isNotEmpty()) "$status $progress".trim() else status
}

private fun formatListActivity(activity: ActivitySnapshot): String? {
    val rawStatus = activity.listStatus?.trim().orEmpty()
    val progress = activity.listProgress?.trim().orEmpty()
    val title = activity.listMedia?.title.orEmpty()
    if (rawStatus.isEmpty() && title.isEmpty()) return null
    val status = rawStatus.replaceFirstChar { it.uppercase() }
    return when {
        progress.isNotEmpty() && title.isNotEmpty() -> "$status $progress of $title"
        progress.isNotEmpty() -> "$status $progress".trim()
        title.isNotEmpty() && status.isNotEmpty() -> "$status $title"
        title.isNotEmpty() -> title
        else -> status
    }
}
