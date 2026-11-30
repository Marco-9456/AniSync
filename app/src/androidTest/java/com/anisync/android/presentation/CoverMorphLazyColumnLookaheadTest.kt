package com.anisync.android.presentation

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.anisync.android.presentation.navigation.CoverMorph
import com.anisync.android.presentation.navigation.LocalCoverMorph
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.coverMorphCard
import com.anisync.android.presentation.navigation.coverMorphPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoverMorphLazyColumnLookaheadTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    fun returningFromMatchedMorphWhileEarlierCardsGrowDoesNotCrashOnDeactivatedNode() {
        var tall by mutableStateOf(false)
        var openedItem by mutableStateOf<Int?>(null)
        val listState = LazyListState()
        val itemsList = (0 until 30).toList()

        rule.setContent {
            MaterialTheme {
                val coverMorph = remember { CoverMorph() }
                CompositionLocalProvider(LocalCoverMorph provides coverMorph) {
                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(targetState = openedItem, label = "nav") { detailId ->
                            if (detailId != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            coverMorphPage(
                                                key = "activity_feed_$detailId",
                                                animatedVisibilityScope = this,
                                                shape = RoundedCornerShape(0.dp),
                                            )
                                        )
                                )
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(
                                        items = itemsList,
                                        key = { it },
                                        contentType = { if (it % 2 == 0) "A" else "B" }
                                    ) { item ->
                                        val itemHeight = if (tall && item < 4) 300.dp else 100.dp
                                        val shape = RoundedCornerShape(24.dp)
                                        MorphCardHost(modifier = Modifier.fillMaxWidth()) {
                                            Card(
                                                onClick = {},
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        coverMorphCard(
                                                            key = "activity_feed_$item",
                                                            animatedVisibilityScope = this@AnimatedContent,
                                                            shape = shape,
                                                        )
                                                    ),
                                                shape = shape,
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .animateContentSize()
                                                        .height(itemHeight)
                                                ) {}
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        rule.waitForIdle()
        val targetItem = listState.layoutInfo.visibleItemsInfo.last().index
        rule.runOnUiThread { openedItem = targetItem }
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { openedItem = null }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.runOnUiThread { tall = true }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        repeat(90) { rule.mainClock.advanceTimeByFrame() }
        rule.runOnIdle {}
        invalidateLazyListPlacement(listState)
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
    }

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    fun returningFromUnmatchedRouteWhileEarlierCardsGrowDoesNotCrashOnDeactivatedNode() {
        var tall by mutableStateOf(false)
        var showOtherScreen by mutableStateOf(false)
        val listState = LazyListState()
        val itemsList = (0 until 30).toList()

        rule.setContent {
            MaterialTheme {
                val coverMorph = remember { CoverMorph() }
                CompositionLocalProvider(LocalCoverMorph provides coverMorph) {
                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(targetState = showOtherScreen, label = "nav") { other ->
                            if (other) {
                                Box(modifier = Modifier.fillMaxSize())
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(
                                        items = itemsList,
                                        key = { it },
                                        contentType = { if (it % 2 == 0) "A" else "B" }
                                    ) { item ->
                                        val itemHeight = if (tall && item < 4) 300.dp else 100.dp
                                        val shape = RoundedCornerShape(24.dp)
                                        MorphCardHost(modifier = Modifier.fillMaxWidth()) {
                                            Card(
                                                onClick = {},
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        coverMorphCard(
                                                            key = "activity_feed_$item",
                                                            animatedVisibilityScope = this@AnimatedContent,
                                                            shape = shape,
                                                        )
                                                    ),
                                                shape = shape,
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .animateContentSize()
                                                        .height(itemHeight)
                                                ) {}
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        rule.waitForIdle()
        rule.runOnUiThread { showOtherScreen = true }
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { showOtherScreen = false }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.runOnUiThread { tall = true }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        repeat(90) { rule.mainClock.advanceTimeByFrame() }
        rule.runOnIdle {}
        invalidateLazyListPlacement(listState)
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
    }

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    fun coverMorphCardKeepsInnerContentAtLookaheadSizeDuringMorph() {
        var opened by mutableStateOf(false)
        var cardContentAtRest = IntSize.Zero
        var cardContentDuringMorph = IntSize.Zero
        var pageContentAtRest = IntSize.Zero
        var pageContentDuringMorph = IntSize.Zero

        rule.setContent {
            MaterialTheme {
                val coverMorph = remember { CoverMorph() }
                CompositionLocalProvider(LocalCoverMorph provides coverMorph) {
                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(targetState = opened, label = "morph") { isOpen ->
                            if (isOpen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            coverMorphPage(
                                                key = "morph_test",
                                                animatedVisibilityScope = this,
                                                shape = RoundedCornerShape(0.dp),
                                            )
                                        )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .onSizeChanged {
                                                if (isTransitionActive) {
                                                    pageContentDuringMorph = it
                                                } else {
                                                    pageContentAtRest = it
                                                }
                                            }
                                    )
                                }
                            } else {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Card(
                                        onClick = {},
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                coverMorphCard(
                                                    key = "morph_test",
                                                    animatedVisibilityScope = this@AnimatedContent,
                                                    shape = RoundedCornerShape(24.dp),
                                                )
                                            ),
                                        shape = RoundedCornerShape(24.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                                .onSizeChanged {
                                                    if (isTransitionActive) {
                                                        cardContentDuringMorph = it
                                                    } else {
                                                        cardContentAtRest = it
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        rule.waitForIdle()
        assertTrue("card rest size should be measured", cardContentAtRest.height > 0)

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { opened = true }
        repeat(8) { rule.mainClock.advanceTimeByFrame() }
        // Mid-morph, inner content of both the card and the page stays at its lookahead size
        // rather than remeasuring to the animating container bounds.
        assertEquals(cardContentAtRest, cardContentDuringMorph)
        assertTrue("page should measure at full size mid-morph", pageContentDuringMorph.height > cardContentAtRest.height)

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(pageContentAtRest, pageContentDuringMorph)
    }

    private fun invalidateLazyListPlacement(listState: LazyListState) {
        rule.runOnUiThread {
            val field = LazyListState::class.java.getDeclaredField("placementScopeInvalidator")
            field.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val state = field.get(listState) as androidx.compose.runtime.MutableState<Unit>
            state.value = Unit
        }
    }
}
