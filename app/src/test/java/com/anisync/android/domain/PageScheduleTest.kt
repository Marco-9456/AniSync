package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PageScheduleTest {

    @Test
    fun `the first two requests are small pages`() {
        assertEquals(PageRequest(page = 1, perPage = 25), PageSchedule.request(1))
        assertEquals(PageRequest(page = 2, perPage = 25), PageSchedule.request(2))
    }

    @Test
    fun `the third request is the second page of fifty`() {
        assertEquals(PageRequest(page = 2, perPage = 50), PageSchedule.request(3))
    }

    @Test
    fun `later requests walk on in fifties`() {
        assertEquals(PageRequest(page = 3, perPage = 50), PageSchedule.request(4))
        assertEquals(PageRequest(page = 4, perPage = 50), PageSchedule.request(5))
    }

    @Test
    fun `each request starts where the one before ended`() {
        var expectedStart = 0
        for (step in 1..100) {
            val request = PageSchedule.request(step)
            val start = (request.page - 1) * request.perPage
            assertEquals("step $step", expectedStart, start)
            expectedStart = start + request.perPage
        }
    }

    @Test
    fun `no request asks for more than AniList allows`() {
        for (step in 1..100) {
            assertTrue("step $step", PageSchedule.request(step).perPage <= 50)
        }
    }

    @Test
    fun `a hundred and fifty items take four requests`() {
        val covered = (1..4).sumOf { PageSchedule.request(it).perPage }
        assertEquals(150, covered)
    }

    @Test
    fun `steps count from one`() {
        assertThrows(IllegalArgumentException::class.java) { PageSchedule.request(0) }
    }
}
