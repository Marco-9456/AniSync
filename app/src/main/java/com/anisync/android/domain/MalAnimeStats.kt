package com.anisync.android.domain

/** Public MyAnimeList community figures returned by Jikan. */
data class MalAnimeStats(
    val members: Int?,
    val popularityRank: Int?
)

/** Public MAL community status counts for one anime or manga, returned by Jikan. */
data class MalMediaStatusDistribution(
    val current: Int,
    val completed: Int,
    val paused: Int,
    val dropped: Int,
    val planning: Int
) {
    val totalEntries: Int
        get() = current + completed + paused + dropped + planning
}
