package com.anisync.android.data

import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class AiringWindowMemoryTest {

    private var now = 5_000_000L
    private val memory = AiringWindowMemory(lifetime = 60.minutes, wallClock = { now })
    private var loads = 0

    private fun key(
        owner: Int = 1,
        mine: Boolean = true,
        adult: Boolean = false,
        start: Long = 0,
        listChanges: Long = 0,
    ) = AiringWindowMemory.Key(owner, mine, adult, startSec = start, endSec = start + 604_800, listChanges = listChanges)

    private fun episode(id: Int) = AiringEpisode(
        id = id, episode = 1, airingAt = 0, mediaId = id, titleRomaji = null, titleEnglish = null,
        titleNative = null, titleUserPreferred = "Show $id", coverImageUrl = null, format = null,
        averageScore = null, isOnList = true, listStatus = null, isAdult = false
    )

    private suspend fun load(key: AiringWindowMemory.Key, refresh: Boolean = false, id: Int = 1) =
        memory.load(key, refresh) {
            loads++
            Result.Success(listOf(episode(id)))
        }

    @Test
    fun `a window asked for twice is fetched once`() = runTest {
        load(key())
        val second = load(key())

        assertEquals(1, loads)
        assertEquals(listOf(1), (second as Result.Success).data.map { it.id })
    }

    @Test
    fun `a title joining or leaving the list asks for the viewer's window again`() = runTest {
        load(key(listChanges = 0))
        load(key(listChanges = 1))
        load(key(listChanges = 1))

        assertEquals(2, loads)
    }

    @Test
    fun `the viewer's list and everything are separate windows`() = runTest {
        load(key(mine = true))
        load(key(mine = false))

        assertEquals(2, loads)
    }

    @Test
    fun `another account and another adult setting do not share a window`() = runTest {
        load(key(owner = 1))
        load(key(owner = 2))
        load(key(adult = true))

        assertEquals(3, loads)
    }

}
