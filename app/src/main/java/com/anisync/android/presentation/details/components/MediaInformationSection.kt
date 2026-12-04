package com.anisync.android.presentation.details.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaRanking
import com.anisync.android.domain.MediaRankingType
import com.anisync.android.domain.StudioRef
import com.anisync.android.presentation.components.AppModalBottomSheet
import com.anisync.android.presentation.components.HeaderLevel
import com.anisync.android.presentation.components.SectionHeader

import com.anisync.android.presentation.util.formatAsTitle
import com.anisync.android.presentation.util.formatCountdownAdaptive
import com.anisync.android.presentation.util.mediaRankingLabel
import com.anisync.android.presentation.util.rememberCopyToClipboard
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaType
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

/**
 * The Information block: two headline rankings, then every scalar fact in one static two-column
 * grid, then the array facts (titles, synonyms, producers) as full-width rows.
 *
 * This used to be three independently scrolling rows of pills, which clipped values at the right
 * edge, hid whichever facts happened to land off screen, and gave a wide window nothing to do with
 * its extra width. The pill anatomy survives — a tinted round icon beside a label over a bold
 * value — the horizontal scrolling does not.
 */
@Composable
fun MediaInformationSection(
    details: MediaDetails,
    malStats: com.anisync.android.domain.MalAnimeStats? = null,
    modifier: Modifier = Modifier,
    onStudioClick: (Int) -> Unit = {},
    onRankingClick: (MediaRanking) -> Unit = {},
    onStatusClick: () -> Unit = {},
    onEpisodesClick: () -> Unit = {},
    onSeasonClick: () -> Unit = {},
    onSourceClick: () -> Unit = {}
) {
    var activeSheet by remember { mutableStateOf<InfoSheetKind?>(null) }

    // The airing countdown has its own strip under the tracker now, so it is not repeated here.
    val infoItems = buildInfoItems(
        details,
        onStudioClick,
        onStatusClick,
        onEpisodesClick,
        onSeasonClick,
        onSourceClick,
        includeAiringCountdown = false
    )
    val expandableItems = buildExpandableInfoItems(details) { activeSheet = it }
    val headlineRankings = details.rankings.take(2)
    val combinedMembers = if (details.type == MediaType.ANIME) {
        listOfNotNull(details.popularity, malStats?.members).takeIf { it.isNotEmpty() }?.sum()
    } else null

    if (infoItems.isEmpty() && expandableItems.isEmpty() && headlineRankings.isEmpty()) return

    Column(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.section_information),
            level = HeaderLevel.Section
        )

        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))

        if (combinedMembers != null || (details.type == MediaType.ANIME && malStats?.popularityRank != null)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensionResource(R.dimen.spacing_large)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_medium))
            ) {
                if (combinedMembers != null) {
                    InfoPill(
                        icon = Icons.Rounded.Visibility,
                        iconResId = null,
                        label = "Popularitas gabungan",
                        value = NumberFormat.getNumberInstance(Locale("id", "ID")).format(combinedMembers),
                        iconTint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (details.type == MediaType.ANIME && malStats?.popularityRank != null) {
                    InfoPill(
                        icon = Icons.Rounded.Star,
                        iconResId = null,
                        label = "Peringkat popularitas MAL",
                        value = "#${malStats.popularityRank}",
                        iconTint = Color(0xFFFFC107),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (combinedMembers != null && malStats?.popularityRank == null) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
        }

        // Headline community rankings (AniList orders the all-time pair first).
        // Tapping opens Discover search scoped to the ranking.
        if (headlineRankings.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensionResource(R.dimen.spacing_large)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_medium))
            ) {
                headlineRankings.forEach { ranking ->
                    RankingInfoPill(
                        ranking = ranking,
                        onClick = { onRankingClick(ranking) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // A lone ranking keeps its half rather than stretching across the row.
                if (headlineRankings.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))
        }

        if (infoItems.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(dimensionResource(R.dimen.corner_radius_extra_large)),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensionResource(R.dimen.spacing_large))
            ) {
                BoxWithConstraints(modifier = Modifier.padding(dimensionResource(R.dimen.spacing_medium))) {
                    val gap = dimensionResource(R.dimen.spacing_medium)
                    val halfTextWidth = (maxWidth - gap) / 2 - FactIconSize - dimensionResource(R.dimen.spacing_normal)
                    val facts = widenWhatHalfCannotHold(infoItems, halfTextWidth)
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        factRows(facts) { it.wide }.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gap),
                                verticalAlignment = Alignment.Top
                            ) {
                                rowItems.forEach { item ->
                                    FactCell(item = item, modifier = Modifier.weight(1f))
                                }
                                // An odd count leaves the last cell in its own column rather than
                                // stretching it across both.
                                if (rowItems.size == 1 && !rowItems[0].wide) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        expandableItems.forEach { item ->
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_small)))
            ExpandRow(item = item)
        }
    }

    activeSheet?.let { kind ->
        InfoExpandSheet(
            kind = kind,
            details = details,
            onStudioClick = onStudioClick,
            onDismiss = { activeSheet = null }
        )
    }
}

@Composable
private fun FactCell(item: InfoItem, modifier: Modifier = Modifier) {
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(FactIconSize)
                    .background(item.iconTint.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (item.iconResId != null) {
                    Icon(
                        painter = painterResource(id = item.iconResId),
                        contentDescription = null,
                        tint = item.iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (item.icon != null) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.spacing_normal)))
            Column {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.value,
                    style = factValueStyle(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (item.wide) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val onClick = item.onClick
    if (onClick != null) {
        Box(modifier = modifier.clickable(onClick = onClick)) { content() }
    } else {
        Box(modifier = modifier) { content() }
    }
}

/** Titles, synonyms and producers: a count and a chevron onto the sheet that lists them. */
@Composable
private fun ExpandRow(item: InfoItem) {
    Surface(
        shape = RoundedCornerShape(dimensionResource(R.dimen.corner_radius_large)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensionResource(R.dimen.spacing_large))
            .clickable(enabled = item.onClick != null) { item.onClick?.invoke() }
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = dimensionResource(R.dimen.spacing_medium),
                vertical = dimensionResource(R.dimen.spacing_normal)
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item.icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = item.iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(dimensionResource(R.dimen.spacing_normal)))
            }
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (item.value.isNotBlank()) {
                Text(
                    text = item.value,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(dimensionResource(R.dimen.spacing_small)))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private data class InfoItem(
    val icon: ImageVector? = null,
    val iconResId: Int? = null,
    val label: String,
    val value: String,
    val iconTint: Color,
    val isStatus: Boolean = false,
    val showChevron: Boolean = false,
    /** Takes a row of its own. Half the card on a 360dp phone cannot hold even one full date. */
    val wide: Boolean = false,
    val onClick: (() -> Unit)? = null
)

private val FactIconSize = 32.dp

@Composable
private fun factValueStyle(): TextStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

/**
 * Widens every fact that half the card would cut after two lines or break inside a word, the way
 * a long hashtag such as #VINLAND_SAGA broke on a phone.
 */
@Composable
private fun widenWhatHalfCannotHold(items: List<InfoItem>, halfTextWidth: Dp): List<InfoItem> {
    val measurer = rememberTextMeasurer()
    val style = factValueStyle()
    val widthPx = with(LocalDensity.current) { halfTextWidth.roundToPx() }
    val values = items.map { it.value }
    val overflowing = remember(values, widthPx, style) {
        values.filterNot { it.fitsInHalf(measurer, style, widthPx) }.toSet()
    }
    return items.map { if (!it.wide && it.value in overflowing) it.copy(wide = true) else it }
}

private fun String.fitsInHalf(measurer: TextMeasurer, style: TextStyle, widthPx: Int): Boolean {
    if (widthPx <= 0) return true
    val wordTooLong = split(' ').any { word ->
        measurer.measure(word, style, softWrap = false, maxLines = 1).size.width > widthPx
    }
    return !wordTooLong &&
        measurer.measure(this, style, constraints = Constraints(maxWidth = widthPx)).lineCount <= 2
}

/**
 * Pairs the facts into rows of two. A wide fact waits for the pair it interrupts to fill, then
 * takes the next row alone, so no half row is left empty in the middle of the grid.
 */
internal fun <T : Any> factRows(items: List<T>, isWide: (T) -> Boolean): List<List<T>> {
    val rows = mutableListOf<List<T>>()
    val waiting = mutableListOf<T>()
    var open: T? = null
    for (item in items) {
        when {
            isWide(item) && open == null -> rows += listOf(item)
            isWide(item) -> waiting += item
            open == null -> open = item
            else -> {
                rows += listOf(open, item)
                open = null
                waiting.forEach { rows += listOf(it) }
                waiting.clear()
            }
        }
    }
    open?.let { rows += listOf(it) }
    waiting.forEach { rows += listOf(it) }
    return rows
}

/**
 * A community ranking as an info pill: rank number as the bold value under the
 * ranking's scope label. Shared by the Information section and the Stats tab.
 */
@Composable
fun RankingInfoPill(
    ranking: MediaRanking,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    InfoPill(
        modifier = modifier,
        icon = when (ranking.type) {
            MediaRankingType.RATED -> Icons.Rounded.Star
            MediaRankingType.POPULAR -> Icons.Filled.Favorite
        },
        iconResId = null,
        label = mediaRankingLabel(ranking),
        value = "#${ranking.rank}",
        iconTint = when (ranking.type) {
            MediaRankingType.RATED -> Color(0xFFFFC107)
            MediaRankingType.POPULAR -> MaterialTheme.colorScheme.error
        },
        onClick = onClick
    )
}

@Composable
private fun buildInfoItems(
    details: MediaDetails,
    onStudioClick: (Int) -> Unit,
    onStatusClick: () -> Unit,
    onEpisodesClick: () -> Unit,
    onSeasonClick: () -> Unit,
    onSourceClick: () -> Unit,
    includeAiringCountdown: Boolean = true
): List<InfoItem> {
    val items = mutableListOf<InfoItem>()
    val uriHandler = LocalUriHandler.current

    // 1. Status
    val statusValue = when {
        details.status.equals("NOT_YET_RELEASED", ignoreCase = true) -> stringResource(R.string.media_status_upcoming)
        details.status.equals("RELEASING", ignoreCase = true) -> stringResource(R.string.media_status_releasing)
        details.status.equals("FINISHED", ignoreCase = true) -> stringResource(R.string.media_status_finished)
        else -> details.status.formatAsTitle() ?: stringResource(R.string.unknown)
    }
    items.add(
        InfoItem(
            icon = MediaDetailsIcons.getStatusIcon(details.status),
            label = stringResource(R.string.stat_status),
            value = statusValue,
            iconTint = MediaDetailsIcons.getStatusColor(details.status),
            isStatus = true,
            onClick = onStatusClick
        )
    )

    // 1b. Airing countdown (only when next episode known)
    if (includeAiringCountdown) details.nextAiringEpisode?.let { airing ->
        val remaining = rememberLiveCountdownSeconds(airing.airingAt, airing.timeUntilAiring)
        if (remaining > 0) {
            items.add(
                InfoItem(
                    icon = Icons.Default.HourglassBottom,
                    label = stringResource(R.string.stat_next_episode),
                    value = stringResource(
                        R.string.airing_countdown_value,
                        airing.episode,
                        formatCountdownAdaptive(remaining)
                    ),
                    iconTint = MaterialTheme.colorScheme.primary
                )
            )
        }
    }

    // 2. Episodes
    val episodesLabel = if (details.type == MediaType.MANGA) {
        stringResource(R.string.stat_chapters)
    } else {
        stringResource(R.string.stat_episodes)
    }
    val episodesValue = if (details.type == MediaType.MANGA) {
        details.chapters?.let { "$it" } ?: stringResource(R.string.unknown)
    } else {
        when {
            details.episodes != null -> "${details.episodes}"
            details.nextAiringEpisode != null -> "${details.nextAiringEpisode.episode - 1}"
            else -> "?"
        }
    }
    // Append unit suffix based on type
    val fullEpisodesValue = if (episodesValue != "?") {
        if (details.type == MediaType.MANGA) "$episodesValue Chs" else "$episodesValue Episode"
    } else {
        stringResource(R.string.unknown)
    }

    items.add(
        InfoItem(
            icon = MediaDetailsIcons.getEpisodesIcon(details.type),
            label = episodesLabel,
            value = fullEpisodesValue,
            iconTint = MaterialTheme.colorScheme.primary,
            onClick = onEpisodesClick
        )
    )

    // 3. Duration
    details.duration?.let { duration ->
        items.add(
            InfoItem(
                icon = Icons.Default.AccessTime,
                label = stringResource(R.string.stat_duration),
                value = "$duration menit",
                iconTint = MaterialTheme.colorScheme.secondary
            )
        )
    }

    // 4. Season
    details.seasonYear?.let { year ->
        val seasonValue = details.season?.let { season ->
            "${season.lowercase().replaceFirstChar { it.uppercase() }} $year"
        } ?: year.toString()

        if (MediaDetailsIcons.useCustomSeasonIcon(details.season)) {
            items.add(
                InfoItem(
                    iconResId = MediaDetailsIcons.getSeasonIconResId(details.season),
                    label = stringResource(R.string.stat_season),
                    value = seasonValue,
                    iconTint = MediaDetailsIcons.getSeasonColor(details.season),
                    onClick = onSeasonClick
                )
            )
        } else {
            items.add(
                InfoItem(
                    icon = MediaDetailsIcons.getSeasonIcon(details.season)!!,
                    label = stringResource(R.string.stat_season),
                    value = seasonValue,
                    iconTint = MediaDetailsIcons.getSeasonColor(details.season),
                    onClick = onSeasonClick
                )
            )
        }
    }

    // 5. Aired Date (Start - End)
    val startDate = details.startDate
    val endDate = details.endDate
    val isDateRange = startDate != null && endDate != null
    val airedDateValue = if (startDate != null && endDate != null) {
        // A range that has to wrap breaks at the dash, never inside a date.
        "${startDate.keptTogether()} - ${endDate.keptTogether()}"
    } else {
        startDate
    }
    airedDateValue?.let { aired ->
        items.add(
            InfoItem(
                icon = Icons.Default.DateRange,
                label = stringResource(R.string.stat_aired),
                value = aired,
                iconTint = MaterialTheme.colorScheme.primary,
                wide = isDateRange
            )
        )
    }

    // 6. Source
    val sourceValue = details.source?.let { getSourceDisplayName(it) } ?: stringResource(R.string.unknown)
    items.add(
        InfoItem(
            icon = MediaDetailsIcons.getSourceIcon(),
            label = stringResource(R.string.stat_source),
            value = sourceValue,
            iconTint = MaterialTheme.colorScheme.tertiary,
            onClick = onSourceClick
        )
    )

    // 6. Studio
    details.studio?.let { studio ->
        items.add(
            InfoItem(
                icon = Icons.Default.Business,
                label = stringResource(R.string.stat_studio),
                value = studio.name,
                iconTint = Color(0xFFFF9800), // Orange
                onClick = { onStudioClick(studio.id) }
            )
        )
    }

    // 7. Official hashtag(s). Tapping opens an X (Twitter) search — OR-joined so
    // multi-hashtag media ("#frieren #葬送のフリーレン") match either variant.
    if (details.hashtags.isNotEmpty()) {
        items.add(
            InfoItem(
                icon = Icons.Default.Tag,
                label = stringResource(R.string.stat_hashtag),
                value = details.hashtags.joinToString(" "),
                iconTint = MaterialTheme.colorScheme.secondary,
                onClick = {
                    val query = android.net.Uri.encode(details.hashtags.joinToString(" OR "))
                    uriHandler.openUri("https://x.com/search?q=$query")
                }
            )
        )
    }

    return items
}

private fun String.keptTogether(): String = replace(' ', '\u00A0')

@Composable
private fun InfoPill(
    icon: ImageVector?,
    iconResId: Int?,
    label: String,
    value: String,
    iconTint: Color,
    modifier: Modifier = Modifier,
    isStatus: Boolean = false,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    // Grows when a two-line ranking label needs the room; 56dp is the resting touch target.
    val cardModifier = modifier.heightIn(min = 56.dp)
    val cardShape = RoundedCornerShape(16.dp)
    val cardColors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = cardModifier,
            shape = cardShape,
            colors = cardColors
        ) {
            InfoPillContent(icon, iconResId, label, value, iconTint, showChevron)
        }
        return
    }
    Card(
        modifier = cardModifier,
        shape = cardShape,
        colors = cardColors
    ) {
        InfoPillContent(icon, iconResId, label, value, iconTint, showChevron)
    }
}

@Composable
private fun InfoPillContent(
    icon: ImageVector?,
    iconResId: Int?,
    label: String,
    value: String,
    iconTint: Color,
    showChevron: Boolean = false
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = iconTint.copy(alpha = 0.12f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (iconResId != null) {
                Icon(
                    painter = painterResource(id = iconResId),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showChevron) {
            // Single-line "expand" pill: bold label (+ optional count) and a trailing chevron.
            Text(
                text = if (value.isBlank()) label else "$label · $value",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Column(
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Live ticker that returns seconds remaining until [airingAt] (unix seconds, absolute).
 * Uses absolute time so the value stays accurate across cache reads and backgrounding.
 * [fallbackSeconds] is used only if airingAt is in the past relative to device clock
 * (e.g., clock skew vs. server-snapshot time).
 */
@Composable
internal fun rememberLiveCountdownSeconds(airingAt: Long, fallbackSeconds: Int): Int {
    var secs by remember(airingAt) {
        val now = System.currentTimeMillis() / 1000
        val initial = (airingAt - now).toInt()
        mutableIntStateOf(if (initial > 0) initial else fallbackSeconds.coerceAtLeast(0))
    }
    LaunchedEffect(airingAt) {
        while (secs > 0) {
            delay(1_000)
            val now = System.currentTimeMillis() / 1000
            secs = ((airingAt - now).coerceAtLeast(0)).toInt()
        }
    }
    return secs
}

@Composable
private fun getSourceDisplayName(source: String): String =
    com.anisync.android.type.MediaSource.safeValueOf(source.uppercase()).toLabel()
        ?: source.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }

// --- Expandable "array" pills (Titles / Synonyms / Producers) ---------------------------------

private enum class InfoSheetKind { TITLES, PRODUCERS }

/**
 * Builds the tappable "expand" pills that trail the scalar info pills. Titles and synonyms share
 * one bottom sheet; producer studios keep their own. Only pills with data are emitted.
 */
@Composable
private fun buildExpandableInfoItems(
    details: MediaDetails,
    onOpen: (InfoSheetKind) -> Unit
): List<InfoItem> {
    val items = mutableListOf<InfoItem>()

    val titleCount = listOfNotNull(
        details.titleRomaji?.takeIf { it.isNotBlank() },
        details.titleEnglish?.takeIf { it.isNotBlank() },
        details.titleNative?.takeIf { it.isNotBlank() }
    ).size + details.synonyms.count { it.isNotBlank() }
    val hasTitles = titleCount > 0
    if (hasTitles) {
        items.add(
            InfoItem(
                icon = Icons.Default.Translate,
                label = stringResource(R.string.details_label_titles),
                value = titleCount.toString(),
                iconTint = MaterialTheme.colorScheme.primary,
                showChevron = true,
                onClick = { onOpen(InfoSheetKind.TITLES) }
            )
        )
    }
    val studios = details.studios.ifEmpty { listOfNotNull(details.studio) }
    if (studios.isNotEmpty() || details.producers.isNotEmpty()) {
        items.add(
            InfoItem(
                icon = Icons.Default.Factory,
                label = "${stringResource(R.string.stat_studio)} & ${stringResource(R.string.details_label_producers)}",
                value = "${studios.size} & ${details.producers.size}",
                iconTint = Color(0xFFFF9800),
                showChevron = true,
                onClick = { onOpen(InfoSheetKind.PRODUCERS) }
            )
        )
    }
    return items
}

@Composable
fun MediaTitlesSheet(details: MediaDetails, onDismiss: () -> Unit) {
    InfoExpandSheet(
        kind = InfoSheetKind.TITLES,
        details = details,
        onStudioClick = {},
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun InfoExpandSheet(
    kind: InfoSheetKind,
    details: MediaDetails,
    onStudioClick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val copyToClipboard = rememberCopyToClipboard()
    val titleClipLabel = stringResource(R.string.clip_label_title)
    val copiedTitleMessage = stringResource(R.string.copied_title)
    val copyTitle: (String) -> Unit = { copyToClipboard(titleClipLabel, it, copiedTitleMessage) }

    AppModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(R.dimen.spacing_large))
                .padding(bottom = 32.dp)
        ) {
            val studiosLabel = stringResource(R.string.stat_studio)
            val producersLabel = stringResource(R.string.details_label_producers)
            val title = when (kind) {
                InfoSheetKind.TITLES -> stringResource(R.string.details_label_titles)
                InfoSheetKind.PRODUCERS -> "$studiosLabel & $producersLabel"
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.spacing_medium)))

            when (kind) {
                InfoSheetKind.TITLES -> {
                    val titles = listOf(
                        R.string.details_label_romaji to details.titleRomaji,
                        R.string.details_label_english to details.titleEnglish,
                        R.string.details_label_native to details.titleNative
                    ).mapNotNull { (label, title) -> title?.takeIf { it.isNotBlank() }?.let { label to it } }
                    Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_medium))) {
                        if (titles.isNotEmpty()) {
                            CopyableNamesCard {
                                titles.forEach { (label, title) ->
                                    CopyableNameRow(stringResource(label), title, copyTitle)
                                }
                            }
                        }
                        val synonyms = details.synonyms.filter { it.isNotBlank() }
                        if (synonyms.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.details_label_synonyms),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "·",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                                Text(
                                    text = synonyms.size.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            CopyableNameChips(names = synonyms, onCopy = copyTitle)
                        }
                    }
                }
                InfoSheetKind.PRODUCERS -> {
                    val studios = details.studios.ifEmpty { listOfNotNull(details.studio) }
                    Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_medium))) {
                        if (studios.isNotEmpty()) {
                            Text(
                                text = studiosLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ProducerChips(studios, onStudioClick)
                        }
                        if (studios.isNotEmpty() && details.producers.isNotEmpty()) {
                            androidx.compose.material3.HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                        }
                        if (details.producers.isNotEmpty()) {
                            Text(
                                text = producersLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ProducerChips(details.producers, onStudioClick)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProducerChips(producers: List<StudioRef>, onStudioClick: (Int) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        producers.forEach { studio ->
            Surface(
                modifier = Modifier.height(32.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
            ) {
                Box(
                    modifier = Modifier
                        .clickable { onStudioClick(studio.id) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = studio.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
