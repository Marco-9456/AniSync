package com.anisync.android.presentation.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityMergeTimeTest {

    @Test
    fun presets_matchTheWebsiteChoices() {
        assertEquals(
            listOf(0, 30, 60, 120, 180, 360, 720, 1440, 2880, 4320, 10080, 20160, 29160),
            ACTIVITY_MERGE_PRESETS,
        )
        assertEquals(
            listOf(
                "Never", "30 minutes", "1 hour", "2 hours", "3 hours", "6 hours", "12 hours",
                "1 day", "2 days", "3 days", "1 week", "2 weeks", "Always",
            ),
            ACTIVITY_MERGE_PRESETS.map { activityMergeLabel(it) },
        )
    }

    @Test
    fun twoWeeks_isNotAlways() {
        assertEquals("2 weeks", activityMergeLabel(20160))
        assertEquals("Always", activityMergeLabel(20161))
    }

    @Test
    fun otherLengths_keepTheirExactValue() {
        assertEquals("1 minute", activityMergeLabel(1))
        assertEquals("90 minutes", activityMergeLabel(90))
        assertEquals("5 days", activityMergeLabel(7200))
    }

    @Test
    fun tick_landsOnTheStoredPreset() {
        ACTIVITY_MERGE_PRESETS.forEach { assertEquals(it, activityMergePreset(it)) }
    }

    @Test
    fun tick_readsAnythingAboveTwoWeeksAsAlways() {
        assertEquals(29160, activityMergePreset(20161))
        assertEquals(29160, activityMergePreset(40000))
    }

    @Test
    fun tick_skipsValuesNoPresetHolds() {
        assertNull(activityMergePreset(90))
        assertNull(activityMergePreset(null))
    }
}
