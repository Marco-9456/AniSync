package com.anisync.android.domain

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Represents a forum category on AniList (e.g., Anime, Manga, General).
 */
@Immutable
@Serializable
data class ForumCategory(
    val id: Int,
    val name: String
)
