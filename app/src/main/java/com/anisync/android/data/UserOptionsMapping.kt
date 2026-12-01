package com.anisync.android.data

import com.anisync.android.domain.AdultMode
import com.anisync.android.domain.AniListStaffNameLanguage
import com.anisync.android.domain.AniListTitleLanguage
import com.anisync.android.domain.UserActivity

/**
 * Pure mapping/resolution helpers shared by the search repository, the options repository, and the
 * AniList options screen. Kept free of Android/Apollo types so they can be unit-tested directly.
 */

/**
 * Resolves the `isAdult` search filter. Returns `null` to leave the filter off (show everything),
 * `false` to hide 18+, or `true` to show only 18+. The per-search [mode] wins; when it is
 * [AdultMode.ANY] the global [showAdultContent] preference acts as a floor that hides adult media,
 * and so does the account's choice to leave 18+ out of this kind of search ([includeByDefault]).
 */
fun resolveAdultIsAdult(
    mode: AdultMode,
    showAdultContent: Boolean,
    includeByDefault: Boolean = true,
): Boolean? = when (mode) {
    AdultMode.ANY -> if (showAdultContent && includeByDefault) null else false
    AdultMode.HIDE -> false
    AdultMode.ONLY -> true
}

/** Collapses AniList's 6-value title language onto the app's 3-value enum (stylised → base). */
fun AniListTitleLanguage.toLocalTitleLanguage(): TitleLanguage = when (this) {
    AniListTitleLanguage.ENGLISH, AniListTitleLanguage.ENGLISH_STYLISED -> TitleLanguage.ENGLISH
    AniListTitleLanguage.NATIVE, AniListTitleLanguage.NATIVE_STYLISED -> TitleLanguage.NATIVE
    else -> TitleLanguage.ROMAJI
}

fun TitleLanguage.toAniListTitleLanguage(): AniListTitleLanguage = when (this) {
    TitleLanguage.ROMAJI -> AniListTitleLanguage.ROMAJI
    TitleLanguage.ENGLISH -> AniListTitleLanguage.ENGLISH
    TitleLanguage.NATIVE -> AniListTitleLanguage.NATIVE
}

/** Maps the AniList staff-name language option onto the local enum (1:1). */
fun AniListStaffNameLanguage.toLocalStaffNameLanguage(): StaffNameLanguage = when (this) {
    AniListStaffNameLanguage.ROMAJI_WESTERN -> StaffNameLanguage.ROMAJI_WESTERN
    AniListStaffNameLanguage.ROMAJI -> StaffNameLanguage.ROMAJI
    AniListStaffNameLanguage.NATIVE -> StaffNameLanguage.NATIVE
}

/**
 * Drops other people's activity for 18+ media unless the account shows adult content and their 18+
 * activity, matching the AniList website. The viewer's own activity always passes, and so do text
 * and message activities, which carry no media (so [UserActivity.mediaIsAdult] is false).
 */
fun List<UserActivity>.filterAdultActivities(
    showAdultContent: Boolean,
    showOthersAdultActivity: Boolean = true,
    viewerId: Int? = null,
): List<UserActivity> =
    if (showAdultContent && showOthersAdultActivity) this
    else filterNot { it.mediaIsAdult && (viewerId == null || it.userId != viewerId) }
