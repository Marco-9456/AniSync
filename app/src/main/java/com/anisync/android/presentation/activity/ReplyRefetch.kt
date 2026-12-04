package com.anisync.android.presentation.activity

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.presentation.util.RevisitCooldown
import kotlin.time.Duration

/**
 * Whether the activity page must be read again after a reply of the viewer's is saved.
 *
 * The save's answer is applied to the page, so two things are left that it cannot carry. Replies
 * other people added since the page was read, which is likely only once the page has grown old. And
 * the subscription AniList gives the viewer for a first reply. A probe on 2026-12-03 showed a reply
 * turns the bell on unless the viewer had switched it off themselves earlier, and the page shows
 * the bell off in both cases, so the first reply from such a page reads again to learn which one it
 * was. Editing a reply changes neither.
 *
 * One per page, told each time the page comes back from AniList.
 */
internal class ReplyRefetch(
    lifetime: () -> Duration = { Lifetimes.ACTIVITY_PAGE },
    wallClock: () -> Long = System::currentTimeMillis,
) {
    private val read = RevisitCooldown(lifetime, wallClock)
    private var replied = false

    /** The whole page came back from AniList. */
    fun pageRead() = read.fetched()

    /** A new reply was saved. [subscribed] is the bell the page showed before it. */
    fun afterReply(subscribed: Boolean): Boolean {
        val first = !replied
        replied = true
        return read.due() || (first && !subscribed)
    }

    /** An edit of one of the viewer's replies was saved. */
    fun afterReplyEdit(): Boolean = read.due()
}
