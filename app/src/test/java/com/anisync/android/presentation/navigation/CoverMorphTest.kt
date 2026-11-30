package com.anisync.android.presentation.navigation

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CoverMorphTest {

    private val morph = CoverMorph()

    @Test
    fun `a push starts closed and a pop starts open`() {
        morph.start("a", opening = true)
        assertEquals(0f, morph.track("a")!!.openness)
        assertEquals(0f, morph.track("a")!!.handoverAlpha.floatValue)

        morph.start("a", opening = false)
        assertEquals(1f, morph.track("a")!!.openness)
        assertEquals(1f, morph.track("a")!!.handoverAlpha.floatValue)
    }

    @Test
    fun `a turn keeps the openness it tracked`() {
        morph.start("a", opening = true)
        morph.track("a")!!.openness = 0.4f

        morph.start("a", opening = false, turning = true)

        assertEquals(0.4f, morph.track("a")!!.openness)
    }

    @Test
    fun `a track whose page never laid out goes when the next move starts`() {
        morph.start("orphan", opening = true)

        morph.start("next", opening = true)

        assertNull(morph.track("orphan"))
        assertNotNull(morph.track("next"))
    }

    @Test
    fun `a page on screen keeps its track`() {
        morph.start("open page", opening = true)
        morph.track("open page")!!.pageSize = IntSize(1080, 2400)

        morph.start("next", opening = true)

        assertNotNull(morph.track("open page"))
    }

    @Test
    fun `follow updates openness smoothly from card size to page size`() {
        morph.start("a", opening = true)
        val track = morph.track("a")!!
        track.cardSize = IntSize(300, 400)
        track.pageSize = IntSize(1100, 2400)

        track.follow(Size(300f, 400f))
        assertEquals(0f, track.openness, 0.001f)
        assertEquals(0f, track.handoverAlpha.floatValue, 0.001f)

        track.follow(Size(700f, 1400f))
        assertEquals(0.5f, track.openness, 0.001f)
        assertEquals(1f, track.handoverAlpha.floatValue, 0.001f)

        track.follow(Size(1100f, 2400f))
        assertEquals(1f, track.openness, 0.001f)
        assertEquals(1f, track.handoverAlpha.floatValue, 0.001f)
    }

    @Test
    fun `activeHandoverAlpha tracks the latest started morph and clears on release`() {
        assertNull(morph.activeHandoverAlpha())

        morph.start("a", opening = true)
        assertEquals(0f, morph.activeHandoverAlpha()!!, 0.001f)

        morph.start("a", opening = false)
        assertEquals(1f, morph.activeHandoverAlpha()!!, 0.001f)

        morph.release("a")
        assertNull(morph.activeHandoverAlpha())
    }
}
