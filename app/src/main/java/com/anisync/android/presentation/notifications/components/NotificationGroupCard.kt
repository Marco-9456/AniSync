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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.anisync.android.R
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
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.components.formatRelativeTimeSeconds
import com.anisync.android.presentation.details.offerTitleHandoff
import com.anisync.android.presentation.notifications.NotificationEntry
import com.anisync.android.presentation.notifications.NotificationTarget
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
    // The target open in the two-pane detail (or null). When this card resolves to that target it
    // shows the Material 3 selection ring (two-pane only).
    selectedTarget: NotificationTarget? = null,
    // Holds an unread notification: one step brighter container, and a dot beside a
    // primary-coloured timestamp.
    isUnread: Boolean = false,
    // Every way out of this card counts as reading it, including the cover and the avatars.
    onOpened: () -> Unit = {},
    onAnswerFollowRequest: (userId: Int, accept: Boolean) -> Unit = { _, _ -> },
    isAnsweringFollowRequest: Boolean = false
) {
    val payload = entry.toPayload(LocalResources.current, LocalContext.current)
    // The cover and the avatars take the tap before the card does, so they carry it themselves.
    val openSubject: (() -> Unit)? = if (payload.hasSubject) {
        {
            onOpened()
            payload.openSubject(onMediaClick, onStaffClick, onCharacterClick)
        }
    } else {
        null
    }
    val openUser: (String) -> Unit = {
        onOpened()
        onUserClick(it)
    }
    // Moderation notes (data change / merge / deletion reasons) can be long; the card expands in
    // place instead of navigating, and the cover thumb keeps the media-details click.
    var expanded by rememberSaveable(entry.key) { mutableStateOf(false) }
    val containerColor = if (isUnread) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val unreadLabel = stringResource(R.string.a11y_notification_unread)
    Card(
        onClick = {
            onOpened()
            if (payload.expandableNote) {
                expanded = !expanded
            } else {
                payload.handleClick(
                    onMediaClick, onUserClick, onActivityClick, onThreadClick, onStaffClick, onCharacterClick
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .selectedPaneItem(payload.isSelectedBy(selectedTarget), MaterialTheme.shapes.large)
            // State rather than a description prefix, so TalkBack says "Unread" before the content
            // and the dot itself stays decorative.
            .semantics { if (isUnread) stateDescription = unreadLabel },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        if (payload.leadingMediaCover != null) {
            // Media layout: cover on the left sits beside the headline + subtitle,
            // timestamp pinned to the top-right corner. Used for airing and other
            // media-centred notifications.
            MediaCardBody(
                entry = entry,
                payload = payload,
                expanded = expanded,
                isUnread = isUnread,
                onSubjectClick = openSubject
            )
        } else {
            // Social layout: vertical stack — avatars/icon header, headline, subtitle.
            SocialCardBody(
                entry = entry,
                payload = payload,
                expanded = expanded,
                isUnread = isUnread,
                containerColor = containerColor,
                onSubjectClick = openSubject,
                onUserClick = openUser,
                onAnswerFollowRequest = { userId, accept ->
                    onOpened()
                    onAnswerFollowRequest(userId, accept)
                },
                isAnsweringFollowRequest = isAnsweringFollowRequest
            )
        }
    }
}

/**
 * Timestamp, and for an unread row the 8dp dot that goes with it. The dot sits inside the same
 * cluster and shares its colour so it reads as part of the time rather than a loose bullet.
 */
@Composable
private fun TimestampCluster(entry: NotificationEntry, isUnread: Boolean) {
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
                entry.representative.createdAt.toLong()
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

/** Explicit expand/collapse affordance under an expandable note — the whole card toggles it. */
@Composable
private fun ExpandAffordance(expanded: Boolean) {
    Row(
        modifier = Modifier.padding(top = 8.dp),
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
            text = stringResource(if (expanded) R.string.show_less else R.string.show_more),
            style = MaterialTheme.typography.labelLarge,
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
            if (payload.expandableNote) {
                ExpandAffordance(expanded)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        TimestampCluster(entry = entry, isUnread = isUnread)
    }
}

@Composable
private fun SocialCardBody(
    entry: NotificationEntry,
    payload: GroupPayload,
    expanded: Boolean,
    isUnread: Boolean,
    containerColor: Color,
    onSubjectClick: (() -> Unit)?,
    onUserClick: (String) -> Unit,
    onAnswerFollowRequest: (userId: Int, accept: Boolean) -> Unit,
    isAnsweringFollowRequest: Boolean
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NotificationLeading(
                payload = payload,
                onSubjectClick = onSubjectClick,
                onUserClick = onUserClick,
                containerColor = containerColor
            )
            Spacer(modifier = Modifier.weight(1f))
            TimestampCluster(entry = entry, isUnread = isUnread)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = payload.headline,
            style = MaterialTheme.typography.titleSmall.emphasis(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )

        SubtitleSlots(payload = payload, expanded = expanded)
        if (payload.expandableNote) {
            ExpandAffordance(expanded)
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

/**
 * Plain context line + plaintext body preview. Both slots are optional;
 * the plain line typically anchors the user (thread title, list status),
 * and the body slot strips AniList HTML (spoilers, embedded media,
 * AniList link cards, videos) down to a short text excerpt so the card
 * stays compact and predictable.
 */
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

/**
 * Strips AniList rich-text HTML to a plain text excerpt, collapsed so a short multi-paragraph
 * comment reads as a single tidy line. Spoilers go with everything they hide, including the ones
 * that cross paragraphs, which Jsoup alone ends at the first `</p>`.
 */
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
                overlapColor = containerColor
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
    maxVisible: Int = 3
) {
    val visible = actors.take(maxVisible)
    val overlapAmount = size * 0.4f
    Box(contentAlignment = Alignment.CenterStart) {
        visible.asReversed().forEachIndexed { reversedIdx, actor ->
            val actualIdx = visible.size - 1 - reversedIdx
            val startOffset = (size - overlapAmount) * actualIdx
            UserAvatar(
                url = actor.avatarUrl,
                contentDescription = actor.name,
                size = size,
                modifier = Modifier
                    .padding(start = startOffset)
                    .clickable { actor.name.let(onUserClick) },
                borderWidth = 2.dp,
                borderColor = overlapColor
            )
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

// ---------- Domain → display payload ----------

private data class GroupPayload(
    val headline: String,
    /** Plain context line (e.g. thread title, "Episode 5", list status text). */
    val subtitlePlain: String? = null,
    /** Rendered AniList HTML body (comment / status / message). */
    val subtitleHtml: String? = null,
    val actors: List<User> = emptyList(),
    val fallbackIcon: ImageVector? = null,
    val leadingMediaCover: String? = null,
    val activityId: Int? = null,
    val mediaId: Int? = null,
    /** The title [mediaId] stands for, handed to its page so it opens on the name and cover. */
    val mediaTitle: String? = null,
    val mediaType: MediaType? = null,
    val staffId: Int? = null,
    val characterId: Int? = null,
    val threadId: Int? = null,
    val threadCommentId: Int? = null,
    val userName: String? = null,
    /** Card click expands the note in place instead of navigating (moderation reasons). */
    val expandableNote: Boolean = false,
    /** Someone still waiting for the viewer to answer their request to follow. */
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

    /** The title, staff member or character the cover stands for. */
    val hasSubject: Boolean get() = mediaId != null || staffId != null || characterId != null

    fun openSubject(
        onMediaClick: (Int) -> Unit,
        onStaffClick: (Int) -> Unit,
        onCharacterClick: (Int) -> Unit
    ) {
        when {
            mediaId != null -> {
                mediaTitle?.let { offerTitleHandoff(mediaId, it, leadingMediaCover, type = mediaType) }
                onMediaClick(mediaId)
            }
            staffId != null -> onStaffClick(staffId)
            characterId != null -> onCharacterClick(characterId)
        }
    }

    /** True when this card's click target equals [target] — mirrors [handleClick]'s priority so the
     *  open notification's card shows the selected state in the two-pane list-detail layout. */
    fun isSelectedBy(target: NotificationTarget?): Boolean = when {
        target == null -> false
        activityId != null -> target is NotificationTarget.Activity && target.activityId == activityId
        threadId != null ->
            target is NotificationTarget.Thread &&
                target.threadId == threadId && target.commentId == threadCommentId
        mediaId != null -> target is NotificationTarget.Media && target.mediaId == mediaId
        staffId != null -> target is NotificationTarget.Staff && target.staffId == staffId
        characterId != null ->
            target is NotificationTarget.Character && target.characterId == characterId
        userName != null -> target is NotificationTarget.Profile && target.username == userName
        else -> false
    }
}

private fun NotificationEntry.toPayload(res: Resources, context: Context): GroupPayload {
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
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.Person,
            userName = rep.user?.name
        )
        is FollowRequestNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_follow_request, actorName(res, rep.user)),
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.PersonAdd,
            userName = rep.user?.name,
            followRequestUserId = rep.user?.id?.takeIf { rep.pending }
        )
        is FollowRequestAcceptedNotification -> GroupPayload(
            headline = res.getString(R.string.notifications_item_follow_request_accepted, actorName(res, rep.user)),
            actors = listOfNotNull(rep.user),
            fallbackIcon = Icons.Default.Person,
            userName = rep.user?.name
        )
        is ActivityLikeNotification -> activityLikePayload(
            actors = actors,
            headline = res.getString(
                R.string.notifications_item_liked_activity,
                combineActors(res, context, actors),
                activityNoun(res, rep.activity)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityReplyLikeNotification -> activityLikePayload(
            actors = actors,
            headline = res.getString(R.string.notifications_item_liked_reply, combineActors(res, context, actors)),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityReplyNotification -> activitySingleActorPayload(
            user = rep.user,
            headline = res.getString(
                R.string.notifications_item_replied_activity,
                actorName(res, rep.user),
                activityNoun(res, rep.activity)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityReplySubscribedNotification -> activitySingleActorPayload(
            user = rep.user,
            headline = res.getString(
                R.string.notifications_item_replied_subscribed,
                actorName(res, rep.user)
            ),
            activity = rep.activity,
            activityId = rep.activityId
        )
        is ActivityMentionNotification -> activitySingleActorPayload(
            user = rep.user,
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
            GroupPayload(
                headline = res.getString(R.string.notifications_item_message, name),
                subtitleHtml = rep.messagePreview?.takeIf { it.isNotBlank() },
                actors = listOfNotNull(rep.user),
                fallbackIcon = Icons.Default.Person,
                activityId = rep.activityId,
                userName = name
            )
        }
        is ThreadLikeNotification -> GroupPayload(
            headline = res.getString(
                R.string.notifications_item_liked_thread,
                combineActors(res, context, actors)
            ),
            subtitlePlain = rep.threadTitle.takeIf { it.isNotBlank() },
            actors = actors,
            fallbackIcon = Icons.Default.Person,
            threadId = rep.threadId
        )
        is ThreadCommentLikeNotification -> GroupPayload(
            headline = res.getString(
                R.string.notifications_item_liked_comment,
                combineActors(res, context, actors)
            ),
            subtitlePlain = rep.threadTitle.takeIf { it.isNotBlank() },
            subtitleHtml = rep.commentPreview?.takeIf { it.isNotBlank() },
            actors = actors,
            fallbackIcon = Icons.Default.Person,
            threadId = rep.threadId,
            threadCommentId = rep.commentId
        )
        is ThreadCommentReplyNotification -> threadCommentPayload(
            user = rep.user,
            headline = res.getString(
                R.string.notifications_item_replied_comment,
                actorName(res, rep.user)
            ),
            threadTitle = rep.threadTitle,
            threadId = rep.threadId,
            commentId = rep.commentId,
            html = rep.commentPreview
        )
        is ThreadCommentSubscribedNotification -> threadCommentPayload(
            user = rep.user,
            headline = res.getString(
                R.string.notifications_item_commented_subscribed,
                actorName(res, rep.user)
            ),
            threadTitle = rep.threadTitle,
            threadId = rep.threadId,
            commentId = rep.commentId,
            html = rep.commentPreview
        )
        is ThreadCommentMentionNotification -> threadCommentPayload(
            user = rep.user,
            headline = res.getString(
                R.string.notifications_item_mentioned_comment,
                actorName(res, rep.user)
            ),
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
            // Moderation note rides the body slot so the card can expand to show all of it.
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
            headline = res.getString(
                R.string.notifications_item_media_deleted,
                rep.deletedMediaTitle
            ),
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

/** A submission's verdict, with the reviewer's note expandable like a moderation reason. */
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

private fun activityLikePayload(
    actors: List<User>,
    headline: String,
    activity: ActivitySnapshot?,
    activityId: Int?
): GroupPayload {
    val (plain, html) = activitySubtitle(activity)
    return GroupPayload(
        headline = headline,
        subtitlePlain = plain,
        subtitleHtml = html,
        actors = actors,
        fallbackIcon = Icons.Default.Person,
        activityId = activityId
    )
}

private fun activitySingleActorPayload(
    user: User?,
    headline: String,
    activity: ActivitySnapshot?,
    activityId: Int?
): GroupPayload {
    val (plain, html) = activitySubtitle(activity)
    return GroupPayload(
        headline = headline,
        subtitlePlain = plain,
        subtitleHtml = html,
        actors = listOfNotNull(user),
        fallbackIcon = Icons.Default.Person,
        activityId = activityId,
        userName = user?.name
    )
}

private fun threadCommentPayload(
    user: User?,
    headline: String,
    threadTitle: String,
    threadId: Int,
    commentId: Int?,
    html: String?
): GroupPayload {
    return GroupPayload(
        headline = headline,
        subtitlePlain = threadTitle.takeIf { it.isNotBlank() },
        subtitleHtml = html?.takeIf { it.isNotBlank() },
        actors = listOfNotNull(user),
        fallbackIcon = Icons.Default.Person,
        threadId = threadId,
        threadCommentId = commentId
    )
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

/**
 * Picks a precise noun phrase for the activity referenced by the notification.
 * AniList serves a generic "activity" string for all three subtypes, but the
 * activity union itself tells us whether the post is a text status, a list
 * update, or a DM — surface that distinction directly in the headline.
 */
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

/**
 * Splits an activity snapshot into the two subtitle slots — list activities
 * become a single plain sentence ("Watched episode 5 of Frieren"), while text
 * and message bodies flow through the rich-text slot so AniList markup renders
 * properly.
 */
private fun activitySubtitle(activity: ActivitySnapshot?): Pair<String?, String?> {
    if (activity == null) return null to null
    return when (activity.kind) {
        ActivityKind.TEXT -> null to activity.text?.takeIf { it.isNotBlank() }
        ActivityKind.MESSAGE -> null to activity.message?.takeIf { it.isNotBlank() }
        ActivityKind.ANIME_LIST, ActivityKind.MANGA_LIST -> formatListActivity(activity) to null
        ActivityKind.UNKNOWN -> null to null
    }
}

/**
 * AniList serves the verb (e.g. "plans to watch", "watched episode") in
 * [ActivitySnapshot.listStatus] and the numeric progress separately. Statuses
 * that carry their own counter ("watched episode", "read chapter") read
 * naturally as `"$status $progress of $title"`; statuses without a counter
 * ("Plans to watch", "Completed") read as `"$status $title"` and tacking
 * "of" between them sounds wrong.
 */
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
