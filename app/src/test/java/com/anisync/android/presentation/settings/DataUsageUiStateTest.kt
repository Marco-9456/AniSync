package com.anisync.android.presentation.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataUsageUiStateTest {

    private fun state(on: Boolean, canPost: Boolean, minutes: Int = 30) = DataUsageUiState(
        notificationsEnabled = on,
        notificationMinutes = minutes,
        canPostNotifications = canPost,
    )

    @Test
    fun `a check that is on and allowed runs at the chosen cadence`() {
        val state = state(on = true, canPost = true, minutes = 60)

        assertEquals(60, state.checkMinutes)
        assertFalse(state.notificationsBlocked)
    }

    @Test
    fun `a check the system blocks reads as off and says why`() {
        val state = state(on = true, canPost = false)

        assertNull(state.checkMinutes)
        assertTrue(state.notificationsBlocked)
    }

    @Test
    fun `a switch that is off has nothing to warn about, allowed or not`() {
        listOf(true, false).forEach { canPost ->
            val state = state(on = false, canPost = canPost)

            assertNull(state.checkMinutes)
            assertFalse(state.notificationsBlocked)
        }
    }

    @Test
    fun `the chosen cadence is kept while the check stands down`() {
        val blocked = state(on = true, canPost = false, minutes = 180)

        assertEquals(180, blocked.notificationMinutes)
        assertEquals(180, blocked.copy(canPostNotifications = true).checkMinutes)
    }
}
