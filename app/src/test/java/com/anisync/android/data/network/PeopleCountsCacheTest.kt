package com.anisync.android.data.network

import com.anisync.android.GetUserPeopleCountsQuery
import com.anisync.android.data.PeopleCountsMemory
import com.anisync.android.data.PeopleCountsSource
import com.anisync.android.domain.Result
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * `GetUserPeopleCounts` asks for two `Page` fields. The normalized cache keys a field by its name and
 * arguments and ignores the alias, so two pages with the same arguments are one record and the
 * `pageInfo.total` written last answers both. A read from the cache then shows the same number for
 * the people someone follows and the people who follow them.
 *
 * The person is no argument of either `Page`, only of the field inside it, so the same goes across
 * people: the totals of whoever was asked about last answer for everybody. That is why
 * [PeopleCountsSource] keeps them out of the cache.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PeopleCountsCacheTest {

    private var answering = counts(following = 2, followers = 1)

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private fun answer(operation: String) =
        if (operation == "GetUserPeopleCounts") answering else ScenarioNetwork.emptyData(operation)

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

    @Test
    fun `the cache holds one record for every person, which is why the totals stay out of it`() = runTest {
        val net = ScenarioNetwork(this, respond = ::answer)
        val mine = GetUserPeopleCountsQuery(userId = 5_603_468)
        val friend = GetUserPeopleCountsQuery(userId = 8_009_875)

        answering = counts(following = 28, followers = 30)
        net.client.query(mine).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow()
        answering = counts(following = 2, followers = 1)
        net.client.query(friend).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow()
        val mineFromCache = net.client.query(mine).fetchPolicy(FetchPolicy.CacheOnly).execute().dataOrThrow()

        assertEquals(
            "the friend's totals came back for the first person",
            2 to 1,
            mineFromCache.following?.pageInfo?.total to mineFromCache.followers?.pageInfo?.total,
        )
    }

    @Test
    fun `one person's totals never answer for another`() = runTest {
        val net = ScenarioNetwork(this, respond = ::answer)
        val source = PeopleCountsSource(net.client, PeopleCountsMemory(net.wallClock))

        answering = counts(following = 28, followers = 30)
        val mine = source.totals(owner = 1, userId = 5_603_468)
        answering = counts(following = 2, followers = 1)
        val friend = source.totals(owner = 1, userId = 8_009_875)
        val mineAgain = source.totals(owner = 1, userId = 5_603_468)
        val friendAgain = source.totals(owner = 1, userId = 8_009_875)

        assertEquals(28 to 30, (mine as Result.Success).data)
        assertEquals(2 to 1, (friend as Result.Success).data)
        assertEquals("back on the first person", 28 to 30, (mineAgain as Result.Success).data)
        assertEquals("and on the second", 2 to 1, (friendAgain as Result.Success).data)
        assertEquals("two requests, the others came from memory", 2, net.seen.count { it == "GetUserPeopleCounts" })
    }

    @Test
    fun `the totals are never written to the cache`() = runTest {
        val net = ScenarioNetwork(this, respond = ::answer)
        val source = PeopleCountsSource(net.client, PeopleCountsMemory(net.wallClock))

        source.totals(owner = 1, userId = 5_603_468)
        val cached = net.client.query(GetUserPeopleCountsQuery(userId = 5_603_468))
            .fetchPolicy(FetchPolicy.CacheOnly)
            .execute()

        assertNull("nothing for a later cached read to find", cached.data)
    }

    @Test
    fun `a pull reaches the network and shows the new totals`() = runTest {
        val net = ScenarioNetwork(this, respond = ::answer)
        val source = PeopleCountsSource(net.client, PeopleCountsMemory(net.wallClock))

        answering = counts(following = 28, followers = 30)
        source.totals(owner = 1, userId = 5_603_468)
        answering = counts(following = 28, followers = 31)
        val remembered = source.totals(owner = 1, userId = 5_603_468)
        val pulled = source.totals(owner = 1, userId = 5_603_468, refresh = true)
        val afterwards = source.totals(owner = 1, userId = 5_603_468)

        assertEquals("inside the hour the old totals stand", 28 to 30, (remembered as Result.Success).data)
        assertEquals("a pull asks again", 28 to 31, (pulled as Result.Success).data)
        assertEquals("and what it brought is kept", 28 to 31, (afterwards as Result.Success).data)
        assertEquals(2, net.seen.count { it == "GetUserPeopleCounts" })
    }

    @Test
    fun `a total that moved is asked for again`() = runTest {
        val net = ScenarioNetwork(this, respond = ::answer)
        val source = PeopleCountsSource(net.client, PeopleCountsMemory(net.wallClock))

        answering = counts(following = 28, followers = 30)
        source.totals(owner = 1, userId = 5_603_468)
        answering = counts(following = 28, followers = 31)
        source.forget(5_603_468)
        val after = source.totals(owner = 1, userId = 5_603_468)

        assertEquals(28 to 31, (after as Result.Success).data)
    }

    private fun counts(following: Int, followers: Int) =
        """{"following":{"__typename":"Page","pageInfo":{"__typename":"PageInfo","total":$following},""" +
            """"following":[{"__typename":"User","id":287201}]},""" +
            """"followers":{"__typename":"Page","pageInfo":{"__typename":"PageInfo","total":$followers},""" +
            """"followers":[{"__typename":"User","id":5603468}]}}"""
}
