package com.anisync.android.data.local

import com.anisync.android.data.local.entity.LibraryEntryEntity

/**
 * [this] row with every column that describes the title taken from [header], and every column of
 * the entry left as it is. A row written from a card has the title's name and cover but not its
 * genres, airing time, banner or trailer, so this is how it catches up with one the list sync wrote.
 */
internal fun LibraryEntryEntity.withHeaderOf(header: LibraryEntryEntity): LibraryEntryEntity = copy(
    titleRomaji = header.titleRomaji,
    titleEnglish = header.titleEnglish,
    titleNative = header.titleNative,
    titleUserPreferred = header.titleUserPreferred,
    coverUrl = header.coverUrl,
    coverMedium = header.coverMedium,
    coverLarge = header.coverLarge,
    coverExtraLarge = header.coverExtraLarge,
    totalEpisodes = header.totalEpisodes,
    totalChapters = header.totalChapters,
    totalVolumes = header.totalVolumes,
    format = header.format,
    nextAiringEpisode = header.nextAiringEpisode,
    timeUntilAiring = header.timeUntilAiring,
    nextAiringEpisodeTime = header.nextAiringEpisodeTime,
    mediaStatus = header.mediaStatus,
    mediaStartDate = header.mediaStartDate,
    genres = header.genres,
    averageScore = header.averageScore,
    coverColor = header.coverColor,
    bannerUrl = header.bannerUrl,
    trailerId = header.trailerId,
    trailerSite = header.trailerSite,
    trailerThumbnail = header.trailerThumbnail,
    season = header.season,
    duration = header.duration,
    headerFetched = true,
)
