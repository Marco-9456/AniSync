package com.anisync.android.presentation.profile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.formatScore
import com.anisync.android.domain.url
import com.anisync.android.presentation.components.MediaPosterCard
import com.anisync.android.presentation.components.MediaPosterCardDefaults
import com.anisync.android.presentation.components.NoteBottomSheet
import com.anisync.android.presentation.components.NotePreview
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.entryeditor.EntryHoldTipAnchor
import com.anisync.android.presentation.entryeditor.rememberEntryHold
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.coverFlight
import com.anisync.android.presentation.navigation.morphCard
import com.anisync.android.presentation.navigation.rememberMorphSource
import com.anisync.android.presentation.profile.lists.ProfileListSort
import com.anisync.android.presentation.util.LocalLibraryStatuses
import com.anisync.android.presentation.util.LocalTitleLanguage
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.bouncyCombinedClickable
import com.anisync.android.presentation.util.coverCacheKey
import com.anisync.android.presentation.util.formatAndYear
import com.anisync.android.presentation.util.pluralStringResourceOrDefault
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.ExpressiveShapes
import com.anisync.android.util.getTitle
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val ProfileListRowShape = RoundedCornerShape(16.dp)

/**
 * A title on someone's list: what it is, then their line (status, progress, score, when), then the
 * viewer's own entry when they have it. The status is left out when the chip already names it.
 */
@Composable
fun ProfileListRow(
    entry: LibraryEntry,
    mediaType: MediaType,
    ownerAvatar: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleLanguage: TitleLanguage = LocalTitleLanguage.current,
    showStatus: Boolean = true,
    yours: LibraryEntry? = null,
    yourAvatar: String? = null,
    yourScoreFormat: ScoreFormat = ScoreFormat.POINT_100,
    /** The date their line ends on, none when null. */
    dateSort: ProfileListSort? = ProfileListSort.UPDATED,
    /** Leads the facts line, which then leaves the length out to make room. */
    factsLead: String? = null,
    /** The source the row opens its title from, see [Morphs]. Null leaves the page to slide in. */
    transitionPrefix: String? = null
) {
    val title = entry.getTitle(titleLanguage)
    val shape = ProfileListRowShape
    val coverUrl = entry.cover.url() ?: entry.coverUrl
    val cacheKey = transitionPrefix?.let { coverCacheKey(it, entry.mediaId, coverUrl) }
    val morph = rememberMorphSource(Morphs.TITLE, entry.mediaId, transitionPrefix)
    val hold = rememberEntryHold(entry.mediaId) { entry }
    var noteOpen by remember(entry.id) { mutableStateOf(false) }
    MorphCardHost(modifier = modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .bouncyCombinedClickable(
                onClick = {
                    morph?.offer()
                    onClick()
                },
                role = Role.Button,
                onClickLabel = stringResource(R.string.a11y_action_open_details, title),
                onLongClick = hold?.onHold,
                onLongClickLabel = hold?.label,
                pressedScale = 0.98f
            )
            .morphCard(morph?.key, shape)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            val context = LocalContext.current
            Box {
                AsyncImage(
                    model = remember(coverUrl, cacheKey) {
                        ImageRequest.Builder(context)
                            .data(coverUrl)
                            .apply { cacheKey?.let { placeholderMemoryCacheKey(it).memoryCacheKey(it) } }
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 56.dp, height = 80.dp)
                        .then(
                            if (transitionPrefix != null) {
                                Modifier.coverFlight(TransitionKeys.cover(transitionPrefix, entry.mediaId), ExpressiveShapes.mediaCover)
                            } else {
                                Modifier
                            }
                        )
                        .clip(ExpressiveShapes.mediaCover)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                transitionPrefix?.let { EntryHoldTipAnchor(entry.mediaId, it) }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val facts = mediaFacts(entry, mediaType, factsLead)
                if (facts.isNotEmpty()) {
                    Text(
                        text = facts,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                PersonLine(
                    avatar = ownerAvatar,
                    text = theirLine(entry, mediaType, showStatus, dateSort),
                    color = MaterialTheme.colorScheme.onSurface
                )
                entry.notes?.takeIf { it.isNotBlank() }?.let { note ->
                    NotePreview(note = note, onOpen = { noteOpen = true }, modifier = Modifier.padding(start = 2.dp))
                }
                if (yours != null) {
                    PersonLine(
                        avatar = yourAvatar,
                        text = yourLine(yours, entry, mediaType, yourScoreFormat),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    }
    if (noteOpen) {
        entry.notes?.let { NoteBottomSheet(note = it, heading = title, onDismiss = { noteOpen = false }) }
    }
}

@Composable
private fun PersonLine(avatar: String?, text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UserAvatar(contentDescription = null, size = 18.dp, url = avatar)
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun mediaFacts(entry: LibraryEntry, mediaType: MediaType, lead: String?): String {
    val total = if (mediaType == MediaType.MANGA) entry.totalChapters else entry.totalEpisodes
    return listOfNotNull(
        lead,
        entry.formatAndYear(),
        total?.takeIf { it > 0 && lead == null }?.let {
            pluralStringResourceOrDefault(if (mediaType == MediaType.MANGA) R.plurals.profile_row_chapters else R.plurals.profile_row_episodes, it, it)
        }
    ).joinToString(" · ")
}

@Composable
private fun theirLine(entry: LibraryEntry, mediaType: MediaType, showStatus: Boolean, dateSort: ProfileListSort?): String {
    val total = if (mediaType == MediaType.MANGA) entry.totalChapters else entry.totalEpisodes
    val dates = rowDates(LocalConfiguration.current.locales[0])
    val parts = buildList {
        if (showStatus) add(entry.status.toLabel(mediaType))
        if (entry.status == LibraryStatus.CURRENT || entry.status == LibraryStatus.PAUSED ||
            entry.status == LibraryStatus.REPEATING || entry.status == LibraryStatus.DROPPED
        ) {
            if (entry.progress > 0) add(progressText(entry.progress, total, mediaType))
        }
        entry.score?.takeIf { it > 0.0 }?.let { add(scoreOnScale(it, entry.scoreFormat ?: ScoreFormat.POINT_100)) }
        if (entry.rewatches > 0) {
            add(pluralStringResourceOrDefault(if (mediaType == MediaType.MANGA) R.plurals.profile_row_reread else R.plurals.profile_row_rewatched, entry.rewatches, entry.rewatches))
        }
        when (dateSort) {
            ProfileListSort.UPDATED -> entry.updatedAt?.let { add(stringResource(R.string.profile_row_updated, dates.format(it, fuzzy = false))) }
            ProfileListSort.STARTED -> entry.startedAt?.let { add(stringResource(R.string.profile_row_started, dates.format(it, fuzzy = true))) }
            ProfileListSort.ADDED -> entry.createdAt?.let { add(stringResource(R.string.profile_row_added, dates.format(it, fuzzy = false))) }
            null -> Unit
            else -> entry.completedAt?.let { add(stringResource(R.string.profile_row_finished, dates.format(it, fuzzy = true))) }
        }
    }
    return parts.joinToString(" · ")
}

@Composable
private fun yourLine(yours: LibraryEntry, theirs: LibraryEntry, mediaType: MediaType, format: ScoreFormat): String {
    val total = if (mediaType == MediaType.MANGA) theirs.totalChapters else theirs.totalEpisodes
    val parts = buildList {
        add(stringResource(R.string.profile_list_you))
        add(yours.status.toLabel(mediaType))
        val underway = yours.status == LibraryStatus.CURRENT || yours.status == LibraryStatus.REPEATING
        when {
            yours.status != LibraryStatus.COMPLETED && yours.status != LibraryStatus.PLANNING && yours.progress > 0 ->
                add(progressText(yours.progress, total, mediaType))
            underway -> add(stringResource(R.string.profile_row_not_started))
        }
        val score = yours.score?.takeIf { it > 0.0 }
        when {
            score != null -> add(scoreOnScale(score, format))
            yours.status == LibraryStatus.COMPLETED -> add(stringResource(R.string.profile_row_no_score))
        }
    }
    return parts.joinToString(" · ")
}

@Composable
internal fun progressText(progress: Int, total: Int?, mediaType: MediaType): String {
    val manga = mediaType == MediaType.MANGA
    return if (total != null && total > 0) {
        stringResource(if (manga) R.string.profile_chapter_of else R.string.profile_episode_of, progress, total)
    } else {
        stringResource(if (manga) R.string.profile_chapter else R.string.profile_episode, progress)
    }
}

/** One set of row date formats per locale, shared by every row. Rows compose on the main thread only. */
private val rowDateFormats = HashMap<Locale, RowDates>()

private fun rowDates(locale: Locale): RowDates = rowDateFormats.getOrPut(locale) { RowDates(locale) }

private class RowDates(locale: Locale) {
    private val thisYear = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    private val otherYear = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)

    /** List dates (started, finished) are stored as midnight UTC, so they are read back in UTC. */
    fun format(millis: Long, fuzzy: Boolean): String {
        val zone = if (fuzzy) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
        val year = Instant.ofEpochMilli(millis).atZone(zone.toZoneId()).year
        val format = if (year == Instant.now().atZone(zone.toZoneId()).year) thisYear else otherYear
        format.timeZone = zone
        return format.format(Date(millis))
    }
}

/** The app's poster card, with the owner's score where the community average usually sits. */
@Composable
fun ProfileListGridCell(
    entry: LibraryEntry,
    titleLanguage: TitleLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showYourStatus: Boolean = true
) {
    val facts = entry.formatAndYear()
    val score = entry.score?.takeIf { it > 0.0 }?.let { scoreOnScale(it, entry.scoreFormat ?: ScoreFormat.POINT_100) }
    MediaPosterCard(
        item = entry,
        onClick = onClick,
        modifier = modifier,
        titleLanguage = titleLanguage,
        transitionPrefix = TransitionKeys.PROFILE,
        listStatus = if (showYourStatus) LocalLibraryStatuses.current[entry.mediaId] else null,
        meta = {
            if (facts != null) MediaPosterCardDefaults.MetaText(facts)
            if (score != null) {
                if (facts != null) MediaPosterCardDefaults.MetaText("·")
                MediaPosterCardDefaults.MetaText(score, emphasized = true)
            }
        }
    )
}

/** Numeric scores carry their scale, "8 / 10", stars and faces read on their own. */
private fun scoreOnScale(score: Double, format: ScoreFormat): String = when (format) {
    ScoreFormat.POINT_10, ScoreFormat.POINT_10_DECIMAL -> formatScore(score, format) + " / 10"
    ScoreFormat.POINT_100 -> formatScore(score, format) + " / 100"
    else -> formatScore(score, format)
}
