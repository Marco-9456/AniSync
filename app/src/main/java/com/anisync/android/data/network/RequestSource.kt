package com.anisync.android.data.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Names the feature a coroutine is working for, so [RequestLedger] can say who spent the budget.
 *
 * Set the way [AmbientRequestPriority] is: repositories build their own Apollo calls, so a tag
 * threaded through their signatures would touch thirty files. An element on the launching
 * coroutine reaches the interceptor instead.
 *
 * Tags are dotted and short, the feature first: `discover.rails`, `library.sync`, `worker.airing`.
 */
class AmbientRequestSource(val source: String) : AbstractCoroutineContextElement(Key) {

    override fun toString(): String = "AmbientRequestSource($source)"

    companion object Key : CoroutineContext.Key<AmbientRequestSource>
}

/** For `launch(requestSource("discover.rails")) { ... }`. */
fun requestSource(source: String): CoroutineContext = AmbientRequestSource(source)

/** Runs [block] with every AniList request it makes attributed to [source]. */
suspend fun <T> withRequestSource(
    source: String,
    block: suspend CoroutineScope.() -> T,
): T = withContext(AmbientRequestSource(source), block)

/** The source in force for the calling coroutine, or [UNTAGGED_SOURCE] when nothing set one. */
suspend fun resolveRequestSource(): String =
    currentCoroutineContext()[AmbientRequestSource]?.source ?: UNTAGGED_SOURCE

const val UNTAGGED_SOURCE = "untagged"
