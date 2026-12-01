package com.anisync.android.presentation.details

import com.anisync.android.domain.CharacterInfo
import com.anisync.android.domain.VoiceActor
import org.junit.Assert.assertEquals
import org.junit.Test

class CastLanguagesTest {

    private fun actor(id: Int, language: String, dubGroup: String? = null, characterName: String? = null) =
        VoiceActor(
            id = id,
            nameFull = "VA $id",
            nameNative = null,
            nameUserPreferred = "VA $id",
            imageUrl = null,
            language = language,
            characterName = characterName,
            dubGroup = dubGroup
        )

    private val luffy = CharacterInfo(
        id = 40,
        nameFull = "Monkey D. Luffy",
        nameNative = null,
        nameUserPreferred = "Monkey D. Luffy",
        imageUrl = null,
        role = "MAIN",
        voiceActors = listOf(
            actor(1, "Japanese"),
            actor(2, "English", dubGroup = "Netflix"),
            actor(3, "German", characterName = "Ruffy")
        )
    )

    @Test
    fun `a dub group is a language of its own`() {
        assertEquals(listOf("Japanese", "English (Netflix)", "German"), availableVoiceActorLanguages(listOf(luffy)))
        assertEquals(2, luffy.voiceActorFor("English (Netflix)")?.id)
    }

    @Test
    fun `a dub names the character its own way`() {
        assertEquals("Ruffy", luffy.nameFor(luffy.voiceActorFor("German")))
        assertEquals("Monkey D. Luffy", luffy.nameFor(luffy.voiceActorFor("Japanese")))
    }
}
