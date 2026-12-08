package com.anisync.android.presentation.profile.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.anisync.android.R
import com.anisync.android.domain.ListUpdateVerb
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.aniListWording
import com.anisync.android.domain.countedListUpdate
import com.anisync.android.domain.url
import com.anisync.android.presentation.activity.ActivityHandoffs
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.morphCard
import com.anisync.android.presentation.navigation.rememberMorphSource
import com.anisync.android.presentation.util.LocalTitleLanguage
import com.anisync.android.util.getMediaTitle
import java.util.Date

@Composable
internal fun ActivityUpdateRow(
    activity: UserActivity,
    shape: Shape,
    onClick: () -> Unit,
    onMediaClick: (Int) -> Unit,
    onLikeClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    extraTop: Dp = 0.dp,
    extraBottom: Dp = 0.dp,
    /** Where the row sits, so the activity page grows out of it, see [Morphs]. Null slides it in. */
    morphSource: String? = null
) {
    val context = LocalContext.current
    val time = remember(activity.timestamp) {
        android.text.format.DateFormat.getTimeFormat(context).format(Date(activity.timestamp))
    }
    val progress = updateAction(activity.status, activity.progress)
    val titleLanguage = LocalTitleLanguage.current
    val mediaTitle = activity.getMediaTitle(titleLanguage)
    val morph = rememberMorphSource(Morphs.ACTIVITY, activity.id, morphSource)
    // A row drawn straight onto its card grows out in the card's colour.
    val shown = color.compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)
    MorphCardHost(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = {
                ActivityHandoffs.offer(activity, titleLanguage)
                morph?.offer()
                onClick()
            },
            shape = shape,
            color = color,
            modifier = Modifier.fillMaxWidth().morphCard(morph?.key, shape, shown)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp + extraTop, bottom = 8.dp + extraBottom)
            ) {
                AsyncImage(
                    model = activity.mediaCover?.url() ?: activity.mediaCoverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 40.dp, height = 56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = mediaTitle) {
                            activity.mediaId?.let(onMediaClick)
                        }
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (progress.isNotBlank()) {
                        Text(
                            text = progress,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = mediaTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 6.dp)) {
                    Text(
                        text = time,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                enabled = onLikeClick != null,
                                role = Role.Button,
                                onClickLabel = stringResource(if (activity.isLiked) R.string.cd_unlike else R.string.cd_like)
                            ) { onLikeClick?.invoke() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (activity.isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (activity.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = activity.likeCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

internal fun updateRowShape(top: Boolean, bottom: Boolean): Shape = RoundedCornerShape(
    topStart = if (top) 24.dp else 0.dp,
    topEnd = if (top) 24.dp else 0.dp,
    bottomStart = if (bottom) 24.dp else 0.dp,
    bottomEnd = if (bottom) 24.dp else 0.dp
)

/**
 * What the update did, "Read chapters 1 to 30" rather than AniList's "read chapter 1 - 30". Verbs
 * without a count, such as completed or dropped, keep AniList's wording.
 */
@Composable
private fun updateAction(status: String?, progress: String?): String {
    val counted = countedListUpdate(status, progress) ?: return aniListWording(status, progress)
    val (one, range) = when (counted.verb) {
        ListUpdateVerb.WATCHED -> R.string.profile_update_watched_one to R.string.profile_update_watched_range
        ListUpdateVerb.REWATCHED -> R.string.profile_update_rewatched_one to R.string.profile_update_rewatched_range
        ListUpdateVerb.READ -> R.string.profile_update_read_one to R.string.profile_update_read_range
        ListUpdateVerb.REREAD -> R.string.profile_update_reread_one to R.string.profile_update_reread_range
    }
    val first = counted.range.first
    val last = counted.range.last
    return if (first == last) stringResource(one, first) else stringResource(range, first, last)
}
