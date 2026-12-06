package com.anisync.android.presentation.activity

import com.anisync.android.data.freshness.Lifetimes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyRefetchTest {
    private var now = 1_000_000L
    private val refetch = ReplyRefetch(wallClock = { now })

    private fun readThePage() = refetch.pageRead()

    private fun advance(millis: Long) {
        now += millis
    }

    private val pastTheLifetime = Lifetimes.ACTIVITY_PAGE.inWholeMilliseconds + 1_000

    @Test
    fun `a page never read is read after a reply`() {
        assertTrue(refetch.afterReply(subscribed = true))
    }

    @Test
    fun `a fresh page the viewer is subscribed to is not read after a reply`() {
        readThePage()
        advance(20_000)

        assertFalse(refetch.afterReply(subscribed = true))
    }

    @Test
    fun `a page that has grown old is read after a reply`() {
        readThePage()
        advance(pastTheLifetime)

        assertTrue(refetch.afterReply(subscribed = true))
    }

    @Test
    fun `a first reply from a page showing the bell off reads to learn the subscription`() {
        readThePage()
        advance(20_000)

        assertTrue(refetch.afterReply(subscribed = false))
    }

    @Test
    fun `only the first reply reads for the subscription`() {
        readThePage()
        advance(20_000)
        refetch.afterReply(subscribed = false)
        readThePage()
        advance(20_000)

        assertFalse(refetch.afterReply(subscribed = false))
    }

    @Test
    fun `an edit of a reply on a fresh page is not read`() {
        readThePage()
        advance(20_000)

        assertFalse(refetch.afterReplyEdit())
    }

    @Test
    fun `an edit of a reply on an old page is read`() {
        readThePage()
        advance(pastTheLifetime)

        assertTrue(refetch.afterReplyEdit())
    }

    @Test
    fun `reading the page again makes it fresh`() {
        readThePage()
        advance(pastTheLifetime)
        readThePage()
        advance(20_000)

        assertFalse(refetch.afterReplyEdit())
    }
}
