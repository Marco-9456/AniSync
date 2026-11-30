package com.anisync.android.presentation.navigation

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverClipTest {

    private val radius = CornerRadius(18f)

    // A 100 x 150 cover with 18px corners, placed at (10, 20).
    private val cover = Outline.Rounded(RoundRect(0f, 0f, 100f, 150f, radius))
    private val offset = Offset(10f, 20f)

    @Test
    fun `a cover inside the area keeps its shape`() {
        val cut = cover.cutTo(Rect(0f, 0f, 500f, 500f), offset)

        assertEquals(RoundRect(10f, 20f, 110f, 170f, radius), cut)
    }

    @Test
    fun `a cut below the top corners squares them and keeps the bottom ones`() {
        val cut = cover.cutTo(Rect(0f, 60f, 500f, 500f), offset)

        assertEquals(
            RoundRect(
                left = 10f,
                top = 60f,
                right = 110f,
                bottom = 170f,
                bottomRightCornerRadius = radius,
                bottomLeftCornerRadius = radius,
            ),
            cut
        )
    }

    @Test
    fun `a cut from the side squares only the corners on that side`() {
        val cut = cover.cutTo(Rect(50f, 0f, 500f, 500f), offset)

        assertEquals(
            RoundRect(
                left = 50f,
                top = 20f,
                right = 110f,
                bottom = 170f,
                topRightCornerRadius = radius,
                bottomRightCornerRadius = radius,
            ),
            cut
        )
    }

    @Test
    fun `a cut through a corner's curve needs a path`() {
        assertNull(cover.cutTo(Rect(0f, 30f, 500f, 500f), offset))
        assertNull(cover.cutTo(Rect(0f, 0f, 500f, 160f), offset))
    }

    @Test
    fun `a cut that leaves less than both corners needs a path`() {
        // The top cut sits inside the bottom corners' curve.
        assertNull(cover.cutTo(Rect(0f, 160f, 500f, 500f), offset))
    }

    @Test
    fun `a cover outside the area shows nothing`() {
        assertEquals(RoundRect(Rect.Zero), cover.cutTo(Rect(200f, 0f, 500f, 500f), offset))
    }

    @Test
    fun `a rectangle is cut to a rectangle`() {
        val cut = Outline.Rectangle(Rect(0f, 0f, 100f, 150f)).cutTo(Rect(0f, 25f, 60f, 500f), offset)

        assertEquals(RoundRect(Rect(10f, 25f, 60f, 170f)), cut)
    }

    @Test
    fun `viewport blend interpolates between full overlay and top-bar viewport`() {
        val overlay = Size(1080f, 2400f)
        val area = Rect(0f, 600f, 1080f, 2400f)

        assertEquals(Rect(0f, 0f, 1080f, 2400f), blendViewport(area, overlay, 0f))
        assertEquals(Rect(0f, 300f, 1080f, 2400f), blendViewport(area, overlay, 0.5f))
        assertEquals(area, blendViewport(area, overlay, 1f))
    }
}
