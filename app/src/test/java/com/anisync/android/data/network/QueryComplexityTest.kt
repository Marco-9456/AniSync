package com.anisync.android.data.network

import com.apollographql.apollo.api.CompiledField
import com.apollographql.apollo.api.CompiledFragment
import com.apollographql.apollo.api.CompiledSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AniList refuses a whole request whose query complexity passes 500 ("Max query complexity should
 * be 500 but got 513"), which is how two new notification types once emptied the inbox.
 *
 * Complexity is counted the way graphql-php's rule counts it: every field is 1 plus its children,
 * fragments add their fields, and the `__typename` and `id` fields Apollo adds count too. Every
 * `@include` is counted as taken, so each figure is the operation's worst case.
 */
class QueryComplexityTest {

    @Test
    fun `every operation stays under AniList's complexity limit`() {
        val over = CompiledOperations.names()
            .associateWith { complexity(CompiledOperations.selectionsOf(it)) }
            .filterValues { it > LIMIT }
        assertTrue("Over AniList's limit of $LIMIT: $over", over.isEmpty())
    }

    @Test
    fun `fields are counted the way AniList counts them`() {
        // Page, its __typename, pageInfo { __typename hasNextPage } and
        // followRequests { __typename id name avatar { __typename large } }.
        assertEquals(12, complexity(CompiledOperations.selectionsOf("GetFollowRequestsQuery")))
    }

    private fun complexity(selections: List<CompiledSelection>): Int = selections.sumOf {
        when (it) {
            is CompiledField -> 1 + complexity(it.selections)
            is CompiledFragment -> complexity(it.selections)
        }
    }

    private companion object {
        const val LIMIT = 500
    }
}
