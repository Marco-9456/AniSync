package com.anisync.android.presentation.details

import com.anisync.android.domain.CharacterDetails
import com.anisync.android.domain.CharacterInfo
import com.anisync.android.domain.StaffDetails
import com.anisync.android.domain.StaffInfo
import com.anisync.android.domain.VoiceActor

/** What a tapped character or staff row knew: the names and the picture. */
data class PersonHandoff(
    val name: String,
    val nameUserPreferred: String,
    val nativeName: String?,
    val imageUrl: String?,
)

/**
 * Hands a tapped row's names and picture to the character or staff page it opens, so the page draws
 * them on its first frame while the rest of it loads. Taken once, like [MediaHandoffs].
 */
object PersonHandoffs {
    enum class Kind { CHARACTER, STAFF }

    private const val MAX_ENTRIES = 8

    private val entries = object : LinkedHashMap<Pair<Kind, Int>, PersonHandoff>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Kind, Int>, PersonHandoff>) =
            size > MAX_ENTRIES
    }

    fun offer(kind: Kind, id: Int, handoff: PersonHandoff) {
        synchronized(entries) { entries[kind to id] = handoff }
    }

    fun take(kind: Kind, id: Int): PersonHandoff? = synchronized(entries) { entries.remove(kind to id) }
}

fun CharacterInfo.offerAsHandoff() = PersonHandoffs.offer(
    PersonHandoffs.Kind.CHARACTER,
    id,
    PersonHandoff(nameFull, nameUserPreferred, nameNative, imageUrl)
)

fun StaffInfo.offerAsHandoff() = PersonHandoffs.offer(
    PersonHandoffs.Kind.STAFF,
    id,
    PersonHandoff(nameFull, nameUserPreferred, nameNative, imageUrl)
)

fun VoiceActor.offerAsHandoff() = PersonHandoffs.offer(
    PersonHandoffs.Kind.STAFF,
    id,
    PersonHandoff(nameFull, nameUserPreferred, nameNative, imageUrl)
)

internal fun PersonHandoff.toCharacter(id: Int) = CharacterDetails(
    id = id,
    name = name,
    nativeName = nativeName,
    nameUserPreferred = nameUserPreferred,
    imageUrl = imageUrl,
    description = null,
    gender = null,
    age = null,
    bloodType = null,
    dateOfBirth = null,
    favourites = null,
    media = emptyList()
)

internal fun PersonHandoff.toStaff(id: Int) = StaffDetails(
    id = id,
    name = name,
    nativeName = nativeName,
    nameUserPreferred = nameUserPreferred,
    imageUrl = imageUrl,
    description = null,
    gender = null,
    age = null,
    bloodType = null,
    dateOfBirth = null,
    dateOfDeath = null,
    favourites = null,
    language = null,
    primaryOccupations = emptyList(),
    yearsActive = emptyList(),
    homeTown = null,
    voicedCharacters = emptyList()
)
