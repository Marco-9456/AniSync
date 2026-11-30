package com.anisync.android.presentation.navigation

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CornerBlendTest {

    private val density = Density(2f)
    private val ltr = LayoutDirection.Ltr
    private val rtl = LayoutDirection.Rtl

    @Test
    fun `a rounded shape gives its radii in pixels`() {
        val radii = RoundedCornerShape(18.dp).cornerRadii(Size(200f, 300f), ltr, density)!!

        assertEquals(listOf(36f, 36f, 36f, 36f), radii.toList())
    }

    @Test
    fun `right to left swaps the start and end corners`() {
        val shape = RoundedCornerShape(topStart = 1.dp, topEnd = 2.dp, bottomEnd = 3.dp, bottomStart = 4.dp)

        assertEquals(listOf(2f, 4f, 6f, 8f), shape.cornerRadii(Size(200f, 300f), ltr, density)!!.toList())
        assertEquals(listOf(4f, 2f, 8f, 6f), shape.cornerRadii(Size(200f, 300f), rtl, density)!!.toList())
    }

    @Test
    fun `a circle is a rounded rectangle with half the shorter side as its radius`() {
        val radii = CircleShape.cornerRadii(Size(100f, 150f), ltr, density)!!

        assertEquals(listOf(50f, 50f, 50f, 50f), radii.toList())
    }

    @Test
    fun `a page is square`() {
        assertEquals(listOf(0f, 0f, 0f, 0f), RectangleShape.cornerRadii(Size(400f, 800f), ltr, density)!!.toList())
    }

    @Test
    fun `a shape that is not a rounded rectangle keeps its own outline`() {
        assertNull(CutCornerShape(8.dp).cornerRadii(Size(100f, 100f), ltr, density))
    }

    @Test
    fun `corners blend by the fraction`() {
        val from = CornerRadii(36f, 36f, 36f, 36f)

        val blended = blendCorners(Size(300f, 600f), from, CornerRadii.Zero, 0.25f)

        assertEquals(RoundRect(Rect(0f, 0f, 300f, 600f), CornerRadius(27f)), blended)
    }

    @Test
    fun `a blended corner never passes half the shorter side`() {
        val circle = CornerRadii(50f, 50f, 50f, 50f)

        val blended = blendCorners(Size(40f, 60f), circle, circle, 0.5f)

        assertEquals(RoundRect(Rect(0f, 0f, 40f, 60f), CornerRadius(20f)), blended)
    }

    @Test
    fun `the side that changes most measures how far a move has gone`() {
        // Wider by 100 but taller by 300: the height measures it.
        assertEquals(0.5f, sizeFraction(Size(150f, 300f), Size(100f, 150f), Size(200f, 450f)))
        // A row that already spans the page only grows taller.
        assertEquals(0.25f, sizeFraction(Size(400f, 300f), Size(400f, 100f), Size(400f, 900f)))
    }

    @Test
    fun `a fraction stays between the two ends`() {
        assertEquals(1f, sizeFraction(Size(220f, 500f), Size(100f, 150f), Size(200f, 450f)))
        assertEquals(0f, sizeFraction(Size(90f, 120f), Size(100f, 150f), Size(200f, 450f)))
    }

    @Test
    fun `there is no fraction before both ends are laid out or when they are the same size`() {
        assertNull(sizeFraction(Size(150f, 300f), Size.Zero, Size(200f, 450f)))
        assertNull(sizeFraction(Size(150f, 300f), Size(100f, 150f), Size.Zero))
        assertNull(sizeFraction(Size(100f, 150f), Size(100f, 150f), Size(100f, 150f)))
    }

    @Test
    fun `a morph blends the card's corners into the page's as it opens`() {
        val track = MorphTrack().apply {
            cardSize = IntSize(200, 300)
            pageSize = IntSize(800, 1600)
            cardShape = RoundedCornerShape(18.dp)
        }
        val size = Size(500f, 950f)

        track.openness.floatValue = 0f
        assertEquals(RoundRect(Rect(0f, 0f, 500f, 950f), CornerRadius(36f)), track.roundRect(size, ltr, density))

        track.openness.floatValue = 0.5f
        assertEquals(RoundRect(Rect(0f, 0f, 500f, 950f), CornerRadius(18f)), track.roundRect(size, ltr, density))

        track.openness.floatValue = 1f
        assertEquals(RoundRect(Rect(0f, 0f, 500f, 950f), CornerRadius.Zero), track.roundRect(size, ltr, density))
    }

    @Test
    fun `a morph keeps the page's own shape until the card is known`() {
        val track = MorphTrack().apply {
            cardSize = IntSize(200, 300)
            pageSize = IntSize(800, 1600)
        }

        assertNull(track.roundRect(Size(500f, 950f), ltr, density))
    }

    @Test
    fun `a morph follows its container's size`() {
        val track = MorphTrack().apply {
            cardSize = IntSize(200, 300)
            pageSize = IntSize(800, 1600)
        }

        track.follow(Rect(0f, 0f, 500f, 950f))

        assertEquals(0.5f, track.openness.floatValue)
    }

    private fun CornerRadii.toList() = listOf(topLeft, topRight, bottomRight, bottomLeft)
}
