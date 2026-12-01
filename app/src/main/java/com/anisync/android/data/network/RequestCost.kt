package com.anisync.android.data.network

import com.apollographql.apollo.annotations.ApolloInternal
import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.CompiledCondition
import com.apollographql.apollo.api.CompiledField
import com.apollographql.apollo.api.CompiledFragment
import com.apollographql.apollo.api.CompiledSelection
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.variables
import com.apollographql.apollo.interceptor.ApolloInterceptor
import com.apollographql.apollo.interceptor.ApolloInterceptorChain
import kotlinx.coroutines.flow.Flow

/**
 * What a request costs against AniList's rate limit.
 *
 * Since 23/11/2026 a request is not one unit. Every root field costs one, and a `Page` costs one
 * for each list it holds. `pageInfo`, `__typename` and anything a directive leaves out are free.
 * Probed against the live API: three aliased `Media` took three, `Page { a: media b: media }` took
 * two, `Page { pageInfo media }` one, and a skipped alias nothing.
 */
internal object RequestCost {

    const val HEADER = "X-AniSync-Request-Cost"

    private const val PAGE = "Page"
    private const val PAGE_INFO = "pageInfo"
    private const val TYPENAME = "__typename"

    fun of(root: CompiledField, variables: Map<String, Any?>): Int {
        var cost = 0
        for (field in included(root.selections, variables)) {
            if (field.name == TYPENAME) continue
            cost += if (field.name == PAGE) {
                included(field.selections, variables)
                    .count { it.name != PAGE_INFO && it.name != TYPENAME }
                    .coerceAtLeast(1)
            } else {
                1
            }
        }
        return cost.coerceAtLeast(1)
    }

    @OptIn(ApolloInternal::class)
    fun <D : Operation.Data> of(operation: Operation<D>, adapters: CustomScalarAdapters): Int =
        of(operation.rootField(), operation.variables(adapters, withDefaultValues = true).valueMap)

    /** The fields AniList will run, with fragments flattened into the level they sit on. */
    private fun included(selections: List<CompiledSelection>, variables: Map<String, Any?>): List<CompiledField> {
        val out = ArrayList<CompiledField>(selections.size)
        for (selection in selections) {
            when (selection) {
                is CompiledField -> if (runs(selection.condition, variables)) out.add(selection)
                is CompiledFragment -> if (runs(selection.condition, variables)) {
                    out.addAll(included(selection.selections, variables))
                }
            }
        }
        return out
    }

    // Same reading as the normalized cache's: an unset variable counts as false.
    private fun runs(conditions: List<CompiledCondition>, variables: Map<String, Any?>): Boolean =
        conditions.all { condition ->
            val value = variables[condition.name] as? Boolean ?: false
            value != condition.inverted
        }
}

/**
 * Stamps each request with its [RequestCost] so [AniListHttpInterceptor] can charge the gate the
 * right amount. The header never leaves the device, the HTTP interceptor takes it off again.
 */
class RequestCostInterceptor : ApolloInterceptor {
    override fun <D : Operation.Data> intercept(
        request: ApolloRequest<D>,
        chain: ApolloInterceptorChain,
    ): Flow<ApolloResponse<D>> {
        val adapters = request.executionContext[CustomScalarAdapters] ?: CustomScalarAdapters.Empty
        val cost = runCatching { RequestCost.of(request.operation, adapters) }
            .onFailure { NetLog.w(TAG) { "AniSyncNet event=cost_failed op=${request.operation.name()} $it" } }
            .getOrDefault(1)
        return chain.proceed(request.newBuilder().addHttpHeader(RequestCost.HEADER, cost.toString()).build())
    }

    private companion object {
        const val TAG = "RequestCost"
    }
}
