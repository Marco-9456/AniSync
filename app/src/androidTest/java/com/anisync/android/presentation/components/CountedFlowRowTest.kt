package com.anisync.android.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * The "+N" count is worked out while measuring. Sizes are given in pixels so the arithmetic holds
 * at any density.
 */
class CountedFlowRowTest {

    @get:Rule
    val rule = createComposeRule()

    private val composed = sortedSetOf<Int>()
    private val placed = sortedSetOf<Int>()
    private var shownHidden: Int? = null

    private fun setRow(
        itemCount: Int,
        rowPx: Int,
        itemPx: Int,
        maxLines: Int,
        withIndicator: Boolean = true,
    ) {
        rule.setContent {
            val density = LocalDensity.current
            val itemDp = with(density) { itemPx.toDp() }
            Box(Modifier.width(with(density) { rowPx.toDp() })) {
                CountedFlowRow(
                    itemCount = itemCount,
                    maxLines = maxLines,
                    overflowIndicator = if (withIndicator) {
                        { hidden -> Cell(itemDp) { shownHidden = hidden } }
                    } else {
                        null
                    },
                ) { index ->
                    SideEffect { composed += index }
                    Cell(itemDp) { placed += index }
                }
            }
        }
        rule.waitForIdle()
    }

    @Composable
    private fun Cell(size: Dp, onPlaced: () -> Unit) {
        Box(Modifier.size(size).onGloballyPositioned { onPlaced() })
    }

    @Test
    fun theIndicatorTakesTheLastItemsPlaceAndCountsTheRest() {
        setRow(itemCount = 10, rowPx = 100, itemPx = 20, maxLines = 1)

        assertEquals((0..3).toSortedSet(), placed)
        assertEquals(6, shownHidden)
    }

    @Test
    fun itemsPastTheLastLineAreNeverComposed() {
        setRow(itemCount = 10, rowPx = 100, itemPx = 20, maxLines = 1)

        // The sixth is composed to learn that it opens a second line, the rest never are.
        assertEquals((0..5).toSortedSet(), composed)
    }

    @Test
    fun theCountHoldsOverSeveralLines() {
        setRow(itemCount = 10, rowPx = 100, itemPx = 30, maxLines = 2)

        assertEquals((0..4).toSortedSet(), placed)
        assertEquals(5, shownHidden)
    }

    @Test
    fun withoutAnIndicatorTheRestIsClipped() {
        setRow(itemCount = 10, rowPx = 100, itemPx = 20, maxLines = 1, withIndicator = false)

        assertEquals((0..4).toSortedSet(), placed)
    }

    @Test
    fun aRowThatFitsShowsNoIndicator() {
        setRow(itemCount = 3, rowPx = 100, itemPx = 20, maxLines = 1)

        assertEquals((0..2).toSortedSet(), placed)
        assertNull(shownHidden)
    }
}
