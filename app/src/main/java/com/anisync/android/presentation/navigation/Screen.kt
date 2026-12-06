package com.anisync.android.presentation.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe route definitions for navigation.
 * - Objects: Routes without arguments
 * - Data classes: Routes with arguments
 */

@Serializable
object Login

@Serializable
object Library

@Serializable
object Discover

/**
 * Airing calendar — weekly anime airing schedule. Reached from the Library top bar.
 */
@Serializable
object Calendar

/**
 * Notes journal — every library entry the viewer has written a note on, searchable. Reached from the
 * Library top bar. Surfaces notes that were otherwise only visible inside the edit sheet.
 */
@Serializable
object Notes

@Serializable
object Feed

@Serializable
object Profile

@Serializable
data class UserProfile(
    val username: String,
    val tab: String? = null,
    val section: String? = null,
    /** The source of the card it was opened from, which it grows out of, see [Morphs]. */
    val from: String? = null
)

/**
 * Details screen route with media ID and source screen for shared element matching.
 * @param mediaId The ID of the media to display
 * @param sourceScreen The screen that initiated navigation (e.g., "library", "discover", "profile")
 *                     Used to match shared element keys and prevent cross-tab transitions.
 */
@Serializable
data class MediaDetails(
    val mediaId: Int,
    val sourceScreen: String = "unknown"
)

@Serializable
data class CharacterDetails(
    val characterId: Int,
    /** The source of the card it was opened from, which it grows out of, see [Morphs]. */
    val from: String? = null
)

@Serializable
data class StaffDetails(
    val staffId: Int,
    /** The source of the card it was opened from, which it grows out of, see [Morphs]. */
    val from: String? = null
)

@Serializable
data class StudioDetails(
    val studioId: Int,
    /** The source of the card it was opened from, which it grows out of, see [Morphs]. */
    val from: String? = null
)

/**
 * Grid screen for displaying all media a staff member voiced characters in.
 * @param staffId The ID of the staff member
 * @param staffName The name of the staff member (for display in app bar)
 */
@Serializable
data class StaffMediaGrid(
    val staffId: Int,
    val staffName: String
)

/**
 * Grid screen for displaying all works (media productions) of a studio.
 * @param studioId The ID of the studio
 * @param studioName The name of the studio (for display in app bar)
 */
@Serializable
data class StudioMediaGrid(
    val studioId: Int,
    val studioName: String
)

/**
 * Grid screen for displaying all media where a staff member has a production role
 * (director, writer, composer, etc.) — distinct from the voiced-characters grid.
 * @param staffId The ID of the staff member
 * @param staffName The name of the staff member (for display in app bar)
 */
@Serializable
data class StaffProductionMediaGrid(
    val staffId: Int,
    val staffName: String
)

/**
 * Section grid screen route for displaying all items from a Discover section.
 * @param sectionTitle The title of the section to display
 * @param sectionType The type of section: "trending", "popular", "upcoming", or "tba"
 * @param mediaType The media type: "ANIME" or "MANGA"
 */
@Serializable
data class SectionGrid(
    val sectionTitle: String,
    val sectionType: String,
    val mediaType: String = "ANIME"
)

/**
 * Discover search on a page of its own, opened on a preset from a title's page: one of its genres,
 * one of its tags or one of its rankings. It opens over the title, so back returns there.
 * @param mediaType "ANIME" or "MANGA", the results it opens on
 * @param genre A genre every result has
 * @param tag A tag every result has
 * @param sort A [com.anisync.android.domain.SearchSortColumn] name the results are ordered by
 * @param season An AniList season name, for a seasonal ranking
 * @param year The year a ranking covers, or 0 for one of all time
 */
@Serializable
data class PresetSearch(
    val mediaType: String,
    val genre: String? = null,
    val tag: String? = null,
    val sort: String? = null,
    val season: String? = null,
    val year: Int = 0
)

/**
 * Grid screen for displaying all related media.
 * @param mediaId The ID of the media
 * @param mediaTitle The title of the media (for display in app bar)
 * @param coverColor The title's cover color, so the grid keeps its palette
 */
@Serializable
data class MediaRelationsGrid(
    val mediaId: Int,
    val mediaTitle: String,
    val coverColor: String? = null
)

/**
 * Grid screen for displaying all media a character appears in.
 * @param characterId The ID of the character
 * @param characterName The name of the character (for display in app bar)
 */
@Serializable
data class CharacterMediaGrid(
    val characterId: Int,
    val characterName: String
)

/**
 * Full list of a title's openings and endings, opened from the section arrow on the
 * media details page.
 * @param mediaId The ID of the media
 * @param mediaTitle The title of the media (for display under the app bar)
 * @param coverColor The title's cover color, so the list keeps its palette
 */
@Serializable
data class MediaThemes(
    val mediaId: Int,
    val mediaTitle: String,
    val totalEpisodes: Int? = null,
    val coverUrl: String? = null,
    val coverColor: String? = null
)

/**
 * Grid screen for displaying all recommendations for a media.
 * @param mediaId The ID of the media
 * @param mediaTitle The title of the media (for display in app bar)
 * @param coverColor The title's cover color, so the grid keeps its palette
 */
@Serializable
data class MediaRecommendationsGrid(
    val mediaId: Int,
    val mediaTitle: String,
    val coverColor: String? = null
)

/**
 * Statistics screen route for displaying user anime/manga statistics.
 * @param userId The AniList user ID
 */
@Serializable
data class Statistics(
    val userId: Int
)

// =============================================================================
// FORUM ROUTES
// =============================================================================

/**
 * Main Forum tab — shows recent threads and category chips.
 */
@Serializable
object Forum

/**
 * Category browse screen — shows threads filtered by a specific category.
 * @param categoryId The AniList ThreadCategory ID
 * @param categoryName Display name for the app bar
 */
@Serializable
data class ForumCategoryBrowse(
    val categoryId: Int,
    val categoryName: String
)

/**
 * Thread detail screen — shows the full thread body and comments.
 * @param threadId The AniList Thread ID
 * @param threadTitle The thread title (for immediate display before data loads)
 * @param coverColor Cover color of the title the thread was opened from, so it keeps that palette
 * @param profileColor Profile color of the user whose profile opened the thread, for the same reason
 */
@Serializable
data class ForumThreadDetail(
    val threadId: Int,
    val threadTitle: String = "",
    val commentId: Int = 0,
    val coverColor: String? = null,
    val profileColor: String? = null,
    /** Where the card that opened it sits, which the page grows out of, see [Morphs]. */
    val from: String? = null
)

/**
 * Thread-body editor — edits the body of an existing thread the viewer owns. A real full-screen
 * destination (not an inline overlay) so authoring is never confined to a list-detail pane on large
 * screens. Title and categories are preserved; only the body is editable here.
 * @param threadId The AniList thread id being edited
 * @param coverColor Cover color of the title the thread was opened from, so it keeps that palette
 * @param profileColor Profile color of the user whose profile opened the thread
 */
@Serializable
data class EditThreadBody(
    val threadId: Int,
    val coverColor: String? = null,
    val profileColor: String? = null
)

/**
 * Create new thread screen.
 *
 * Optionally pre-attaches a media to the thread's `mediaCategories` when launched
 * from a media's discussions (forum search media filter / detail "Discussions").
 * Defaults of [mediaId] = 0 / empty strings mean "no pre-attached media" so the
 * plain FAB entry point still works. Nullable primitives are avoided because
 * type-safe nav can't represent a nullable `Int` argument without a custom
 * NavType.
 * @param mediaId AniList media id to pre-attach, or 0 for none
 * @param mediaTitle Display title for the pre-attached media chip
 * @param mediaCoverUrl Cover image URL for the pre-attached media chip
 * @param coverColor Cover color of the pre-attached media, so the composer keeps its palette
 */
@Serializable
data class CreateThread(
    val mediaId: Int = 0,
    val mediaTitle: String = "",
    val mediaCoverUrl: String = "",
    val coverColor: String? = null
)

/**
 * Per-media discussions list — every thread with [mediaId] as a `mediaCategory`.
 * Reached from the media detail "Discussions" section ("View all").
 * @param mediaId The AniList media id
 * @param mediaTitle Display title for the app bar
 * @param coverColor The title's cover color, so the list and the threads it opens keep its palette
 */
@Serializable
data class ForumMediaThreads(
    val mediaId: Int,
    val mediaTitle: String = "",
    val coverColor: String? = null
)

// =============================================================================
// REVIEW ROUTES
// =============================================================================

/**
 * Standalone review screen — used by deep-links.
 *
 * @param sourceScreen The screen that initiated navigation ("discover", "recent_reviews", …).
 *                     Used to match shared element keys; deep links keep the default.
 * @param coverColor Cover color of the reviewed title when its page opened the review, so the
 *                   first frame already wears its palette.
 */
@Serializable
data class ReviewDetail(
    val reviewId: Int,
    val sourceScreen: String = "link",
    val coverColor: String? = null,
    /** Where the card that opened it sits, which the page grows out of, see [Morphs]. */
    val from: String? = null
)

/**
 * The share studio for one subject, a full page so a notification or a recap story can open it too.
 * @param subject A [com.anisync.android.presentation.share.studio.ShareStudioSubject] name
 * @param id The media, character, staff, review or user id
 * @param userName Whose profile, for stats and favourites
 * @param mediaType ANIME or MANGA, for stats and favourites
 * @param coverColor Cover color of the title that opened the studio, so the chrome keeps its palette
 * @param profileColor Profile color of the user whose profile opened it, for the same reason
 * @param periodKey The recap's period, for a recap
 */
@Serializable
data class ShareStudio(
    val subject: String,
    val id: Int,
    val userName: String? = null,
    val mediaType: String? = null,
    val coverColor: String? = null,
    val profileColor: String? = null,
    val periodKey: String? = null
)

/**
 * A monthly or yearly recap told as a story.
 * @param periodKey "2026-09" for a month, "2025" for a year
 * @param preview True when Developer Tools built it for another user and left it in
 *                [com.anisync.android.presentation.recap.RecapPreviewStore]
 */
@Serializable
data class RecapStory(
    val periodKey: String,
    val preview: Boolean = false
)

/**
 * Recent reviews list — AniList's newest reviews, filterable by media type.
 * Reached from the "Recent Reviews" section on Discover.
 * @param mediaType Initial filter: "ANIME", "MANGA", or "ALL".
 */
@Serializable
data class RecentReviews(val mediaType: String = "ANIME")

/**
 * Review editor — write a new review or edit the viewer's existing one for a media.
 * @param mediaId The media being reviewed
 * @param mediaTitle The media title (for display in app bar)
 * @param coverColor The title's cover color, so the editor keeps its palette
 */
@Serializable
data class WriteReview(
    val mediaId: Int,
    val mediaTitle: String = "",
    val coverColor: String? = null
)

// =============================================================================
// ACTIVITY ROUTES
// =============================================================================

/**
 * A single activity and its replies.
 * @param profileColor Profile color of the user whose profile opened it, so it keeps that palette
 */
@Serializable
data class ActivityDetail(
    val activityId: Int,
    val targetReplyId: Int = 0,
    val profileColor: String? = null,
    /** Where the card that opened it sits, which the page grows out of, see [Morphs]. */
    val from: String? = null
)

/**
 * Status editor — edits the body of the viewer's own text or message activity. A real full-screen
 * destination (not an inline overlay) so authoring is never confined to a list-detail pane on large
 * screens.
 * @param activityId The AniList activity id being edited
 * @param profileColor Profile color of the user whose profile opened the activity
 */
@Serializable
data class EditActivity(
    val activityId: Int,
    val profileColor: String? = null
)

/**
 * New-status composer — posts a new text activity to the viewer's feed. A real full-screen
 * destination (not an inline overlay) so authoring is never confined to the Feed list pane on large
 * screens (where a detail pane may shrink the list to a sliver).
 */
@Serializable
object CreateStatus

/**
 * Notifications inbox screen for the current viewer.
 */
@Serializable
object Notifications



/**
 * Main settings hub screen.
 */
@Serializable
object Settings

/**
 * General settings: start screen, app lock, tab gestures, haptics, language, streaming service.
 */
@Serializable
object SettingsGeneral

/**
 * Look and Feel settings: theme, colors, bottom bar, avatars, app icon.
 */
@Serializable
object SettingsLookAndFeel

/**
 * App language picker subscreen.
 */
@Serializable
object SettingsLanguage

/**
 * AniList settings: account management (add / switch / remove / logout) merged with the AniList
 * account options (adult content, languages, score format, activity, profile color).
 */
@Serializable
object SettingsAniList

/** Follow requests the viewer sent that have not been answered, kept with the account settings. */
@Serializable
object SettingsSentFollowRequests

/**
 * Notification settings with master toggle and granular controls.
 */
@Serializable
object SettingsNotifications

/** Recaps: which ones get built, what they count, their song, how they arrive and what is stored. */
@Serializable
object SettingsRecaps

/**
 * Storage management (cache size, clear cache).
 */
@Serializable
object SettingsStorage

/** Data usage: refresh mode, notification checks, widget syncs and the request budget. */
@Serializable
object SettingsDataUsage

/**
 * About app (version, licenses, acknowledgments).
 */
@Serializable
object SettingsAbout

/**
 * Support AniSync: a tip through Ko-fi or GitHub Sponsors, the people who left one, and free ways
 * to help.
 */
@Serializable
object SettingsSupport

/**
 * Open source licenses screen.
 */
@Serializable
object SettingsOpenSourceLicenses

/**
 * Acknowledgments screen (credits to contributors and libraries).
 */
@Serializable
object SettingsAcknowledgments

/**
 * App updates screen.
 */
@Serializable
object SettingsUpdates

/**
 * Developer and source links screen.
 */
@Serializable
object SettingsLinks

/**
 * Developer tools screen (debug builds only).
 */
@Serializable
object SettingsDeveloperTools

/**
 * Font playground — live variable-font axis sliders (debug builds only).
 */
@Serializable
object SettingsFontPlayground

/** Developer Tools' recap builder, for checking recap numbers against any public user. */
@Serializable
object SettingsRecapBuilder

/**
 * Media upload host configuration (Catbox / Litterbox / custom).
 */
@Serializable
object SettingsMediaUpload