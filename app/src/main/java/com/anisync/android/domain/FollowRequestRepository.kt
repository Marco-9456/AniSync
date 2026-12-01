package com.anisync.android.domain

/** One page of people from a list AniList hands out a page at a time. */
data class FollowRequestPage(val users: List<SocialUser>, val hasNextPage: Boolean)

/**
 * Follow requests, which AniList added on 29/11/2026 for accounts set to Follower Requests: only
 * followers they approve see their lists and activity, everyone else has to ask first.
 */
interface FollowRequestRepository {
    /** People waiting for the viewer to answer. */
    suspend fun received(page: Int): Result<FollowRequestPage>

    /** People the viewer asked to follow who have not answered yet. */
    suspend fun sent(page: Int): Result<FollowRequestPage>

    suspend fun approve(userId: Int): Result<Unit>

    /** AniList does not tell the other person. */
    suspend fun decline(userId: Int): Result<Unit>

    /** Withdraws the viewer's own request to follow [userId]. */
    suspend fun cancel(userId: Int): Result<Unit>

    companion object {
        const val PER_PAGE = 25
    }
}
