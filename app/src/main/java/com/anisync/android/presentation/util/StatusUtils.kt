package com.anisync.android.presentation.util

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.anisync.android.R
import com.anisync.android.domain.LibraryPriority
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.OriginCountry
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaSource
import com.anisync.android.type.MediaStatus
import com.anisync.android.type.MediaType

@Composable
fun LibraryStatus.toLabel(type: MediaType?): String {
    val isManga = type == MediaType.MANGA
    return when(this) {
        LibraryStatus.CURRENT -> if (isManga) stringResource(R.string.status_reading) else stringResource(R.string.status_watching)
        LibraryStatus.PLANNING -> stringResource(R.string.status_planning)
        LibraryStatus.COMPLETED -> stringResource(R.string.status_completed)
        LibraryStatus.PAUSED -> stringResource(R.string.status_paused)
        LibraryStatus.DROPPED -> stringResource(R.string.status_dropped)
        LibraryStatus.REPEATING -> if (isManga) stringResource(R.string.status_rereading) else stringResource(R.string.status_rewatching)
        LibraryStatus.UNKNOWN -> stringResource(R.string.unknown)
    }
}

/** Sentinel tab id for the synthetic, always-first "All" library tab (union of every status list). */
const val LIBRARY_ALL_TAB_ID = com.anisync.android.domain.LibraryTabs.ALL_ID

/** Tab id for the Favorites list, matching the format stored in the AppSettings tab order. */
const val LIBRARY_FAVORITES_TAB_ID = "status:FAVORITES"

/**
 * Resolves a library tab identifier — [LIBRARY_ALL_TAB_ID], [LIBRARY_FAVORITES_TAB_ID],
 * "status:<NAME>", or a raw custom-list name — to its display label. Single source of truth shared
 * by the tab row, the manage-lists sheet, and the search category chips.
 */
@Composable
fun libraryTabLabel(tabId: String, type: MediaType?): String = when {
    tabId == LIBRARY_ALL_TAB_ID -> stringResource(R.string.all)
    tabId == LIBRARY_FAVORITES_TAB_ID -> "Favorites"
    tabId.startsWith("status:") -> {
        val statusName = tabId.removePrefix("status:")
        LibraryStatus.entries.find { it.name == statusName }?.toLabel(type) ?: statusName
    }
    else -> tabId
}

/** Status accent color, shared by the Following cards and the profile list rows. */
fun LibraryStatus.toColor(): Color = when (this) {
    LibraryStatus.CURRENT -> Color(0xFF4CAF50)
    LibraryStatus.COMPLETED -> Color(0xFF2196F3)
    LibraryStatus.PLANNING -> Color(0xFF9C27B0)
    LibraryStatus.PAUSED -> Color(0xFFFF9800)
    LibraryStatus.DROPPED -> Color(0xFFF44336)
    LibraryStatus.REPEATING -> Color(0xFF009688)
    LibraryStatus.UNKNOWN -> Color(0xFF9E9E9E)
}

fun LibraryStatus.toIcon(type: MediaType?): ImageVector {
    val isManga = type == MediaType.MANGA
    return when(this) {
        LibraryStatus.CURRENT -> if (isManga) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow
        LibraryStatus.PLANNING -> Icons.Default.Event
        LibraryStatus.COMPLETED -> Icons.Default.Check
        LibraryStatus.DROPPED -> Icons.Default.Delete
        LibraryStatus.PAUSED -> Icons.Default.Pause
        LibraryStatus.REPEATING -> Icons.Default.Repeat
        else -> Icons.Default.Add
    }
}

/**
 * The list glyphs from the design file, drawn from the exported paths rather than the Material set.
 *
 * These differ from [toIcon] on purpose: a bookmark for Planning, a clock for Paused and a cross
 * for Dropped read as "which list" rather than "what happens if I tap this".
 */
@Composable
fun LibraryStatus.toListIcon(): ImageVector = ImageVector.vectorResource(toListIconRes())

@DrawableRes
fun LibraryStatus.toListIconRes(): Int = when (this) {
    LibraryStatus.CURRENT -> R.drawable.ic_list_watching
    LibraryStatus.REPEATING -> R.drawable.ic_list_repeating
    LibraryStatus.PLANNING -> R.drawable.ic_list_planning
    LibraryStatus.PAUSED -> R.drawable.ic_list_paused
    LibraryStatus.COMPLETED -> R.drawable.ic_list_completed
    LibraryStatus.DROPPED -> R.drawable.ic_list_dropped
    LibraryStatus.UNKNOWN -> R.drawable.ic_list_custom
}

@Composable
fun LibraryPriority.toLabel(): String = when (this) {
    LibraryPriority.LOW -> stringResource(R.string.priority_low)
    LibraryPriority.MEDIUM -> stringResource(R.string.priority_medium)
    LibraryPriority.HIGH -> stringResource(R.string.priority_high)
}

/** Chevrons, from the design file: one down for Low, one up for Medium, two up for High. */
@DrawableRes
fun LibraryPriority.toIconRes(): Int = when (this) {
    LibraryPriority.LOW -> R.drawable.ic_priority_low
    LibraryPriority.MEDIUM -> R.drawable.ic_priority_medium
    LibraryPriority.HIGH -> R.drawable.ic_priority_high
}

@Composable
fun LibraryPriority.toIcon(): ImageVector = ImageVector.vectorResource(toIconRes())

@Composable
fun MediaStatus.toLabel(): String {
    return when (this) {
        MediaStatus.RELEASING -> stringResource(R.string.media_status_releasing)
        MediaStatus.FINISHED -> stringResource(R.string.media_status_finished)
        MediaStatus.NOT_YET_RELEASED -> stringResource(R.string.media_status_not_yet_released)
        MediaStatus.CANCELLED -> stringResource(R.string.media_status_cancelled)
        MediaStatus.HIATUS -> stringResource(R.string.media_status_hiatus)
        MediaStatus.UNKNOWN__ -> ""
    }
}

@Composable
fun MediaSource.toLabel(): String? = when (this) {
    MediaSource.ORIGINAL -> stringResource(R.string.source_original)
    MediaSource.MANGA -> stringResource(R.string.source_manga)
    MediaSource.LIGHT_NOVEL -> stringResource(R.string.source_light_novel)
    MediaSource.VISUAL_NOVEL -> stringResource(R.string.source_visual_novel)
    MediaSource.VIDEO_GAME -> stringResource(R.string.source_video_game)
    MediaSource.OTHER -> stringResource(R.string.source_other)
    MediaSource.NOVEL -> stringResource(R.string.source_novel)
    MediaSource.DOUJINSHI -> stringResource(R.string.source_doujinshi)
    MediaSource.ANIME -> stringResource(R.string.source_anime)
    MediaSource.WEB_NOVEL -> stringResource(R.string.source_web_novel)
    MediaSource.LIVE_ACTION -> stringResource(R.string.source_live_action)
    MediaSource.GAME -> stringResource(R.string.source_game)
    MediaSource.COMIC -> stringResource(R.string.source_comic)
    MediaSource.MULTIMEDIA_PROJECT -> stringResource(R.string.source_multimedia_project)
    MediaSource.PICTURE_BOOK -> stringResource(R.string.source_picture_book)
    MediaSource.UNKNOWN__ -> null
}

@Composable
fun OriginCountry.toLabel(): String = stringResource(
    when (this) {
        OriginCountry.JAPAN -> R.string.country_japan
        OriginCountry.SOUTH_KOREA -> R.string.country_south_korea
        OriginCountry.CHINA -> R.string.country_china
        OriginCountry.TAIWAN -> R.string.country_taiwan
    }
)

@Composable
fun MediaSeason.toLabel(): String? = when (this) {
    MediaSeason.WINTER -> stringResource(R.string.season_winter)
    MediaSeason.SPRING -> stringResource(R.string.season_spring)
    MediaSeason.SUMMER -> stringResource(R.string.season_summer)
    MediaSeason.FALL -> stringResource(R.string.season_fall)
    MediaSeason.UNKNOWN__ -> null
}

/**
 * Converts a MediaFormat enum to a user-friendly display label.
 * For example: TV -> "TV Series", MOVIE -> "Movie", OVA -> "OVA", etc.
 */
@Composable
fun MediaFormat.toLabel(): String {
    return when (this) {
        MediaFormat.TV -> stringResource(R.string.format_tv)
        MediaFormat.TV_SHORT -> stringResource(R.string.format_tv_short)
        MediaFormat.MOVIE -> stringResource(R.string.format_movie)
        MediaFormat.SPECIAL -> stringResource(R.string.format_special)
        MediaFormat.OVA -> stringResource(R.string.format_ova)
        MediaFormat.ONA -> stringResource(R.string.format_ona)
        MediaFormat.MUSIC -> stringResource(R.string.format_music)
        MediaFormat.MANGA -> stringResource(R.string.media_type_manga)
        MediaFormat.NOVEL -> stringResource(R.string.format_novel)
        MediaFormat.ONE_SHOT -> stringResource(R.string.format_one_shot)
        MediaFormat.UNKNOWN__ -> stringResource(R.string.unknown)
    }
}

/**
 * Formats a snake_case string (e.g., "SOME_STATUS") to Title Case (e.g., "Some Status").
 * Returns null if the input is null.
 */
fun String?.formatAsTitle(): String? {
    if (this == null) return null
    return this.replace("_", " ")
        .split(" ")
        .joinToString(" ") { word ->
            when (word.uppercase()) {
                "TV", "OVA", "ONA" -> word.uppercase()
                else -> word.lowercase().replaceFirstChar { char -> char.uppercase() }
            }
        }
}

/**
 * Display label for a community ranking: "highest rated all time" → "Highest Rated
 * All Time"; seasonal/yearly ranks get their scope appended ("Highest Rated Fall 2023").
 * Shared by the media Stats tab pills and the overview Information cards.
 */
fun mediaRankingLabel(ranking: com.anisync.android.domain.MediaRanking): String = buildString {
    append(ranking.context.formatAsTitle() ?: ranking.context)
    if (!ranking.allTime) {
        ranking.season?.let { append(' ').append(it.formatAsTitle()) }
        ranking.year?.let { append(' ').append(it) }
    }
}


