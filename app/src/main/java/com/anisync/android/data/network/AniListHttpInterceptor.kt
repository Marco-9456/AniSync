package com.anisync.android.data.network

import com.anisync.android.data.util.ApiError
import com.apollographql.apollo.api.http.HttpHeader
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Identity, pacing and rate limit accounting for every AniList request.
 *
 * Deliberately small. It attaches who we are, waits its turn at [RateLimitGate], and folds the
 * response's rate limit headers back into the window. It classifies nothing and it never reads a
 * response body.
 *
 * That last part matters. The interceptor this replaces called `readUtf8()` on every response,
 * including multi-megabyte library collections, purely to substring-search for an embedded error
 * status. Classification now happens in [AniListErrorInterceptor], one layer up, where Apollo has
 * already parsed the errors and where the only bodies that get read are the small ones that failed.
 *
 * A request that arrives already carrying an `Authorization` header is left alone. That is how
 * [com.anisync.android.data.account.TokenedApolloClientFactory] polls accounts other than the
 * active one, and its failures must not disturb the active session.
 *
 * Every other request is signed with the token that was active when it arrived, and fails with
 * [ApiError.SessionChanged] if a different account is active by the time its answer comes back.
 *
 * It is also the one place every network request passes exactly once, so it is where
 * [RequestLedger] is told what went out, for whom and how it ended.
 */
@Singleton
class AniListHttpInterceptor @Inject constructor(
    private val session: SessionTokens,
    private val gate: RateLimitGate,
    private val ledger: RequestLedger,
) : HttpInterceptor {

    override suspend fun intercept(
        request: HttpRequest,
        chain: HttpInterceptorChain,
    ): HttpResponse {
        // Read before the wait at the gate, so a request made as one account is never sent as the
        // account that replaced it while it queued.
        val token = if (request.headers.has(AniListIdentity.HEADER_AUTHORIZATION)) null else session.getToken()
        val priority = resolveRequestPriority()
        val cost = request.headers.intValue(RequestCost.HEADER)?.coerceAtLeast(1) ?: 1
        val (operation, fingerprint) = RequestStamp.decode(request.headers.value(RequestStamp.HEADER))
        val ticket = ledger.begin(operation, resolveRequestSource(), priority, cost, fingerprint)
        var outcome = RequestOutcome.Cancelled
        var status: Int? = null
        var remaining: Int? = null
        try {
            try {
                gate.acquire(priority, cost)
            } catch (e: ApiError) {
                outcome = if (e is ApiError.Deferred) RequestOutcome.Deferred else RequestOutcome.Refused
                throw e
            }
            ledger.admitted(ticket)
            try {
                val response = chain.proceed(identify(request, token))
                status = response.statusCode
                remaining = response.headers.intValue(AniListIdentity.HEADER_RATE_REMAINING)
                gate.onResponse(
                    statusCode = response.statusCode,
                    limit = response.headers.intValue(AniListIdentity.HEADER_RATE_LIMIT),
                    remaining = remaining,
                    retryAfterSeconds = response.headers.longValue(AniListIdentity.HEADER_RETRY_AFTER),
                    cost = cost,
                )
                if (token != null && token != session.getToken()) {
                    // Thrown here, below the normalized cache, so an answer about the previous account
                    // never lands in the cache the next one reads.
                    outcome = RequestOutcome.SessionChanged
                    response.body?.close()
                    NetLog.i(TAG) { "AniSyncNet event=session_changed status=${response.statusCode}" }
                    throw ApiError.SessionChanged()
                }
                outcome = when (response.statusCode) {
                    in 200..299 -> RequestOutcome.Ok
                    RateLimitGate.HTTP_TOO_MANY_REQUESTS -> RequestOutcome.RateLimited
                    else -> RequestOutcome.Failed
                }
                return response
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (status == null) outcome = RequestOutcome.Failed
                throw e
            } finally {
                gate.release()
            }
        } finally {
            ledger.finish(ticket, outcome, status, remaining)
        }
    }

    private fun identify(request: HttpRequest, token: String?): HttpRequest {
        val builder = request.newBuilder()
            .headers(
                request.headers.filterNot {
                    it.name.equals(RequestCost.HEADER, ignoreCase = true) ||
                        it.name.equals(RequestStamp.HEADER, ignoreCase = true)
                },
            )
            .addHeader(AniListIdentity.HEADER_USER_AGENT, AniListIdentity.USER_AGENT)
            .addHeader(AniListIdentity.HEADER_REFERER, AniListIdentity.REFERER)

        token?.let { builder.addHeader(AniListIdentity.HEADER_AUTHORIZATION, "Bearer $it") }
        return builder.build()
    }

    private companion object {
        const val TAG = "AniListHttp"
    }
}

private fun List<HttpHeader>.has(name: String): Boolean =
    any { it.name.equals(name, ignoreCase = true) }

private fun List<HttpHeader>.value(name: String): String? =
    firstOrNull { it.name.equals(name, ignoreCase = true) }?.value?.trim()

internal fun List<HttpHeader>.intValue(name: String): Int? = value(name)?.toIntOrNull()

internal fun List<HttpHeader>.longValue(name: String): Long? = value(name)?.toLongOrNull()
