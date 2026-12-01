package com.anisync.android.presentation.details

import com.anisync.android.domain.ActivityMediaType
import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.CardHeader
import com.anisync.android.domain.CharacterMedia
import com.anisync.android.domain.CharacterMediaAppearance
import com.anisync.android.domain.CoverImage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.NextAiringEpisode
import com.anisync.android.domain.RecommendedMedia
import com.anisync.android.domain.RelatedMedia
import com.anisync.android.domain.StaffProductionMedia
import com.anisync.android.domain.StudioMediaEntry
import com.anisync.android.domain.UserActivity
import com.anisync.android.presentation.util.HandoffStore
import com.anisync.android.type.MediaType

/** What the screen a title page opened from already knew about the title. */
data class MediaHandoff(val details: MediaDetails, val known: KnownParts)

/**
 * Hands what a tapped card knew to the title page it opens, so the page draws it on its first frame
 * instead of waiting on Room or the network. Keyed by media id. Routes stay small, and a page that
 * finds nothing here, after a link or a restart, simply starts from less.
 */
object MediaHandoffs {
    private val offers = HandoffStore<Int, MediaHandoff>()
    private val coverKeys = HandoffStore<Int, String>()

    fun offer(handoff: MediaHandoff) = offers.offer(handoff.details.id, handoff)

    /** Taken once, so a later open of the same title from a link never reuses an old card's entry. */
    fun take(mediaId: Int): MediaHandoff? = offers.take(mediaId)

    /**
     * The memory cache key the tapped card drew its cover under. A page in a detail pane names its
     * cover by the pane, so without it the header's cover would start empty.
     */
    fun offerCoverKey(mediaId: Int, key: String) = coverKeys.offer(mediaId, key)

    fun takeCoverKey(mediaId: Int): String? = coverKeys.take(mediaId)

    /** A Library card's offer carries the viewer's entry, which must not reach another account. */
    fun clear() {
        offers.clear()
        coverKeys.clear()
    }
}

/**
 * Offers this card's title to the page its tap opens.
 *
 * @param isViewerEntry whether this is the viewer's own list entry, as on a Library card, so the
 * tracker can be drawn from it. Discover and search entries carry no entry of the viewer's.
 * @param onList the viewer's status on a title that is not their entry, which only tells the
 * tracker's placeholder which height to hold until the library answers
 */
fun LibraryEntry.offerAsHandoff(isViewerEntry: Boolean = false, onList: LibraryStatus? = null) {
    MediaHandoffs.offer(toHandoff(isViewerEntry, onList))
}

/** A card's title as the page's starting point. See [offerAsHandoff]. */
fun LibraryEntry.toHandoff(isViewerEntry: Boolean, onList: LibraryStatus? = null): MediaHandoff {
    val details = blankMediaDetails(mediaId).copy(
        titleRomaji = titleRomaji,
        titleEnglish = titleEnglish,
        titleNative = titleNative,
        titleUserPreferred = titleUserPreferred,
        coverUrl = coverUrl,
        cover = cover,
        coverColor = coverColor,
        bannerUrl = bannerUrl,
        trailer = trailer,
        duration = duration,
        score = averageScore,
        popularity = popularity,
        episodes = totalEpisodes,
        chapters = totalChapters,
        volumes = totalVolumes,
        nextAiringEpisode = nextAiringEpisode?.let { episode ->
            nextAiringEpisodeTime?.let { airingAt ->
                NextAiringEpisode(episode = episode, airingAt = airingAt, timeUntilAiring = timeUntilAiring ?: 0)
            }
        },
        type = type,
        status = mediaStatus.orEmpty(),
        format = format?.name,
        genres = genres,
        season = season?.name,
        seasonYear = releaseYear,
        year = releaseYear,
        listEntryId = id.takeIf { isViewerEntry },
        listStatus = if (isViewerEntry) status.takeIf { it != LibraryStatus.UNKNOWN } else onList,
        listProgress = progress.takeIf { isViewerEntry },
        listNotes = notes?.takeIf { isViewerEntry && it.isNotBlank() },
        listEntryPrivate = isPrivate.takeIf { isViewerEntry },
        listEntryHiddenFromStatusLists = hiddenFromStatusLists.takeIf { isViewerEntry },
    )
    return MediaHandoff(
        details = details,
        known = KnownParts(
            header = true,
            banner = headerFetched || bannerUrl != null || trailer?.thumbnail != null,
            entry = isViewerEntry
        )
    )
}

fun RelatedMedia.offerAsHandoff(onList: LibraryStatus? = null) = offerCard(
    id, titleRomaji, titleEnglish, titleNative, titleUserPreferred, coverUrl, cover, format, status, null, header,
    onList = onList
)

fun RecommendedMedia.offerAsHandoff(onList: LibraryStatus? = null) = offerCard(
    id, titleRomaji, titleEnglish, titleNative, titleUserPreferred, coverUrl, cover, format, null, score, header,
    onList = onList
)

fun CharacterMedia.offerAsHandoff(onList: LibraryStatus? = null) = offerCard(
    id, titleRomaji, titleEnglish, titleNative, titleUserPreferred, coverUrl, cover, header?.format, null,
    averageScore, header, onList = onList
)

fun CharacterMediaAppearance.offerAsHandoff(onList: LibraryStatus? = null) = offerCard(
    mediaId, mediaTitleRomaji, mediaTitleEnglish, mediaTitleNative, mediaTitle, coverUrl, cover, header?.format,
    null, averageScore, header, onList = onList
)

fun StaffProductionMedia.offerAsHandoff(onList: LibraryStatus? = null) = offerCard(
    mediaId, titleRomaji, titleEnglish, titleNative, titleUserPreferred, coverUrl, cover, header?.format, null,
    averageScore, header, onList = onList
)

fun StudioMediaEntry.offerAsHandoff(onList: LibraryStatus? = null) = offerCard(
    mediaId, titleRomaji, titleEnglish, titleNative, titleUserPreferred, coverUrl, cover, format, status,
    averageScore, header, onList = onList
)

fun AiringEpisode.offerAsHandoff() = offerCard(
    mediaId, titleRomaji, titleEnglish, titleNative, titleUserPreferred, coverImageUrl, null, format, null,
    averageScore, header, onList = listStatus
)

/**
 * A related, recommended or airing title as the page's starting point. Its header is null on old
 * rows. [onList] only tells the tracker's placeholder which height to hold.
 */
private fun offerCard(
    id: Int,
    titleRomaji: String?,
    titleEnglish: String?,
    titleNative: String?,
    titleUserPreferred: String,
    coverUrl: String?,
    cover: CoverImage?,
    format: String?,
    status: String?,
    score: Int?,
    header: CardHeader?,
    onList: LibraryStatus? = null,
) {
    val details = blankMediaDetails(id).copy(
        titleRomaji = titleRomaji,
        titleEnglish = titleEnglish,
        titleNative = titleNative,
        titleUserPreferred = titleUserPreferred,
        coverUrl = coverUrl,
        cover = cover,
        format = format,
        status = status.orEmpty(),
        score = header?.averageScore ?: score,
        type = header?.type,
        episodes = header?.episodes,
        chapters = header?.chapters,
        coverColor = header?.coverColor,
        bannerUrl = header?.bannerUrl,
        trailer = header?.trailer,
        season = header?.season,
        seasonYear = header?.startYear,
        year = header?.startYear,
        duration = header?.duration,
        nextAiringEpisode = header?.nextAiringEpisode,
        listStatus = onList,
    )
    MediaHandoffs.offer(
        MediaHandoff(details, KnownParts(header = true, banner = header != null, entry = false))
    )
}

/**
 * A title a screen showed only by its name and cover, such as an activity, a notification or a
 * review. The page draws both and holds the native title, format and score lines until it loads.
 *
 * [bannerKnown] says that a null [bannerUrl] means the title has none, so the header opens at its
 * final height.
 */
fun offerTitleHandoff(
    id: Int,
    title: String,
    coverUrl: String?,
    cover: CoverImage? = null,
    coverColor: String? = null,
    bannerUrl: String? = null,
    type: MediaType? = null,
    bannerKnown: Boolean = false,
) {
    if (title.isBlank()) return
    val details = blankMediaDetails(id).copy(
        titleUserPreferred = title,
        coverUrl = coverUrl,
        cover = cover,
        coverColor = coverColor,
        bannerUrl = bannerUrl,
        type = type,
    )
    MediaHandoffs.offer(
        MediaHandoff(details, KnownParts(header = true, banner = bannerKnown || bannerUrl != null, entry = false, facts = false))
    )
}

fun UserActivity.offerAsHandoff(title: String) {
    val id = mediaId ?: return
    offerTitleHandoff(id, title, mediaCoverUrl, mediaCover, mediaCoverColor, type = mediaType?.toMediaType())
}

internal fun ActivityMediaType.toMediaType(): MediaType = when (this) {
    ActivityMediaType.ANIME -> MediaType.ANIME
    ActivityMediaType.MANGA -> MediaType.MANGA
}

/** Takes the viewer's entry from [from], when it has one, over this copy's. */
internal fun MediaDetails.withEntryFrom(from: MediaDetails?): MediaDetails {
    if (from?.listEntryId == null) return this
    return copy(
        listEntryId = from.listEntryId,
        listStatus = from.listStatus,
        listProgress = from.listProgress,
        listNotes = from.listNotes,
        listEntryPrivate = from.listEntryPrivate,
        listEntryHiddenFromStatusLists = from.listEntryHiddenFromStatusLists,
    )
}
