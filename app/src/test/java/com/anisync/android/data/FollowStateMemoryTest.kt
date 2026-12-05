package com.anisync.android.data

import com.anisync.android.data.util.FakeClock
import com.anisync.android.domain.FollowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FollowStateMemoryTest {

    private val clock = FakeClock(1_000)
    private val memory = FollowStateMemory(clock, lifetimeMs = 30_000)
    private val following = FollowState(isFollowing = true, isFollower = false, isRequested = false, takesRequests = false)
    private val requested = FollowState(isFollowing = false, isFollower = true, isRequested = true, takesRequests = true)

    @Test
    fun `a remembered state is recalled inside its lifetime`() {
        memory.remember(5, following)
        clock.advanceBy(29_000)

        assertEquals(following, memory.recall(5))
    }

    @Test
    fun `it is gone once the lifetime has passed`() {
        memory.remember(5, following)
        clock.advanceBy(30_001)

        assertNull(memory.recall(5))
    }

    @Test
    fun `users are remembered apart`() {
        memory.remember(5, following)
        memory.remember(6, requested)

        assertEquals(following, memory.recall(5))
        assertEquals(requested, memory.recall(6))
        assertNull(memory.recall(7))
    }

    @Test
    fun `forgetting a user leaves the others`() {
        memory.remember(5, following)
        memory.remember(6, requested)

        memory.forget(5)

        assertNull(memory.recall(5))
        assertEquals(requested, memory.recall(6))
    }

    @Test
    fun `a newer state replaces the older one and starts its lifetime again`() {
        memory.remember(5, following)
        clock.advanceBy(20_000)
        memory.remember(5, requested)
        clock.advanceBy(20_000)

        assertEquals(requested, memory.recall(5))
    }
}
