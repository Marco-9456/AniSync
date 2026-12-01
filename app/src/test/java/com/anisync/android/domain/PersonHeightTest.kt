package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonHeightTest {

    private val short = PersonHeight.Value(170.0, "5'7\"")
    private val tall = PersonHeight.Value(183.0, "6'0\"")

    @Test
    fun `a range runs from min to max`() {
        val height = PersonHeight(min = short, max = tall)

        assertEquals(short to tall, height.ends)
        assertFalse(height.isInitial)
    }

    @Test
    fun `an initial height stands alone`() {
        val height = PersonHeight(initial = short)

        assertEquals(short to short, height.ends)
        assertTrue(height.isInitial)
    }

    @Test
    fun `half a range is no height`() {
        assertNull(PersonHeight(min = short).ends)
        assertNull(PersonHeight().ends)
    }
}
