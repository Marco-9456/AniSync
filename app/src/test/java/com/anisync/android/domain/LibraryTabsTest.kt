package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTabsTest {

    @Test
    fun `the status tabs and the All tab are not custom lists`() {
        assertFalse(LibraryTabs.isCustomList("all"))
        assertFalse(LibraryTabs.isCustomList("status:CURRENT"))
        assertFalse(LibraryTabs.isCustomList("status:FAVORITES"))
        assertTrue(LibraryTabs.isCustomList("Rewatch queue"))
        assertTrue(LibraryTabs.isCustomList("All"))
    }

    @Test
    fun `a new list is sent after the custom lists and none of the tabs`() {
        val order = listOf("all", "status:CURRENT", "Rewatch queue", "status:COMPLETED", "Comfort")

        assertEquals(listOf("Rewatch queue", "Comfort", "Seasonal"), LibraryTabs.customListsWith(order, "Seasonal"))
    }

    @Test
    fun `a list already in the order is not sent twice`() {
        val order = listOf("status:CURRENT", "Comfort")

        assertEquals(listOf("Comfort"), LibraryTabs.customListsWith(order, "Comfort"))
    }

    @Test
    fun `an order with only tabs sends only the new list`() {
        assertEquals(listOf("Comfort"), LibraryTabs.customListsWith(listOf("all", "status:CURRENT"), "Comfort"))
    }
}
