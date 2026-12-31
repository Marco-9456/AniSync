package com.anisync.android.presentation.entryeditor

import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.CoverImage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.RecommendedMedia
import com.anisync.android.domain.RelatedMedia
import com.anisync.android.type.MediaType

/**
 * The title a cover shows, as the entry editor opens on it. It is on no list until AniList says
 * otherwise, and the answer brings the type and totals a cover may not know.
 */
fun entryCard(
    mediaId: Int,
    titleUserPreferred: String,
    coverUrl: String?,
    titleRomaji: String? = null,
    titleEnglish: String? = null,
    titleNative: String? = null,
    cover: CoverImage? = null,
    type: MediaType? = null,
    episodes: Int? = null,
    chapters: Int? = null,
    volumes: Int? = null,
): LibraryEntry = LibraryEntry(
    id = 0,
    mediaId = mediaId,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverUrl,
    cover = cover,
    progress = 0,
    totalEpisodes = episodes,
    totalChapters = chapters,
    totalVolumes = volumes,
    type = type,
    status = LibraryStatus.UNKNOWN,
)

fun AiringEpisode.asEntryCard(): LibraryEntry = entryCard(
    mediaId = mediaId,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverImageUrl,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    type = MediaType.ANIME,
)

fun RelatedMedia.asEntryCard(): LibraryEntry = entryCard(
    mediaId = id,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverUrl,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    cover = cover,
)

fun RecommendedMedia.asEntryCard(): LibraryEntry = entryCard(
    mediaId = id,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverUrl,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    cover = cover,
)

fun MediaDetails.asEntryCard(): LibraryEntry = entryCard(
    mediaId = id,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverUrl,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    cover = cover,
    type = type,
    episodes = episodes,
    chapters = chapters,
    volumes = volumes,
)
