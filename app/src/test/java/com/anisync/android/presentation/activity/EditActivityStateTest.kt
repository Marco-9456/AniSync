package com.anisync.android.presentation.activity

import com.anisync.android.domain.ContentLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditActivityStateTest {

    @Test
    fun `a status opens on its raw text with the status length`() {
        val state = EditActivityUiState().openedOn(aPost(markdown = "**hi**"))

        assertFalse(state.isLoading)
        assertEquals("**hi**", state.initialBody)
        assertEquals(ContentLimits.TextActivity.min, state.minLength)
        assertEquals(ContentLimits.TextActivity.max, state.maxLength)
    }

    @Test
    fun `a message opens with the message length`() {
        val state = EditActivityUiState().openedOn(aPost(markdown = "hello", isMessage = true))

        assertEquals(ContentLimits.MessageActivity.min, state.minLength)
        assertEquals(ContentLimits.MessageActivity.max, state.maxLength)
    }

    @Test
    fun `a post without raw text opens on its body`() {
        val state = EditActivityUiState().openedOn(aPost(markdown = null))

        assertEquals("<p>text</p>", state.initialBody)
    }

    @Test
    fun `opening leaves a save in flight as it was`() {
        val state = EditActivityUiState(isSubmitting = true).openedOn(aPost())

        assertTrue(state.isSubmitting)
    }
}
