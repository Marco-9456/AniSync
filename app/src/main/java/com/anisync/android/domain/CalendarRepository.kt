package com.anisync.android.domain

/**
 * Repository for the airing calendar. Fetches the anime episodes airing within a
 * time window (typically one week) from the AniList airing schedule.
 *
 * A window asked for again inside its lifetime is answered from memory. A pull to refresh passes
 * `refresh = true` to skip that.
 */
interface CalendarRepository {
    /**
     * Get every episode airing in the half-open window
     * `[weekStartEpochSec, weekEndEpochSec)`.
     *
     * @param weekStartEpochSec inclusive lower bound, Unix seconds (UTC)
     * @param weekEndEpochSec   exclusive upper bound, Unix seconds (UTC)
     * @return episodes sorted by airing time, or an error
     */
    suspend fun getWeekSchedule(
        weekStartEpochSec: Long,
        weekEndEpochSec: Long,
        refresh: Boolean = false
    ): Result<List<AiringEpisode>>

    /**
     * The same window for the anime on the viewer's list only, from one query on their ids. A list
     * airs a few dozen episodes a week, one page where the whole schedule is several.
     */
    suspend fun getViewerSchedule(
        weekStartEpochSec: Long,
        weekEndEpochSec: Long,
        refresh: Boolean = false
    ): Result<List<AiringEpisode>>

    /** Whether the viewer has any anime on their list, which decides if the calendar opens on it. */
    suspend fun hasListedAnime(): Boolean
}
