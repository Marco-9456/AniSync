package com.anisync.android.presentation.details

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialPreviewsTest {

    @Test
    fun `a page nobody opened the tab of asks for nothing`() {
        val previews = SocialPreviews()

        assertFalse(previews.pulled())
    }

    @Test
    fun `the tab asks for the previews the first time it shows`() {
        val previews = SocialPreviews()

        assertTrue(previews.shown())
    }

    @Test
    fun `the tab shown again asks for nothing more`() {
        val previews = SocialPreviews()
        previews.shown()

        assertFalse(previews.shown())
        assertFalse(previews.shown())
    }

    @Test
    fun `a pull reloads the previews once they were asked for`() {
        val previews = SocialPreviews()
        previews.shown()

        assertTrue(previews.pulled())
    }

    @Test
    fun `followed users that never came are asked for again`() {
        val previews = SocialPreviews()
        previews.shown()

        assertTrue(previews.followingMissed())
    }

    @Test
    fun `followed users that came, even none, are not asked for again`() {
        val previews = SocialPreviews()
        previews.shown()
        previews.followingLoaded()

        assertFalse(previews.followingMissed())
    }

    @Test
    fun `nothing is missed before the tab was shown`() {
        val previews = SocialPreviews()

        assertFalse(previews.followingMissed())
    }
}
