package com.anisync.android.domain

import androidx.compose.runtime.Immutable
import com.anisync.android.type.MediaType
import kotlinx.serialization.Serializable

/**
 * Type of external link.
 */
enum class ExternalLinkType {
    STREAMING,
    SOCIAL,
    INFO
}

/**
 * Represents an external link to a streaming service or other resource.
 */
@Immutable
@Serializable
data class ExternalLink(
    val id: Int,
    val url: String?,
    val site: String,
    val type: ExternalLinkType?,
    val color: String?,   // Hex color (e.g., "#E50914" for Netflix)
    val icon: String?,    // URL to 64x64 PNG icon
    val language: String?,
    val notes: String? = null
)

/**
 * Represents a content tag for themes, warnings, etc.
 */
@Immutable
@Serializable
data class Tag(
    val name: String,
    val category: String,
    val description: String? = null,
    val isMediaSpoiler: Boolean = false,
    val isGeneralSpoiler: Boolean = false,
    val rank: Int?,
    val isAdult: Boolean = false
)

/**
 * Represents a media trailer (typically from YouTube).
 */
@Immutable
@Serializable
data class Trailer(
    val id: String?,
    val site: String?,
    val thumbnail: String?
) {
    companion object {
        /** A trailer only counts with both an id and a site, the two a player needs. */
        fun of(id: String?, site: String?, thumbnail: String?): Trailer? =
            if (id != null && site != null) Trailer(id, site, thumbnail) else null
    }
}

@Immutable
data class MediaDetails(
    val id: Int,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val titleNative: String?,
    val titleUserPreferred: String,
    val coverUrl: String?,
    val cover: CoverImage? = null,
    /** Average cover color as a `#RRGGBB` hex string; used to tint link-preview cards. */
    val coverColor: String? = null,
    val bannerUrl: String?,
    val description: String,
    val score: Int?,
    val meanScore: Int? = null,
    val popularity: Int? = null,
    val favourites: Int? = null,
    val episodes: Int?,
    val nextAiringEpisode: NextAiringEpisode? = null,
    val chapters: Int?,
    val volumes: Int?,
    val type: MediaType?,
    val status: String,
    val format: String?,
    val genres: List<String>,
    val synonyms: List<String> = emptyList(),
    val hashtags: List<String> = emptyList(),
    /** Community rankings ("#1 Highest Rated All Time", …) from `Media.rankings`. */
    val rankings: List<MediaRanking> = emptyList(),
    val source: String?,
    val studio: StudioRef?,
    /** Main animation studios (isMain = true on the AniList studio edge). */
    val studios: List<StudioRef> = emptyList(),
    /** Non-main studios — producers, distributors, etc. (isMain = false). */
    val producers: List<StudioRef> = emptyList(),
    val year: Int?,
    val startDate: String?,
    val endDate: String?,
    val season: String?,
    val seasonYear: Int?,
    val duration: Int?, // Episode duration in minutes
    val tags: List<Tag>,
    val trailer: Trailer?,
    // User's list entry (null if not in user's list)
    val listEntryId: Int?,
    val listStatus: LibraryStatus?,
    val listProgress: Int?,
    /** The viewer's private freeform note on this entry (null/blank if none). */
    val listNotes: String? = null,
    val listEntryPrivate: Boolean? = null,
    val listEntryHiddenFromStatusLists: Boolean? = null,
    // Characters
    val characters: List<CharacterInfo>,
    // Staff
    val staff: List<StaffInfo> = emptyList(),
    // Related media
    val relations: List<RelatedMedia>,
    // External and streaming links
    val externalLinks: List<ExternalLink>,
    // Recommendations
    val recommendations: List<RecommendedMedia> = emptyList(),
    // Reviews
    val reviews: List<MediaReview> = emptyList(),
    // Whether this media is in user's favorites
    val isFavourite: Boolean = false,
    // Whether this media is blocked from being recommended to/from (null = unknown)
    val isRecommendationBlocked: Boolean? = null,
    // Whether this media is blocked from being reviewed (null = unknown)
    val isReviewBlocked: Boolean? = null
)

@Immutable
@Serializable
data class StudioRef(
    val id: Int,
    val name: String
)

@Immutable
@Serializable
data class CharacterInfo(
    val id: Int,
    val nameFull: String,
    val nameNative: String?,
    val nameUserPreferred: String,
    val imageUrl: String?,
    val role: String,
    /**
     * Voice actors for this character across all languages (empty for the cached
     * preview list, populated by the paged [GetMediaCharacters] fetch). The Characters
     * tab groups these by [VoiceActor.language] to drive the language filter (#83 follow-up).
     */
    val voiceActors: List<VoiceActor> = emptyList(),
    /** The series a favourite character is best known from. Favourites only. */
    val series: TitleSet? = null
)

@Immutable
@Serializable
data class TitleSet(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
    val userPreferred: String? = null
)

@Immutable
@Serializable
data class NextAiringEpisode(
    val episode: Int,
    val airingAt: Long,         // unix seconds, absolute — survives cache reads
    val timeUntilAiring: Int    // seconds, snapshot at fetch time (fallback only)
) {
    /**
     * Seconds until it airs, counted from the absolute [airingAt] so the figure stays right across
     * cache reads and backgrounding, and 0 once it has aired. [timeUntilAiring] was only true when
     * the title was fetched, so it stands in just when there is no airing time at all.
     */
    fun secondsLeft(nowSeconds: Long): Int =
        if (airingAt > 0) (airingAt - nowSeconds).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        else timeUntilAiring.coerceAtLeast(0)
}

/**
 * Episodes to measure a theme's coverage against.
 *
 * AniList leaves [MediaDetails.episodes] null for a show that is still airing, which would
 * cost every long-running series its episode bar. How many have aired is still knowable:
 * the next episode number, minus the one that has not arrived. The denominator grows week
 * to week, which is honest rather than misleading, and the scale label says what it used.
 */
val MediaDetails.coverageEpisodeCount: Int?
    get() = coverageEpisodeCount(episodes, nextAiringEpisode?.episode)

/** The rule behind [coverageEpisodeCount], kept separate so it can be tested on its own. */
fun coverageEpisodeCount(episodes: Int?, nextAiringEpisode: Int?): Int? =
    episodes ?: nextAiringEpisode?.minus(1)?.takeIf { it > 0 }

@Immutable
@Serializable
data class StaffInfo(
    val id: Int,
    val nameFull: String,
    val nameNative: String?,
    val nameUserPreferred: String,
    val imageUrl: String?,
    val role: String,
    val primaryOccupations: List<String> = emptyList()
)

@Immutable
@Serializable
data class RelatedMedia(
    val id: Int,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val titleNative: String?,
    val titleUserPreferred: String,
    val coverUrl: String?,
    val cover: CoverImage? = null,
    val format: String?,
    val status: String?,
    val relationType: String,
    val header: CardHeader? = null
)

/**
 * Represents a recommended media item from the AniList recommendations system.
 */
@Immutable
@Serializable
data class RecommendedMedia(
    val id: Int,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val titleNative: String?,
    val titleUserPreferred: String,
    val coverUrl: String?,
    val cover: CoverImage? = null,
    val format: String?,
    val score: Int?,
    val rating: Int, // Community recommendation rating
    val userRating: String? = null, // "RATE_UP", "RATE_DOWN", or "NO_RATING"/null
    val header: CardHeader? = null
)

/**
 * What a title page draws above its tabs, carried by a related or recommended title so the page it
 * opens starts from it. Null on rows cached before it was fetched.
 */
@Immutable
@Serializable
data class CardHeader(
    val type: MediaType? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val averageScore: Int? = null,
    val coverColor: String? = null,
    val bannerUrl: String? = null,
    val trailer: Trailer? = null,
    val season: String? = null,
    val startYear: Int? = null,
    val duration: Int? = null,
    val nextAiringEpisode: NextAiringEpisode? = null,
    val format: String? = null
)

/**
 * Represents a followed user's list entry for a given media.
 */
@Immutable
@Serializable
data class MediaFollowingEntry(
    val userId: Int,
    val userName: String,
    val userAvatarUrl: String?,
    val status: LibraryStatus,
    val score: Double?,
    val progress: Int?,
    val scoreFormat: ScoreFormat? = null,
    /** The user's freeform note on this entry, read-only. Null/blank when they left none (#78). */
    val notes: String? = null
)

/**
 * Represents a user review for a media.
 */
@Immutable
@Serializable
data class MediaReview(
    val id: Int,
    val summary: String,
    val body: String? = null,
    val score: Int,
    val rating: Int,        // Upvotes
    val ratingAmount: Int,  // Total votes
    val userRating: String? = null,
    val userName: String,
    val userAvatarUrl: String?,
    val createdAt: Long,    // Unix timestamp
    val mediaId: Int? = null,
    val mediaTitle: String? = null,
    val mediaTitles: TitleSet? = null,
    val mediaCoverUrl: String? = null,
    val mediaCover: CoverImage? = null,
    val mediaBannerUrl: String? = null,
    val mediaCoverColor: String? = null
)
