package com.anisync.android.presentation.navigation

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
        assertEquals(0f, morph.track("a")!!.openness.floatValue)

        morph.start("a", opening = false)
        assertEquals(1f, morph.track("a")!!.openness.floatValue)
    }

    @Test
    fun `a turn keeps the openness it tracked`() {
        morph.start("a", opening = true)
        morph.track("a")!!.openness.floatValue = 0.4f

        morph.start("a", opening = false, turning = true)

        assertEquals(0.4f, morph.track("a")!!.openness.floatValue)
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
}
