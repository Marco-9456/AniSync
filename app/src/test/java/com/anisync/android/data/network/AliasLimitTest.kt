package com.anisync.android.data.network

import com.apollographql.apollo.api.CompiledField
import com.apollographql.apollo.api.CompiledFragment
import com.apollographql.apollo.api.CompiledSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Since 2026-12-06 AniList refuses a whole request when one field takes more than eight response
 * keys in a selection set ("Field "title" may use at most 8 response keys in a selection set"), so
 * a ninth alias of the same field would empty a screen.
 *
 * Fragments on the same level are counted with the fields beside them. That is stricter than
 * AniList at the root, where nine aliased `Media` still passed a probe on 2026-12-07, so a count
 * that passes here passes there.
 */
class AliasLimitTest {

    @Test
    fun `no field takes more response keys than AniList allows`() {
        val over = CompiledOperations.names().flatMap { operation ->
            keysPerField(operation, CompiledOperations.selectionsOf(operation))
                .filter { it.second > LIMIT }
        }
        assertTrue("Over AniList's limit of $LIMIT keys per field: $over", over.isEmpty())
    }

    @Test
    fun `aliases of one field are counted together`() {
        // Anime, manga, characters, staff, studios and users, each its own aliased Page.
        val root = keysPerField("SearchEverythingQuery", CompiledOperations.selectionsOf("SearchEverythingQuery"))
            .first { it.first == "SearchEverythingQuery.Page" }
        assertEquals(6, root.second)
    }

    /** The response keys each field takes in every selection set under [path], as path and count. */
    private fun keysPerField(path: String, selections: List<CompiledSelection>): List<Pair<String, Int>> {
        val level = flatten(selections)
        val counts = level.groupBy { it.name }
            .map { (name, fields) -> "$path.$name" to fields.map { it.responseName }.toSet().size }
        val nested = level.flatMap { keysPerField("$path.${it.responseName}", it.selections) }
        return counts + nested
    }

    private fun flatten(selections: List<CompiledSelection>): List<CompiledField> = selections.flatMap {
        when (it) {
            is CompiledField -> listOf(it)
            is CompiledFragment -> flatten(it.selections)
        }
    }

    private companion object {
        const val LIMIT = 8
    }
}
