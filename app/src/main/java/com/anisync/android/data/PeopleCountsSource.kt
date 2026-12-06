package com.anisync.android.data

import com.anisync.android.GetUserPeopleCountsQuery
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.Result
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks AniList for the follower and following totals of one person and remembers the answer in
 * [PeopleCountsMemory].
 *
 * The totals stay out of Apollo's normalized cache on purpose. They arrive in two `Page` fields whose
 * arguments name no person, the person is an argument of the field inside them. The cache keys a
 * record by field name and arguments, so every person's totals land in one record and a cached read
 * gives whoever was asked about last to everybody, the total of a friend on your own profile.
 */
@Singleton
class PeopleCountsSource @Inject constructor(
    private val apolloClient: ApolloClient,
    private val memory: PeopleCountsMemory,
) {

    /** (following, followers) of [userId] as seen by account [owner]. A pull passes [refresh] to ask again. */
    suspend fun totals(owner: Int, userId: Int, refresh: Boolean = false): Result<Pair<Int?, Int?>> =
        memory.counts(owner, userId, refresh) {
            safeApiCall {
                val response = apolloClient.query(GetUserPeopleCountsQuery(userId = userId))
                    .fetchPolicy(FetchPolicy.NetworkOnly)
                    .doNotStore(true)
                    .execute()
                if (response.hasErrors()) {
                    throw Exception(response.errors?.first()?.message ?: "Unknown API Error")
                }
                val data = response.data ?: throw Exception("Empty response data")
                data.following?.pageInfo?.total to data.followers?.pageInfo?.total
            }
        }

    /** A total of [userId] moved, so the next read asks again. */
    fun forget(userId: Int) = memory.forget(userId)
}
