package com.anisync.android.data.freshness

import com.anisync.android.domain.RefreshMode
import com.apollographql.apollo.ApolloCall
import com.apollographql.apollo.api.Operation
import com.apollographql.cache.normalized.maxStale
import kotlin.time.Duration

/**
 * How stale a cached record may be and still be served. Apollo's max ages were written for Automatic,
 * where every lifetime is shorter than the age that guards it. Manual keeps a screen until it is
 * pulled, and a cache that expired its records after a few hours turned that into a refetch on the
 * first visit after them.
 */
fun staleAllowedIn(mode: RefreshMode): Duration =
    if (mode == RefreshMode.Manual) Duration.INFINITE else Duration.ZERO

/**
 * For a read the [FreshnessStore] has already approved. In Manual it takes whatever the cache holds,
 * whatever its age, and only a record that was never stored or was trimmed goes to the network.
 * Other modes read as before.
 */
fun <D : Operation.Data> ApolloCall<D>.allowStaleInManual(): ApolloCall<D> {
    val allowed = staleAllowedIn(Lifetimes.current)
    return if (allowed == Duration.ZERO) this else maxStale(allowed)
}
