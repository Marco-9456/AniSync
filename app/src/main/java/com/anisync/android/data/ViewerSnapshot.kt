package com.anisync.android.data

import com.anisync.android.GetViewerQuery
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.util.ApiError
import com.anisync.android.data.util.dataOrThrow
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.Result
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

/**
 * The last `GetViewer` answer, shared by the unread badge and the options pull.
 *
 * Both read the same operation. The badge asks at the first resume and the options pull a moment
 * later when it is due, so each used to pay a unit for what the other already held. The badge
 * fetches through here, and the options pull takes what is [recent] before it asks for itself.
 *
 * The answer is kept for [Lifetimes.VIEWER] and only for the account that asked. A reader that
 * wants it younger than that says so in [recent], since in Manual the answer would otherwise stand
 * until the next pull. Whoever changes what the answer describes calls [clear], or a reader would
 * reconcile against the old values.
 */
@Singleton
class ViewerSnapshot(
    private val apolloClient: ApolloClient,
    private val ownerId: () -> Int,
    private val wallClock: () -> Long,
) {
    @Inject
    constructor(apolloClient: ApolloClient, accountStore: AccountStore) :
        this(apolloClient, accountStore::activeOwnerId, System::currentTimeMillis)

    /** What AniList said about the viewer, and when the request that brought it left the device. */
    class Held(val viewer: GetViewerQuery.Viewer, val requestedAt: Long)

    private class Slot(val owner: Int, val held: Held)

    @Volatile
    private var slot: Slot? = null

    /**
     * Asks AniList, never the cache: the unread count in a cached answer can be any age, and handing
     * one to the badge is what used to bring back an inbox the person had just marked read.
     */
    suspend fun fetch(): Result<Held> {
        val owner = ownerId()
        val requestedAt = wallClock()
        val result = safeApiCall {
            val response = apolloClient.query(GetViewerQuery())
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()
            val viewer = response.dataOrThrow().Viewer ?: throw ApiError.Unknown("The server returned no viewer.")
            Held(viewer, requestedAt)
        }
        // An answer that lands after an account switch describes the account that left.
        if (result is Result.Success && owner == ownerId()) slot = Slot(owner, result.data)
        return result
    }

    /**
     * The answer from the last [Lifetimes.VIEWER], or from the last [within] when that is shorter,
     * for the signed in account, or null. A zero [within] never shares.
     */
    fun recent(within: Duration = Lifetimes.VIEWER): Held? {
        val current = slot ?: return null
        if (current.owner != ownerId()) return null
        val age = wallClock() - current.held.requestedAt
        return current.held.takeIf { age in 0 until minOf(within, Lifetimes.VIEWER).inWholeMilliseconds }
    }

    fun clear() {
        slot = null
    }
}
