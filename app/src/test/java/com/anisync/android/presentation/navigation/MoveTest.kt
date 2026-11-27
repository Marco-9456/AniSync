package com.anisync.android.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveTest {

    @Test
    fun `a morph push grows the new page out of the old page's card`() {
        val move = Move(from = "studio", to = "title", deeper = true, morph = true)

        assertEquals("title", move.morphingPage)
        assertEquals("studio", move.cardPage)
    }

    @Test
    fun `a morph back shrinks the page it leaves into the card of the page it returns to`() {
        val move = Move(from = "title", to = "studio", deeper = false, morph = true)

        assertEquals("title", move.morphingPage)
        assertEquals("studio", move.cardPage)
    }

    @Test
    fun `a slide has no page or card in a morph`() {
        // A title opened from a studio, then the studio's link on it: the title page must not shrink
        // into the new studio page's row for the same title.
        val move = Move(from = "title", to = "studio again", deeper = true, morph = false)

        assertNull(move.morphingPage)
        assertNull(move.cardPage)
    }

    @Test
    fun `a morphed page opening another morph holds the card, not the growing page`() {
        val move = Move(from = "title", to = "character", deeper = true, morph = true)

        assertEquals("character", move.morphingPage)
        assertEquals("title", move.cardPage)
    }
}
