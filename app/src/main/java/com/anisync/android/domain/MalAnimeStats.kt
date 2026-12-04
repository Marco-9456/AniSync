package com.anisync.android.domain

/** Public MyAnimeList community figures returned by Jikan. */
data class MalAnimeStats(
    val members: Int?,
    val popularityRank: Int?
)
