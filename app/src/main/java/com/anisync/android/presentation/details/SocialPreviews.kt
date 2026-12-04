package com.anisync.android.presentation.details

/**
 * When the title page asks for the previews that sit on its Social tab, the viewer's followed users
 * and the discussions about the title.
 *
 * They are asked for the first time the tab is shown instead of when the page opens, which most
 * visits never get to. A pull reloads them only once they have been asked for, as it does the
 * statistics.
 */
internal class SocialPreviews {
    private var asked = false
    private var followingArrived = false

    /** The Social tab is showing. True the first time only. */
    fun shown(): Boolean {
        if (asked) return false
        asked = true
        return true
    }

    /** A pull to refresh. True when the previews are on the page and come down with it. */
    fun pulled(): Boolean = asked

    /** The followed users came down, even when none of them follow this title. */
    fun followingLoaded() {
        followingArrived = true
    }

    /**
     * The followed users never came, so a retry of the discussions asks for them again. Their
     * section hides itself when empty, which leaves a failed load with no retry button of its own.
     */
    fun followingMissed(): Boolean = asked && !followingArrived
}
