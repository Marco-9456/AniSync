package com.anisync.android.presentation.discover

import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.DiscoverSection.AIRING_TODAY
import com.anisync.android.domain.DiscoverSection.NEWLY_ADDED
import com.anisync.android.domain.DiscoverSection.NOT_YET_RELEASED
import com.anisync.android.domain.DiscoverSection.POPULAR
import com.anisync.android.domain.DiscoverSection.RELEASING_NOW
import com.anisync.android.domain.DiscoverSection.REVIEWS
import com.anisync.android.domain.DiscoverSection.TRENDING
import com.anisync.android.type.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class DiscoverRailMemoryTest {

    private var now = 1_000_000L
    private val memory = DiscoverRailMemory(lifetime = 30.minutes, wallClock = { now })

    private val animeOrder = DiscoverSection.defaultOrder(MediaType.ANIME)
    private val mangaOrder = DiscoverSection.defaultOrder(MediaType.MANGA)

    private fun load(type: MediaType, section: DiscoverSection, succeeded: Boolean = true) {
        assertTrue(memory.begin(type, section))
        memory.end(type, section, succeeded)
    }

    @Test
    fun `opening a tab asks for its first three rails and no more`() {
        assertEquals(
            listOf(TRENDING, AIRING_TODAY, POPULAR),
            memory.dueOnOpen(MediaType.ANIME, animeOrder)
        )
        assertEquals(
            listOf(TRENDING, RELEASING_NOW, POPULAR),
            memory.dueOnOpen(MediaType.MANGA, mangaOrder)
        )
    }

    @Test
    fun `a rail the viewer hid is not among the first three`() {
        val order = animeOrder - TRENDING - POPULAR

        assertEquals(
            listOf(AIRING_TODAY, NOT_YET_RELEASED, NEWLY_ADDED),
            memory.dueOnOpen(MediaType.ANIME, order)
        )
    }

    @Test
    fun `a tab with fewer rails than three asks for what it has`() {
        assertEquals(listOf(REVIEWS), memory.dueOnOpen(MediaType.ANIME, listOf(REVIEWS)))
        assertEquals(emptyList<DiscoverSection>(), memory.dueOnOpen(MediaType.ANIME, emptyList()))
    }

    @Test
    fun `a rail the tab cannot show is never asked for`() {
        assertEquals(listOf(TRENDING), memory.dueOnOpen(MediaType.ANIME, listOf(RELEASING_NOW, TRENDING)))
        assertEquals(emptyList<DiscoverSection>(), memory.dueWhenSeen(MediaType.MANGA, listOf(AIRING_TODAY)))
    }

    @Test
    fun `switching back inside the lifetime asks for nothing`() {
        animeOrder.take(3).forEach { load(MediaType.ANIME, it) }
        mangaOrder.take(3).forEach { load(MediaType.MANGA, it) }

        now += 29.minutes.inWholeMilliseconds

        assertEquals(emptyList<DiscoverSection>(), memory.dueOnOpen(MediaType.ANIME, animeOrder))
        assertEquals(emptyList<DiscoverSection>(), memory.dueOnOpen(MediaType.MANGA, mangaOrder))
    }

    @Test
    fun `switching back after the lifetime asks for the first three again`() {
        animeOrder.take(3).forEach { load(MediaType.ANIME, it) }

        now += 30.minutes.inWholeMilliseconds

        assertEquals(listOf(TRENDING, AIRING_TODAY, POPULAR), memory.dueOnOpen(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `a clock set back reads the answer as old`() {
        load(MediaType.ANIME, TRENDING)

        now -= 5.minutes.inWholeMilliseconds

        assertEquals(listOf(TRENDING), memory.dueOnOpen(MediaType.ANIME, animeOrder).take(1))
    }

    @Test
    fun `each tab remembers its own rails`() {
        load(MediaType.ANIME, TRENDING)

        assertEquals(TRENDING, memory.dueOnOpen(MediaType.MANGA, mangaOrder).first())
        assertFalse(TRENDING in memory.dueOnOpen(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `a rail already being asked for is not asked for twice`() {
        assertTrue(memory.begin(MediaType.ANIME, TRENDING))

        assertFalse(memory.begin(MediaType.ANIME, TRENDING))
        assertFalse(TRENDING in memory.dueOnOpen(MediaType.ANIME, animeOrder))
        assertEquals(emptyList<DiscoverSection>(), memory.dueWhenSeen(MediaType.ANIME, listOf(TRENDING)))
    }

    @Test
    fun `a rail below the fold is asked for when it is seen`() {
        animeOrder.take(3).forEach { load(MediaType.ANIME, it) }

        assertEquals(
            listOf(NOT_YET_RELEASED, NEWLY_ADDED),
            memory.dueWhenSeen(MediaType.ANIME, listOf(POPULAR, NOT_YET_RELEASED, NEWLY_ADDED))
        )
    }

    @Test
    fun `a rail that failed waits for its Retry button when it is only seen`() {
        load(MediaType.ANIME, TRENDING, succeeded = false)

        now += 5.minutes.inWholeMilliseconds

        assertEquals(emptyList<DiscoverSection>(), memory.dueWhenSeen(MediaType.ANIME, listOf(TRENDING)))
    }

    @Test
    fun `a rail that failed is asked again when the tab is opened a minute later`() {
        load(MediaType.ANIME, TRENDING, succeeded = false)

        now += 30_000
        assertFalse(TRENDING in memory.dueOnOpen(MediaType.ANIME, animeOrder))

        now += 30_000
        assertTrue(TRENDING in memory.dueOnOpen(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `a stale rail that failed to refresh is not retried every time it scrolls into view`() {
        load(MediaType.ANIME, POPULAR)
        now += 31.minutes.inWholeMilliseconds
        assertEquals(listOf(POPULAR), memory.dueWhenSeen(MediaType.ANIME, listOf(POPULAR)))

        load(MediaType.ANIME, POPULAR, succeeded = false)

        now += 10_000
        assertEquals(emptyList<DiscoverSection>(), memory.dueWhenSeen(MediaType.ANIME, listOf(POPULAR)))
        now += 50_000
        assertEquals(listOf(POPULAR), memory.dueWhenSeen(MediaType.ANIME, listOf(POPULAR)))
    }

    @Test
    fun `a pull refreshes the rails that were asked for and the first three`() {
        load(MediaType.ANIME, TRENDING)
        load(MediaType.ANIME, REVIEWS)
        now += 10_000

        assertEquals(
            listOf(TRENDING, AIRING_TODAY, POPULAR, REVIEWS),
            memory.dueOnPull(MediaType.ANIME, animeOrder)
        )
    }

    @Test
    fun `a pull right after the rails came back asks for none`() {
        load(MediaType.ANIME, TRENDING)
        load(MediaType.ANIME, AIRING_TODAY)
        load(MediaType.ANIME, POPULAR)

        now += 9_999
        assertEquals(emptyList<DiscoverSection>(), memory.dueOnPull(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `a pull asks again once the cooldown has passed`() {
        load(MediaType.ANIME, TRENDING)

        now += 10_000
        assertTrue(TRENDING in memory.dueOnPull(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `a pull inside the cooldown still asks for a rail that failed or never came`() {
        load(MediaType.ANIME, TRENDING)
        load(MediaType.ANIME, AIRING_TODAY, succeeded = false)

        now += 5_000
        assertEquals(listOf(AIRING_TODAY, POPULAR), memory.dueOnPull(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `a pull skips only the rails that just came back`() {
        load(MediaType.ANIME, TRENDING)
        load(MediaType.ANIME, AIRING_TODAY)
        load(MediaType.ANIME, POPULAR)
        now += 8_000
        load(MediaType.ANIME, REVIEWS)

        now += 5_000
        assertEquals(
            listOf(TRENDING, AIRING_TODAY, POPULAR),
            memory.dueOnPull(MediaType.ANIME, animeOrder)
        )
    }

    @Test
    fun `a pull leaves a rail nobody asked for alone`() {
        load(MediaType.ANIME, TRENDING)

        assertFalse(NEWLY_ADDED in memory.dueOnPull(MediaType.ANIME, animeOrder))
    }

    @Test
    fun `the rails on screen and the one below are asked for`() {
        val order = animeOrder

        assertEquals(
            listOf(TRENDING, AIRING_TODAY),
            railsNearViewport(order, "trending_header", "trending_rank_rail")
        )
        assertEquals(
            listOf(AIRING_TODAY, POPULAR, NOT_YET_RELEASED),
            railsNearViewport(order, "airing_today_header", "popular_rail")
        )
    }

    @Test
    fun `the last rail has nothing below it`() {
        assertEquals(listOf(REVIEWS), railsNearViewport(animeOrder, "reviews_header", "reviews_rail"))
    }

    @Test
    fun `a list showing the shimmer or an empty state is not on any rail`() {
        assertEquals(emptyList<DiscoverSection>(), railsNearViewport(animeOrder, "shimmer", "shimmer"))
        assertEquals(emptyList<DiscoverSection>(), railsNearViewport(animeOrder, null, null))
    }

    @Test
    fun `a hidden rail is not found by its key`() {
        val order = animeOrder - AIRING_TODAY

        assertEquals(
            listOf(TRENDING, POPULAR),
            railsNearViewport(order, "trending_rank_rail", "trending_rank_rail")
        )
        assertEquals(emptyList<DiscoverSection>(), railsNearViewport(order, "airing_today_header", "airing_today_timeline"))
    }

    @Test
    fun `every item key of a rail belongs to it`() {
        val keys = listOf(
            "trending_header", "trending_skeleton", "trending_error", "trending_spotlight", "trending_rank_rail",
            "airing_today_timeline", "releasing_now_rail", "popular_rail", "not_yet_released_rail",
            "newly_added_rail", "reviews_rail"
        )
        val owners = keys.map { key ->
            DiscoverSection.entries.single { railsNearViewport(listOf(it), key, key).isNotEmpty() }
        }

        assertEquals(
            listOf(
                TRENDING, TRENDING, TRENDING, TRENDING, TRENDING,
                AIRING_TODAY, RELEASING_NOW, POPULAR, NOT_YET_RELEASED, NEWLY_ADDED, REVIEWS
            ),
            owners
        )
    }
}
