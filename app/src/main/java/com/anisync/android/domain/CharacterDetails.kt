package com.anisync.android.domain

import androidx.compose.runtime.Immutable
import com.anisync.android.type.MediaType
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class CharacterDetails(
    val id: Int,
    val name: String,
    val nativeName: String?,
    val nameUserPreferred: String,
    val alternativeNames: List<String> = emptyList(),
    val spoilerNames: List<String> = emptyList(),
    val imageUrl: String?,
    val description: String?,
    val gender: String?,
    val age: String?,
    val bloodType: String?,
    val height: PersonHeight? = null,
    val dateOfBirth: String?,
    val favourites: Int?,
    val isFavourite: Boolean = false,
    val media: List<CharacterMedia>,
    val hasNextPage: Boolean = false,
    /** Total appearances AniList holds, not just the page loaded. */
    val mediaTotal: Int? = null
)

@Immutable
@Serializable
data class CharacterMedia(
    val id: Int,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val titleNative: String?,
    val titleUserPreferred: String,
    val coverUrl: String?,
    val cover: CoverImage? = null,
    val bannerUrl: String?,
    val type: MediaType?,
    val characterRole: String?,
    val startYear: Int?,
    val popularity: Int?,
    val averageScore: Int?,
    val favourites: Int?,
    val isOnList: Boolean,
    val voiceActors: List<VoiceActor>,
    /** The title page header's fields, so a tap opens on it. */
    val header: CardHeader? = null
)

@Immutable
@Serializable
data class VoiceActor(
    val id: Int,
    val nameFull: String,
    val nameNative: String?,
    val nameUserPreferred: String,
    val imageUrl: String?,
    val language: String?,
    /** What this dub calls the character, when it differs. */
    val characterName: String? = null,
    /** Which of a language's dubs this is, when there are several. */
    val dubGroup: String? = null
) {
    /** The cast's language choice this role belongs to: "English", or "English (Netflix)" for a dub group. */
    val languageKey: String?
        get() = language?.takeIf { it.isNotBlank() }?.let { lang ->
            dubGroup?.takeIf { it.isNotBlank() }?.let { "$lang ($it)" } ?: lang
        }
}