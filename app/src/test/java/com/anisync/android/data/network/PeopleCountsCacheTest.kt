package com.anisync.android.data.network

import com.anisync.android.GetUserPeopleCountsQuery
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * `GetUserPeopleCounts` asks for two `Page` fields. The normalized cache keys a field by its name and
 * arguments and ignores the alias, so two pages with the same arguments are one record and the
 * `pageInfo.total` written last answers both. A read from the cache then shows the same number for
 * the people someone follows and the people who follow them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PeopleCountsCacheTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private fun answer(operation: String) =
        if (operation == "GetUserPeopleCounts") COUNTS else ScenarioNetwork.emptyData(operation)

    @Test
    fun `a cached read keeps the following and the follower count apart`() = runTest {
        val net = ScenarioNetwork(this, respond = ::answer)
        val query = GetUserPeopleCountsQuery(userId = 8_009_875)

        val fromNetwork = net.client.query(query).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow()
        val fromCache = net.client.query(query).fetchPolicy(FetchPolicy.CacheOnly).execute().dataOrThrow()

        assertEquals(
            "the network answer",
            2 to 1,
            fromNetwork.following?.pageInfo?.total to fromNetwork.followers?.pageInfo?.total,
        )
        assertEquals(
            "the same answer read back from the cache",
            2 to 1,
            fromCache.following?.pageInfo?.total to fromCache.followers?.pageInfo?.total,
        )
    }

    private companion object {
        const val COUNTS =
            """{"following":{"__typename":"Page","pageInfo":{"__typename":"PageInfo","total":2},""" +
                """"following":[{"__typename":"User","id":287201}]},""" +
                """"followers":{"__typename":"Page","pageInfo":{"__typename":"PageInfo","total":1},""" +
                """"followers":[{"__typename":"User","id":5603468}]}}"""
    }
}
