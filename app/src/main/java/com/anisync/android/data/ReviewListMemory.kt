package com.anisync.android.data

import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.Result
import com.anisync.android.domain.ReviewSortOption
import com.anisync.android.domain.UserReviewsPage
import com.anisync.android.type.MediaType
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pages of the recent reviews list, kept for [Lifetimes.REVIEW_LIST] so the Reviews screen opened
 * from Discover's rail, or a filter or sort flipped back to, costs no request.
 *
 * One for the whole process. Discover and the Reviews screen each get a repository of their own, so
 * a memory kept inside either would be gone by the time the other asked. A card carries the viewer's
 * own vote, so the account is in every key. A vote, a saved review or a deleted one goes through
 * [changed], and a pull to refresh passes `refresh = true`, which asks and replaces what is held.
 *
 * Every page is a key of its own, so paging back over pages already read is free too.
 */
@Singleton
class ReviewListMemory(wallClock: () -> Long, private val owner: () -> Int) {

    @Inject
    constructor(accountStore: AccountStore) : this(System::currentTimeMillis, accountStore::activeOwnerId)

    private data class Key(
        val owner: Int,
        val mediaType: MediaType?,
        val mediaId: Int?,
        val userId: Int?,
        val sort: ReviewSortOption,
        val page: Int,
    )

    private val pages = ResultMemory<Key, UserReviewsPage>(
        lifetime = { Lifetimes.REVIEW_LIST },
        capacity = MAX_REMEMBERED_PAGES,
        wallClock = wallClock
    )

    suspend fun page(
        mediaType: MediaType?,
        mediaId: Int?,
        userId: Int?,
        sort: ReviewSortOption,
        page: Int,
        refresh: Boolean,
        load: suspend () -> Result<UserReviewsPage>
    ): Result<UserReviewsPage> =
        pages.load(Key(owner(), mediaType, mediaId, userId, sort, page), refresh = refresh, load = load)

    /** A vote, a saved review or a deleted one may sit on any remembered page. */
    fun changed() {
        pages.forget { true }
    }

    private companion object {
        /** A page is twenty review bodies as HTML, so only a few are kept. */
        const val MAX_REMEMBERED_PAGES = 8
    }
}
