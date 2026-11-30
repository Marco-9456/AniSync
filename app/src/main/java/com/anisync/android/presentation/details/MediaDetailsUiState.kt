package com.anisync.android.presentation.details

import androidx.compose.runtime.Immutable
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaTheme

@Immutable
sealed interface DetailsUiState {
    /** Nothing is known yet, as when the page opens from a link. */
    data object Loading : DetailsUiState

    /**
     * What the screen that opened the page already knew, drawn while the rest is on its way. Only
     * [known] parts of [details] are real, every other section waits in its own slot.
     */
    data class Partial(val details: MediaDetails, val known: KnownParts) : DetailsUiState

    data class Success(val details: MediaDetails) : DetailsUiState
    data class Error(val message: String) : DetailsUiState
}

/**
 * Which parts of a [DetailsUiState.Partial] page can be drawn for real.
 *
 * @param header titles, cover, format, score and airing
 * @param banner whether the title has a banner or trailer art, which sets the header's height
 * @param entry the viewer's own list entry, which decides what the tracker shows
 * @param facts the native title, format line and score. A screen that only showed a title's name
 * and cover leaves them out, and the header holds their lines until the page loads.
 */
@Immutable
data class KnownParts(
    val header: Boolean,
    val banner: Boolean,
    val entry: Boolean,
    val facts: Boolean = true,
) {
    companion object {
        val Nothing = KnownParts(header = false, banner = false, entry = false)
    }
}

/** A page with only its id, drawn as placeholders until something is known. */
internal fun blankMediaDetails(id: Int) = MediaDetails(
    id = id,
    titleRomaji = null,
    titleEnglish = null,
    titleNative = null,
    titleUserPreferred = "",
    coverUrl = null,
    bannerUrl = null,
    description = "",
    score = null,
    episodes = null,
    chapters = null,
    volumes = null,
    type = null,
    status = "",
    format = null,
    genres = emptyList(),
    source = null,
    studio = null,
    year = null,
    startDate = null,
    endDate = null,
    season = null,
    seasonYear = null,
    duration = null,
    tags = emptyList(),
    trailer = null,
    listEntryId = null,
    listStatus = null,
    listProgress = null,
    characters = emptyList(),
    relations = emptyList(),
    externalLinks = emptyList()
)

/**
 * Openings and endings, loaded separately from the AniList page they sit on.
 *
 * [hasLoaded] tells an empty list from one that has not arrived yet, which is what decides
 * between drawing the skeleton rail and drawing no section at all.
 */
@Immutable
data class MediaThemesState(
    val animeSlug: String? = null,
    val themes: List<MediaTheme> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** Seconds AnimeThemes asked us to wait, from a 429's Retry-After. Null for other failures. */
    val retryAfterSeconds: Long? = null,
    val hasLoaded: Boolean = false
)
