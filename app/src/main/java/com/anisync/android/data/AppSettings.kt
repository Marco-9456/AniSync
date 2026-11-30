package com.anisync.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import com.anisync.android.BuildConfig
import com.anisync.android.R
import com.anisync.android.data.AppSettings.Companion.MAX_GRID_COLUMNS
import com.anisync.android.data.AppSettings.Companion.MIN_GRID_COLUMNS
import com.anisync.android.domain.FeedFilter
import com.anisync.android.domain.FeedMediaType
import com.anisync.android.domain.FeedScope
import com.anisync.android.domain.SearchFilters
import com.anisync.android.domain.SearchSort
import com.anisync.android.domain.SearchSortColumn
import com.anisync.android.domain.IntRangeFilter
import com.anisync.android.domain.IntComparatorFilter
import com.anisync.android.domain.ComparatorMode
import com.anisync.android.domain.OriginCountry
import com.anisync.android.domain.AdultMode
import com.anisync.android.domain.ResultCategory
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaSource
import com.anisync.android.type.MediaStatus
import org.json.JSONArray
import org.json.JSONObject
import com.anisync.android.domain.ResultCategory
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.media.MediaHost
import com.anisync.android.domain.recap.DEFAULT_KEPT_MONTHS
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.AppPaletteStyles
import com.anisync.android.ui.theme.FontAxisOverrides
import com.anisync.android.ui.theme.TypeCategory
import com.anisync.android.ui.theme.TypographyOverrides
import com.anisync.android.widget.UpNextWidgetProvider
import com.anisync.android.widget.core.WidgetRefresh
import com.materialkolor.PaletteStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.collections.List
import kotlin.collections.Set
import kotlin.collections.emptyList
import kotlin.collections.emptySet
import kotlin.collections.filter
import kotlin.collections.getOrElse
import kotlin.collections.joinToString
import kotlin.text.getOrElse
import kotlin.text.ifBlank
import kotlin.text.isNotEmpty
import kotlin.text.orEmpty
import kotlin.text.split

/**
 * Theme mode options for the app.
 */
enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM
}

/** Maps a [ThemeMode] to the matching AppCompat night-mode constant. */
fun ThemeMode.toNightMode(): Int = when (this) {
    ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
    ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
    ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
}

/**
 * Layout mode used by the discover search results overlay. Persisted so the
 * user's preferred density (rows vs grid of posters) survives app restarts.
 */
enum class DiscoverViewMode {
    LIST,
    GRID
}

/**
 * Which tab a cold launch opens on.
 *
 * [LAST_VISITED] is the behaviour the app has always had and stays the default; the rest pin the
 * app to one tab however the user left it. The last visited tab keeps being recorded either way, so
 * switching back to [LAST_VISITED] resumes where the user actually was.
 */
enum class StartScreen(val tabKey: String?) {
    LAST_VISITED(null),
    LIBRARY("library"),
    DISCOVER("discover"),
    FEED("feed"),
    FORUM("forum"),
    PROFILE("profile")
}

/**
 * The size a share card opens at in the studio. [CHAT] fits its height to the content and keeps
 * rounded corners, the others are fixed at 1:1, 4:5 and 9:16.
 */
enum class CardSize {
    CHAT,
    SQUARE,
    PORTRAIT,
    STORY
}

/** How a finished recap announces itself. Persisted by name. */
enum class RecapDelivery {
    /** A notification on the day, and a banner in Library for a week. */
    NOTIFICATION_AND_BANNER,

    /** The banner in Library and the profile, no notification. */
    BANNER_ONLY,

    /** Nothing, recaps wait under Statistics. */
    NOWHERE
}

/**
 * Visual style of the bottom navigation bar.
 *
 *  - [ANCHORED]: bar pinned to the bottom edge with rounded top corners.
 *  - [FLOATING]: pill-shaped bar detached from the edges with margins.
 */
enum class NavBarStyle {
    ANCHORED,
    FLOATING
}

/**
 * Cover-image quality picked from AniList's [CoverImage] sizes. Applied app-wide
 * via a Coil interceptor that rewrites AniList CDN cover URLs to the chosen size,
 * so every cover (cards, lists, detail screens) follows this preference.
 *
 * Order matches the picker (largest first). Persisted by name so reordering
 * doesn't shift saved values.
 */
enum class CoverQuality {
    EXTRA_LARGE,
    LARGE,
    MEDIUM
}

/**
 * Preferred streaming service for widget icons.
 * Icons are loaded from AniList CDN URLs (same as external links).
 * Note: Icon URLs are from AniList's external links API and may change over time.
 */
enum class StreamingService(
    val displayName: String,
    val iconUrl: String?,
    @DrawableRes val fallbackDrawable: Int,
    val brandColor: String
) {
    NONE(
        displayName = "None",
        iconUrl = null,
        fallbackDrawable = android.R.drawable.ic_media_play,
        brandColor = "#FFFFFF"
    ),
    CRUNCHYROLL(
        displayName = "Crunchyroll",
        iconUrl = "https://s4.anilist.co/file/anilistcdn/link/icon/5-AWN2pVlluCOO.png",
        fallbackDrawable = R.drawable.ic_streaming_fallback,
        brandColor = "#F47521"
    ),
    NETFLIX(
        displayName = "Netflix",
        iconUrl = "https://s4.anilist.co/file/anilistcdn/link/icon/10-rVGPom8RCiwH.png",
        fallbackDrawable = R.drawable.ic_streaming_fallback,
        brandColor = "#E50914"
    ),
    AMAZON_PRIME(
        displayName = "Amazon Prime Video",
        iconUrl = "https://s4.anilist.co/file/anilistcdn/link/icon/21-bDoNIomehkOx.png",
        fallbackDrawable = R.drawable.ic_streaming_fallback,
        brandColor = "#00A8E1"
    ),
    BILIBILI(
        displayName = "Bilibili TV",
        iconUrl = "https://s4.anilist.co/file/anilistcdn/link/icon/119-NCwGvCjFADGQ.png",
        fallbackDrawable = R.drawable.ic_streaming_fallback,
        brandColor = "#00A1D6"
    )
}

/**
 * Centralized app settings manager using SharedPreferences.
 * Provides reactive StateFlows for all settings to enable UI updates.
 */
@Singleton
class AppSettings @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    
    // Coroutine scope for widget updates
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // Theme setting
    private val _themeMode = MutableStateFlow(
        ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)) { ThemeMode.SYSTEM }
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    // AMOLED ("pure black") dark theme. Only takes effect while the dark theme is active; it forces
    // background/surface to true black to save power on OLED panels. Device-local; default off.
    private val _amoledEnabled = MutableStateFlow(prefs.getBoolean(KEY_AMOLED_ENABLED, false))
    val amoledEnabled: StateFlow<Boolean> = _amoledEnabled.asStateFlow()

    // Display size, multiplied into the density the whole app composes with. Device-local.
    private val _displaySize = MutableStateFlow(
        runCatching { DisplaySize.valueOf(prefs.getString(KEY_DISPLAY_SIZE, null) ?: DisplaySize.DEFAULT.name) }
            .getOrDefault(DisplaySize.DEFAULT)
    )
    val displaySize: StateFlow<DisplaySize> = _displaySize.asStateFlow()

    // Avatar shape setting
    private val _avatarShape = MutableStateFlow(readAvatarShape())
    val avatarShape: StateFlow<AvatarShape> = _avatarShape.asStateFlow()

    private fun readAvatarShape(): AvatarShape {
        val name = runCatching { prefs.getString(KEY_AVATAR_SHAPE, null) }.getOrNull()
        // Legacy: the 8-leaf clover used to be stored as "CLOVER"; map it forward.
        if (name == "CLOVER") return AvatarShape.CLOVER_8_LEAF
        return runCatching { AvatarShape.valueOf(name ?: AvatarShape.CLOVER_8_LEAF.name) }
            .getOrDefault(AvatarShape.CLOVER_8_LEAF)
    }

    // Avatar background enabled setting
    private val _avatarBackgroundEnabled = MutableStateFlow(prefs.getBoolean(KEY_AVATAR_BACKGROUND_ENABLED, true))
    val avatarBackgroundEnabled: StateFlow<Boolean> = _avatarBackgroundEnabled.asStateFlow()
    
    // Disable avatar shape for own profile setting
    private val _disableAvatarShapeProfile = MutableStateFlow(prefs.getBoolean(KEY_DISABLE_AVATAR_SHAPE_PROFILE, false))
    val disableAvatarShapeProfile: StateFlow<Boolean> = _disableAvatarShapeProfile.asStateFlow()

    // When on, visiting another user's profile retints the app (MaterialKolor seed) with their
    // AniList profile color. Device-local appearance preference; default off (opt-in).
    private val _respectUserProfileColors = MutableStateFlow(prefs.getBoolean(KEY_RESPECT_PROFILE_COLORS, false))
    val respectUserProfileColors: StateFlow<Boolean> = _respectUserProfileColors.asStateFlow()

    // When on, a media page retints itself (MaterialKolor seed) from the cover artwork's own color.
    // Device-local appearance preference; default on, since a flat page for every title is what it
    // exists to fix.
    private val _mediaArtworkTheming = MutableStateFlow(prefs.getBoolean(KEY_MEDIA_ARTWORK_THEMING, true))
    val mediaArtworkTheming: StateFlow<Boolean> = _mediaArtworkTheming.asStateFlow()
    
    // Haptic feedback setting
    private val _hapticEnabled = MutableStateFlow(prefs.getBoolean(KEY_HAPTIC_ENABLED, true))
    val hapticEnabled: StateFlow<Boolean> = _hapticEnabled.asStateFlow()

    // Offer the score sheet when a quick action finishes a title that has no score yet. Default on,
    // since asking at the moment the title ends is the point of it.
    private val _scoreOnComplete = MutableStateFlow(prefs.getBoolean(KEY_SCORE_ON_COMPLETE, true))
    val scoreOnComplete: StateFlow<Boolean> = _scoreOnComplete.asStateFlow()

    // App lock: require the device screen lock (biometric or PIN/pattern/password) to open the app.
    // Device-local privacy toggle; default off.
    private val _appLockEnabled = MutableStateFlow(prefs.getBoolean(KEY_APP_LOCK_ENABLED, false))
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    // Navigation bar style (anchored rounded top vs floating pill)
    private val _navBarStyle = MutableStateFlow(readNavBarStyle())
    val navBarStyle: StateFlow<NavBarStyle> = _navBarStyle.asStateFlow()

    // Whether nav bar labels are shown
    private val _navBarShowLabels = MutableStateFlow(prefs.getBoolean(KEY_NAV_BAR_LABELS, true))
    val navBarShowLabels: StateFlow<Boolean> = _navBarShowLabels.asStateFlow()

    // Nav bar corner radius (dp). Range constrained in UI; persisted as float.
    private val _navBarCornerRadius = MutableStateFlow(
        prefs.getFloat(KEY_NAV_BAR_CORNER_RADIUS, DEFAULT_NAV_BAR_CORNER_RADIUS)
    )
    val navBarCornerRadius: StateFlow<Float> = _navBarCornerRadius.asStateFlow()

    // Whether tapping the current tab twice opens that tab's search. The first tap always scrolls
    // to the top; this only governs the second one, so turning it off costs nothing else.
    private val _navBarDoubleTapSearch =
        MutableStateFlow(prefs.getBoolean(KEY_NAV_BAR_DOUBLE_TAP_SEARCH, true))
    val navBarDoubleTapSearch: StateFlow<Boolean> = _navBarDoubleTapSearch.asStateFlow()

    // Whether holding a back arrow opens the trail of pages behind it. Off, a long press is a tap.
    private val _backTrailEnabled = MutableStateFlow(prefs.getBoolean(KEY_BACK_TRAIL, true))
    val backTrailEnabled: StateFlow<Boolean> = _backTrailEnabled.asStateFlow()

    private val _searchHistoryEnabled = MutableStateFlow(prefs.getBoolean(KEY_SEARCH_HISTORY, true))
    val searchHistoryEnabled: StateFlow<Boolean> = _searchHistoryEnabled.asStateFlow()

    private val recentSearchLists = SearchSurface.entries.associateWith { surface ->
        MutableStateFlow(readStringList(surface.recentSearchesKey()))
    }

    private fun readNavBarStyle(): NavBarStyle {
        val name = runCatching { prefs.getString(KEY_NAV_BAR_STYLE, null) }.getOrNull()
        return runCatching { NavBarStyle.valueOf(name ?: NavBarStyle.ANCHORED.name) }
            .getOrDefault(NavBarStyle.ANCHORED)
    }
    
    // Notifications setting
    private val _notificationsEnabled = MutableStateFlow(prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, false))
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    // Score Format setting
    private val _userScoreFormat = MutableStateFlow(
        ScoreFormat.entries.getOrElse(prefs.getInt(KEY_USER_SCORE_FORMAT, ScoreFormat.POINT_100.ordinal)) { ScoreFormat.POINT_100 }
    )
    val userScoreFormat: StateFlow<ScoreFormat> = _userScoreFormat.asStateFlow()
    
    // Title language setting
    private val _titleLanguage = MutableStateFlow(
        TitleLanguage.entries.getOrElse(prefs.getInt(KEY_TITLE_LANGUAGE, TitleLanguage.ROMAJI.ordinal)) { TitleLanguage.ROMAJI }
    )
    val titleLanguage: StateFlow<TitleLanguage> = _titleLanguage.asStateFlow()

    // Staff & character name language. Mirrored from the AniList account option
    // (UserOptions.staffNameLanguage); applied client-side when rendering staff/character names.
    private val _staffNameLanguage = MutableStateFlow(
        StaffNameLanguage.entries.getOrElse(
            prefs.getInt(KEY_STAFF_NAME_LANGUAGE, StaffNameLanguage.ROMAJI_WESTERN.ordinal)
        ) { StaffNameLanguage.ROMAJI_WESTERN }
    )
    val staffNameLanguage: StateFlow<StaffNameLanguage> = _staffNameLanguage.asStateFlow()

    // Cover image quality setting
    private val _coverQuality = MutableStateFlow(readCoverQuality())
    val coverQuality: StateFlow<CoverQuality> = _coverQuality.asStateFlow()

    /**
     * Reads the cover quality preference, migrating older builds that stored it as an
     * ordinal Int. The dev branch shipped both encodings during development; without
     * this fallback, an upgrade from the Int-encoded build crashes on launch with a
     * ClassCastException inside [SharedPreferences.getString].
     */
    private fun readCoverQuality(): CoverQuality {
        val nameValue = runCatching { prefs.getString(KEY_COVER_QUALITY, null) }.getOrNull()
        if (nameValue != null) {
            return runCatching { CoverQuality.valueOf(nameValue) }.getOrDefault(CoverQuality.LARGE)
        }
        // Legacy ordinal-encoded value, or never-set. The original ordering was
        // [MEDIUM, LARGE, EXTRA_LARGE]; the new [CoverQuality] reorders these.
        // Map by the original ordinal so saved values keep their meaning.
        val legacyOrdinal = runCatching { prefs.getInt(KEY_COVER_QUALITY, 1) }.getOrDefault(1)
        val migrated = when (legacyOrdinal) {
            0 -> CoverQuality.MEDIUM
            2 -> CoverQuality.EXTRA_LARGE
            else -> CoverQuality.LARGE
        }
        prefs.edit().putString(KEY_COVER_QUALITY, migrated.name).apply()
        return migrated
    }
    
// Preferred streaming service setting
    private val _preferredStreamingService = MutableStateFlow(
        StreamingService.entries.getOrElse(prefs.getInt(KEY_PREFERRED_STREAMING_SERVICE, StreamingService.NONE.ordinal)) { StreamingService.NONE }
    )
    val preferredStreamingService: StateFlow<StreamingService> = _preferredStreamingService.asStateFlow()
    
    // ==========================================================================
    // THEME PALETTE SETTINGS
    // ==========================================================================
    
    // Selected palette ID (e.g., "dynamic", "pink", "blue", or "custom")
    private val _selectedPaletteId = MutableStateFlow(
        prefs.getString(KEY_SELECTED_PALETTE, "dynamic") ?: "dynamic"
    )
    val selectedPaletteId: StateFlow<String> = _selectedPaletteId.asStateFlow()
    
    // Custom seed color (when user picks their own color)
    // Use prefs.contains() instead of sentinel value to avoid collision with Color(0x00000000)
    private val _customSeedColor = MutableStateFlow<Color?>(
        if (prefs.contains(KEY_CUSTOM_SEED_COLOR)) Color(prefs.getInt(KEY_CUSTOM_SEED_COLOR, 0)) else null
    )
    val customSeedColor: StateFlow<Color?> = _customSeedColor.asStateFlow()
    
    // Palette style for color generation
    private val _paletteStyle = MutableStateFlow(
        AppPaletteStyles.getOrElse(prefs.getInt(KEY_PALETTE_STYLE, 0)) { PaletteStyle.TonalSpot }
    )
    val paletteStyle: StateFlow<PaletteStyle> = _paletteStyle.asStateFlow()

    // App locale setting for in-app language switching
    private val _appLocale = MutableStateFlow(
        AppLocale.entries.getOrElse(prefs.getInt(KEY_APP_LOCALE, AppLocale.SYSTEM.ordinal)) { AppLocale.SYSTEM }
    )
    val appLocale: StateFlow<AppLocale> = _appLocale.asStateFlow()

    // Updates settings
    private val _autoUpdateEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_UPDATE_ENABLED, false))
    val autoUpdateEnabled: StateFlow<Boolean> = _autoUpdateEnabled.asStateFlow()

    private val _allowPrerelease = MutableStateFlow(prefs.getBoolean(KEY_ALLOW_PRERELEASE, false))
    val allowPrerelease: StateFlow<Boolean> = _allowPrerelease.asStateFlow()

    // Library Custom Lists settings separated by media type
    private val _animeListOrder = MutableStateFlow(
        prefs.getString(KEY_ANIME_LIST_ORDER, "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()
    )
    val animeListOrder: StateFlow<List<String>> = _animeListOrder.asStateFlow()

    private val _mangaListOrder = MutableStateFlow(
        prefs.getString(KEY_MANGA_LIST_ORDER, "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()
    )
    val mangaListOrder: StateFlow<List<String>> = _mangaListOrder.asStateFlow()

    /**
     * The viewer's advanced scoring categories, in AniList's order. The order is what the save
     * mutation sends scores in, so it is persisted as JSON rather than joined on a separator a
     * category name could contain.
     */
    private val _animeAdvancedScoring = MutableStateFlow(readStringList(KEY_ANIME_ADVANCED_SCORING))
    val animeAdvancedScoring: StateFlow<List<String>> = _animeAdvancedScoring.asStateFlow()

    private val _mangaAdvancedScoring = MutableStateFlow(readStringList(KEY_MANGA_ADVANCED_SCORING))
    val mangaAdvancedScoring: StateFlow<List<String>> = _mangaAdvancedScoring.asStateFlow()

    private val _animeAdvancedScoringEnabled = MutableStateFlow(prefs.getBoolean(KEY_ANIME_ADVANCED_SCORING_ENABLED, false))
    val animeAdvancedScoringEnabled: StateFlow<Boolean> = _animeAdvancedScoringEnabled.asStateFlow()

    private val _mangaAdvancedScoringEnabled = MutableStateFlow(prefs.getBoolean(KEY_MANGA_ADVANCED_SCORING_ENABLED, false))
    val mangaAdvancedScoringEnabled: StateFlow<Boolean> = _mangaAdvancedScoringEnabled.asStateFlow()

    private val _hiddenAnimeLists = MutableStateFlow(
        prefs.getStringSet(KEY_HIDDEN_ANIME_LISTS, emptySet()) ?: emptySet()
    )
    val hiddenAnimeLists: StateFlow<Set<String>> = _hiddenAnimeLists.asStateFlow()

    private val _hiddenMangaLists = MutableStateFlow(
        prefs.getStringSet(KEY_HIDDEN_MANGA_LISTS, emptySet()) ?: emptySet()
    )
    val hiddenMangaLists: StateFlow<Set<String>> = _hiddenMangaLists.asStateFlow()

    private val _showPrivateEntries = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_PRIVATE_ENTRIES, true)
    )
    val showPrivateEntries: StateFlow<Boolean> = _showPrivateEntries.asStateFlow()

    // Effective "show adult content" flag, followed by search + the activity feed. Mirrored from the
    // local-first options state (UserOptions.displayAdultContent); see UserOptionsRepositoryImpl.
    private val _showAdultContent = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_ADULT_CONTENT, false)
    )
    val showAdultContent: StateFlow<Boolean> = _showAdultContent.asStateFlow()

    // AniList's 18+ sub-options, mirrored the same way. They only count while adult content is on.
    private val _adultInSearch = MutableStateFlow(prefs.getBoolean(KEY_ADULT_IN_SEARCH, true))
    val adultInSearch: StateFlow<Boolean> = _adultInSearch.asStateFlow()

    private val _adultInQuickSearch = MutableStateFlow(prefs.getBoolean(KEY_ADULT_IN_QUICK_SEARCH, true))
    val adultInQuickSearch: StateFlow<Boolean> = _adultInQuickSearch.asStateFlow()

    private val _othersAdultActivity = MutableStateFlow(prefs.getBoolean(KEY_OTHERS_ADULT_ACTIVITY, true))
    val othersAdultActivity: StateFlow<Boolean> = _othersAdultActivity.asStateFlow()

    /**
     * Discover's rail order, per media type. The two tabs do not carry the same set (the airing
     * timeline is anime only, Releasing now is manga only), so one shared order could not describe
     * both. Stored as ids joined on a comma; [com.anisync.android.domain.DiscoverSection] repairs
     * the list against the current build on read.
     */
    /** The Overview's section order and which of them are switched off. */
    private val _forumSectionOrder = MutableStateFlow(readCsv(KEY_FORUM_SECTIONS))
    val forumSectionOrder: StateFlow<List<String>> = _forumSectionOrder.asStateFlow()

    private val _hiddenForumSections = MutableStateFlow(
        prefs.getStringSet(KEY_FORUM_HIDDEN_SECTIONS, emptySet()) ?: emptySet()
    )
    val hiddenForumSections: StateFlow<Set<String>> = _hiddenForumSections.asStateFlow()

    private val _discoverAnimeSectionOrder = MutableStateFlow(readCsv(KEY_DISCOVER_ANIME_SECTIONS))
    val discoverAnimeSectionOrder: StateFlow<List<String>> = _discoverAnimeSectionOrder.asStateFlow()

    private val _discoverMangaSectionOrder = MutableStateFlow(readCsv(KEY_DISCOVER_MANGA_SECTIONS))
    val discoverMangaSectionOrder: StateFlow<List<String>> = _discoverMangaSectionOrder.asStateFlow()

    /** Rails the viewer switched off, per media type. */
    private val _hiddenDiscoverAnimeSections = MutableStateFlow(
        prefs.getStringSet(KEY_DISCOVER_ANIME_HIDDEN, emptySet()) ?: emptySet()
    )
    val hiddenDiscoverAnimeSections: StateFlow<Set<String>> =
        _hiddenDiscoverAnimeSections.asStateFlow()

    private val _hiddenDiscoverMangaSections = MutableStateFlow(
        prefs.getStringSet(KEY_DISCOVER_MANGA_HIDDEN, emptySet()) ?: emptySet()
    )
    val hiddenDiscoverMangaSections: StateFlow<Set<String>> =
        _hiddenDiscoverMangaSections.asStateFlow()

    private fun readCsv(key: String): List<String> =
        prefs.getString(key, "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()

    private val _discoverSearchViewMode = MutableStateFlow(
        DiscoverViewMode.entries.getOrElse(
            prefs.getInt(KEY_DISCOVER_SEARCH_VIEW_MODE, DiscoverViewMode.LIST.ordinal)
        ) { DiscoverViewMode.LIST }
    )
    val discoverSearchViewMode: StateFlow<DiscoverViewMode> = _discoverSearchViewMode.asStateFlow()

    // Last selected library tab (per media type)
    private val _lastSelectedAnimeTab = MutableStateFlow(
        prefs.getString(KEY_LAST_SELECTED_ANIME_TAB, null)
    )
    val lastSelectedAnimeTab: StateFlow<String?> = _lastSelectedAnimeTab.asStateFlow()

    private val _lastSelectedMangaTab = MutableStateFlow(
        prefs.getString(KEY_LAST_SELECTED_MANGA_TAB, null)
    )
    val lastSelectedMangaTab: StateFlow<String?> = _lastSelectedMangaTab.asStateFlow()

    // Last selected activity-feed scope (Global vs Following). Persisted so the feed
    // opens on the tab the user actually reads instead of always resetting to Global.
    private val _lastFeedScope = MutableStateFlow(readFeedScope())
    val lastFeedScope: StateFlow<FeedScope> = _lastFeedScope.asStateFlow()

    private fun readFeedScope(): FeedScope {
        val name = runCatching { prefs.getString(KEY_FEED_SCOPE, null) }.getOrNull()
        return runCatching { FeedScope.valueOf(name ?: FeedScope.GLOBAL.name) }
            .getOrDefault(FeedScope.GLOBAL)
    }

    // Library view density: grid of posters (true) vs single-column list (false). One choice for the
    // whole screen — switching layout on any list switches every list. Persisted so it survives
    // restarts instead of resetting to grid.
    private val _libraryGridView = MutableStateFlow(prefs.getBoolean(KEY_LIBRARY_GRID_VIEW, true))
    val libraryGridView: StateFlow<Boolean> = _libraryGridView.asStateFlow()

    // Poster-grid columns: automatic (adaptive to window width) vs a manual fixed count (2..8).
    // Surfaced via the Library view bottom sheet and applied app-wide via posterGridColumns().
    private val _gridColumnsAuto = MutableStateFlow(prefs.getBoolean(KEY_GRID_COLUMNS_AUTO, true))
    val gridColumnsAuto: StateFlow<Boolean> = _gridColumnsAuto.asStateFlow()

    private val _gridColumnCount = MutableStateFlow(
        prefs.getInt(KEY_GRID_COLUMN_COUNT, DEFAULT_GRID_COLUMNS)
            .coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
    )
    val gridColumnCount: StateFlow<Int> = _gridColumnCount.asStateFlow()

    // Show the user's saved score on Library list/grid cards. Persisted like the other Library view
    // options so the choice survives restarts.
    private val _showScoreOnCards = MutableStateFlow(prefs.getBoolean(KEY_SHOW_SCORE_ON_CARDS, true))
    val showScoreOnCards: StateFlow<Boolean> = _showScoreOnCards.asStateFlow()

    // Two-pane list/detail split, stored as the list pane's width fraction so a resized split
    // survives app restarts (M3 panes guidance). Only real split widths are written here; the
    // fully-collapsed state is a transient per-session toggle, not a width preference.
    private val _paneListFraction = MutableStateFlow(
        prefs.getFloat(KEY_PANE_LIST_FRACTION, DEFAULT_PANE_LIST_FRACTION).coerceIn(0f, 1f)
    )
    val paneListFraction: StateFlow<Float> = _paneListFraction.asStateFlow()

    // Two-pane editor/preview split, stored as the editor pane's width fraction so a resized split
    // survives app restarts. Independent of [paneListFraction] (different context + default ratio).
    private val _paneEditorFraction = MutableStateFlow(
        prefs.getFloat(KEY_PANE_EDITOR_FRACTION, DEFAULT_PANE_EDITOR_FRACTION).coerceIn(0f, 1f)
    )
    val paneEditorFraction: StateFlow<Float> = _paneEditorFraction.asStateFlow()

    // Two-pane calendar split, stored as the month-grid pane's width fraction. Independent of the
    // other two splits (the grid + day panes are both permanent, so it has its own default ratio).
    private val _paneCalendarFraction = MutableStateFlow(
        prefs.getFloat(KEY_PANE_CALENDAR_FRACTION, DEFAULT_PANE_CALENDAR_FRACTION).coerceIn(0f, 1f)
    )
    val paneCalendarFraction: StateFlow<Float> = _paneCalendarFraction.asStateFlow()

    // Two-pane profile split, stored as the identity pane's width fraction. Independent of the other
    // splits (the identity + tabbed-content panes are both permanent, so it has its own ratio).
    private val _paneProfileFraction = MutableStateFlow(
        prefs.getFloat(KEY_PANE_PROFILE_FRACTION, DEFAULT_PANE_PROFILE_FRACTION).coerceIn(0f, 1f)
    )
    val paneProfileFraction: StateFlow<Float> = _paneProfileFraction.asStateFlow()

    // Library sort option + direction, stored by LibrarySort enum name. Persisted so the chosen sort
    // survives app restarts instead of resetting to the default (Airing Soon) on every launch.
    private val _librarySortOption =
        MutableStateFlow(prefs.getString(KEY_LIBRARY_SORT_OPTION, DEFAULT_LIBRARY_SORT) ?: DEFAULT_LIBRARY_SORT)
    val librarySortOption: StateFlow<String> = _librarySortOption.asStateFlow()
    private val _librarySortAscending = MutableStateFlow(prefs.getBoolean(KEY_LIBRARY_SORT_ASCENDING, true))
    val librarySortAscending: StateFlow<Boolean> = _librarySortAscending.asStateFlow()

    // Last selected feed content filter (All / Status / List).
    private val _feedFilter = MutableStateFlow(readFeedFilter())
    val feedFilter: StateFlow<FeedFilter> = _feedFilter.asStateFlow()

    private fun readFeedFilter(): FeedFilter {
        val name = runCatching { prefs.getString(KEY_FEED_FILTER, null) }.getOrNull()
        return runCatching { FeedFilter.valueOf(name ?: FeedFilter.ALL.name) }
            .getOrDefault(FeedFilter.ALL)
    }

    // Last selected feed media type. Kept apart from the Library and Discover ones: the feed asks
    // the question about other people's list activity, not about your own shelf.
    private val _feedMediaType = MutableStateFlow(
        if (prefs.getBoolean(KEY_FEED_MEDIA_TYPE_MANGA, false)) {
            FeedMediaType.MANGA
        } else {
            FeedMediaType.ANIME
        }
    )
    val feedMediaType: StateFlow<FeedMediaType> = _feedMediaType.asStateFlow()

    // Collapse a run of list updates from one person into a single feed card.
    private val _groupFeedListUpdates =
        MutableStateFlow(prefs.getBoolean(KEY_FEED_GROUP_LIST_UPDATES, true))
    val groupFeedListUpdates: StateFlow<Boolean> = _groupFeedListUpdates.asStateFlow()

    // Last selected media type (Anime vs Manga), stored per surface so the Library
    // and Discover screens each keep their own preference. Encoded as a boolean
    // (true = Manga) to stay independent of the generated MediaType enum's encoding.
    private val _libraryMediaType = MutableStateFlow(
        if (prefs.getBoolean(KEY_LIBRARY_MEDIA_TYPE_MANGA, false)) MediaType.MANGA else MediaType.ANIME
    )
    val libraryMediaType: StateFlow<MediaType> = _libraryMediaType.asStateFlow()

    private val _discoverMediaType = MutableStateFlow(
        if (prefs.getBoolean(KEY_DISCOVER_MEDIA_TYPE_MANGA, false)) MediaType.MANGA else MediaType.ANIME
    )
    val discoverMediaType: StateFlow<MediaType> = _discoverMediaType.asStateFlow()

    // Last selected forum feed (stored by enum name) and category filter
    // (stored as the AniList category id, or absent when browsing all categories).
    private val _forumFeed = MutableStateFlow(prefs.getString(KEY_FORUM_FEED, null))
    val forumFeed: StateFlow<String?> = _forumFeed.asStateFlow()

    // AniList merged Misc (17) into General (7), so a stored Misc would open an empty feed.
    private val _forumCategoryId = MutableStateFlow(
        prefs.getInt(KEY_FORUM_CATEGORY_ID, -1).takeIf { it >= 0 }?.let { if (it == 17) 7 else it }
    )
    val forumCategoryId: StateFlow<Int?> = _forumCategoryId.asStateFlow()

    // Last visited main bottom-nav tab key ("library" / "discover" / "feed" / "forum").
    // Restored as the nav-graph start destination on cold launch so the app reopens
    // on the screen the user left. Profile and Settings are intentionally never stored.
    private val _lastMainTab = MutableStateFlow(prefs.getString(KEY_LAST_MAIN_TAB, null))
    val lastMainTab: StateFlow<String?> = _lastMainTab.asStateFlow()

    // Share cards: whether scores start hidden in the studio, and the size it opens at.
    private val _hideScoresOnCards = MutableStateFlow(prefs.getBoolean(KEY_HIDE_SCORES_ON_CARDS, false))
    val hideScoresOnCards: StateFlow<Boolean> = _hideScoresOnCards.asStateFlow()

    fun setHideScoresOnCards(hidden: Boolean) {
        _hideScoresOnCards.value = hidden
        prefs.edit { putBoolean(KEY_HIDE_SCORES_ON_CARDS, hidden) }
    }

    private val _defaultCardSize = MutableStateFlow(readDefaultCardSize())
    val defaultCardSize: StateFlow<CardSize> = _defaultCardSize.asStateFlow()

    private fun readDefaultCardSize(): CardSize {
        val name = runCatching { prefs.getString(KEY_DEFAULT_CARD_SIZE, null) }.getOrNull()
            ?: return CardSize.STORY
        return runCatching { CardSize.valueOf(name) }.getOrDefault(CardSize.STORY)
    }

    fun setDefaultCardSize(size: CardSize) {
        _defaultCardSize.value = size
        prefs.edit { putString(KEY_DEFAULT_CARD_SIZE, size.name) }
    }

    // Recaps: which ones get built, what they count, how they arrive and how long they stay.
    private val _recapMonthly = MutableStateFlow(prefs.getBoolean(KEY_RECAP_MONTHLY, true))
    val recapMonthly: StateFlow<Boolean> = _recapMonthly.asStateFlow()

    fun setRecapMonthly(enabled: Boolean) {
        _recapMonthly.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_MONTHLY, enabled) }
    }

    private val _recapYearly = MutableStateFlow(prefs.getBoolean(KEY_RECAP_YEARLY, true))
    val recapYearly: StateFlow<Boolean> = _recapYearly.asStateFlow()

    fun setRecapYearly(enabled: Boolean) {
        _recapYearly.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_YEARLY, enabled) }
    }

    private val _recapIncludeManga = MutableStateFlow(prefs.getBoolean(KEY_RECAP_INCLUDE_MANGA, true))
    val recapIncludeManga: StateFlow<Boolean> = _recapIncludeManga.asStateFlow()

    fun setRecapIncludeManga(enabled: Boolean) {
        _recapIncludeManga.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_INCLUDE_MANGA, enabled) }
    }

    private val _recapCountRepeats = MutableStateFlow(prefs.getBoolean(KEY_RECAP_COUNT_REPEATS, false))
    val recapCountRepeats: StateFlow<Boolean> = _recapCountRepeats.asStateFlow()

    fun setRecapCountRepeats(enabled: Boolean) {
        _recapCountRepeats.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_COUNT_REPEATS, enabled) }
    }

    /** Lets recaps name adult titles while the account's adult content setting is off. */
    private val _recapShowAdult = MutableStateFlow(prefs.getBoolean(KEY_RECAP_SHOW_ADULT, false))
    val recapShowAdult: StateFlow<Boolean> = _recapShowAdult.asStateFlow()

    fun setRecapShowAdult(enabled: Boolean) {
        _recapShowAdult.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_SHOW_ADULT, enabled) }
    }

    private val _recapThemeSong = MutableStateFlow(prefs.getBoolean(KEY_RECAP_THEME_SONG, true))
    val recapThemeSong: StateFlow<Boolean> = _recapThemeSong.asStateFlow()

    fun setRecapThemeSong(enabled: Boolean) {
        _recapThemeSong.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_THEME_SONG, enabled) }
    }

    private val _recapSongsOnMobileData = MutableStateFlow(prefs.getBoolean(KEY_RECAP_SONGS_ON_MOBILE_DATA, false))
    val recapSongsOnMobileData: StateFlow<Boolean> = _recapSongsOnMobileData.asStateFlow()

    fun setRecapSongsOnMobileData(enabled: Boolean) {
        _recapSongsOnMobileData.value = enabled
        prefs.edit { putBoolean(KEY_RECAP_SONGS_ON_MOBILE_DATA, enabled) }
    }

    private val _recapDelivery = MutableStateFlow(readRecapDelivery())
    val recapDelivery: StateFlow<RecapDelivery> = _recapDelivery.asStateFlow()

    private fun readRecapDelivery(): RecapDelivery {
        val name = runCatching { prefs.getString(KEY_RECAP_DELIVERY, null) }.getOrNull()
            ?: return RecapDelivery.NOTIFICATION_AND_BANNER
        return runCatching { RecapDelivery.valueOf(name) }.getOrDefault(RecapDelivery.NOTIFICATION_AND_BANNER)
    }

    fun setRecapDelivery(delivery: RecapDelivery) {
        _recapDelivery.value = delivery
        prefs.edit { putString(KEY_RECAP_DELIVERY, delivery.name) }
    }

    /** When a finished recap is built and announced on the 1st, stored as minutes past midnight. */
    private val _recapTime = MutableStateFlow(
        LocalTime.MIN.plusMinutes(
            prefs.getInt(KEY_RECAP_TIME_MINUTES, DEFAULT_RECAP_TIME_MINUTES).coerceIn(0, MINUTES_PER_DAY - 1).toLong()
        )
    )
    val recapTime: StateFlow<LocalTime> = _recapTime.asStateFlow()

    fun setRecapTime(time: LocalTime) {
        _recapTime.value = time
        prefs.edit { putInt(KEY_RECAP_TIME_MINUTES, time.hour * 60 + time.minute) }
    }

    private val _recapKeptMonths = MutableStateFlow(
        prefs.getInt(KEY_RECAP_KEPT_MONTHS, DEFAULT_KEPT_MONTHS).coerceAtLeast(1)
    )
    val recapKeptMonths: StateFlow<Int> = _recapKeptMonths.asStateFlow()

    private val _startScreen = MutableStateFlow(readStartScreen())
    val startScreen: StateFlow<StartScreen> = _startScreen.asStateFlow()

    private fun readStartScreen(): StartScreen {
        val name = runCatching { prefs.getString(KEY_START_SCREEN, null) }.getOrNull()
            ?: return StartScreen.LAST_VISITED
        return runCatching { StartScreen.valueOf(name) }.getOrDefault(StartScreen.LAST_VISITED)
    }

    /** Pins cold launches to one tab, or hands them back to the last visited one. */
    fun setStartScreen(screen: StartScreen) {
        _startScreen.value = screen
        prefs.edit().putString(KEY_START_SCREEN, screen.name).apply()
    }

    // ==========================================================================
    // MEDIA UPLOAD SETTINGS — third-party host config for in-composer attach
    // ==========================================================================

    private val _mediaHost = MutableStateFlow(readMediaHost())
    val mediaHost: StateFlow<MediaHost> = _mediaHost.asStateFlow()

    private val _litterboxDuration = MutableStateFlow(
        prefs.getString(KEY_LITTERBOX_DURATION, "1h").orEmpty().ifBlank { "1h" }
    )
    val litterboxDuration: StateFlow<String> = _litterboxDuration.asStateFlow()

    private val _customHostUrl = MutableStateFlow(prefs.getString(KEY_CUSTOM_HOST_URL, "").orEmpty())
    val customHostUrl: StateFlow<String> = _customHostUrl.asStateFlow()

    private val _customHostFileField = MutableStateFlow(
        prefs.getString(KEY_CUSTOM_HOST_FIELD, "fileToUpload").orEmpty()
    )
    val customHostFileField: StateFlow<String> = _customHostFileField.asStateFlow()

    private val _customHostAuthHeader = MutableStateFlow(
        prefs.getString(KEY_CUSTOM_HOST_AUTH, "").orEmpty()
    )
    val customHostAuthHeader: StateFlow<String> = _customHostAuthHeader.asStateFlow()

    private val _customHostResponseJsonPath = MutableStateFlow(
        prefs.getString(KEY_CUSTOM_HOST_JSON_PATH, "").orEmpty()
    )
    val customHostResponseJsonPath: StateFlow<String> = _customHostResponseJsonPath.asStateFlow()

    // Optional Catbox account userhash. When set, uploads are bound to the user's
    // Catbox account so they can view/manage them at catbox.moe; blank = anonymous.
    private val _catboxUserHash = MutableStateFlow(prefs.getString(KEY_CATBOX_USERHASH, "").orEmpty())
    val catboxUserHash: StateFlow<String> = _catboxUserHash.asStateFlow()

    private fun readMediaHost(): MediaHost {
        val name = runCatching { prefs.getString(KEY_MEDIA_HOST, null) }.getOrNull()
        return runCatching { MediaHost.valueOf(name ?: MediaHost.CATBOX.name) }
            .getOrDefault(MediaHost.CATBOX)
    }

    // ==========================================================================
    // FONT PLAYGROUND — live per-category variable-font axis overrides (developer screen)
    // ==========================================================================

    // The whole TypographyOverrides object is persisted as a single JSON string. With five
    // categories x five axes that is far less boilerplate than 25 typed preference keys, and
    // the structure can evolve without a migration as long as unknown keys are ignored.
    private val typographyJson = Json { ignoreUnknownKeys = true }
    private val _typographyOverrides = MutableStateFlow(readTypographyOverrides())
    val typographyOverrides: StateFlow<TypographyOverrides> = _typographyOverrides.asStateFlow()

    private fun readTypographyOverrides(): TypographyOverrides {
        val json = prefs.getString(KEY_TYPOGRAPHY_OVERRIDES, null) ?: return TypographyOverrides.None
        return runCatching { typographyJson.decodeFromString<TypographyOverrides>(json) }
            .getOrDefault(TypographyOverrides.None)
    }

    private fun persistTypographyOverrides(value: TypographyOverrides) {
        _typographyOverrides.value = value
        prefs.edit()
            .putString(KEY_TYPOGRAPHY_OVERRIDES, typographyJson.encodeToString(value))
            .apply()
    }

    /** Update one M3 role [category]'s axis overrides (used by the per-category sliders). */
    fun updateTypographyCategory(
        category: TypeCategory,
        transform: (FontAxisOverrides) -> FontAxisOverrides,
    ) {
        val current = _typographyOverrides.value
        persistTypographyOverrides(
            current.withCategory(category, transform(current.forCategory(category))),
        )
    }

    /** "All" shortcut — apply the same axis [transform] to every category at once. */
    fun updateTypographyAll(transform: (FontAxisOverrides) -> FontAxisOverrides) {
        val current = _typographyOverrides.value
        persistTypographyOverrides(
            TypographyOverrides(
                display = transform(current.display),
                headline = transform(current.headline),
                title = transform(current.title),
                body = transform(current.body),
                label = transform(current.label),
            ),
        )
    }

    /** Clears the playground — every category back to its per-role preset typography. */
    fun resetTypography() {
        _typographyOverrides.value = TypographyOverrides.None
        prefs.edit().remove(KEY_TYPOGRAPHY_OVERRIDES).apply()
    }

    // ==========================================================================
    // DEVELOPER TOOLS — unlock flag (lets release builds reach the dev screens)
    // ==========================================================================

    private val _devToolsUnlocked = MutableStateFlow(
        prefs.getBoolean(KEY_DEV_TOOLS_UNLOCKED, false)
    )
    val devToolsUnlocked: StateFlow<Boolean> = _devToolsUnlocked.asStateFlow()

    /** Permanently reveals the Developer Tools entry — triggered by the hidden tap gesture. */
    fun unlockDevTools() {
        _devToolsUnlocked.value = true
        prefs.edit().putBoolean(KEY_DEV_TOOLS_UNLOCKED, true).apply()
    }

    /**
     * Re-hides the Developer Tools entry. In debug builds the entry is still shown because
     * [SettingsScreen] also checks `BuildConfig.DEBUG`, so this only has a visible effect on
     * release builds where the gesture-unlock is the gate.
     */
    fun lockDevTools() {
        _devToolsUnlocked.value = false
        prefs.edit().putBoolean(KEY_DEV_TOOLS_UNLOCKED, false).apply()
    }

    // ==========================================================================
    // ONBOARDING — first-run flow
    // ==========================================================================

    private val _onboardingCompleted = MutableStateFlow(
        prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    )
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    /**
     * A developer-triggered replay of the first-run flow. Held in memory only: a replay is a review
     * aid, and persisting it would strand the user in onboarding if the process died mid-flow.
     */
    private val _onboardingReplay = MutableStateFlow(false)
    val onboardingReplay: StateFlow<Boolean> = _onboardingReplay.asStateFlow()

    /**
     * Whether the flow has ever been opened. Separate from [onboardingCompleted] because the
     * upgrade backfill keys off "an account exists", and a run that died part way through leaves
     * exactly that state — without this marker the next launch would skip the rest of the flow.
     */
    val onboardingStarted: Boolean get() = prefs.getBoolean(KEY_ONBOARDING_STARTED, false)

    fun markOnboardingStarted() {
        if (onboardingStarted) return
        prefs.edit().putBoolean(KEY_ONBOARDING_STARTED, true).apply()
    }

    /** Marks the first-run flow done, and ends a replay if one was running. */
    fun completeOnboarding() {
        _onboardingReplay.value = false
        _onboardingCompleted.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, true).apply()
    }

    /** Shows the first-run flow again over the running app (Developer Tools). */
    fun replayOnboarding() {
        _onboardingReplay.value = true
    }

    // ==========================================================================
    // BACK TRAIL TIPS: three at most between them, and none once the trail is used
    // ==========================================================================

    /** Whether a back arrow may still point at its long press. */
    fun backTrailTipsAllowed(): Boolean =
        prefs.getInt(KEY_BACK_TRAIL_TIPS_SHOWN, 0) < MAX_BACK_TRAIL_TIPS &&
            !prefs.getBoolean(KEY_BACK_TRAIL_OPENED, false)

    /** Whether the tip for the first long chain has had its one showing. */
    fun backTrailFirstTipShown(): Boolean = prefs.getBoolean(KEY_BACK_TRAIL_FIRST_TIP, false)

    fun noteBackTrailTip(first: Boolean) {
        val editor = prefs.edit()
            .putInt(KEY_BACK_TRAIL_TIPS_SHOWN, prefs.getInt(KEY_BACK_TRAIL_TIPS_SHOWN, 0) + 1)
        if (first) editor.putBoolean(KEY_BACK_TRAIL_FIRST_TIP, true)
        editor.apply()
    }

    fun noteBackTrailOpened() {
        if (prefs.getBoolean(KEY_BACK_TRAIL_OPENED, false)) return
        prefs.edit().putBoolean(KEY_BACK_TRAIL_OPENED, true).apply()
    }

    /**
     * The last build the old support card recorded, or 0 if it never ran. Nothing writes it any
     * more: [WhatsNewStore] and [SupportPromptStore] read it once, to tell an update from one of
     * those builds apart from a fresh install.
     */
    fun lastSeenVersionCode(): Int = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0)

    /**
     * Set the app theme mode. Main thread only: it re-syncs AppCompat's night mode (seeded at
     * process start in AniSyncApplication) — without this, SYSTEM keeps reading a stale uiMode
     * override after the user ever forced Light/Dark and stops following the system theme.
     */
    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putInt(KEY_THEME_MODE, mode.ordinal).apply()
        AppCompatDelegate.setDefaultNightMode(mode.toNightMode())
    }

    /** Enable or disable the AMOLED ("pure black") dark theme. */
    fun setAmoledEnabled(enabled: Boolean) {
        _amoledEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AMOLED_ENABLED, enabled).apply()
    }

    fun setDisplaySize(size: DisplaySize) {
        _displaySize.value = size
        prefs.edit().putString(KEY_DISPLAY_SIZE, "${(size.scale * 100f).toInt()}").apply()
    }

    fun setAvatarShape(shape: AvatarShape) {
        _avatarShape.value = shape
        prefs.edit().putString(KEY_AVATAR_SHAPE, shape.name).apply()
    }
    
    fun setAvatarBackgroundEnabled(enabled: Boolean) {
        _avatarBackgroundEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AVATAR_BACKGROUND_ENABLED, enabled).apply()
    }

    fun setDisableAvatarShapeProfile(disabled: Boolean) {
        _disableAvatarShapeProfile.value = disabled
        prefs.edit().putBoolean(KEY_DISABLE_AVATAR_SHAPE_PROFILE, disabled).apply()
    }

    fun setRespectUserProfileColors(enabled: Boolean) {
        _respectUserProfileColors.value = enabled
        prefs.edit().putBoolean(KEY_RESPECT_PROFILE_COLORS, enabled).apply()
    }

    fun setMediaArtworkTheming(enabled: Boolean) {
        _mediaArtworkTheming.value = enabled
        prefs.edit().putBoolean(KEY_MEDIA_ARTWORK_THEMING, enabled).apply()
    }
    
    /**
     * Enable or disable haptic feedback.
     */
    fun setHapticEnabled(enabled: Boolean) {
        _hapticEnabled.value = enabled
        prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }

    fun setScoreOnComplete(enabled: Boolean) {
        _scoreOnComplete.value = enabled
        prefs.edit().putBoolean(KEY_SCORE_ON_COMPLETE, enabled).apply()
    }

    /** Enable or disable the app lock (device screen-lock gate). */
    fun setAppLockEnabled(enabled: Boolean) {
        _appLockEnabled.value = enabled
        prefs.edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
    }

    fun setNavBarStyle(style: NavBarStyle) {
        _navBarStyle.value = style
        prefs.edit().putString(KEY_NAV_BAR_STYLE, style.name).apply()
    }

    fun setNavBarShowLabels(show: Boolean) {
        _navBarShowLabels.value = show
        prefs.edit().putBoolean(KEY_NAV_BAR_LABELS, show).apply()
    }

    fun setNavBarCornerRadius(radius: Float) {
        val coerced = radius.coerceIn(MIN_NAV_BAR_CORNER_RADIUS, MAX_NAV_BAR_CORNER_RADIUS)
        _navBarCornerRadius.value = coerced
        prefs.edit().putFloat(KEY_NAV_BAR_CORNER_RADIUS, coerced).apply()
    }

    fun setNavBarDoubleTapSearch(enabled: Boolean) {
        _navBarDoubleTapSearch.value = enabled
        prefs.edit().putBoolean(KEY_NAV_BAR_DOUBLE_TAP_SEARCH, enabled).apply()
    }

    fun setBackTrailEnabled(enabled: Boolean) {
        _backTrailEnabled.value = enabled
        prefs.edit().putBoolean(KEY_BACK_TRAIL, enabled).apply()
    }

    /** Off also forgets what is already kept, so turning it back on starts empty. */
    fun setSearchHistoryEnabled(enabled: Boolean) {
        _searchHistoryEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SEARCH_HISTORY, enabled).apply()
        if (!enabled) SearchSurface.entries.forEach(::clearRecentSearches)
    }

    fun recentSearches(surface: SearchSurface): StateFlow<List<String>> =
        recentSearchLists.getValue(surface).asStateFlow()

    fun addRecentSearch(surface: SearchSurface, query: String) {
        if (!_searchHistoryEnabled.value) return
        editRecentSearches(surface) { it.withRecentSearch(query) }
    }

    fun removeRecentSearch(surface: SearchSurface, query: String) {
        editRecentSearches(surface) { it - query }
    }

    fun clearRecentSearches(surface: SearchSurface) {
        editRecentSearches(surface) { emptyList() }
    }

    private fun editRecentSearches(surface: SearchSurface, change: (List<String>) -> List<String>) {
        val flow = recentSearchLists.getValue(surface)
        val updated = change(flow.value)
        if (updated == flow.value) return
        flow.value = updated
        prefs.edit().putString(surface.recentSearchesKey(), Json.encodeToString(updated)).apply()
    }

    private fun SearchSurface.recentSearchesKey(): String = when (this) {
        SearchSurface.DISCOVER -> KEY_RECENT_SEARCHES_DISCOVER
        SearchSurface.LIBRARY -> KEY_RECENT_SEARCHES_LIBRARY
        SearchSurface.FORUM -> KEY_RECENT_SEARCHES_FORUM
    }
    
    /**
     * Enable or disable notifications.
     */
    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }
    
    /**
     * Set the preferred score format.
     */
    fun setUserScoreFormat(format: ScoreFormat) {
        _userScoreFormat.value = format
        prefs.edit().putInt(KEY_USER_SCORE_FORMAT, format.ordinal).apply()
    }
    
    /**
     * Set the preferred title language.
     */
    fun setTitleLanguage(language: TitleLanguage) {
        _titleLanguage.value = language
        prefs.edit().putInt(KEY_TITLE_LANGUAGE, language.ordinal).apply()
    }

    /**
     * Set the staff/character name language. Normally mirrored from the AniList account option.
     */
    fun setStaffNameLanguage(language: StaffNameLanguage) {
        _staffNameLanguage.value = language
        prefs.edit().putInt(KEY_STAFF_NAME_LANGUAGE, language.ordinal).apply()
    }

    /**
     * Set the preferred media cover image quality.
     */
    fun setCoverQuality(quality: CoverQuality) {
        _coverQuality.value = quality
        prefs.edit().putString(KEY_COVER_QUALITY, quality.name).apply()
    }


/**
     * Set the preferred streaming service for widget icons.
     * Automatically refreshes the Up Next widget to reflect the change.
     */
    fun setPreferredStreamingService(service: StreamingService) {
        _preferredStreamingService.value = service
        prefs.edit().putInt(KEY_PREFERRED_STREAMING_SERVICE, service.ordinal).apply()
        
        // Refresh Up Next widget to show the new icon
        refreshUpNextWidget()
    }
    
    // ==========================================================================
    // THEME PALETTE SETTERS
    // ==========================================================================
    
    /**
     * Set the selected theme palette by ID.
     */
    fun setSelectedPalette(paletteId: String) {
        _selectedPaletteId.value = paletteId
        prefs.edit().putString(KEY_SELECTED_PALETTE, paletteId).apply()
    }
    
    /**
     * Set a custom seed color for theme generation.
     * Pass null to clear the custom color.
     */
    fun setCustomSeedColor(color: Color?) {
        _customSeedColor.value = color
        prefs.edit().apply {
            if (color != null) {
                putInt(KEY_CUSTOM_SEED_COLOR, color.toArgb())
            } else {
                remove(KEY_CUSTOM_SEED_COLOR)
            }
        }.apply()
        // Auto-reset palette if clearing custom color while "custom" is selected,
        // to prevent an orphaned state where no palette circle is highlighted
        if (color == null && _selectedPaletteId.value == "custom") {
            setSelectedPalette("dynamic")
        }
    }
    
    /**
     * Set the palette style for MaterialKolor color generation.
     */
    fun setPaletteStyle(style: PaletteStyle) {
        _paletteStyle.value = style
        prefs.edit().putInt(KEY_PALETTE_STYLE, AppPaletteStyles.indexOf(style)).apply()
    }

    /**
     * Set the app locale for in-app language switching.
     * The caller is responsible for applying the locale via AppCompatDelegate.
     */
    fun setAppLocale(locale: AppLocale) {
        _appLocale.value = locale
        prefs.edit().putInt(KEY_APP_LOCALE, locale.ordinal).apply()
    }
    
    fun setAutoUpdateEnabled(enabled: Boolean) {
        _autoUpdateEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_UPDATE_ENABLED, enabled).apply()
    }

    fun setAllowPrerelease(allowed: Boolean) {
        _allowPrerelease.value = allowed
        prefs.edit().putBoolean(KEY_ALLOW_PRERELEASE, allowed).apply()
    }

    fun setAnimeListOrder(order: List<String>) {
        _animeListOrder.value = order
        prefs.edit().putString(KEY_ANIME_LIST_ORDER, order.joinToString(",")).apply()
    }

    fun setMangaListOrder(order: List<String>) {
        _mangaListOrder.value = order
        prefs.edit().putString(KEY_MANGA_LIST_ORDER, order.joinToString(",")).apply()
    }

    fun setAdvancedScoring(type: MediaType, categories: List<String>, enabled: Boolean) {
        val isAnime = type == MediaType.ANIME
        val categoryFlow = if (isAnime) _animeAdvancedScoring else _mangaAdvancedScoring
        val enabledFlow = if (isAnime) _animeAdvancedScoringEnabled else _mangaAdvancedScoringEnabled
        categoryFlow.value = categories
        enabledFlow.value = enabled
        prefs.edit()
            .putString(if (isAnime) KEY_ANIME_ADVANCED_SCORING else KEY_MANGA_ADVANCED_SCORING, Json.encodeToString(categories))
            .putBoolean(if (isAnime) KEY_ANIME_ADVANCED_SCORING_ENABLED else KEY_MANGA_ADVANCED_SCORING_ENABLED, enabled)
            .apply()
    }

    private fun readStringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            Json.decodeFromString<List<String>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Persist the Overview's section order. */
    fun setForumSectionOrder(order: List<String>) {
        _forumSectionOrder.value = order
        prefs.edit().putString(KEY_FORUM_SECTIONS, order.joinToString(",")).apply()
    }

    /** Persist which Overview sections are switched off. */
    fun setHiddenForumSections(hidden: Set<String>) {
        _hiddenForumSections.value = hidden
        prefs.edit().putStringSet(KEY_FORUM_HIDDEN_SECTIONS, hidden).apply()
    }

    /** Persist Discover's rail order for one tab. */
    fun setDiscoverSectionOrder(type: MediaType, order: List<String>) {
        val isAnime = type == MediaType.ANIME
        val flow = if (isAnime) _discoverAnimeSectionOrder else _discoverMangaSectionOrder
        flow.value = order
        prefs.edit()
            .putString(
                if (isAnime) KEY_DISCOVER_ANIME_SECTIONS else KEY_DISCOVER_MANGA_SECTIONS,
                order.joinToString(",")
            )
            .apply()
    }

    /** Persist which Discover rails are switched off for one tab. */
    fun setHiddenDiscoverSections(type: MediaType, hidden: Set<String>) {
        val isAnime = type == MediaType.ANIME
        val flow = if (isAnime) _hiddenDiscoverAnimeSections else _hiddenDiscoverMangaSections
        flow.value = hidden
        prefs.edit()
            .putStringSet(
                if (isAnime) KEY_DISCOVER_ANIME_HIDDEN else KEY_DISCOVER_MANGA_HIDDEN,
                hidden
            )
            .apply()
    }

    fun setHiddenAnimeLists(hidden: Set<String>) {
        _hiddenAnimeLists.value = hidden
        prefs.edit().putStringSet(KEY_HIDDEN_ANIME_LISTS, hidden).apply()
    }

    fun setHiddenMangaLists(hidden: Set<String>) {
        _hiddenMangaLists.value = hidden
        prefs.edit().putStringSet(KEY_HIDDEN_MANGA_LISTS, hidden).apply()
    }
    
    fun setShowPrivateEntries(show: Boolean) {
        _showPrivateEntries.value = show
        prefs.edit().putBoolean(KEY_SHOW_PRIVATE_ENTRIES, show).apply()
    }

    fun setShowAdultContent(show: Boolean) {
        _showAdultContent.value = show
        prefs.edit().putBoolean(KEY_SHOW_ADULT_CONTENT, show).apply()
    }

    fun setAdultSubOptions(inSearch: Boolean, inQuickSearch: Boolean, othersActivity: Boolean) {
        _adultInSearch.value = inSearch
        _adultInQuickSearch.value = inQuickSearch
        _othersAdultActivity.value = othersActivity
        prefs.edit()
            .putBoolean(KEY_ADULT_IN_SEARCH, inSearch)
            .putBoolean(KEY_ADULT_IN_QUICK_SEARCH, inQuickSearch)
            .putBoolean(KEY_OTHERS_ADULT_ACTIVITY, othersActivity)
            .apply()
    }

    fun setDiscoverSearchViewMode(mode: DiscoverViewMode) {
        _discoverSearchViewMode.value = mode
        prefs.edit().putInt(KEY_DISCOVER_SEARCH_VIEW_MODE, mode.ordinal).apply()
    }

    /** Each search category remembers its own grid/list preference across app restarts. */
    fun getDiscoverSearchViewMode(category: ResultCategory): DiscoverViewMode {
        val key = "${KEY_DISCOVER_SEARCH_VIEW_MODE}_${category.name.lowercase()}"
        return DiscoverViewMode.entries.getOrElse(
            prefs.getInt(key, DiscoverViewMode.LIST.ordinal)
        ) { DiscoverViewMode.LIST }
    }

    fun setDiscoverSearchViewMode(category: ResultCategory, mode: DiscoverViewMode) {
        prefs.edit()
            .putInt("${KEY_DISCOVER_SEARCH_VIEW_MODE}_${category.name.lowercase()}", mode.ordinal)
            .apply()
        // Keep the legacy value in sync for older code paths and upgrades.
        setDiscoverSearchViewMode(mode)
    }

    /** Restore the last advanced-search filters from device-local preferences. */
    fun getDiscoverSearchFilters(): SearchFilters = runCatching {
        val json = prefs.getString(KEY_DISCOVER_SEARCH_FILTERS, null)
            ?.let(::JSONObject) ?: return@runCatching SearchFilters()
        fun strings(key: String) = json.optJSONArray(key)?.let { array ->
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.toSet()
        }.orEmpty()
        fun <T : Enum<T>> enumSet(key: String, values: Array<T>): Set<T> {
            val names = strings(key)
            return values.filter { it.name in names }.toSet()
        }
        fun comparator(key: String): IntComparatorFilter {
            val value = json.optJSONObject(key) ?: return IntComparatorFilter()
            return IntComparatorFilter(
                mode = runCatching { ComparatorMode.valueOf(value.optString("mode")) }.getOrDefault(ComparatorMode.ANY),
                value = value.optInt("value").takeIf { value.has("value") && !value.isNull("value") },
                maxValue = value.optInt("max").takeIf { value.has("max") && !value.isNull("max") }
            )
        }
        val range = json.optJSONObject("year")
        SearchFilters(
            sort = SearchSort(
                column = runCatching { SearchSortColumn.valueOf(json.optJSONObject("sort")?.optString("column").orEmpty()) }
                    .getOrDefault(SearchSortColumn.POPULARITY),
                descending = json.optJSONObject("sort")?.optBoolean("descending", true) ?: true
            ),
            genresIncluded = strings("genresIn"),
            genresExcluded = strings("genresOut"),
            tagsIncluded = strings("tagsIn"),
            tagsExcluded = strings("tagsOut"),
            minimumTagRank = json.optInt("tagRank", 18),
            yearRange = IntRangeFilter(
                min = range?.optInt("min")?.takeIf { range.has("min") && !range.isNull("min") },
                max = range?.optInt("max")?.takeIf { range.has("max") && !range.isNull("max") }
            ),
            season = json.optString("season").takeIf { it.isNotBlank() && it != "null" }
                ?.let { runCatching { MediaSeason.valueOf(it) }.getOrNull() },
            formats = enumSet("formats", MediaFormat.entries.toTypedArray()),
            statuses = enumSet("statuses", MediaStatus.entries.toTypedArray()),
            sources = enumSet("sources", MediaSource.entries.toTypedArray()),
            score = comparator("score"),
            episodes = comparator("episodes"),
            chapters = comparator("chapters"),
            country = json.optString("country").takeIf { it.isNotBlank() && it != "null" }
                ?.let { runCatching { OriginCountry.valueOf(it) }.getOrNull() },
            adultMode = runCatching { AdultMode.valueOf(json.optString("adultMode", "ANY")) }
                .getOrDefault(AdultMode.ANY),
            hideMyAnime = json.optBoolean("hideMyAnime", false)
        )
    }.getOrDefault(SearchFilters())

    /** Save all search filters, including sorting, so they survive process death and app restarts. */
    fun setDiscoverSearchFilters(filters: SearchFilters) {
        fun array(values: Collection<String>) = JSONArray().apply { values.forEach(::put) }
        fun comparator(value: IntComparatorFilter) = JSONObject().apply {
            put("mode", value.mode.name)
            put("value", value.value)
            put("max", value.maxValue)
        }
        val json = JSONObject().apply {
            put("sort", JSONObject().apply {
                put("column", filters.sort.column.name)
                put("descending", filters.sort.descending)
            })
            put("genresIn", array(filters.genresIncluded))
            put("genresOut", array(filters.genresExcluded))
            put("tagsIn", array(filters.tagsIncluded))
            put("tagsOut", array(filters.tagsExcluded))
            put("tagRank", filters.minimumTagRank)
            put("year", JSONObject().apply {
                put("min", filters.yearRange.min)
                put("max", filters.yearRange.max)
            })
            put("season", filters.season?.name)
            put("formats", array(filters.formats.map { it.name }))
            put("statuses", array(filters.statuses.map { it.name }))
            put("sources", array(filters.sources.map { it.name }))
            put("score", comparator(filters.score))
            put("episodes", comparator(filters.episodes))
            put("chapters", comparator(filters.chapters))
            put("country", filters.country?.name)
            put("adultMode", filters.adultMode.name)
            put("hideMyAnime", filters.hideMyAnime)
        }
        prefs.edit().putString(KEY_DISCOVER_SEARCH_FILTERS, json.toString()).apply()
    }

    /**
     * Persist the last selected library tab for anime.
     */
    fun setLastSelectedAnimeTab(tabId: String?) {
        _lastSelectedAnimeTab.value = tabId
        prefs.edit().apply {
            if (tabId != null) putString(KEY_LAST_SELECTED_ANIME_TAB, tabId)
            else remove(KEY_LAST_SELECTED_ANIME_TAB)
        }.apply()
    }

    /**
     * Persist the last selected library tab for manga.
     */
    fun setLastSelectedMangaTab(tabId: String?) {
        _lastSelectedMangaTab.value = tabId
        prefs.edit().apply {
            if (tabId != null) putString(KEY_LAST_SELECTED_MANGA_TAB, tabId)
            else remove(KEY_LAST_SELECTED_MANGA_TAB)
        }.apply()
    }

    /**
     * Persist the last selected activity-feed scope so the feed reopens on it.
     */
    fun setLastFeedScope(scope: FeedScope) {
        _lastFeedScope.value = scope
        prefs.edit().putString(KEY_FEED_SCOPE, scope.name).apply()
    }

    /**
     * Persist the library view density (grid vs list).
     */
    fun setLibraryGridView(isGrid: Boolean) {
        _libraryGridView.value = isGrid
        prefs.edit().putBoolean(KEY_LIBRARY_GRID_VIEW, isGrid).apply()
    }

    /** Toggle automatic (width-adaptive) poster-grid columns. */
    fun setGridColumnsAuto(auto: Boolean) {
        _gridColumnsAuto.value = auto
        prefs.edit().putBoolean(KEY_GRID_COLUMNS_AUTO, auto).apply()
    }

    /** Set the manual poster-grid column count (coerced to [MIN_GRID_COLUMNS]..[MAX_GRID_COLUMNS]). */
    fun setGridColumnCount(count: Int) {
        val coerced = count.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
        _gridColumnCount.value = coerced
        prefs.edit().putInt(KEY_GRID_COLUMN_COUNT, coerced).apply()
    }

    /** Toggle the saved-score badge on Library list/grid cards. */
    fun setShowScoreOnCards(show: Boolean) {
        _showScoreOnCards.value = show
        prefs.edit().putBoolean(KEY_SHOW_SCORE_ON_CARDS, show).apply()
    }

    /** Persist the two-pane list/detail split as the list pane's width fraction (coerced to 0..1). */
    fun setPaneListFraction(fraction: Float) {
        val coerced = fraction.coerceIn(0f, 1f)
        _paneListFraction.value = coerced
        prefs.edit().putFloat(KEY_PANE_LIST_FRACTION, coerced).apply()
    }

    /** Persist the two-pane editor/preview split as the editor pane's width fraction (coerced to 0..1). */
    fun setPaneEditorFraction(fraction: Float) {
        val coerced = fraction.coerceIn(0f, 1f)
        _paneEditorFraction.value = coerced
        prefs.edit().putFloat(KEY_PANE_EDITOR_FRACTION, coerced).apply()
    }

    /** Persist the two-pane calendar split as the month-grid pane's width fraction (coerced to 0..1). */
    fun setPaneCalendarFraction(fraction: Float) {
        val coerced = fraction.coerceIn(0f, 1f)
        _paneCalendarFraction.value = coerced
        prefs.edit().putFloat(KEY_PANE_CALENDAR_FRACTION, coerced).apply()
    }

    /** Persist the two-pane profile split as the identity pane's width fraction (coerced to 0..1). */
    fun setPaneProfileFraction(fraction: Float) {
        val coerced = fraction.coerceIn(0f, 1f)
        _paneProfileFraction.value = coerced
        prefs.edit().putFloat(KEY_PANE_PROFILE_FRACTION, coerced).apply()
    }

    /**
     * Persist the library sort option (by [LibrarySort] enum name) and direction.
     */
    fun setLibrarySort(optionName: String, ascending: Boolean) {
        _librarySortOption.value = optionName
        _librarySortAscending.value = ascending
        prefs.edit()
            .putString(KEY_LIBRARY_SORT_OPTION, optionName)
            .putBoolean(KEY_LIBRARY_SORT_ASCENDING, ascending)
            .apply()
    }

    /**
     * Persist the last selected feed content filter.
     */
    fun setFeedFilter(filter: FeedFilter) {
        _feedFilter.value = filter
        prefs.edit().putString(KEY_FEED_FILTER, filter.name).apply()
    }

    /**
     * Persist the last selected feed media type (Anime vs Manga).
     */
    fun setFeedMediaType(type: FeedMediaType) {
        _feedMediaType.value = type
        prefs.edit().putBoolean(KEY_FEED_MEDIA_TYPE_MANGA, type == FeedMediaType.MANGA).apply()
    }

    /**
     * Persist whether a run of list updates from one person collapses into one feed card.
     */
    fun setGroupFeedListUpdates(enabled: Boolean) {
        _groupFeedListUpdates.value = enabled
        prefs.edit().putBoolean(KEY_FEED_GROUP_LIST_UPDATES, enabled).apply()
    }

    /**
     * Persist the last selected Library media type (Anime vs Manga).
     */
    fun setLibraryMediaType(type: MediaType) {
        _libraryMediaType.value = type
        prefs.edit().putBoolean(KEY_LIBRARY_MEDIA_TYPE_MANGA, type == MediaType.MANGA).apply()
    }

    /**
     * Persist the last selected Discover media type (Anime vs Manga).
     */
    fun setDiscoverMediaType(type: MediaType) {
        _discoverMediaType.value = type
        prefs.edit().putBoolean(KEY_DISCOVER_MEDIA_TYPE_MANGA, type == MediaType.MANGA).apply()
    }

    /**
     * Persist the last selected forum feed (by `ForumFeed` enum name).
     */
    fun setForumFeed(feedName: String) {
        _forumFeed.value = feedName
        prefs.edit().putString(KEY_FORUM_FEED, feedName).apply()
    }

    /**
     * Persist the last selected forum category filter. Pass null to clear it
     * (browsing all categories).
     */
    fun setForumCategoryId(categoryId: Int?) {
        _forumCategoryId.value = categoryId
        prefs.edit().apply {
            if (categoryId != null) putInt(KEY_FORUM_CATEGORY_ID, categoryId)
            else remove(KEY_FORUM_CATEGORY_ID)
        }.apply()
    }

    /**
     * Persist the last visited main bottom-nav tab so the app reopens on it.
     * Only Library/Discover/Feed/Forum are ever stored.
     */
    fun setLastMainTab(tabKey: String) {
        _lastMainTab.value = tabKey
        prefs.edit().putString(KEY_LAST_MAIN_TAB, tabKey).apply()
    }
    
    /**
     * Set the media upload host. The new value applies to all subsequent attach
     * operations across every composer surface.
     */
    fun setMediaHost(host: MediaHost) {
        _mediaHost.value = host
        prefs.edit().putString(KEY_MEDIA_HOST, host.name).apply()
    }

    /** [duration] must be `"1h"`, `"24h"`, or `"72h"` to match Litterbox's API. */
    fun setLitterboxDuration(duration: String) {
        _litterboxDuration.value = duration
        prefs.edit().putString(KEY_LITTERBOX_DURATION, duration).apply()
    }

    fun setCustomHostUrl(value: String) {
        _customHostUrl.value = value
        prefs.edit().putString(KEY_CUSTOM_HOST_URL, value).apply()
    }

    fun setCustomHostFileField(value: String) {
        _customHostFileField.value = value
        prefs.edit().putString(KEY_CUSTOM_HOST_FIELD, value).apply()
    }

    fun setCustomHostAuthHeader(value: String) {
        _customHostAuthHeader.value = value
        prefs.edit().putString(KEY_CUSTOM_HOST_AUTH, value).apply()
    }

    fun setCustomHostResponseJsonPath(value: String) {
        _customHostResponseJsonPath.value = value
        prefs.edit().putString(KEY_CUSTOM_HOST_JSON_PATH, value).apply()
    }

    fun setCatboxUserHash(value: String) {
        _catboxUserHash.value = value
        prefs.edit().putString(KEY_CATBOX_USERHASH, value).apply()
    }

    /**
     * Get the preferred streaming service directly from SharedPreferences.
     * Use this for widgets to ensure the latest value is always read.
     */
    fun getPreferredStreamingServiceDirect(): StreamingService {
        return StreamingService.entries.getOrElse(
            prefs.getInt(KEY_PREFERRED_STREAMING_SERVICE, StreamingService.NONE.ordinal)
        ) { StreamingService.NONE }
    }
    
    /** Repaints every placed Up Next widget, for settings it renders (the streaming service icon). */
    private fun refreshUpNextWidget() {
        runCatching { WidgetRefresh.refresh(context, UpNextWidgetProvider::class.java) }
    }
    
    /**
     * Resets the per-account view preferences on account switch so one account's custom-list
     * layout / hidden lists / last-opened tabs don't bleed into another. Account-agnostic
     * preferences (theme, locale, cover quality, nav bar, etc.) are left untouched.
     *
     * Score format is intentionally NOT reset here — it self-heals from the next library load,
     * which reads the new account's MediaListOptions (see LibraryRepositoryImpl).
     */
    fun clearAccountScoped() {
        _hiddenAnimeLists.value = emptySet()
        _hiddenMangaLists.value = emptySet()
        _animeListOrder.value = emptyList()
        _mangaListOrder.value = emptyList()
        _animeAdvancedScoring.value = emptyList()
        _mangaAdvancedScoring.value = emptyList()
        _animeAdvancedScoringEnabled.value = false
        _mangaAdvancedScoringEnabled.value = false
        _lastSelectedAnimeTab.value = null
        _lastSelectedMangaTab.value = null
        _showPrivateEntries.value = true
        // Land on the default home tab after a switch instead of the other account's last tab.
        _lastMainTab.value = null
        prefs.edit()
            .remove(KEY_LAST_MAIN_TAB)
            .remove(KEY_HIDDEN_ANIME_LISTS)
            .remove(KEY_HIDDEN_MANGA_LISTS)
            .remove(KEY_ANIME_LIST_ORDER)
            .remove(KEY_MANGA_LIST_ORDER)
            .remove(KEY_ANIME_ADVANCED_SCORING)
            .remove(KEY_MANGA_ADVANCED_SCORING)
            .remove(KEY_ANIME_ADVANCED_SCORING_ENABLED)
            .remove(KEY_MANGA_ADVANCED_SCORING_ENABLED)
            .remove(KEY_LAST_SELECTED_ANIME_TAB)
            .remove(KEY_LAST_SELECTED_MANGA_TAB)
            .remove(KEY_SHOW_PRIVATE_ENTRIES)
            .apply()
    }

companion object {
        /**
         * Reads the persisted [ThemeMode] straight from SharedPreferences (no Hilt/coroutines) and maps
         * it to the matching AppCompat night-mode constant. Applied at process start in
         * [com.anisync.android.AniSyncApplication] so the app's light/dark choice reaches the *resource
         * configuration* before the launch window is drawn — this is what makes the cold-start splash
         * and window background follow the in-app theme, not just the system setting (issue #84).
         */
        fun persistedNightMode(context: Context): Int {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val mode = ThemeMode.entries.getOrElse(
                prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)
            ) { ThemeMode.SYSTEM }
            return mode.toNightMode()
        }

        private const val PREFS_NAME = "anisync_settings"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AMOLED_ENABLED = "amoled_enabled"
        private const val KEY_AVATAR_SHAPE = "avatar_shape"
        private const val KEY_DISPLAY_SIZE = "display_size"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_SCORE_ON_COMPLETE = "score_on_complete"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_NAV_BAR_STYLE = "nav_bar_style"
        private const val KEY_NAV_BAR_LABELS = "nav_bar_show_labels"
        private const val KEY_NAV_BAR_CORNER_RADIUS = "nav_bar_corner_radius"
        private const val KEY_NAV_BAR_DOUBLE_TAP_SEARCH = "nav_bar_double_tap_search"
        private const val KEY_BACK_TRAIL = "back_trail"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_RECENT_SEARCHES_DISCOVER = "recent_searches_discover"
        private const val KEY_RECENT_SEARCHES_LIBRARY = "recent_searches_library"
        private const val KEY_RECENT_SEARCHES_FORUM = "recent_searches_forum"

        const val MIN_NAV_BAR_CORNER_RADIUS = 0f
        const val MAX_NAV_BAR_CORNER_RADIUS = 36f
        const val DEFAULT_NAV_BAR_CORNER_RADIUS = 28f

        // Font playground axis ranges + defaults (Google Sans Flex).
        const val MIN_FONT_WEIGHT = 100f
        const val MAX_FONT_WEIGHT = 1000f
        const val DEFAULT_FONT_WEIGHT = 400f
        const val MIN_FONT_WIDTH = 25f
        const val MAX_FONT_WIDTH = 151f
        const val DEFAULT_FONT_WIDTH = 100f
        const val MIN_FONT_OPSZ = 8f
        const val MAX_FONT_OPSZ = 144f
        const val DEFAULT_FONT_OPSZ = 24f
        const val MIN_FONT_SLANT = -10f
        const val MAX_FONT_SLANT = 0f
        const val DEFAULT_FONT_SLANT = 0f
        const val MIN_FONT_ROUNDNESS = 0f
        const val MAX_FONT_ROUNDNESS = 100f
        // AniSync ships fully rounded — see TypographyAxisConfig.
        const val DEFAULT_FONT_ROUNDNESS = 100f

        private const val KEY_TYPOGRAPHY_OVERRIDES = "typography_overrides"
        private const val KEY_DEV_TOOLS_UNLOCKED = "dev_tools_unlocked"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_ONBOARDING_STARTED = "onboarding_started"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_BACK_TRAIL_TIPS_SHOWN = "back_trail_tips_shown"
        private const val KEY_BACK_TRAIL_FIRST_TIP = "back_trail_first_tip_shown"
        private const val KEY_BACK_TRAIL_OPENED = "back_trail_opened"
        private const val MAX_BACK_TRAIL_TIPS = 3

        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_TITLE_LANGUAGE = "title_language"
        private const val KEY_AVATAR_BACKGROUND_ENABLED = "avatar_background_enabled"
        private const val KEY_DISABLE_AVATAR_SHAPE_PROFILE = "disable_avatar_shape_profile"
        private const val KEY_RESPECT_PROFILE_COLORS = "respect_user_profile_colors"
        private const val KEY_MEDIA_ARTWORK_THEMING = "media_artwork_theming"
        private const val KEY_COVER_QUALITY = "cover_quality"
        private const val KEY_PREFERRED_STREAMING_SERVICE = "preferred_streaming_service"
        private const val KEY_SELECTED_PALETTE = "selected_palette"
        private const val KEY_CUSTOM_SEED_COLOR = "custom_seed_color"
        private const val KEY_PALETTE_STYLE = "palette_style"
        private const val KEY_APP_LOCALE = "app_locale"
        private const val KEY_AUTO_UPDATE_ENABLED = "auto_update_enabled"
        private const val KEY_ALLOW_PRERELEASE = "allow_prerelease"
        private const val KEY_ANIME_ADVANCED_SCORING = "anime_advanced_scoring"
        private const val KEY_MANGA_ADVANCED_SCORING = "manga_advanced_scoring"
        private const val KEY_ANIME_ADVANCED_SCORING_ENABLED = "anime_advanced_scoring_enabled"
        private const val KEY_MANGA_ADVANCED_SCORING_ENABLED = "manga_advanced_scoring_enabled"
        private const val KEY_ANIME_LIST_ORDER = "anime_list_order"
        private const val KEY_MANGA_LIST_ORDER = "manga_list_order"
        private const val KEY_HIDDEN_ANIME_LISTS = "hidden_anime_lists"
        private const val KEY_HIDDEN_MANGA_LISTS = "hidden_manga_lists"
        private const val KEY_USER_SCORE_FORMAT = "user_score_format"
        private const val KEY_SHOW_PRIVATE_ENTRIES = "show_private_entries"
        private const val KEY_SHOW_ADULT_CONTENT = "show_adult_content"
        private const val KEY_ADULT_IN_SEARCH = "adult_in_search"
        private const val KEY_ADULT_IN_QUICK_SEARCH = "adult_in_quick_search"
        private const val KEY_OTHERS_ADULT_ACTIVITY = "others_adult_activity"
        private const val KEY_STAFF_NAME_LANGUAGE = "staff_name_language"
        private const val KEY_DISCOVER_SEARCH_VIEW_MODE = "discover_search_view_mode"
        private const val KEY_DISCOVER_SEARCH_FILTERS = "discover_search_filters"
        private const val KEY_LAST_SELECTED_ANIME_TAB = "last_selected_anime_tab"
        private const val KEY_LAST_SELECTED_MANGA_TAB = "last_selected_manga_tab"
        private const val KEY_FEED_SCOPE = "feed_scope"
        private const val KEY_FEED_FILTER = "feed_filter"
        private const val KEY_FEED_GROUP_LIST_UPDATES = "feed_group_list_updates"
        private const val KEY_FEED_MEDIA_TYPE_MANGA = "feed_media_type_manga"
        private const val KEY_LIBRARY_GRID_VIEW = "library_grid_view"
        private const val KEY_DISCOVER_ANIME_SECTIONS = "discover_anime_sections"
        private const val KEY_DISCOVER_MANGA_SECTIONS = "discover_manga_sections"
        private const val KEY_DISCOVER_ANIME_HIDDEN = "discover_anime_hidden_sections"
        private const val KEY_DISCOVER_MANGA_HIDDEN = "discover_manga_hidden_sections"
        private const val KEY_GRID_COLUMNS_AUTO = "grid_columns_auto"
        private const val KEY_GRID_COLUMN_COUNT = "grid_column_count"
        private const val KEY_SHOW_SCORE_ON_CARDS = "show_score_on_cards"
        const val MIN_GRID_COLUMNS = 2
        const val MAX_GRID_COLUMNS = 8
        const val DEFAULT_GRID_COLUMNS = 3
        private const val KEY_PANE_LIST_FRACTION = "pane_list_fraction"
        const val DEFAULT_PANE_LIST_FRACTION = 1f / 3f
        private const val KEY_PANE_EDITOR_FRACTION = "pane_editor_fraction"
        const val DEFAULT_PANE_EDITOR_FRACTION = 0.667f
        private const val KEY_PANE_CALENDAR_FRACTION = "pane_calendar_fraction"
        const val DEFAULT_PANE_CALENDAR_FRACTION = 0.42f
        private const val KEY_PANE_PROFILE_FRACTION = "pane_profile_fraction"
        const val DEFAULT_PANE_PROFILE_FRACTION = 0.32f
        private const val KEY_LIBRARY_SORT_OPTION = "library_sort_option"
        private const val KEY_LIBRARY_SORT_ASCENDING = "library_sort_ascending"
        private const val DEFAULT_LIBRARY_SORT = "AIRING_SOON"
        private const val KEY_LIBRARY_MEDIA_TYPE_MANGA = "library_media_type_manga"
        private const val KEY_DISCOVER_MEDIA_TYPE_MANGA = "discover_media_type_manga"
        private const val KEY_FORUM_FEED = "forum_feed"
        private const val KEY_FORUM_SECTIONS = "forum_sections"
        private const val KEY_FORUM_HIDDEN_SECTIONS = "forum_hidden_sections"
        private const val KEY_FORUM_CATEGORY_ID = "forum_category_id"
        private const val KEY_LAST_MAIN_TAB = "last_main_tab"
        private const val KEY_START_SCREEN = "start_screen"
        private const val KEY_HIDE_SCORES_ON_CARDS = "hide_scores_on_cards"
        private const val KEY_DEFAULT_CARD_SIZE = "default_card_size"
        private const val KEY_RECAP_MONTHLY = "recap_monthly"
        private const val KEY_RECAP_YEARLY = "recap_yearly"
        private const val KEY_RECAP_INCLUDE_MANGA = "recap_include_manga"
        private const val KEY_RECAP_COUNT_REPEATS = "recap_count_repeats"
        private const val KEY_RECAP_SHOW_ADULT = "recap_show_adult"
        private const val KEY_RECAP_THEME_SONG = "recap_theme_song"
        private const val KEY_RECAP_SONGS_ON_MOBILE_DATA = "recap_songs_on_mobile_data"
        private const val KEY_RECAP_DELIVERY = "recap_delivery"
        private const val KEY_RECAP_TIME_MINUTES = "recap_time_minutes"
        private const val KEY_RECAP_KEPT_MONTHS = "recap_kept_months"
        private const val DEFAULT_RECAP_TIME_MINUTES = 9 * 60
        private const val MINUTES_PER_DAY = 24 * 60
        private const val KEY_MEDIA_HOST = "media_host"
        private const val KEY_LITTERBOX_DURATION = "litterbox_duration"
        private const val KEY_CUSTOM_HOST_URL = "custom_host_url"
        private const val KEY_CUSTOM_HOST_FIELD = "custom_host_field"
        private const val KEY_CUSTOM_HOST_AUTH = "custom_host_auth"
        private const val KEY_CUSTOM_HOST_JSON_PATH = "custom_host_json_path"
        private const val KEY_CATBOX_USERHASH = "catbox_userhash"
    }
}

/**
 * Preferred title language options.
 */
enum class TitleLanguage {
    ROMAJI,
    ENGLISH,
    NATIVE
}

/**
 * Staff & character name language options. Mirrors AniList's `UserStaffNameLanguage`
 * ([com.anisync.android.domain.AniListStaffNameLanguage]) but kept as a local enum so the
 * presentation layer doesn't depend on generated GraphQL types.
 */
enum class StaffNameLanguage {
    ROMAJI_WESTERN,
    ROMAJI,
    NATIVE
}

/**
 * App UI locale options for in-app language switching.
 * Each entry maps to a BCP 47 language tag.
 * [displayName] is shown in native script so users can always identify their language.
 * Persisted by ordinal — append new entries at the end, never reorder.
 */
enum class AppLocale(val tag: String, val displayName: String) {
    SYSTEM("", "System Default"),
    ENGLISH("en", "English"),
    GERMAN("de", "Deutsch"),
    ARABIC("ar", "العربية"),
    SPANISH("es", "Español"),
    PORTUGUESE_BR("pt-BR", "Português (Brasil)"),
    PORTUGUESE("pt", "Português"),
    FRENCH("fr", "Français"),
    PERSIAN("fa", "فارسی"),
    RUSSIAN("ru", "Русский"),
    TAMIL("ta", "தமிழ்"),
    INDONESIAN("id", "Bahasa Indonesia"),
    POLISH("pl", "Polski"),
    CHINESE_TRADITIONAL("zh-TW", "繁體中文")
}
