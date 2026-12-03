package com.anisync.android.presentation.discover

import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.DiscoverSection.AIRING_TODAY
import com.anisync.android.domain.DiscoverSection.NEWLY_ADDED
import com.anisync.android.domain.DiscoverSection.POPULAR
import com.anisync.android.domain.DiscoverSection.TRENDING
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Result
import com.anisync.android.type.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverUiStateTest {

    private val order = DiscoverSection.defaultOrder(MediaType.ANIME)

    private fun state(feeds: DiscoverFeeds, sections: List<DiscoverSection> = order) =
        DiscoverUiState(feeds = feeds, sectionOrder = sections)

    private fun entry(id: Int) = LibraryEntry(
        id = id, mediaId = id, titleRomaji = null, titleEnglish = null, titleNative = null,
        titleUserPreferred = "Title $id", coverUrl = null, progress = 0, totalEpisodes = null,
        totalChapters = null, totalVolumes = null, type = MediaType.ANIME, status = LibraryStatus.UNKNOWN
    )

    private fun <T> loaded(items: List<T>) = SectionFeed(items = items, isLoading = false, requested = true)

    private fun <T> failed() = SectionFeed<T>(isLoading = false, error = "offline", requested = true)

    @Test
    fun `before any rail finishes the screen shows its shimmer`() {
        val asking = DiscoverFeeds().markLoading(TRENDING).markLoading(AIRING_TODAY).markLoading(POPULAR)

        assertTrue(state(asking).isInitialLoad)
        assertFalse(state(asking).hasNothingToShow)
    }

    @Test
    fun `one finished rail is enough to draw the list`() {
        val feeds = DiscoverFeeds(trending = loaded(emptyList<LibraryEntry>()))

        assertFalse(state(feeds).isInitialLoad)
    }

    @Test
    fun `a tab coming back after its lifetime refreshes behind the rails it still has`() {
        val feeds = DiscoverFeeds(
            trending = SectionFeed(items = listOf(entry(1)), isLoading = true, requested = true)
        )

        assertFalse(state(feeds).isInitialLoad)
    }

    @Test
    fun `every rail asked for failing leaves nothing to show even with rails nobody asked for`() {
        val feeds = DiscoverFeeds(
            trending = failed(),
            airingToday = failed(),
            popular = failed()
        )

        assertTrue(state(feeds).hasNothingToShow)
        assertFalse(state(feeds).isInitialLoad)
    }

    @Test
    fun `a rail still on its way keeps the screen from calling it empty`() {
        val feeds = DiscoverFeeds(trending = failed()).markLoading(AIRING_TODAY)

        assertFalse(state(feeds).hasNothingToShow)
    }

    @Test
    fun `one rail with content means there is something to show`() {
        val feeds = DiscoverFeeds(trending = failed(), popular = loaded(listOf(entry(1))))

        assertFalse(state(feeds).hasNothingToShow)
        assertFalse(state(feeds).isInitialLoad)
    }

    @Test
    fun `rails that finished empty leave nothing to show`() {
        val feeds = DiscoverFeeds(trending = failed(), popular = loaded(emptyList<LibraryEntry>()))

        assertTrue(state(feeds).hasNothingToShow)
    }

    @Test
    fun `every rail hidden is neither loading nor a failure`() {
        val hidden = state(DiscoverFeeds(), sections = emptyList())

        assertFalse(hidden.isInitialLoad)
        assertFalse(hidden.hasNothingToShow)
    }

    @Test
    fun `a rail never asked for is not counted as asked`() {
        val untouched = SectionFeed<String>()

        assertFalse(untouched.requested)
        assertTrue(untouched.isLoading)
        assertTrue(DiscoverFeeds().markLoading(NEWLY_ADDED).newlyAdded.requested)
    }

    @Test
    fun `a failed refresh the viewer did not ask for keeps what the rail shows`() {
        val showing = loaded(listOf("a", "b"))

        val after = showing.settled(Result.Error("offline"), keepOnError = true)

        assertEquals(listOf("a", "b"), after.items)
        assertNull(after.error)
        assertFalse(after.isLoading)
    }

    @Test
    fun `a failed pull or retry replaces the rail with its error`() {
        val showing = loaded(listOf("a", "b"))

        val after = showing.settled(Result.Error("offline"), keepOnError = false)

        assertTrue(after.items.isEmpty())
        assertEquals("offline", after.error)
    }

    @Test
    fun `a failed first ask shows the error even when asked quietly`() {
        val after = SectionFeed<String>().settled(Result.Error("offline"), keepOnError = true)

        assertEquals("offline", after.error)
        assertTrue(after.requested)
    }

    @Test
    fun `a successful ask replaces the items`() {
        val after = loaded(listOf("a")).settled(Result.Success(listOf("b", "c")), keepOnError = true)

        assertEquals(listOf("b", "c"), after.items)
        assertNull(after.error)
    }
}
