package com.anisync.android.presentation.util

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SettlingAtTest {

    @Test
    fun `a spring keeps its feel and gains the threshold`() {
        val spec = spring<Float>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow).settlingAt(0.5f)

        assertTrue(spec is SpringSpec)
        spec as SpringSpec
        assertEquals(0.9f, spec.dampingRatio)
        assertEquals(Spring.StiffnessMediumLow, spec.stiffness)
        assertEquals(0.5f, spec.visibilityThreshold)
    }

    @Test
    fun `anything but a spring is left as it is`() {
        val tween = tween<Float>(durationMillis = 300)

        assertSame(tween, tween.settlingAt(0.5f))
    }
}
