package com.anisync.android.presentation.feed

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivatePostGateTest {

    @Test
    fun `a public account posts at once`() = runTest {
        val gate = PrivatePostGate { false }
        assertTrue(gate.admits("hello"))
        assertNull(gate.held.value)
    }

    @Test
    fun `a private account's status waits for a yes`() = runTest {
        val gate = PrivatePostGate { true }
        assertFalse(gate.admits("hello"))
        assertEquals("hello", gate.held.value)
        assertEquals("hello", gate.confirm())
        assertNull(gate.held.value)
    }

    @Test
    fun `a no drops the question and keeps nothing to post`() = runTest {
        val gate = PrivatePostGate { true }
        gate.admits("hello")
        gate.dismiss()
        assertNull(gate.held.value)
        assertNull(gate.confirm())
    }
}
