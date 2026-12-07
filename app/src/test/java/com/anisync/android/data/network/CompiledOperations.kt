package com.anisync.android.data.network

import com.apollographql.apollo.api.CompiledSelection
import org.junit.Assert.assertTrue
import java.io.File

/** Every operation in `src/main/graphql`, as the selections Apollo compiled for it. */
internal object CompiledOperations {

    private val OPERATION = Regex("""^(query|mutation|subscription)\s+(\w+)""", RegexOption.MULTILINE)

    /** Class names of the generated operations, such as `GetViewerQuery`. */
    fun names(): List<String> {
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
    fun selectionsOf(operation: String): List<CompiledSelection> {
        val type = Class.forName("com.anisync.android.selections.${operation}Selections")
        val instance = type.getField("INSTANCE").get(null)
        return type.getMethod("get__root").invoke(instance) as List<CompiledSelection>
    }
}
