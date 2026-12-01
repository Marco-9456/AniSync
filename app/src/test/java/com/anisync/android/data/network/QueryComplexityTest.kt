package com.anisync.android.data.network

import com.apollographql.apollo.api.CompiledField
import com.apollographql.apollo.api.CompiledFragment
import com.apollographql.apollo.api.CompiledSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
        val over = operations()
            .associateWith { complexity(selectionsOf(it)) }
            .filterValues { it > LIMIT }
        assertTrue("Over AniList's limit of $LIMIT: $over", over.isEmpty())
    }

    @Test
    fun `fields are counted the way AniList counts them`() {
        // Page, its __typename, pageInfo { __typename hasNextPage } and
        // followRequests { __typename id name avatar { __typename large } }.
        assertEquals(12, complexity(selectionsOf("GetFollowRequestsQuery")))
    }

    private fun operations(): List<String> {
        val dir = File("src/main/graphql")
        assertTrue("Run from the app module, ${dir.absolutePath} is missing", dir.isDirectory)
        return dir.walkTopDown()
            .filter { it.extension == "graphql" }
            .flatMap { OPERATION.findAll(it.readText()) }
            .map { match ->
                val suffix = match.groupValues[1].replaceFirstChar { it.uppercase() }
                val name = match.groupValues[2]
                if (name.endsWith(suffix)) name else name + suffix
            }
            .toList()
            .also { assertTrue("No operations found", it.isNotEmpty()) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun selectionsOf(operation: String): List<CompiledSelection> {
        val type = Class.forName("com.anisync.android.selections.${operation}Selections")
        val instance = type.getField("INSTANCE").get(null)
        return type.getMethod("get__root").invoke(instance) as List<CompiledSelection>
    }

    private fun complexity(selections: List<CompiledSelection>): Int = selections.sumOf {
        when (it) {
            is CompiledField -> 1 + complexity(it.selections)
            is CompiledFragment -> complexity(it.selections)
        }
    }

    private companion object {
        const val LIMIT = 500
        val OPERATION = Regex("""^(query|mutation|subscription)\s+(\w+)""", RegexOption.MULTILINE)
    }
}
