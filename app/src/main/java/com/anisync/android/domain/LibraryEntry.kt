package com.anisync.android.domain

import androidx.compose.runtime.Immutable
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaType
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneOffset

/**
 * The three levels AniList's `MediaList.priority` is shown as.
 *
 * The API documents the field only as "Priority of planning (Min: 0, Max: 255)" — no enum, no
 * named levels, and anilist.co never renders it. 255 is the storage ceiling, not a scale, so the
 * meaning belongs to the client: 0/1/2 matches AniHyou, which is the only other client that writes
 * the field, and interop is the whole reason to agree on numbers at all.
 *
 * Reading is deliberately wider than writing. [of] folds anything at or above 2 into [HIGH] so a
 * value set elsewhere still renders, and a save only sends `priority` when the control was
 * actually touched, so a foreign 3..255 survives a round trip through this app.
 */
enum class LibraryPriority {
    /** Raw 0 — which is also "never set", so this level renders as nothing. */
    LOW,
    MEDIUM,
    HIGH;

    val raw: Int get() = ordinal

    companion object {
        fun of(raw: Int): LibraryPriority = when {
            raw <= 0 -> LOW
            raw == 1 -> MEDIUM
            else -> HIGH
        }
    }
}

enum class LibraryStatus {
    CURRENT,
    PLANNING,
    COMPLETED,
    DROPPED,
    PAUSED,
    REPEATING,
    UNKNOWN
}

@Immutable
@Serializable
data class LibraryEntry(
    val id: Int,
    val mediaId: Int,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val titleNative: String?,
    val titleUserPreferred: String,
    val coverUrl: String?,
    val cover: CoverImage? = null,
    val progress: Int,
    val totalEpisodes: Int?,
    val totalChapters: Int?,
    val totalVolumes: Int?,
    val type: MediaType?,
    val format: MediaFormat? = null,
    val status: LibraryStatus,
    val nextAiringEpisode: Int? = null,
    val timeUntilAiring: Int? = null,
    val nextAiringEpisodeTime: Long? = null, // Absolute timestamp (seconds since epoch)
    val mediaStatus: String? = null,
    val averageScore: Int? = null,
    val popularity: Int? = null,
    val score: Double? = 0.0,
    val startedAt: Long? = null,
    val completedAt: Long? = null,
    val rewatches: Int = 0,
    /** Raw AniList `MediaList.priority`. Read it through [priorityLevel] rather than directly. */
    val priority: Int = 0,
    val notes: String? = null,
    /**
     * The owning user's score display format. Carried in-memory for read-only views of another
     * user's list (profile media list, #78) so their score renders in their own format; null for
     * the local library, where score isn't shown on cards.
     */
    val scoreFormat: ScoreFormat? = null,
    val updatedAt: Long? = null,
    val createdAt: Long? = null,
    val mediaStartDate: Long? = null,
    val customLists: List<String> = emptyList(),
    /** Media genres, used by the library filter sheet. Empty until the next library refresh. */
    val genres: List<String> = emptyList(),
    /**
     * Wide banner art. Only Discover's spotlight asks for it, and AniList leaves it null for a
     * good share of titles, so every caller has to be able to fall back to the cover.
     */
    val bannerUrl: String? = null,
    /**
     * The year the media started. An anime carries it as `seasonYear`; manga usually does not,
     * which is why nothing may render it as required.
     */
    val seasonYear: Int? = null,
    /**
     * Release season. Anime only in practice: AniList leaves it null on almost every manga, which
     * is what collapses Discover's upcoming/TBA split on the Manga tab.
     */
    val season: MediaSeason? = null,
    val isPrivate: Boolean = false,
    val hiddenFromStatusLists: Boolean = false,
    /** Volumes read. Manga only, and null when the entry has never recorded one. */
    val progressVolumes: Int? = null,
    /**
     * Per-category scores, keyed by the category names in the viewer's AniList advanced scoring
     * settings. Empty when the viewer has advanced scoring off, which is the default.
     */
    val advancedScores: Map<String, Double> = emptyMap(),
    /** AniList's average cover colour as `#RRGGBB`, which the title page's palette grows from. */
    val coverColor: String? = null,
    val trailer: Trailer? = null,
    /** Episode length in minutes. */
    val duration: Int? = null,
    /**
     * Whether the query behind this entry asked for the title page's header (cover colour, banner,
     * trailer, season, duration), so a null there means the title has none.
     */
    val headerFetched: Boolean = false
) {
    val priorityLevel: LibraryPriority get() = LibraryPriority.of(priority)

    /**
     * The year the title started, read off its start date first because that is what the year
     * filter matches against, and off [seasonYear] when only the season is known.
     */
    val releaseYear: Int?
        get() = mediaStartDate?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).year } ?: seasonYear

    /**
     * Computes the dynamic time until airing based on the absolute timestamp.
     * Returns null if no airing scheduled or already aired.
     */
    val dynamicTimeUntilAiring: Int?
        get() {
            val airingTime = nextAiringEpisodeTime ?: return timeUntilAiring
            val now = System.currentTimeMillis() / 1000
            val remaining = (airingTime - now).toInt()
            return if (remaining > 0) remaining else null
        }
}

/**
 * The title half of [this] with no list entry on it, the way a title that is on no list reads. A card
 * on someone else's list carries their status, progress and score, none of which are the viewer's.
 */
fun LibraryEntry.titleOnly(): LibraryEntry = LibraryEntry(
    id = 0,
    mediaId = mediaId,
    titleRomaji = titleRomaji,
    titleEnglish = titleEnglish,
    titleNative = titleNative,
    titleUserPreferred = titleUserPreferred,
    coverUrl = coverUrl,
    cover = cover,
    progress = 0,
    totalEpisodes = totalEpisodes,
    totalChapters = totalChapters,
    totalVolumes = totalVolumes,
    type = type,
    format = format,
    status = LibraryStatus.UNKNOWN,
    nextAiringEpisode = nextAiringEpisode,
    timeUntilAiring = timeUntilAiring,
    nextAiringEpisodeTime = nextAiringEpisodeTime,
    mediaStatus = mediaStatus,
    averageScore = averageScore,
    popularity = popularity,
    mediaStartDate = mediaStartDate,
    genres = genres,
    bannerUrl = bannerUrl,
    seasonYear = seasonYear,
    season = season,
    coverColor = coverColor,
    trailer = trailer,
    duration = duration,
    headerFetched = headerFetched
)
