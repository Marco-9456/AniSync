package com.anisync.android.data

import com.anisync.android.SaveMediaListEntryMutation
import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.data.local.entity.MediaDetailsEntity
import com.anisync.android.data.local.toDomain
import com.anisync.android.domain.CoverImage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.fragment.ViewerListEntryFields
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaStatus

/**
 * What a save answered, in the shape every other answer about the viewer's entry has, so a saved
 * entry goes through the same sync rules as one a fetch brought back.
 */
internal fun SaveMediaListEntryMutation.SaveMediaListEntry.asViewerEntry() = ViewerListEntryFields(
    __typename = __typename,
    id = id,
    status = status,
    progress = progress,
    progressVolumes = progressVolumes,
    score = score,
    advancedScores = advancedScores,
    repeat = repeat,
    priority = priority,
    notes = notes,
    `private` = `private`,
    hiddenFromStatusLists = hiddenFromStatusLists,
    startedAt = startedAt?.let { ViewerListEntryFields.StartedAt(it.__typename, it.year, it.month, it.day) },
    completedAt = completedAt?.let { ViewerListEntryFields.CompletedAt(it.__typename, it.year, it.month, it.day) },
    customLists = customLists,
    updatedAt = updatedAt,
    createdAt = createdAt,
)

/**
 * The title's half of a library row, from the details already cached for it, with no entry on it
 * yet. Every field the title page's header carries is here, so the row is as complete as one the
 * list sync would have written, bar the start date, which the details keep only as text.
 */
internal fun MediaDetailsEntity.toLibraryEntry(): LibraryEntry = LibraryEntry(
    id = 0,
    mediaId = id,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverUrl,
    cover = CoverImage.of(coverMedium, coverLarge, coverExtraLarge),
    progress = 0,
    totalEpisodes = episodes,
    totalChapters = chapters,
    totalVolumes = volumes,
    type = mediaType,
    format = format?.let { MediaFormat.safeValueOf(it) }?.takeIf { it != MediaFormat.UNKNOWN__ },
    status = LibraryStatus.UNKNOWN,
    nextAiringEpisode = nextAiringEpisode,
    timeUntilAiring = nextAiringTimeUntil,
    nextAiringEpisodeTime = nextAiringEpisodeTime,
    mediaStatus = status,
    averageScore = score,
    popularity = popularity,
    genres = genres,
    bannerUrl = bannerUrl,
    seasonYear = seasonYear,
    season = season?.let { MediaSeason.safeValueOf(it) }?.takeIf { it != MediaSeason.UNKNOWN__ },
    coverColor = coverColor,
    trailer = trailer,
    duration = duration,
    headerFetched = true,
)

/**
 * The title's half of the row a save writes, from the first of these that knows the title: the row
 * the library already holds, the details cached for it, or [card], the title as the caller shows it.
 * Null when none does, and the caller fetches the title instead.
 *
 * A card with no type is ignored, because the row would be filed under the wrong one. A media status
 * that is not one of AniList's is dropped, since Discover tags its upcoming rails with its own.
 */
internal fun mediaHalfForSave(
    row: LibraryEntryEntity?,
    details: MediaDetailsEntity?,
    card: LibraryEntry?,
): LibraryEntry? = row?.toDomain()
    ?: details?.toLibraryEntry()
    ?: card?.takeIf { it.type != null }?.let { shown ->
        shown.copy(mediaStatus = shown.mediaStatus?.takeIf { name -> MediaStatus.entries.any { it.name == name } })
    }

/** [this] with the type, format and totals of [title] wherever [title] knows them. */
internal fun LibraryEntry.withTotalsFrom(title: LibraryEntry): LibraryEntry = copy(
    type = title.type ?: type,
    format = title.format ?: format,
    totalEpisodes = title.totalEpisodes ?: totalEpisodes,
    totalChapters = title.totalChapters ?: totalChapters,
    totalVolumes = title.totalVolumes ?: totalVolumes,
)
