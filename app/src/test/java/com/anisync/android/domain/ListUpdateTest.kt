package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListUpdateTest {

    @Test
    fun `counted verbs carry their range`() {
        assertEquals(CountedListUpdate(ListUpdateVerb.WATCHED, 5..5), countedListUpdate("watched episode", "5"))
        assertEquals(CountedListUpdate(ListUpdateVerb.REWATCHED, 1..3), countedListUpdate("rewatched episode", "1 - 3"))
        assertEquals(CountedListUpdate(ListUpdateVerb.READ, 30..30), countedListUpdate(" Read chapter ", "30"))
        assertEquals(CountedListUpdate(ListUpdateVerb.REREAD, 2..4), countedListUpdate("reread chapter", "2 - 4"))
    }

    @Test
    fun `verbs without a readable count are not counted`() {
        assertNull(countedListUpdate("completed", null))
        assertNull(countedListUpdate("plans to watch", ""))
        assertNull(countedListUpdate("watched episode", "soon"))
    }

    @Test
    fun `AniList wording keeps the verb and raises its first letter`() {
        assertEquals("Completed", aniListWording("completed", null))
        assertEquals("Watched episode soon", aniListWording("watched episode", "soon"))
        assertEquals("", aniListWording(null, " "))
    }
}
