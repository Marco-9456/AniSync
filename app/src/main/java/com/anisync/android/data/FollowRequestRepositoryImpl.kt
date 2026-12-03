package com.anisync.android.data

import com.anisync.android.ApproveFollowRequestMutation
import com.anisync.android.CancelFollowRequestMutation
import com.anisync.android.DeclineFollowRequestMutation
import com.anisync.android.GetFollowRequestsQuery
import com.anisync.android.GetSentFollowRequestsQuery
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.FollowRequestPage
import com.anisync.android.domain.FollowRequestRepository
import com.anisync.android.domain.FollowRequestRepository.Companion.PER_PAGE
import com.anisync.android.domain.Result
import com.anisync.android.domain.SocialUser
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import javax.inject.Inject

class FollowRequestRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val accountStore: AccountStore,
    private val freshness: FreshnessStore,
) : FollowRequestRepository {

    override suspend fun received(page: Int): Result<FollowRequestPage> = safeApiCall {
        val data = apolloClient.query(GetFollowRequestsQuery(page = page, perPage = PER_PAGE))
            .fetchPolicy(FetchPolicy.NetworkOnly)
            .doNotStore(true)
            .execute()
            .dataOrFail()
        FollowRequestPage(
            users = data.Page?.followRequests.orEmpty().filterNotNull()
                .map { SocialUser(id = it.id, name = it.name, avatarUrl = it.avatar?.large) },
            hasNextPage = data.Page?.pageInfo?.hasNextPage == true,
        )
    }

    override suspend fun sent(page: Int): Result<FollowRequestPage> = safeApiCall {
        val data = apolloClient.query(GetSentFollowRequestsQuery(page = page, perPage = PER_PAGE))
            .fetchPolicy(FetchPolicy.NetworkOnly)
            .doNotStore(true)
            .execute()
            .dataOrFail()
        FollowRequestPage(
            users = data.Page?.sentFollowRequests.orEmpty().filterNotNull()
                .map { SocialUser(id = it.id, name = it.name, avatarUrl = it.avatar?.large) },
            hasNextPage = data.Page?.pageInfo?.hasNextPage == true,
        )
    }

    override suspend fun approve(userId: Int): Result<Unit> = safeApiCall {
        apolloClient.mutation(ApproveFollowRequestMutation(userId = userId)).execute().dataOrFail()
        // The requester now follows the viewer, which moves a count on each profile.
        freshness.forget(FreshnessKey.peopleCounts(userId))
        accountStore.activeAccount.value?.id?.takeIf { it > 0 }?.let { freshness.forget(FreshnessKey.peopleCounts(it)) }
        Unit
    }

    override suspend fun decline(userId: Int): Result<Unit> = safeApiCall {
        apolloClient.mutation(DeclineFollowRequestMutation(userId = userId)).execute().dataOrFail()
        Unit
    }

    override suspend fun cancel(userId: Int): Result<Unit> = safeApiCall {
        apolloClient.mutation(CancelFollowRequestMutation(userId = userId)).execute().dataOrFail()
        Unit
    }

    private fun <D : Operation.Data> ApolloResponse<D>.dataOrFail(): D {
        exception?.let { throw it }
        errors?.firstOrNull()?.let { throw Exception(it.message) }
        return data ?: throw Exception("Empty response")
    }
}
