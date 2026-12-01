package com.anisync.android.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * An equal-width group against real text layout: a label shows whole at the size its neighbours
 * use, or at the floor ends in an ellipsis, and is never cut into what reads as another word.
 */
class SegmentedTabGroupTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(360.dp)
    private var labels by mutableStateOf(LabelSets.first())

    private fun setGroup(icons: Boolean = true, badged: Set<Int> = emptySet(), padding: PaddingValues? = null) {
        rule.setContent {
            val context = LocalContext.current
            val appSettings = remember(context) { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides appSettings) {
                MaterialTheme {
                    Box(Modifier.width(width)) {
                        SegmentedTabGroup(
                            options = labels.indices.toList(),
                            selected = 0,
                            onSelect = {},
                            label = { labels[it] },
                            icon = { if (icons) Icons.Default.Star else null },
                            fillEqually = true,
                            badge = { if (it in badged) ({ WhatsNewDot() }) else null },
                            contentPadding = padding ?: ToggleButtonDefaults.contentPaddingFor(ToggleButtonDefaults.size)
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    // A plain string's layout result is rebuilt at the full width it was offered, so its width
    // overflow reports any label narrower than that. A cut shows as an ellipsis or a lost line.
    private fun TextLayoutResult.isCut() = lineCount > 1 || isLineEllipsized(0) || didOverflowHeight

    private fun describe(layout: TextLayoutResult) = with(layout) {
        "${layoutInput.text} is ${size.width} of ${layoutInput.constraints.maxWidth}px at ${layoutInput.style.fontSize}"
    }

    @Test
    fun everyLabelShowsWholeAtOneSize() {
        setGroup()
        for (set in LabelSets) {
            for (groupWidth in listOf(240, 280, 320, 360, 480, 720)) {
                labels = set
                width = groupWidth.dp
                rule.waitForIdle()

                val layouts = set.map(::layoutOf)
                layouts.forEach { assertFalse("${describe(it)} at $groupWidth dp", it.isCut()) }
                assertEquals("$set at $groupWidth dp", 1, layouts.map { it.layoutInput.style.fontSize }.distinct().size)
            }
        }
    }

    @Test
    fun aLabelAnEqualShareWouldCutTakesTheWidthItNeeds() {
        // The profile strip in Polish on a narrow phone, with two What's New dots.
        labels = listOf("Przegląd", "Listy", "Statystyki", "Aktywność")
        width = 296.dp
        setGroup(icons = false, badged = setOf(1, 3), padding = PaddingValues(horizontal = 8.dp))

        val layouts = labels.map(::layoutOf)
        layouts.forEach { assertFalse(describe(it), it.isCut()) }
        assertEquals(1, layouts.map { it.layoutInput.style.fontSize }.distinct().size)
    }

    @Test
    fun roomToSpareKeepsTheDesignedSize() {
        width = 720.dp
        setGroup()

        labels.forEach { assertEquals(14.sp, layoutOf(it).layoutInput.style.fontSize) }
    }

    @Test
    fun tooNarrowEndsInAnEllipsisAtTheFloor() {
        width = 120.dp
        setGroup()

        val chapters = layoutOf("Chapters")
        assertEquals(10.sp, chapters.layoutInput.style.fontSize)
        assertTrue(chapters.isCut())
    }

    private companion object {
        // The Statistics sort labels that cut first, across the locales that have them.
        val LabelSets = listOf(
            listOf("Titles", "Chapters", "Score"),
            listOf("Role", "Godziny", "Ocena"),
            listOf("Tytuły", "Rozdziały", "Ocena"),
            listOf("Títulos", "Capítulos", "Puntuación"),
            listOf("Titel", "Chapters", "Bewertung"),
        )
    }
}
