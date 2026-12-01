package com.anisync.android.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Widths are in pixels. Unless a test says otherwise a label is 40 wide at 10sp and grows 4 pixels
 * an sp, to 56 at 14sp. Padding is 32 (16 a side), compact padding 16, an icon and its gap 32.
 */
class SegmentFitTest {

    private val linear = { _: Int, size: Float -> 40f + 4f * (size - 10f) }

    private fun fit(
        space: Float,
        icons: List<Boolean> = listOf(true),
        badges: List<Boolean> = icons.map { false },
        padding: Float = 32f,
        compactPadding: Float = 16f,
        widthAt: (Int, Float) -> Float = linear,
    ) = fitSegments(
        hasIcon = icons,
        hasBadge = badges,
        widthAt = widthAt,
        space = space,
        padding = padding,
        compactPadding = compactPadding,
        iconSpace = 32f,
        badgeSpace = 14f,
        maxSize = 14f,
        comfortSize = 12f,
        floorSize = 10f,
        step = 0.25f,
    )

    @Test
    fun labelsThatFitKeepEverythingAsDesigned() {
        assertEquals(SegmentFit(icons = true, compact = false, fontSize = 14f), fit(space = 120f))
    }

    @Test
    fun aLittleShortShrinksTheLabelsFirst() {
        assertEquals(SegmentFit(icons = true, compact = false, fontSize = 13f), fit(space = 116f))
    }

    @Test
    fun theSizeSnapsDownToAStep() {
        assertEquals(SegmentFit(icons = true, compact = false, fontSize = 12.5f), fit(space = 114.5f))
    }

    @Test
    fun belowTwelveTheIconsStayAndThePaddingNarrows() {
        assertEquals(SegmentFit(icons = true, compact = true, fontSize = 14f), fit(space = 108f))
    }

    @Test
    fun theIconsGoBeforeTheLabelsShrinkPastTwelve() {
        assertEquals(SegmentFit(icons = false, compact = false, fontSize = 14f), fit(space = 90f))
    }

    @Test
    fun withoutIconsThePaddingNarrowsBeforeTheLabelsShrinkPastTwelve() {
        assertEquals(SegmentFit(icons = false, compact = true, fontSize = 14f), fit(space = 78f))
    }

    @Test
    fun theTightestLookShrinksTowardsTheFloor() {
        assertEquals(SegmentFit(icons = false, compact = true, fontSize = 11f), fit(space = 60f))
    }

    @Test
    fun pastTheFloorTheLabelsStayAtTheFloor() {
        assertEquals(SegmentFit(icons = false, compact = true, fontSize = 10f), fit(space = 50f))
    }

    @Test
    fun theLongestLabelDecidesForTheWholeGroup() {
        // The first label is half as wide, so it alone would keep its icon at 13sp.
        val widths = { index: Int, size: Float -> if (index == 0) 20f + 2f * (size - 10f) else linear(index, size) }

        assertEquals(
            SegmentFit(icons = false, compact = false, fontSize = 14f),
            fit(space = 180f, icons = listOf(true, true), widthAt = widths)
        )
    }

    @Test
    fun aGroupWithoutIconsNeverClaimsThem() {
        assertEquals(SegmentFit(icons = false, compact = false, fontSize = 14f), fit(space = 120f, icons = listOf(false)))
    }

    @Test
    fun aCallerAlreadyCompactKeepsItsPadding() {
        assertEquals(
            SegmentFit(icons = false, compact = false, fontSize = 14f),
            fit(space = 92f, padding = 16f, compactPadding = 16f)
        )
    }

    @Test
    fun aBadgeTakesRoomFromItsOwnLabelOnly() {
        assertEquals(
            SegmentFit(icons = true, compact = true, fontSize = 14f),
            fit(space = 240f, icons = listOf(true, true), badges = listOf(false, true))
        )
    }

    @Test
    fun aGuessShortOfTheEdgeWalksUpToIt() {
        // Narrow below 12sp and wide above it, so a straight line between the ends guesses low.
        val widths = { _: Int, size: Float -> if (size <= 12f) 40f + 2f * (size - 10f) else 44f + 6f * (size - 12f) }

        assertEquals(SegmentFit(icons = true, compact = false, fontSize = 12.25f), fit(space = 110f, widthAt = widths))
    }

    @Test
    fun aGuessPastTheEdgeWalksBackToIt() {
        // Wide below 12sp and narrow above it, so a straight line between the ends guesses high.
        val widths = { _: Int, size: Float -> if (size <= 12f) 40f + 6f * (size - 10f) else 52f + 2f * (size - 12f) }

        assertEquals(
            SegmentFit(icons = false, compact = true, fontSize = 11.5f),
            fit(space = 66f, icons = listOf(false), widthAt = widths)
        )
    }

    @Test
    fun belowTwelveTheWidthsFollowTheLabelsWhenThatKeepsThemLarger() {
        // Equal shares fit both labels only at 11sp, widths that follow them fit both at 14sp.
        val widths = { index: Int, size: Float -> if (index == 0) 20f + 2f * (size - 10f) else linear(index, size) }

        assertEquals(
            SegmentFit(icons = false, compact = true, fontSize = 14f, weights = listOf(45f, 73f)),
            fit(space = 120f, icons = listOf(false, false), widthAt = widths)
        )
    }

    @Test
    fun aLabelAnEqualShareWouldCutGetsTheWidthItNeeds() {
        // An equal share leaves the long label 54 pixels, short of the 60 it needs even at 10sp.
        val widths = { index: Int, size: Float -> if (index == 0) 20f + 2f * (size - 10f) else 60f + 6f * (size - 10f) }

        assertEquals(
            SegmentFit(icons = false, compact = true, fontSize = 13.25f, weights = listOf(43.5f, 96.5f)),
            fit(space = 140f, icons = listOf(false, false), widthAt = widths)
        )
    }

    @Test
    fun whenNoWidthsFitTheLabelsStayEqualAtTheFloor() {
        val widths = { index: Int, size: Float -> if (index == 0) 20f + 2f * (size - 10f) else 60f + 6f * (size - 10f) }

        assertEquals(
            SegmentFit(icons = false, compact = true, fontSize = 10f),
            fit(space = 100f, icons = listOf(false, false), widthAt = widths)
        )
    }
}
