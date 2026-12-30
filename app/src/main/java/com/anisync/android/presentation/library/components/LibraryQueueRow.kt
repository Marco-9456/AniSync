package com.anisync.android.presentation.library.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryPriority
import com.anisync.android.domain.url
import com.anisync.android.presentation.components.AverageScoreBadge
import com.anisync.android.presentation.components.LibraryCoverBadges
import com.anisync.android.presentation.details.MediaHandoffs
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.coverFlight
import com.anisync.android.presentation.navigation.coverMorphCard
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalTitleLanguage
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.bouncyClickable
import com.anisync.android.presentation.util.bouncyCombinedClickable
import com.anisync.android.presentation.util.coverCacheKey
import com.anisync.android.presentation.util.formatTimeUntilAiring
import com.anisync.android.presentation.util.rememberHapticFeedback
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.ListIndicatorKind
import com.anisync.android.ui.theme.listIndicatorColor
import com.anisync.android.util.getTitle

/**
 * Card height. Fixed so the right-hand action column lines up down the whole list, and shared with
 * the loading row so the list does not jump when it arrives.
 */
internal val RowHeight = 112.dp
private val CoverWidth = 70.dp
private val ActionSize = 56.dp
private val QueueCardShape = RoundedCornerShape(16.dp)
private val QueueCoverShape = RoundedCornerShape(12.dp)

/**
 * Above this many episodes a tick per episode is thinner than the gaps between them, so the bar
 * degrades to a continuous three-tier fill instead.
 */
private const val MaxTicks = 16

/**
 * A row of the library queue: cover, title, one line of state, an episode bar, and the single
 * action you came here to press.
 *
 * The card carries one action rather than the +/- pair the poster card used to: decrements are a
 * correction, increments are the daily job, and giving them equal weight cost half the action area
 * and a whole row of card height. Correcting a mistake goes through the edit sheet on long-press
 * of the button, which is also where every other per-entry field already lives.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryQueueRow(
    entry: LibraryEntry,
    mediaType: MediaType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleLanguage: TitleLanguage = LocalTitleLanguage.current,
    /** Off wherever the view already states the priority, which is the Priority sort's headers. */
    showPriority: Boolean = false,
    showAverageScore: Boolean = false,
    onIncrement: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val effectsSpec = AppMotion.rememberSlowEffectsSpec()
    val haptic = rememberHapticFeedback()

    val title = entry.getTitle(titleLanguage)
    val total = if (mediaType == MediaType.MANGA) entry.totalChapters else entry.totalEpisodes
    val aired = airedCount(entry, total)
    val animatedProgress by animateFloatAsState(
        targetValue = if ((total ?: 0) > 0) entry.progress.toFloat() / total!! else 0f,
        animationSpec = effectsSpec,
        label = "QueueProgress"
    )

    val shape = QueueCardShape
    val coverKey = coverCacheKey(TransitionKeys.LIBRARY, entry.mediaId, entry.cover.url() ?: entry.coverUrl)
    val open = {
        MediaHandoffs.offerCoverKey(entry.mediaId, coverKey)
        onClick()
    }
    val clickModifier = if (onLongPress != null) {
        Modifier.bouncyCombinedClickable(
            onClick = open,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongPress()
            },
            role = Role.Button,
            onClickLabel = stringResource(R.string.a11y_action_open_details, title),
            onLongClickLabel = stringResource(R.string.a11y_action_select_entry),
            clipShape = shape
        )
    } else {
        Modifier.bouncyClickable(
            onClick = open,
            role = Role.Button,
            onClickLabel = stringResource(R.string.a11y_action_open_details, title),
            clipShape = shape
        )
    }

    val sharedModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            coverMorphCard(
                key = TransitionKeys.container(TransitionKeys.LIBRARY, entry.mediaId),
                animatedVisibilityScope = animatedVisibilityScope,
                shape = shape
            )
        }
    } else {
        Modifier
    }

    MorphCardHost(modifier = modifier) {
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .testTag("library_card")
            .fillMaxWidth()
            .height(RowHeight)
            .then(clickModifier)
            .then(sharedModifier)
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                }
            )
    ) {
        Row(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            QueueCover(
                entry = entry,
                title = title,
                dimmed = selected,
                priority = entry.priorityLevel.takeIf { showPriority },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                notesOpen = !selectionMode,
                showAverageScore = showAverageScore
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(40.dp)
                )
                Spacer(Modifier.height(6.dp))
                StateLineWithCount(
                    stateLine = { QueueStateLine(entry = entry, total = total, aired = aired) },
                    count = progressLabel(entry.progress, aired, total),
                    compactCount = progressLabel(entry.progress, aired, total, compact = true),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                EpisodeProgressBar(
                    progress = entry.progress,
                    aired = aired,
                    total = total,
                    fraction = animatedProgress,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.width(12.dp))

            Box(
                modifier = Modifier.size(ActionSize).align(Alignment.CenterVertically),
                contentAlignment = Alignment.Center
            ) {
                when {
                    selectionMode -> SelectionCheck(selected = selected)
                    onIncrement != null -> IncrementButton(
                        nextEpisode = entry.progress + 1,
                        onIncrement = onIncrement,
                        onEdit = onEdit
                    )
                    // A list with nothing to advance still gets its one-tap edit.
                    onEdit != null -> EditButton(onEdit = onEdit)
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun QueueCover(
    entry: LibraryEntry,
    title: String,
    dimmed: Boolean,
    priority: LibraryPriority?,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    /** The source the cover flies from, which its image is also cached under for the page. */
    transitionPrefix: String = TransitionKeys.LIBRARY,
    notesOpen: Boolean = true,
    showAverageScore: Boolean = false
) {
    val spatialSpec = AppMotion.rememberSlowSpatialSpec()
    // A list thumbnail this small takes the shape scale's list-item radius, not the 18dp poster
    // radius: 18 on a 70dp-wide cover eats a quarter of its width.
    val shape = QueueCoverShape
    val coverData = entry.cover.url() ?: entry.coverUrl
    val cacheKey = coverCacheKey(transitionPrefix, entry.mediaId, coverData)
    val context = LocalContext.current
    val imageRequest = remember(context, coverData, cacheKey) {
        ImageRequest.Builder(context)
            .data(coverData)
            .crossfade(true)
            .placeholderMemoryCacheKey(cacheKey)
            .memoryCacheKey(cacheKey)
            .build()
    }

    val coverModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        Modifier.coverFlight(TransitionKeys.cover(transitionPrefix, entry.mediaId), sharedTransitionScope, animatedVisibilityScope, shape, spec = spatialSpec)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .width(CoverWidth)
            .aspectRatio(0.7f)
            .then(coverModifier)
            .clip(shape)
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = stringResource(R.string.a11y_media_poster, title),
            onState = rememberCoverDrawnReport(cacheKey),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (dimmed) 0.72f else 1f }
        )

        // Spot an annotated or prioritised entry while scanning, without opening anything
        // (#75, #131). Both marks share this corner, so they stack rather than fight for it.
        LibraryCoverBadges(
            entry = entry,
            title = title,
            priority = priority,
            notesOpen = notesOpen,
            modifier = Modifier.align(Alignment.TopStart)
        )

        if (showAverageScore) {
            AverageScoreBadge(
                averageScore = entry.averageScore,
                besideOwnScore = true,
                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
            )
        }
    }
}

/**
 * The one meta line: an episode you can watch now, or the wait until the next one.
 *
 * Being behind is reported in the tertiary tone rather than the error tone the old badge used. A
 * backlog is the normal state of a library, not a fault, and painting six cards red made the list
 * read as broken.
 */
@Composable
internal fun QueueStateLine(
    entry: LibraryEntry,
    total: Int?,
    aired: Int?,
    modifier: Modifier = Modifier
) {
    val behind = if (aired != null && entry.progress < aired) aired - entry.progress else 0
    val ready = behind > 0
    val countdown = entry.dynamicTimeUntilAiring
    val nextEpisode = entry.nextAiringEpisode

    // "EP 13 out now" reads as a release announcement, which is wrong for anything that finished
    // years ago and is redundant for anything still running: the count of what is waiting says the
    // same thing in fewer words and never implies the show is still going out.
    val label: String? = when {
        ready -> stringResource(R.string.library_episodes_behind_short, behind)

        countdown != null && nextEpisode != null -> stringResource(
            R.string.airing_episode_in,
            nextEpisode,
            formatTimeUntilAiring(countdown)
        )

        total != null && entry.progress >= total ->
            stringResource(R.string.library_all_caught_up)

        else -> null
    }
    if (label == null) return

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (ready) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(listIndicatorColor(ListIndicatorKind.WATCHING).content)
            )
        } else {
            Icon(
                imageVector = if (total != null && entry.progress >= total) {
                    Icons.Default.Check
                } else {
                    Icons.Default.Schedule
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (ready) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The state line with the progress count at the end. The count never ellipsizes, so when both no
 * longer fit (a long count on a narrow phone or at a large display size) the count drops its "out"
 * before "4 behind" is cut short.
 */
@Composable
internal fun StateLineWithCount(
    stateLine: @Composable () -> Unit,
    count: String,
    compactCount: String,
    modifier: Modifier = Modifier
) {
    Layout(
        modifier = modifier,
        content = {
            Box { stateLine() }
            ProgressCount(count)
            ProgressCount(compactCount)
        }
    ) { measurables, constraints ->
        val (line, full, compact) = measurables
        val gap = 8.dp.roundToPx()
        val fits = line.maxIntrinsicWidth(constraints.maxHeight) + gap +
            full.maxIntrinsicWidth(constraints.maxHeight) <= constraints.maxWidth
        val countPlaceable = (if (fits) full else compact).measure(Constraints())
        val linePlaceable = line.measure(
            Constraints(maxWidth = (constraints.maxWidth - gap - countPlaceable.width).coerceAtLeast(0))
        )
        val height = maxOf(linePlaceable.height, countPlaceable.height)
        layout(constraints.maxWidth, height) {
            linePlaceable.place(0, (height - linePlaceable.height) / 2)
            countPlaceable.place(constraints.maxWidth - countPlaceable.width, (height - countPlaceable.height) / 2)
        }
    }
}

@Composable
private fun ProgressCount(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

/**
 * Watched, aired-but-unwatched and unaired in one glyph.
 *
 * A plain bar answers only "how far in"; the interesting question in a library is "how much is
 * waiting for me", which needs the middle tier. Short runs get a tick per episode because that is
 * also the count.
 */
@Composable
fun EpisodeProgressBar(
    progress: Int,
    aired: Int?,
    total: Int?,
    fraction: Float,
    modifier: Modifier = Modifier,
    /** A grid cell is too narrow for a tick per episode; it asks for the continuous form. */
    allowTicks: Boolean = true
) {
    val watched = MaterialTheme.colorScheme.primary
    val available = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val shape = RoundedCornerShape(3.dp)

    when {
        // Short runs get a tick per episode, because at that length the ticks are also the count.
        allowTicks && total != null && total in 1..MaxTicks -> Row(
            modifier = modifier.height(6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            repeat(total) { index ->
                val color = when {
                    index < progress -> watched
                    aired != null && index < aired -> available
                    else -> track
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(shape)
                        .background(color)
                )
            }
        }

        total != null -> Box(modifier = modifier.height(6.dp).clip(shape).background(track)) {
            val airedFraction = if (total > 0 && aired != null) {
                (aired.toFloat() / total).coerceIn(0f, 1f)
            } else {
                fraction
            }
            Box(Modifier.fillMaxWidth(airedFraction).fillMaxSize().background(available))
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxSize().background(watched))
        }

        // No announced ending. Measuring against a denominator that will not exist for years says
        // nothing, so the bar measures against what has actually aired and the run visibly carries
        // on past the end of the track. The gap between the fill and that end is exactly what is
        // waiting to be watched — the thing a "/ ?" bar can never draw.
        aired != null && aired > 0 -> {
            val fill = (progress.toFloat() / aired).coerceIn(0f, 1f)
            if (allowTicks) {
                // Roomy: a dotted tail past the track reads as "and it keeps going".
                Row(
                    modifier = modifier.height(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(shape)
                            .background(available)
                    ) {
                        Box(Modifier.fillMaxWidth(fill).fillMaxSize().background(watched))
                    }
                    Spacer(Modifier.width(6.dp))
                    OpenEndedTail(color = track)
                }
            } else {
                // A grid cell shares one line with a count that can run to four digits each side.
                // The dotted tail costs 20dp there and leaves the bar a stub, so the open end is
                // carried by the track fading out instead — no extra width at all.
                Box(
                    modifier = modifier
                        .height(6.dp)
                        .clip(shape)
                        .background(
                            Brush.horizontalGradient(
                                0f to available,
                                0.8f to available,
                                1f to Color.Transparent
                            )
                        )
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fill)
                            .fillMaxSize()
                            .background(
                                // Only a full fill needs its own fade; a partial one already has
                                // visible track after it saying the run continues.
                                if (fill > 0.98f) {
                                    Brush.horizontalGradient(
                                        0f to watched,
                                        0.8f to watched,
                                        1f to Color.Transparent
                                    )
                                } else {
                                    SolidColor(watched)
                                }
                            )
                    )
                }
            }
        }

        // Nothing known at all: no length, no schedule. The rail claims no denominator.
        else -> Row(
            modifier = modifier.height(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(10) {
                Box(
                    modifier = Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(track)
                )
            }
        }
    }
}

/** The run continues past the track: four dots, fading out. */
@Composable
private fun OpenEndedTail(color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(4) { index ->
            Box(
                modifier = Modifier
                    .size(3.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 1f - index * 0.2f))
            )
        }
    }
}

/**
 * The single primary action, as a squircle so it reads as a control against the card's own radius.
 * Long-press opens the edit sheet, which is where a decrement or any other correction belongs.
 */
@Composable
internal fun IncrementButton(
    nextEpisode: Int,
    onIncrement: () -> Unit,
    onEdit: (() -> Unit)?
) {
    val haptic = rememberHapticFeedback()
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .size(ActionSize)
            .bouncyCombinedClickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncrement()
                },
                onLongClick = onEdit?.let {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        it()
                    }
                },
                role = Role.Button,
                onClickLabel = stringResource(R.string.a11y_action_mark_episode, nextEpisode),
                onLongClickLabel = stringResource(R.string.a11y_action_edit_entry),
                clipShape = shape
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
internal fun EditButton(onEdit: () -> Unit) {
    val haptic = rememberHapticFeedback()
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .size(ActionSize)
            .bouncyClickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEdit()
                },
                role = Role.Button,
                onClickLabel = stringResource(R.string.a11y_action_edit_entry),
                clipShape = shape
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** The action slot becomes the checkbox during selection, so nothing shifts on the way in. */
@Composable
private fun SelectionCheck(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.primary)
                } else {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * The count under a progress bar.
 *
 * With no announced ending the denominator is what has aired, not a question mark: "1175 / 1176
 * out" is a number you can act on, and it is the same denominator the bar is drawn against.
 */
@Composable
fun progressLabel(progress: Int, aired: Int?, total: Int?, compact: Boolean = false): String = when {
    total != null -> stringResource(R.string.progress_format, progress, total.toString())
    aired != null && aired > 0 -> if (compact) {
        // "1175 / 1175 out" beside a bar in a 150dp grid cell leaves the bar a stub.
        stringResource(R.string.progress_format, progress, aired.toString())
    } else {
        stringResource(R.string.library_progress_out, progress, aired)
    }
    else -> stringResource(
        R.string.progress_format,
        progress,
        stringResource(R.string.progress_unknown)
    )
}

/**
 * How many episodes exist to watch right now.
 *
 * The next airing episode number minus one is the last one out; without a schedule the whole run
 * is assumed available, which is right for anything finished.
 */
fun airedCount(entry: LibraryEntry, total: Int?): Int? {
    val next = entry.nextAiringEpisode
    return if (next != null) (next - 1).coerceAtLeast(0) else total
}
