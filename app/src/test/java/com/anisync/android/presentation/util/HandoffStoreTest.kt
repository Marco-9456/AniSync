package com.anisync.android.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HandoffStoreTest {

    private var clock = 1_000L
    private val store = HandoffStore<Int, String>(capacity = 3, lifetimeMillis = 5_000L, now = { clock })

    @Test
    fun `an offer is taken once`() {
        store.offer(1, "card")

        assertEquals("card", store.take(1))
        assertNull(store.take(1))
    }

    @Test
    fun `another id takes nothing and leaves the offer`() {
        store.offer(1, "card")

        assertNull(store.take(2))
        assertEquals("card", store.take(1))
    }

    @Test
    fun `an offer older than its lifetime is not taken`() {
        store.offer(1, "card")
        clock += 5_000L

        assertNull(store.take(1))
    }

    @Test
    fun `an offer inside its lifetime is taken`() {
        store.offer(1, "card")
        clock += 4_999L

        assertEquals("card", store.take(1))
    }

    @Test
    fun `a later offer for the same id replaces the earlier one`() {
        store.offer(1, "first")
        clock += 4_000L
        store.offer(1, "second")
        clock += 4_000L

        assertEquals("second", store.take(1))
    }

    @Test
    fun `clear drops every offer`() {
        store.offer(1, "a")
        store.offer(2, "b")

        store.clear()

        assertNull(store.take(1))
        assertNull(store.take(2))
    }

    @Test
    fun `the oldest offer goes once the store is full`() {
        store.offer(1, "a")
        store.offer(2, "b")
        store.offer(3, "c")
        store.offer(4, "d")

        assertNull(store.take(1))
        assertEquals("d", store.take(4))
    }

    @Test
    fun `a peek reads an offer and leaves it`() {
        store.offer(1, "card")

        assertEquals("card", store.peek(1))
        assertEquals("card", store.take(1))
    }

    @Test
    fun `an offer that never expires is still read much later`() {
        val lasting = HandoffStore<Int, String>(lifetimeMillis = HandoffStore.NoExpiry, now = { clock })
        lasting.offer(1, "header")
        clock += 86_400_000L

        assertEquals("header", lasting.peek(1))
    }
}
