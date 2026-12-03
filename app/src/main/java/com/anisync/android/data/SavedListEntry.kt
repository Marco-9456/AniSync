package com.anisync.android.data

import com.anisync.android.SaveMediaListEntryMutation
import com.anisync.android.data.local.entity.MediaDetailsEntity
import com.anisync.android.domain.CoverImage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.fragment.ViewerListEntryFields
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason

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
